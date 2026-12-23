package com.aionn.gateway;

import com.aionn.gateway.config.GatewaySecurityProperties;
import com.aionn.gateway.filter.IdentityRelayGlobalFilter;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdentityRelayGlobalFilterTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";
    private final IdentityRelayGlobalFilter filter = new IdentityRelayGlobalFilter(new GatewaySecurityProperties(
            "aionn-identity", SECRET, true,
            List.of("/ucp/**", "/.well-known/ucp"),
            List.of("/api/v1/catalog/**"),
            List.of("/api/v1/auth/login")));

    @Test
    void stripsSpoofedHeadersAndInjectsVerifiedIdentity() {
        String token = Jwts.builder()
                .subject("user-123")
                .id("jti-1")
                .claim("sid", "session-1")
                .claim("roles", List.of("BUYER", "SELLER"))
                .claim("email", "buyer@example.com")
                .issuer("aionn-identity")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/orders")
                .header("Authorization", "Bearer " + token)
                .header("X-User-Id", "attacker")
                .header("X-User-Roles", "ADMIN")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        ServerWebExchange result = forwarded.get();
        assertEquals("user-123", result.getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("BUYER,SELLER", result.getRequest().getHeaders().getFirst("X-User-Roles"));
        assertEquals("session-1", result.getRequest().getHeaders().getFirst("X-Session-Id"));
        assertEquals("buyer@example.com", result.getRequest().getHeaders().getFirst("X-User-Email"));
    }

    @Test
    void rejectsInvalidTokenOnProtectedRoute() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/orders")
                .header("Authorization", "Bearer not-a-jwt")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertNull(forwarded.get());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void rejectsMissingTokenOnProtectedRoute() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/orders")
                .header("X-User-Id", "attacker")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertNull(forwarded.get());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void allowsPublicRouteAndStillStripsIdentityHeaders() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/catalog/products")
                .header("X-User-Id", "attacker")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertTrue(forwarded.get() != null);
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id"));
    }

    @Test
    void allowsAnonymousHeadOnPublicGetRoute() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .head("/api/v1/catalog/products")
                .header("X-User-Id", "attacker")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertTrue(forwarded.get() != null);
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id"));
    }

    @Test
    void relaysVerifiedIdentityOnPublicRouteWhenValidBearerPresented() {
        String token = Jwts.builder()
                .subject("merchant-owner-1")
                .id("jti-2")
                .claim("sid", "session-2")
                .claim("roles", List.of("BUYER", "MERCHANT"))
                .claim("email", "merchant_001@example.test")
                .issuer("aionn-identity")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/catalog/merchants/me")
                .header("Authorization", "Bearer " + token)
                .header("X-User-Id", "attacker")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        ServerWebExchange result = forwarded.get();
        assertTrue(result != null);
        assertEquals("merchant-owner-1", result.getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("BUYER,MERCHANT", result.getRequest().getHeaders().getFirst("X-User-Roles"));
        assertEquals("session-2", result.getRequest().getHeaders().getFirst("X-Session-Id"));
        assertEquals("merchant_001@example.test", result.getRequest().getHeaders().getFirst("X-User-Email"));
    }

    @Test
    void allowsPublicRouteAnonymouslyWhenBearerIsInvalid() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/catalog/merchants/me")
                .header("Authorization", "Bearer not-a-jwt")
                .header("X-User-Id", "attacker")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertTrue(forwarded.get() != null);
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-User-Roles"));
    }

    @Test
    void relaysIdentityWithCaseInsensitiveBearerScheme() {
        String token = Jwts.builder()
                .subject("merchant-owner-2")
                .id("jti-3")
                .claim("roles", List.of("MERCHANT"))
                .issuer("aionn-identity")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/catalog/merchants/me")
                .header("Authorization", "bearer " + token)
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertTrue(forwarded.get() != null);
        assertEquals("merchant-owner-2", forwarded.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("MERCHANT", forwarded.get().getRequest().getHeaders().getFirst("X-User-Roles"));
    }

    @Test
    void missingSubjectStaysAnonymousOnPublicRouteButRejectedOnProtectedRoute() {
        String token = Jwts.builder()
                .id("jti-4")
                .claim("roles", List.of("BUYER"))
                .issuer("aionn-identity")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();
        MockServerWebExchange publicExchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/catalog/merchants/me")
                .header("Authorization", "Bearer " + token)
                .header("X-User-Id", "attacker")
                .build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        filter.filter(publicExchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        }).block();
        assertTrue(forwarded.get() != null);
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-User-Roles"));

        MockServerWebExchange protectedExchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/orders")
                .header("Authorization", "Bearer " + token)
                .build());
        AtomicReference<ServerWebExchange> protectedForwarded = new AtomicReference<>();
        filter.filter(protectedExchange, ex -> {
            protectedForwarded.set(ex);
            return Mono.empty();
        }).block();
        assertNull(protectedForwarded.get());
        assertEquals(HttpStatus.UNAUTHORIZED, protectedExchange.getResponse().getStatusCode());
    }
}