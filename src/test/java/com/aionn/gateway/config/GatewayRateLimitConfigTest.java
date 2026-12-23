package com.aionn.gateway.config;

import com.aionn.gateway.filter.IdentityRelayGlobalFilter;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GatewayRateLimitConfigTest {

    private final KeyResolver resolver = new GatewayRateLimitConfig().aionnKeyResolver();

    @Test
    void keysAuthenticatedRequestsByUser() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/orders")
                .header(IdentityRelayGlobalFilter.HEADER_USER_ID, "user-1")
                .build());

        assertEquals("user:user-1", resolver.resolve(exchange).block());
    }

    @Test
    void keysAnonymousAndBlankUserRequestsByRemoteAddress() {
        MockServerWebExchange anonymous = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/catalog/products")
                .remoteAddress(new InetSocketAddress("10.0.0.7", 5555))
                .build());
        assertEquals("ip:10.0.0.7", resolver.resolve(anonymous).block());

        MockServerWebExchange blank = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/catalog/products")
                .header(IdentityRelayGlobalFilter.HEADER_USER_ID, "  ")
                .build());
        assertEquals("ip:unknown", resolver.resolve(blank).block());
    }

    @Test
    void propertiesFallBackToSafeDefaults() {
        GatewayRateLimitProperties defaults = new GatewayRateLimitProperties(true, 0, 0, 0);
        assertEquals(50, defaults.replenishRate());
        assertEquals(100L, defaults.burstCapacity());
        assertEquals(1, defaults.requestedTokens());

        GatewayRateLimitProperties custom = new GatewayRateLimitProperties(false, 10, 20, 2);
        assertEquals(false, custom.enabled());
        assertEquals(10, custom.replenishRate());
        assertEquals(20L, custom.burstCapacity());
        assertEquals(2, custom.requestedTokens());
    }
}
