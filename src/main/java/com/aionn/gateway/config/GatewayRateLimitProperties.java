package com.aionn.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aionn.gateway.rate-limit")
public record GatewayRateLimitProperties(
        boolean enabled,
        int replenishRate,
        long burstCapacity,
        int requestedTokens) {

    public GatewayRateLimitProperties {
        replenishRate = replenishRate <= 0 ? 50 : replenishRate;
        burstCapacity = burstCapacity <= 0 ? 100 : burstCapacity;
        requestedTokens = requestedTokens <= 0 ? 1 : requestedTokens;
        if (requestedTokens > burstCapacity) {
            // A token cost above the bucket capacity can never be satisfied by the limiter.
            requestedTokens = (int) Math.min(Integer.MAX_VALUE, burstCapacity);
        }
    }
}
