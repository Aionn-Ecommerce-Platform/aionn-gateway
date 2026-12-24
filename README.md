# Aionn Gateway

Reactive API gateway for the Aionn microservices platform, built with Spring Cloud Gateway (WebFlux). It is the single public entry point in front of the backend services and is responsible for routing, CORS, JWT verification with identity header relay, service discovery, and observability. It owns no business logic and no database.

## Architecture

The gateway is the public edge of the microservices stack. Browser UIs and UCP clients call the gateway. In local Docker Compose it resolves backend service instances through Eureka; in Kubernetes it calls each service's Kubernetes Service directly through environment-provided URLs and Eureka is disabled. UCP paths are always proxied directly through `UCP_URI`.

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

    Gateway -->|"AIONN_IDENTITY_URI"| Identity
    Gateway -->|"AIONN_CATALOG_URI"| Catalog
    Gateway -->|"AIONN_INVENTORY_URI"| Inventory
    Gateway -->|"AIONN_ORDERING_URI"| Ordering
    Gateway -->|"AIONN_PAYMENT_URI"| Payment
    Gateway -->|"AIONN_SHIPPING_URI"| Shipping
    Gateway -->|"AIONN_PROMOTION_URI"| Promotion
    Gateway -->|"AIONN_NOTIFICATION_URI"| Notification
    Gateway -->|"AIONN_RECOMMENDATION_URI"| Recommendation
    Gateway -->|"AIONN_CHAT_URI · /ws/chat/**"| Chat
    Gateway -->|"direct HTTP via UCP_URI"| UCP

    Gateway -.->|"local mode only"| Eureka
    Services -.->|"local mode only"| Eureka
    UCP -->|"gRPC / internal HTTP"| Ordering

    Gateway -.->|"metrics · traces · logs"| Monitoring
