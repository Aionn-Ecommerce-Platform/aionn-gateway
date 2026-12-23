package com.aionn.gateway.config;

import com.aionn.gateway.filter.IdentityRelayGlobalFilter;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Resolves the token-bucket key for the gateway rate limiter: the authenticated user id when the
 * relay filter has already verified the JWT, otherwise the client IP address.
 */
@Configuration
public class GatewayRateLimitConfig {

    @Bean
    public KeyResolver aionnKeyResolver() {
        return exchange -> {
            String userId = exchange.getRequest().getHeaders()
                    .getFirst(IdentityRelayGlobalFilter.HEADER_USER_ID);
            if (userId != null && !userId.isBlank()) {
                return Mono.just("user:" + userId);
            }
            String apiKey = exchange.getRequest().getHeaders().getFirst("X-UCP-Api-Key");
            if (apiKey != null && !apiKey.isBlank()) {
                // Give each UCP agent its own bucket without keeping the raw key in Redis keys.
                return Mono.just("agent:" + sha256Hex(apiKey).substring(0, 24));
            }
            InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
            String host = remote == null || remote.getAddress() == null
                    ? "unknown" : remote.getAddress().getHostAddress();
            return Mono.just("ip:" + host);
        };
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
