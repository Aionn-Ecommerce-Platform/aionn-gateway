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
    }
}