```

Service map:

- `aionn-gateway` (`SERVER_PORT`, default `8080`): the only public edge for `/api/v1/**`, `/ws/chat/**`, and UCP routes (`/.well-known/ucp`, `/ucp/v1/**`, `/ucp/mcp`, `/ucp/schemas/**`, `/ucp/catalog/**`, `/ucp/oauth2/**`, `/.well-known/oauth-authorization-server`, `/.well-known/openid-configuration`, `/.well-known/oauth-protected-resource`, `/.well-known/oauth-protected-resource/**`).
- `aionn-discovery` (Eureka): service registry used in local Docker Compose; services register there and the gateway resolves the default `lb://aionn-*-service` upstreams through it. It is not deployed to Kubernetes; there, Kubernetes Service DNS and readiness probes provide service discovery and load balancing.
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
- `aionn-ucp`: standalone UCP adapter addressed through `UCP_URI`. The gateway proxies `/.well-known/ucp`, `/ucp/v1/**`, `/ucp/mcp`, `/ucp/schemas/**`, `/ucp/catalog/**`, the OAuth endpoints `/ucp/oauth2/**` and the OAuth discovery documents (`/.well-known/oauth-authorization-server`, `/.well-known/openid-configuration`, `/.well-known/oauth-protected-resource`, `/.well-known/oauth-protected-resource/**`) to it directly through the configured URL (not through Eureka); the adapter exposes the UCP REST API, the OAuth 2.0 authorization server for identity linking, and a Streamable HTTP MCP endpoint, and calls the commerce backend over internal gRPC/HTTP.
- Data ownership: each service owns its own PostgreSQL database and credentials with its own Flyway migrations; databases are never shared between services.

## What it does

- Routes `/api/v1/**` requests to the upstream configured for each service via `AIONN_*_URI`: local default is `lb://aionn-*-service` through Eureka; Kubernetes overrides them with `http://aionn-*-service:<port>` direct Kubernetes Services, preserving the monolith REST paths.
- Routes UCP traffic to the standalone UCP adapter (`UCP_URI`): `/.well-known/ucp`, `/ucp/v1/**`, `/ucp/mcp`, `/ucp/schemas/**`, `/ucp/catalog/**`, `/ucp/oauth2/**`, `/.well-known/oauth-authorization-server`, `/.well-known/openid-configuration`, `/.well-known/oauth-protected-resource` and `/.well-known/oauth-protected-resource/**` (the discovery routes accept `GET`/`HEAD` only).
- Routes chat WebSocket traffic at `/ws/chat/**` through `AIONN_CHAT_URI` (local `lb://aionn-chat-service`, Kubernetes `http://aionn-chat-service:8090`).
- Applies CORS for `/api/**`, `/ucp/**`, `/.well-known/ucp` and the OAuth discovery documents (`/.well-known/oauth-authorization-server`, `/.well-known/openid-configuration`, `/.well-known/oauth-protected-resource`, `/.well-known/oauth-protected-resource/**`) from `SECURITY_CORS_ALLOWED_ORIGINS` (credentials enabled, all headers allowed, exposes `X-Request-Id` and `Idempotent-Replay`).
- Strips client-supplied identity headers (`X-User-Id`, `X-User-Roles`, `X-User-Email`, `X-User-Permissions`, `X-Session-Id`, `X-Gateway-Signature`) so they cannot be spoofed.
- Verifies a `Bearer` access token when present using `IDENTITY_JWT_ISSUER` and the HMAC secret `GATEWAY_JWT_SECRET`, then relays claims downstream as `X-User-Id` (subject), `X-Session-Id` (`sid`), `X-User-Roles`, `X-User-Permissions`, and `X-User-Email`.
  - Public routes (configured in `aionn.gateway.security`) allow anonymous access; invalid tokens on public routes are treated as anonymous and identity headers are still stripped.
  - Protected routes require a valid `Bearer` token: a missing `Authorization` header, an invalid/expired token, or a token without a subject returns `401` with a JSON error envelope.
  - Public GET patterns also allow anonymous `HEAD` requests (for example health checks, catalog metadata and the OAuth discovery documents `/.well-known/oauth-authorization-server`, `/.well-known/openid-configuration`, `/.well-known/oauth-protected-resource` and `/.well-known/oauth-protected-resource/**`). UCP OAuth endpoints under `/ucp/oauth2/**` are public because they authenticate the client or the signed-in customer themselves.
- Applies Redis-backed token-bucket rate limiting (`RequestRateLimiter` + `RedisRateLimiter`) to every route, keyed by the verified user id, then the UCP agent API-key fingerprint, then the client IP (so agents behind shared egress do not share one budget). Exceeding the limit returns `429`; disable with `GATEWAY_RATE_LIMIT_ENABLED=false`.
- Blocks `/internal/**` and `/actuator/**` paths from being proxied to downstream services.
- Exposes health, info, metrics, and Prometheus endpoints through Spring Boot Actuator and publishes OpenTelemetry traces over OTLP.

## Configuration

Routes are declared in [`src/main/resources/gateway-routes.yml`](src/main/resources/gateway-routes.yml), imported through `spring.config.import: classpath:gateway-routes.yml`, bound by `GatewayRouteProperties`, and registered by `GatewayRoutesConfig` as a `RouteLocator`. Keep route paths in sync with the target service controllers.

### Upstream routing modes

Each backend service route uses an environment-overridable URI. The defaults target Eureka (`lb://`) for local Docker Compose; Kubernetes overrides every variable with the corresponding Kubernetes Service URL and disables Eureka (`EUREKA_CLIENT_ENABLED=false`, `EUREKA_REGISTER=false`, `EUREKA_FETCH=false`).

| Service | Override variable | Local/Compose default | Kubernetes value |
| --- | --- | --- | --- |
| identity | `AIONN_IDENTITY_URI` | `lb://aionn-identity-service` | `http://aionn-identity-service:8081` |
| catalog | `AIONN_CATALOG_URI` | `lb://aionn-catalog-service` | `http://aionn-catalog-service:8082` |
| inventory | `AIONN_INVENTORY_URI` | `lb://aionn-inventory-service` | `http://aionn-inventory-service:8083` |
| ordering | `AIONN_ORDERING_URI` | `lb://aionn-ordering-service` | `http://aionn-ordering-service:8084` |
| payment | `AIONN_PAYMENT_URI` | `lb://aionn-payment-service` | `http://aionn-payment-service:8085` |
| shipping | `AIONN_SHIPPING_URI` | `lb://aionn-shipping-service` | `http://aionn-shipping-service:8086` |
| promotion | `AIONN_PROMOTION_URI` | `lb://aionn-promotion-service` | `http://aionn-promotion-service:8087` |
| notification | `AIONN_NOTIFICATION_URI` | `lb://aionn-notification-service` | `http://aionn-notification-service:8088` |
| recommendation | `AIONN_RECOMMENDATION_URI` | `lb://aionn-recommendation-service` | `http://aionn-recommendation-service:8089` |
| chat | `AIONN_CHAT_URI` | `lb://aionn-chat-service` | `http://aionn-chat-service:8090` |

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Gateway HTTP port |
| `EUREKA_CLIENT_ENABLED` | `true` | Enable Eureka client (`false` in Kubernetes) |
| `EUREKA_URL` | `http://localhost:8761/eureka/` | Eureka server URL |
| `EUREKA_REGISTER` | `true` | Register the gateway in Eureka |
| `EUREKA_FETCH` | `true` | Fetch the Eureka registry |
| `EUREKA_INSTANCE_HOSTNAME` | `localhost` | Hostname advertised to Eureka |
| `GATEWAY_AUTH_ENABLED` | `true` | Enable JWT verification and identity relay |
| `IDENTITY_JWT_ISSUER` | `aionn-identity` | Expected JWT issuer |
| `GATEWAY_JWT_SECRET` | empty | HMAC secret for access token verification; required when auth is enabled |
| `SECURITY_CORS_ALLOWED_ORIGINS` | empty | Comma-separated list of allowed browser origins |
| `REDIS_HOST` | `localhost` | Redis host used by the rate limiter |
| `REDIS_LOCAL_PORT` | `6379` | Redis port used by the rate limiter |
| `REDIS_PASSWORD` | empty | Redis password used by the rate limiter |
| `GATEWAY_RATE_LIMIT_ENABLED` | `true` | Enable Redis token-bucket rate limiting on all routes |
| `GATEWAY_RATE_LIMIT_REPLENISH_RATE` | `50` | Tokens replenished per second per key |
| `GATEWAY_RATE_LIMIT_BURST_CAPACITY` | `100` | Maximum bucket size per key |
| `GATEWAY_RATE_LIMIT_REQUESTED_TOKENS` | `1` | Tokens consumed per request (clamped to burst capacity) |
| `UCP_URI` | `http://aionn-ucp:8081` | Base URI of the standalone UCP adapter |
| `OTEL_TRACES_SAMPLER_PROBABILITY` | `1.0` | Trace sampling probability |
| `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` | `http://localhost:4318/v1/traces` | OTLP trace exporter endpoint |
| `LOG_LEVEL` | `INFO` | `com.aionn` log level |

Public endpoint patterns live in `src/main/resources/application.yml` under `aionn.gateway.security` (`public-path-patterns`, `public-get-path-patterns`, `public-post-path-patterns`). Route entries in `gateway-routes.yml` also accept an optional `methods` list (for example `methods: [GET, HEAD]` for the discovery metadata routes), which constrains the gateway predicate to those HTTP methods.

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

Integrated local runs expect Eureka and the target backend services to be available. Tests disable Eureka discovery, and `KubernetesRouteOverrideTest` verifies that setting all `AIONN_*_URI` variables removes every `lb://` route.

Build and run the container image (the Dockerfile copies the already-built boot jar):

```bash
./gradlew bootJar
docker build -t aionn-gateway .
docker run --rm -p 8080:8080 \
  -e EUREKA_URL=http://host.docker.internal:8761/eureka/ \
  -e GATEWAY_JWT_SECRET=<secret> \
  -e SECURITY_CORS_ALLOWED_ORIGINS=http://localhost:3000 \
  -e REDIS_HOST=host.docker.internal \
  -e REDIS_LOCAL_PORT=6379 \
  -e REDIS_PASSWORD=<redis-password> \
  aionn-gateway

# Without a reachable Redis instance, disable the limiter explicitly:
#   -e GATEWAY_RATE_LIMIT_ENABLED=false
```

## Adding or changing a route

1. Update the service controller and its mapping.
2. Add or update the route entry (`id`, `uri`, `path`, optional `methods`) in `src/main/resources/gateway-routes.yml`. For existing backend services, reuse the service's `AIONN_*_URI` placeholder so local Eureka (`lb://`) and Kubernetes Service URLs both work. For a new service, add a new `AIONN_*_URI` variable with an `lb://` default and provide its Kubernetes Service URL in the Kubernetes gateway manifest.
3. If the endpoint is public, add it to the appropriate `public-*` pattern list in `src/main/resources/application.yml`.
