package com.aionn.gateway;

import com.aionn.gateway.config.GatewayRouteProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
    void contextLoadsWithAllControllerRoutes() throws IOException {
        assertFalse(routes.routes().isEmpty());
        Set<String> routePaths = routes.routes().stream()
                .map(GatewayRouteProperties.RouteSpec::path)
                .collect(Collectors.toSet());
        List<String> bases = Files.readAllLines(Path.of("scripts/controller-routes.tsv")).stream()
                .skip(1)
                .filter(line -> !line.isBlank())
                .map(line -> line.split("\t")[0])
                .toList();
        for (String base : bases) {
            assertTrue(routePaths.contains(base + "/**") || routePaths.contains(base),
                    "Missing gateway route for controller base " + base);
        }
        assertTrue(routePaths.contains("/.well-known/ucp"));
        assertTrue(routePaths.contains("/ucp/mcp"));
        assertTrue(routePaths.contains("/ucp/schemas/**"));
        assertTrue(routePaths.contains("/ucp/catalog/**"));
        assertTrue(routePaths.contains("/ws/chat/**"));
    }
}