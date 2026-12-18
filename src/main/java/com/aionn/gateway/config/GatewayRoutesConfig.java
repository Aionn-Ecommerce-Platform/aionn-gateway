package com.aionn.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator aionnRouteLocator(RouteLocatorBuilder builder, GatewayRouteProperties properties) {
        RouteLocatorBuilder.Builder routes = builder.routes();
        for (GatewayRouteProperties.RouteSpec spec : properties.routes()) {
            routes.route(spec.id(), predicate -> predicate.path(spec.path()).uri(spec.uri()));
        }
        return routes.build();
    }
}