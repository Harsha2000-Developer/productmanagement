# productmanagement

Product catalog service for the ecommerce platform. Admins create, edit and deactivate products;
every signed-in user can browse active ones. Every change is published to Kafka on `products.v1`
as a full snapshot, so inventory, cart and orders keep their own copy of names and prices without
calling this service.

| | |
| --- | --- |
| Language / framework | Java 21, Spring Boot 4.2 (virtual threads) |
| Storage | PostgreSQL 17, schema managed by Flyway |
| Messaging | Kafka, transactional outbox |
| Security | OAuth2 resource server, JWT bearer tokens |
| Ports | 9002 API, 9102 management locally; 8080 and 8081 in containers |

## Design

```
            HTTPS + JWT                                      products.v1
 client ───────────────▶ api ──▶ domain ──▶ persistence ──▶ Postgres ──▶ outbox relay ──▶ Kafka
                          │        │                          ▲
                          │        └── OutboxWriter ──────────┘  (same transaction)
                          └── error (problem+json), security (JWT, roles)
```

| Package | Responsibility |
| --- | --- |
| `api` | REST controller, request and response records, paging, ETag handling, OpenAPI annotations |
| `domain` | `ProductEntity`, `ProductService` rules, sealed `DomainException` hierarchy |
| `persistence` | Spring Data repository with paged search queries |
| `events` | Event payloads, CloudEvents-style envelope, outbox writer and relay |
| `security` | Filter chain, Keycloak role mapping, problem JSON for 401 and 403 |
| `error` | Global exception handler: every error is `application/problem+json` |
| `config` | Validated `@ConfigurationProperties`, Kafka topic creation, OpenAPI, clock |

ArchUnit tests enforce these boundaries.

**Products are never deleted.** Orders refer to them, so an admin sets `active` to false instead.
Inactive products are hidden from customers (404) and can no longer be added to carts or ordered.

**Optimistic concurrency.** Single-product responses carry an `ETag` with the product's version.
Send it back as `If-Match` on `PUT`; if someone changed the product in between, the update is
rejected with 412 instead of silently overwriting their change.

**Events are snapshots with a revision.** `ProductCreated` and `ProductUpdated` both carry the full
product and its `revision` (the version). Consumers keep the highest revision they have seen and
ignore older snapshots, so redelivered or reordered events cannot roll a price back.

**Transactional outbox.** The product and its event are saved in one transaction; a relay publishes
pending events in order with `FOR UPDATE SKIP LOCKED`, so several pods can run it. Delivery is at
least once.

## API

All routes need `Authorization: Bearer <JWT>` with audience `ecommerce-api`. Swagger UI:
`http://localhost:9002/swagger-ui.html` (disabled in prod).

| Method and path | Who | Result |
| --- | --- | --- |
| `POST /api/v1/products` | `admin` | 201 with `Location` and `ETag` |
| `GET /api/v1/products?q=lamp&page=0&size=20` | any signed-in user | 200, active products, newest first; admins may add `includeInactive=true` |
| `GET /api/v1/products/{id}` | any signed-in user | 200 with `ETag`; 404 `PRODUCT_NOT_FOUND` (also for inactive products unless admin) |
| `PUT /api/v1/products/{id}` | `admin` | 200 with new `ETag`; optional `If-Match`; 412 `PRODUCT_VERSION_MISMATCH` |

Request body for `POST` and `PUT`:

```json
{ "name": "Desk Lamp", "description": "LED lamp with a flexible arm", "price": 24.99, "active": true }
```

`name` 1 to 160 characters, `description` optional up to 2000, `price` in USD from 0.01 with at most
two decimals, `active` required. Unknown fields are rejected.

Errors follow RFC 9457 and always include a stable `code` and, when tracing is on, a `traceId`:

| Code | Status | Meaning |
| --- | --- | --- |
| `VALIDATION_FAILED` | 400 | One or more fields or parameters are invalid; see `violations` |
| `MALFORMED_BODY` | 400 | Body missing, not JSON, wrong types, or unknown fields |
| `INVALID_PARAMETER` | 400 | A path or query value has the wrong type, such as a bad UUID |
| `UNAUTHENTICATED` | 401 | No token, or the token is invalid or expired |
| `ACCESS_DENIED` | 403 | The token's roles do not allow this operation |
| `PRODUCT_NOT_FOUND` | 404 | No such product, or it is inactive |
| `CONCURRENT_UPDATE` | 409 | Two updates raced; read again and retry |
| `PRODUCT_VERSION_MISMATCH` | 412 | `If-Match` is not the current version |
| `RESOURCE_BUSY` | 503 | Database lock timeout; retry after `Retry-After` |
| `INTERNAL_ERROR` | 500 | Unexpected; quote `errorId` and `traceId` |

## Events published

Topic `products.v1`, key = product ID, schema in
`ecommerce-platform/contracts/events/products.v1.schema.json`.

```json
{
  "id": "0d5c...",
  "type": "com.ecommerce.products.ProductUpdated",
  "source": "/ecommerce/productmanagement",
  "subject": "7a1c...",
  "time": "2026-12-05T12:00:00Z",
  "dataVersion": 1,
  "data": { "productId": "7a1c...", "name": "Desk Lamp", "price": 19.99, "active": false, "revision": 1 }
}
```

