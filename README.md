# Aionn Gateway

Reactive API gateway for the Aionn microservices platform, built with Spring Cloud Gateway (WebFlux). It is the single public entry point in front of the backend services and is responsible for routing, CORS, JWT verification with identity header relay, service discovery, and observability. It owns no business logic and no database.

## Architecture

The gateway is the public edge of the microservices stack. Browser UIs and UCP clients call the gateway; it routes API and WebSocket traffic to backend services through Eureka and forwards UCP paths directly to the standalone UCP adapter.

```mermaid
flowchart LR
    Client["Clients"]

    Gateway["aionn-gateway :8080"]
    Eureka["aionn-discovery :8761"]
    UCP["aionn-ucp"]
    Monitoring["Monitoring"]

    subgraph Services["Aionn microservices"]
        direction TB
        Identity["identity-service"]
        Catalog["catalog-service"]
        Inventory["inventory-service"]
        Ordering["ordering-service"]
        Payment["payment-service"]
        Shipping["shipping-service"]
        Promotion["promotion-service"]
        Notification["notification-service"]
        Recommendation["recommendation-service"]
        Chat["chat-service"]
    end

    Client -->|"/api/v1/**, /ws/chat/**"| Gateway
    Client -->|"/.well-known/ucp, /ucp/**"| Gateway

    Gateway -->|"lb://aionn-identity-service"| Identity
    Gateway -->|"lb://aionn-catalog-service"| Catalog
    Gateway -->|"lb://aionn-inventory-service"| Inventory
    Gateway -->|"lb://aionn-ordering-service"| Ordering
    Gateway -->|"lb://aionn-payment-service"| Payment
    Gateway -->|"lb://aionn-shipping-service"| Shipping
    Gateway -->|"lb://aionn-promotion-service"| Promotion
    Gateway -->|"lb://aionn-notification-service"| Notification
    Gateway -->|"lb://aionn-recommendation-service"| Recommendation
    Gateway -->|"lb://aionn-chat-service · /ws/chat/**"| Chat
    Gateway -->|"direct HTTP via UCP_URI"| UCP

    Gateway -.->|"discover service instances"| Eureka
    Services -.->|"register"| Eureka
    UCP -->|"gRPC / internal HTTP"| Ordering

    Gateway -.->|"metrics · traces · logs"| Monitoring
```

Service map:

- `aionn-gateway` (`SERVER_PORT`, default `8080`): the only public edge for `/api/v1/**`, `/ws/chat/**`, and UCP routes (`/.well-known/ucp`, `/ucp/v1/**`, `/ucp/mcp`, `/ucp/schemas/**`, `/ucp/catalog/**`).
- `aionn-discovery` (Eureka): service registry used by the gateway and backend services; the gateway resolves `lb://aionn-*-service` targets through it.
- Backend microservices:
  - `identity-service`: authentication, JWT/refresh sessions, users, addresses, KYC, agent identities.
  - `catalog-service`: products, categories, brands, reviews, and OpenSearch indexing.
  - `inventory-service`: stock levels, warehouses, reservations, and transfers.
  - `ordering-service`: carts, orders, checkout orchestration, returns, and compensation.
  - `payment-service`: Stripe (cards, 3DS, Connect), VNPay, COD, payouts, and payment webhooks.
  - `shipping-service`: shipping quotes, shipments, labels, and carrier webhooks.
  - `promotion-service`: vouchers, flash sales, campaigns, and banners.
  - `notification-service`: email/SMS/push notifications and subscriptions.
  - `recommendation-service`: home and product recommendations.
  - `chat-service`: buyer/merchant chat, presence, and the `/ws/chat/**` WebSocket endpoint.
- `aionn-ucp`: standalone UCP adapter addressed through `UCP_URI`. The gateway proxies `/.well-known/ucp`, `/ucp/v1/**`, `/ucp/mcp`, `/ucp/schemas/**`, and `/ucp/catalog/**` to it directly (not through Eureka load balancing); the adapter exposes the UCP REST API and a Streamable HTTP MCP endpoint, and calls the commerce backend over internal gRPC/HTTP.
- Data ownership: each service owns its own PostgreSQL database (`aionn_identity`, `aionn_catalog`, `aionn_inventory`, `aionn_ordering`, `aionn_payment`, `aionn_shipping`, `aionn_promotion`, `aionn_notification`, `aionn_recommendation`, `aionn_chat`, `aionn_ucp`) with its own Flyway migrations; databases are never shared between services.

## What it does

