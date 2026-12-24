package com.aionn.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "aionn.gateway")
public record GatewayRouteProperties(List<RouteSpec> routes) {

    public GatewayRouteProperties {
        routes = routes == null ? List.of() : List.copyOf(routes);
    }

    public record RouteSpec(String id, String uri, String path, List<String> methods) {

        public RouteSpec {
            methods = methods == null ? List.of() : List.copyOf(methods);
        }
    }
}