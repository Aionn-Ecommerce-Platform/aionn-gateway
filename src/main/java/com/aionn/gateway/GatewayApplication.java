package com.aionn.gateway;

import com.aionn.gateway.config.GatewayRateLimitProperties;
import com.aionn.gateway.config.GatewayRouteProperties;
import com.aionn.gateway.config.GatewaySecurityProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({GatewayRouteProperties.class, GatewaySecurityProperties.class,
        GatewayRateLimitProperties.class})
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}