- Routes `/api/v1/**` requests to backend services registered in Eureka (`lb://aionn-catalog-service`, `lb://aionn-ordering-service`, `lb://aionn-payment-service`, etc.), preserving the monolith REST paths.
- Routes UCP traffic to the standalone UCP adapter (`UCP_URI`): `/.well-known/ucp`, `/ucp/v1/**`, `/ucp/mcp`, `/ucp/schemas/**`, and `/ucp/catalog/**`.
- Routes chat WebSocket traffic at `/ws/chat/**` to `aionn-chat-service`.
- Applies CORS for `/api/**`, `/ucp/**`, and `/.well-known/ucp` from `SECURITY_CORS_ALLOWED_ORIGINS` (credentials enabled, all headers allowed, exposes `X-Request-Id` and `Idempotent-Replay`).
- Strips client-supplied identity headers (`X-User-Id`, `X-User-Roles`, `X-User-Email`, `X-User-Permissions`, `X-Session-Id`, `X-Gateway-Signature`) so they cannot be spoofed.
- Verifies a `Bearer` access token when present using `IDENTITY_JWT_ISSUER` and the HMAC secret `GATEWAY_JWT_SECRET`, then relays claims downstream as `X-User-Id` (subject), `X-Session-Id` (`sid`), `X-User-Roles`, `X-User-Permissions`, and `X-User-Email`.
  - Public routes (configured in `aionn.gateway.security`) allow anonymous access; invalid tokens on public routes are treated as anonymous and identity headers are still stripped.
  - Protected routes return `401` with a JSON error envelope for invalid/expired tokens or a missing subject.
  - Requests without an `Authorization` header pass through for downstream services to authorize.
- Blocks `/internal/**` and `/actuator/**` paths from being proxied to downstream services.
- Exposes health, info, metrics, and Prometheus endpoints through Spring Boot Actuator and publishes OpenTelemetry traces over OTLP.

## Configuration

Routes are declared in [`src/main/resources/gateway-routes.yml`](src/main/resources/gateway-routes.yml), imported through `spring.config.import: classpath:gateway-routes.yml`, bound by `GatewayRouteProperties`, and registered by `GatewayRoutesConfig` as a `RouteLocator`. Keep route paths in sync with the target service controllers.

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Gateway HTTP port |
| `EUREKA_URL` | `http://localhost:8761/eureka/` | Eureka server URL |
| `EUREKA_REGISTER` | `true` | Register the gateway in Eureka |
| `EUREKA_INSTANCE_HOSTNAME` | `localhost` | Hostname advertised to Eureka |
| `GATEWAY_AUTH_ENABLED` | `true` | Enable JWT verification and identity relay |
| `IDENTITY_JWT_ISSUER` | `aionn-identity` | Expected JWT issuer |
| `GATEWAY_JWT_SECRET` | empty | HMAC secret for access token verification; required when auth is enabled |
| `SECURITY_CORS_ALLOWED_ORIGINS` | empty | Comma-separated list of allowed browser origins |
| `UCP_URI` | `http://aionn-ucp:8081` | Base URI of the standalone UCP adapter |
| `OTEL_TRACES_SAMPLER_PROBABILITY` | `1.0` | Trace sampling probability |
| `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` | `http://localhost:4318/v1/traces` | OTLP trace exporter endpoint |
| `LOG_LEVEL` | `INFO` | `com.aionn` log level |

Public endpoint patterns live in `src/main/resources/application.yml` under `aionn.gateway.security` (`public-path-patterns`, `public-get-path-patterns`, `public-post-path-patterns`).

## Observability

- `GET /actuator/health` and readiness probes.
- `GET /actuator/info`, `/actuator/metrics`, `/actuator/prometheus` (Micrometer with Prometheus registry and HTTP latency histograms).
- OpenTelemetry tracing through the OTLP exporter.
- Structured Logstash console logging.

## Development

Requires Java 21.

```bash
./gradlew test
./gradlew bootRun
./gradlew bootJar
```

Integrated runs expect Eureka and the target backend services to be available; tests disable Eureka discovery.

Build and run the container image (the Dockerfile copies the already-built boot jar):

```bash
./gradlew bootJar
docker build -t aionn-gateway .
docker run --rm -p 8080:8080 \
  -e EUREKA_URL=http://host.docker.internal:8761/eureka/ \
  -e GATEWAY_JWT_SECRET=<secret> \
  -e SECURITY_CORS_ALLOWED_ORIGINS=http://localhost:3000 \
  aionn-gateway
```

## Adding or changing a route

1. Update the service controller and its mapping.
2. Add or update the route entry (`id`, `uri`, `path`) in `src/main/resources/gateway-routes.yml`.
3. If the endpoint is public, add it to the appropriate `public-*` pattern list in `src/main/resources/application.yml`.
