package com.aionn.gateway.config;

import com.aionn.gateway.filter.IdentityRelayGlobalFilter;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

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
            InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
            String host = remote == null || remote.getAddress() == null
                    ? "unknown" : remote.getAddress().getHostAddress();
            return Mono.just("ip:" + host);
        };
    }
}