| Type | When |
| --- | --- |
| `com.ecommerce.products.ProductCreated` | A product was added |
| `com.ecommerce.products.ProductUpdated` | Name, price or active flag changed (deactivation is `active: false`) |

This service consumes no topics.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | none | `local`, `dev`, `staging` or `prod` |
| `PORT` / `MANAGEMENT_PORT` | 9002 / 9102 | API and actuator ports |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/products` | JDBC URL |
| `DATABASE_USERNAME` / `DATABASE_PASSWORD` | `products` / empty | Database credentials (from Secrets Manager in AWS) |
| `DATABASE_POOL_SIZE` | 10 | Hikari pool size |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka brokers |
| `OAUTH2_ISSUER_URI` | `http://localhost:8180/realms/ecommerce` | Token issuer |
| `OAUTH2_AUDIENCE` | `ecommerce-api` | Required `aud` claim |
| `TRACING_SAMPLING_PROBABILITY` | 0.1 (1.0 local and dev) | Share of requests traced |
| `MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT` | unset | OTLP traces endpoint |

`app.*` settings (outbox interval, batch size, topic creation) are bound to the validated
`AppProperties` record, so a bad value stops startup. Profiles:

| Profile | Used by | Differences |
| --- | --- | --- |
| `local` | developers, Docker Compose | Creates topics, plain logs, full tracing |
| `test` | integration tests | Testcontainers Postgres and Kafka |
| `dev`, `staging`, `prod` | EKS | MSK over IAM, JSON (ECS) logs, Swagger off in prod |

## How to run

### Tests

```bash
mvn verify
```

Runs unit tests, MVC slice tests, ArchUnit rules and integration tests against real Postgres and
Kafka in Docker (Testcontainers). Without Docker the integration tests are skipped. CI enforces
80% line coverage; the JaCoCo report is in `target/site/jacoco/index.html`.

### Locally with the platform stack

The [ecommerce-platform](../ecommerce-platform) repo starts Postgres, Kafka, Keycloak and all
services with Docker Compose:

```bash
cd ../ecommerce-platform
docker compose up -d
```

To run only this service from your IDE against that stack:

```bash
docker compose -f ../ecommerce-platform/compose.yaml up -d postgres kafka keycloak
SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
```

Get a token for the test user `admin` (password `admin`) and add a product:

```bash
TOKEN=$(curl -s -d grant_type=password -d client_id=ecommerce-cli -d username=admin -d password=admin \
  http://localhost:8180/realms/ecommerce/protocol/openid-connect/token | jq -r .access_token)
curl -si -X POST localhost:9002/api/v1/products -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"name":"Desk Lamp","price":24.99,"active":true}'
```

### Docker image

```bash
docker build -t ecommerce/productmanagement:dev .
```

Multi-stage build on Eclipse Temurin 21; runs as a non-root user with Spring Boot's layered jar.

### Kubernetes

The Helm chart is in `deploy/helm/productmanagement` with values per environment:

```bash
helm upgrade --install productmanagement deploy/helm/productmanagement -n ecommerce \
  -f deploy/helm/productmanagement/values-dev.yaml \
  --set image.tag=<git-sha> \
  --set config.DATABASE_URL=<terraform output database_jdbc_url> \
  --set externalSecret.remoteKey=<terraform output database_secret_arn> \
  --set config.KAFKA_BOOTSTRAP_SERVERS=<platform output msk_bootstrap_brokers_iam> \
  --set config.OAUTH2_ISSUER_URI=<issuer>
```

It deploys the service with probes, resource limits, a read-only root file system, an HPA, a
PodDisruptionBudget, a NetworkPolicy, a ServiceMonitor for Prometheus, an ALB Ingress for
`/api/v1/products`, and an ExternalSecret that copies the database credentials from Secrets Manager.
CI normally does this; see below.

### AWS infrastructure (Terraform)

`infra/terraform` creates what this service owns. Shared infrastructure (VPC, EKS, MSK, ingress
controller, External Secrets) comes from `ecommerce-platform`.

| Stack | Creates |
| --- | --- |
| `envs/shared` | ECR repository (immutable tags, scan on push) |
| `envs/dev`, `staging`, `prod` | RDS Postgres 17 (encrypted, SSL only, managed password, Multi-AZ in prod), `products.v1` topic, IAM role for the pods bound with EKS Pod Identity |

```bash
cp infra/terraform/envs/backend.hcl.example infra/terraform/envs/backend.hcl   # fill in the bucket
cd infra/terraform/envs/dev
terraform init -backend-config=../backend.hcl
terraform plan -var state_bucket=<bucket>
```

## CI/CD

`.github/workflows/ci.yml` calls the shared pipeline in `ecommerce-platform`: build and test,
CodeQL, dependency and image scans, Helm lint, Terraform checks and plan on pull requests; on
`main` it pushes the image to ECR and deploys to dev, then to staging and prod after approval in
GitHub environments.
