# aionn-gateway

Spring Cloud Gateway edge service for Aionn microservices. Scaffolded from the migration plan (../AIONN-MICROSERVICES-MIGRATION-PLAN.md).

## Trạng thái
- Skeleton Spring Boot 4.1.2 / Java 21 + CI/ruleset; implementation sẽ làm ở Phase 1.
- \src/main/resources/gateway-routes.yml\ là route inventory khởi tạo; job \oute-parity\ kiểm tra các prefix bắt buộc (/api/v1/**, \/ucp/v1/**\, \/.well-known/ucp\, \/ucp/mcp\, \/ucp/schemas/**\, \/ucp/catalog/**\, \/ws/chat/**\).

## Chạy local
`ash
./gradlew test
./gradlew bootRun
`

## CI
- \uild-test\: \./gradlew clean test bootJar\
- \docker-build\: \docker build\ (verify only, không push)
- \oute-parity\: kiểm tra route inventory phủ đủ prefix bắt buộc.
- Không có CD/deploy.