package com.aionn.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "aionn.gateway.security")
public record GatewaySecurityProperties(
        String issuer,
        String secret,
        boolean enabled,
        List<String> publicPathPatterns,
        List<String> publicGetPathPatterns,
        List<String> publicPostPathPatterns) {

    public GatewaySecurityProperties {
        issuer = (issuer == null || issuer.isBlank()) ? "aionn-identity" : issuer;
        publicPathPatterns = publicPathPatterns == null ? List.of() : List.copyOf(publicPathPatterns);
        publicGetPathPatterns = publicGetPathPatterns == null ? List.of() : List.copyOf(publicGetPathPatterns);
        publicPostPathPatterns = publicPostPathPatterns == null ? List.of() : List.copyOf(publicPostPathPatterns);
    }
}