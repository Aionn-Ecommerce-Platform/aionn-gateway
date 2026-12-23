package com.aionn.gateway.filter;

import com.aionn.gateway.config.GatewaySecurityProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Set;

@Component
public class IdentityRelayGlobalFilter implements GlobalFilter, Ordered {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLES = "X-User-Roles";
    public static final String HEADER_USER_EMAIL = "X-User-Email";
    public static final String HEADER_USER_PERMISSIONS = "X-User-Permissions";
    public static final String HEADER_SESSION_ID = "X-Session-Id";
    private static final Set<String> STRIPPED_HEADERS = Set.of(
            HEADER_USER_ID, HEADER_USER_ROLES, HEADER_USER_EMAIL, HEADER_USER_PERMISSIONS,
            HEADER_SESSION_ID, "X-Gateway-Signature");

    private static final Logger log = LoggerFactory.getLogger(IdentityRelayGlobalFilter.class);
    private final GatewaySecurityProperties properties;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public IdentityRelayGlobalFilter(GatewaySecurityProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        ServerHttpRequest.Builder mutated = request.mutate()
                .headers(headers -> STRIPPED_HEADERS.forEach(headers::remove));

        String path = request.getURI().getPath();
        if (path.startsWith("/internal/") || path.startsWith("/actuator/")) {
            return reject(exchange, HttpStatus.NOT_FOUND, "not_found", "Route not available");
        }

        if (!properties.enabled()) {
            return chain.filter(exchange.mutate().request(mutated.build()).build());
        }

        boolean publicRoute = isPublic(request.getMethod(), path);
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || authorization.isBlank()) {
            // Public routes stay anonymous; every other route requires a bearer token at the edge
            // (UCP routes authenticate with the agent API key and are listed as public paths).
            if (publicRoute) {
                return chain.filter(exchange.mutate().request(mutated.build()).build());
            }
            return reject(exchange, HttpStatus.UNAUTHORIZED, "unauthorized", "Missing Authorization header");
        }
        if (!authorization.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
            if (publicRoute) {
                return chain.filter(exchange.mutate().request(mutated.build()).build());
            }
            return reject(exchange, HttpStatus.UNAUTHORIZED, "unauthorized", "Invalid Authorization header");
        }
        String token = authorization.substring("Bearer ".length()).trim();
        try {
            Claims claims = parse(token);
            List<String> roles = toStringList(claims.get("roles"));
            List<String> permissions = toStringList(claims.get("permissions"));
            String userId = claims.getSubject();
            String sessionId = claims.get("sid", String.class);
            if (userId == null || userId.isBlank()) {
                if (publicRoute) {
                    return chain.filter(exchange.mutate().request(mutated.build()).build());
                }
                return reject(exchange, HttpStatus.UNAUTHORIZED, "unauthorized", "Token subject missing");
            }
            mutated.header(HEADER_USER_ID, userId);
            if (sessionId != null) {
                mutated.header(HEADER_SESSION_ID, sessionId);
            }
            if (!roles.isEmpty()) {
                mutated.header(HEADER_USER_ROLES, String.join(",", roles));
            }
            if (!permissions.isEmpty()) {
                mutated.header(HEADER_USER_PERMISSIONS, String.join(",", permissions));
            }
            if (claims.get("email") instanceof String email && !email.isBlank()) {
                mutated.header(HEADER_USER_EMAIL, email);
            }
            return chain.filter(exchange.mutate().request(mutated.build()).build());
        } catch (JwtException | IllegalArgumentException | IllegalStateException ex) {
            log.debug("Rejected invalid gateway token: {}", ex.getMessage());
            if (publicRoute) {
                // Public routes still allow anonymous access, but never relay spoofed headers.
                return chain.filter(exchange.mutate().request(mutated.build()).build());
            }
            return reject(exchange, HttpStatus.UNAUTHORIZED, "unauthorized", "Invalid or expired access token");
        }
    }

    private boolean isPublic(HttpMethod method, String path) {
        if (matchesAny(path, properties.publicPathPatterns())) {
            return true;
        }
        if ((HttpMethod.GET.equals(method) || HttpMethod.HEAD.equals(method))
                && matchesAny(path, properties.publicGetPathPatterns())) {
            return true;
        }
        return HttpMethod.POST.equals(method) && matchesAny(path, properties.publicPostPathPatterns());
    }

    private boolean matchesAny(String path, List<String> patterns) {
        for (String pattern : patterns) {
            if (pathMatcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private Claims parse(String token) {
        String secret = properties.secret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("Gateway JWT secret is not configured (GATEWAY_JWT_SECRET)");
        }
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.issuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private static List<String> toStringList(Object raw) {
        if (raw instanceof Collection<?> collection) {
            return collection.stream().map(String::valueOf).toList();
        }
        if (raw instanceof String string && !string.isBlank()) {
            return List.of(string.split(","));
        }
        return List.of();
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String code, String message) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"success\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}}";
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse().bufferFactory().wrap(bytes)));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}