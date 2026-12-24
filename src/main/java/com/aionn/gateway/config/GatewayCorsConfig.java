package com.aionn.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class GatewayCorsConfig {

    private static final List<String> ALLOWED_METHODS =
            List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");

    private static final List<String> EXPOSED_HEADERS =
            List.of("X-Request-Id", "Idempotent-Replay");

    @Bean
    public CorsWebFilter aionnCorsWebFilter(
            @Value("${SECURITY_CORS_ALLOWED_ORIGINS:}") String allowedOrigins) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
                .toList();
        if (origins.isEmpty()) {
            return new CorsWebFilter(source);
        }

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(ALLOWED_METHODS);
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(EXPOSED_HEADERS);
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        source.registerCorsConfiguration("/api/**", configuration);
        source.registerCorsConfiguration("/ucp/**", configuration);
        source.registerCorsConfiguration("/.well-known/ucp", configuration);
        source.registerCorsConfiguration("/.well-known/oauth-authorization-server", configuration);
        source.registerCorsConfiguration("/.well-known/openid-configuration", configuration);
        source.registerCorsConfiguration("/.well-known/oauth-protected-resource", configuration);
        source.registerCorsConfiguration("/.well-known/oauth-protected-resource/**", configuration);
        return new CorsWebFilter(source);
    }
}
