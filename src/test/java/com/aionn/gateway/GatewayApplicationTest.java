package com.aionn.gateway;

import com.aionn.gateway.config.GatewayRouteProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "aionn.gateway.security.secret=test-secret-test-secret-test-secret-123456"
})
class GatewayApplicationTest {

    @Autowired
    private GatewayRouteProperties routes;

    @Test
    void contextLoadsWithRequiredRoutes() {
        assertFalse(routes.routes().isEmpty());
        Set<String> routePaths = routes.routes().stream()
                .map(GatewayRouteProperties.RouteSpec::path)
                .collect(Collectors.toSet());
        assertTrue(routePaths.stream().anyMatch(path -> path.startsWith("/api/v1/")));
        assertTrue(routePaths.contains("/.well-known/ucp"));
        assertTrue(routePaths.contains("/ucp/v1/**"));
        assertTrue(routePaths.contains("/ucp/mcp"));
        assertTrue(routePaths.contains("/ucp/schemas/**"));
        assertTrue(routePaths.contains("/ucp/catalog/**"));
        assertTrue(routePaths.contains("/ws/chat/**"));
    }
}
