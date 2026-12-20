package com.aionn.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.reactive.CorsWebFilter;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayCorsConfigTest {

    @Test
    void allowsConfiguredOriginOnPreflightWithoutReachingDownstream() {
        CorsWebFilter filter = new GatewayCorsConfig()
                .aionnCorsWebFilter("https://tuantranpro.id.vn, https://www.tuantranpro.id.vn");
        MockServerHttpRequest request = MockServerHttpRequest
                .options("https://api.tuantranpro.id.vn/api/v1/recommendations/home")
                .header(HttpHeaders.ORIGIN, "https://tuantranpro.id.vn")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.GET.name())
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        filter.filter(exchange, ignored -> {
            chainCalled.set(true);
            return Mono.empty();
        }).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .isEqualTo("https://tuantranpro.id.vn");
        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                .isEqualTo("true");
    }

    @Test
    void doesNotAllowUnknownOrigin() {
        CorsWebFilter filter = new GatewayCorsConfig().aionnCorsWebFilter("https://tuantranpro.id.vn");
        MockServerHttpRequest request = MockServerHttpRequest
                .options("/api/v1/recommendations/home")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.GET.name())
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, ignored -> Mono.empty()).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void doesNotAllowLocalhostWhenOriginsAreNotConfigured() {
        CorsWebFilter filter = new GatewayCorsConfig().aionnCorsWebFilter("");
        MockServerHttpRequest request = MockServerHttpRequest
                .options("/api/v1/recommendations/home")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.GET.name())
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, ignored -> Mono.empty()).block();

        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
    }

    @Test
    void doesNotApplyCorsToActuatorPaths() {
        CorsWebFilter filter = new GatewayCorsConfig().aionnCorsWebFilter("https://tuantranpro.id.vn");
        MockServerHttpRequest request = MockServerHttpRequest
                .options("/actuator/env")
                .header(HttpHeaders.ORIGIN, "https://tuantranpro.id.vn")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.GET.name())
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, ignored -> Mono.empty()).block();

        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
    }
}
