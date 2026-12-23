package com.aionn.gateway.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator aionnRouteLocator(RouteLocatorBuilder builder,
                                          GatewayRouteProperties properties,
                                          GatewayRateLimitProperties rateLimitProperties,
                                          ObjectProvider<KeyResolver> keyResolver,
                                          ObjectProvider<RedisRateLimiter> rateLimiter) {
        RouteLocatorBuilder.Builder routes = builder.routes();
        boolean rateLimitEnabled = rateLimitProperties.enabled();
        KeyResolver resolver = rateLimitEnabled ? keyResolver.getIfAvailable() : null;
        RedisRateLimiter limiter = rateLimitEnabled ? rateLimiter.getIfAvailable() : null;
        if (rateLimitEnabled && (resolver == null || limiter == null)) {
            throw new IllegalStateException(
                    "Gateway rate limiting is enabled but no KeyResolver/RedisRateLimiter bean is available");
        }
        for (GatewayRouteProperties.RouteSpec spec : properties.routes()) {
            if (rateLimitEnabled) {
                routes.route(spec.id(), predicate -> predicate.path(spec.path())
                        .filters(f -> f.requestRateLimiter()
                                .rateLimiter(RedisRateLimiter.class, c -> c
                                        .setReplenishRate(rateLimitProperties.replenishRate())
                                        .setBurstCapacity(rateLimitProperties.burstCapacity())
                                        .setRequestedTokens(rateLimitProperties.requestedTokens()))
                                .configure(c -> c.setKeyResolver(resolver)))
                        .uri(spec.uri()));
            } else {
                routes.route(spec.id(), predicate -> predicate.path(spec.path()).uri(spec.uri()));
            }
        }
        return routes.build();
    }
}
