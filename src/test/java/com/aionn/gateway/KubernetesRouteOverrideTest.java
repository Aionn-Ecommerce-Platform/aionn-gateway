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
        "aionn.gateway.security.secret=test-secret-test-secret-test-secret-123456",
        "AIONN_IDENTITY_URI=http://aionn-identity-service:8081",
        "AIONN_CATALOG_URI=http://aionn-catalog-service:8082",
        "AIONN_INVENTORY_URI=http://aionn-inventory-service:8083",
        "AIONN_ORDERING_URI=http://aionn-ordering-service:8084",
        "AIONN_PAYMENT_URI=http://aionn-payment-service:8085",
        "AIONN_SHIPPING_URI=http://aionn-shipping-service:8086",
        "AIONN_PROMOTION_URI=http://aionn-promotion-service:8087",
        "AIONN_NOTIFICATION_URI=http://aionn-notification-service:8088",
        "AIONN_RECOMMENDATION_URI=http://aionn-recommendation-service:8089",
        "AIONN_CHAT_URI=http://aionn-chat-service:8090"
})
class KubernetesRouteOverrideTest {

    @Autowired
    private GatewayRouteProperties routes;

    @Test
    void routesUseKubernetesServiceUrisWhenConfigured() {
        Set<String> uris = routes.routes().stream()
                .map(GatewayRouteProperties.RouteSpec::uri)
                .collect(Collectors.toSet());

        assertTrue(uris.contains("http://aionn-identity-service:8081"));
        assertTrue(uris.contains("http://aionn-catalog-service:8082"));
        assertTrue(uris.contains("http://aionn-inventory-service:8083"));
        assertTrue(uris.contains("http://aionn-ordering-service:8084"));
        assertTrue(uris.contains("http://aionn-payment-service:8085"));
        assertTrue(uris.contains("http://aionn-shipping-service:8086"));
        assertTrue(uris.contains("http://aionn-promotion-service:8087"));
        assertTrue(uris.contains("http://aionn-notification-service:8088"));
        assertTrue(uris.contains("http://aionn-recommendation-service:8089"));
        assertTrue(uris.contains("http://aionn-chat-service:8090"));
        assertFalse(uris.stream().anyMatch(uri -> uri.startsWith("lb://")));
    }
}
