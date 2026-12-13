# Mastering gRPC Using Spring Boot (2nd edition): companion code

Maven multi-module code for the book. Built on Spring Boot 4.2.0 and the
official Spring gRPC starters. Everything runs with the Maven wrapper.

## Prerequisites

- JDK 21 (CI uses 21)
- Internet access to Maven Central on the first build
- Optional: Docker (for the Testcontainers PostgreSQL test and `deploy/`),
  Python 3.10+ (for `python-client/`), PostgreSQL 16 (for the `postgres` profile)

Check your setup:

```bash
java -version      # 21.x
./mvnw -v          # Maven 3.9.x (downloaded by the wrapper)
```

## Build and test

```bash
./mvnw verify
```

Each module can also be built on its own, for example
`./mvnw -pl product-service -am verify`.

## Run the examples

### 1. Hello (chapter 2)

```bash
./mvnw -pl proto,ch02-hello -am install -DskipTests
./mvnw -pl ch02-hello spring-boot:run
```

The app starts a gRPC server on port 9090, prints one `SayHello` reply from its
own client bean, and keeps running. Server reflection is enabled, so
reflection-aware tools such as `grpcurl` can list the services.

### 2. Product service (server on port 9090)

```bash
./mvnw -pl product-service -am install -DskipTests
java -jar product-service/target/product-service-1.0.0-SNAPSHOT.jar
```

Every gRPC call needs a bearer JWT, except health and reflection. The dev secret is
read from `PRODUCT_JWT_SECRET` and falls back to a built-in dev-only value.
DeleteProduct also needs the `products:admin` scope.

REST facade on the same port 8080 (same JWT; `products:admin` to create):

```bash
TOKEN=$(python3 python-client/gen_token.py)          # or any HS256 token
curl -H "Authorization: Bearer $TOKEN" 'localhost:8080/api/products?category=peripherals'
curl -H "Authorization: Bearer $TOKEN" localhost:8080/api/products/1
curl -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"Desk Mat","description":"Wide","priceCents":2500,"category":"desk"}' \
  localhost:8080/api/products
```

PostgreSQL profile (PostgreSQL 16 on localhost:5432, database `products`,
user/password from `POSTGRES_USER`/`POSTGRES_PASSWORD`, default `products`).
It recreates the schema and reseeds on every start, so it is for demos only:

```bash
java -jar product-service/target/product-service-1.0.0-SNAPSHOT.jar \
  --spring.profiles.active=postgres
```

Run over TLS instead (port 9443, dev-only self-signed certificate):

```bash
java -jar product-service/target/product-service-1.0.0-SNAPSHOT.jar \
  --spring.profiles.active=tls
```

Health and metrics (HTTP port 8080):

```bash
curl localhost:8080/actuator/health
# gRPC metrics appear after the first RPC; the status label is on the
# *_seconds_count series (grpc_status_code="OK", "NOT_FOUND", ...)
curl localhost:8080/actuator/prometheus | grep grpc_server_seconds_count
```

### 3. Product client (chapter 5)

With the product service running:

```bash
./mvnw -pl product-client -am install -DskipTests
java -jar product-client/target/product-client-1.0.0-SNAPSHOT.jar
```

The client prints one line per step: blocking, async and future stubs, server
streaming, client streaming, bidirectional streaming, a deadline that is
exceeded on purpose, and error handling with `google.rpc.BadRequest` details.
It mints its own admin token from the same dev secret. Real clients obtain
tokens from an identity provider.

### 4. Python client (`python-client/`)

With the product service running (the dev secret is the default):

```bash
cd python-client
python3 -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
python gen_stubs.py                                  # writes ./generated
PRODUCT_TOKEN=$(python gen_token.py) python client.py --target localhost:9090
python -m unittest -v test_client                    # offline, uses a fake server
```

`gen_token.py` signs an HS256 JWT with `PRODUCT_JWT_SECRET` (default: the dev
secret). Pass `--scope "products:admin products:read"` for deletes.

### 5. Container and Kubernetes (`deploy/`)

```bash
docker build -f deploy/Dockerfile -t product-service .   # multi-stage, JRE 21, non-root
cd deploy && cp .env.example .env && docker compose up --build
```

`deploy/k8s/` holds a Deployment, Service, ConfigMap and a placeholder Secret.
The Deployment uses native gRPC probes on port 9090 (Kubernetes 1.27+).
`./mvnw -pl product-service spring-boot:build-image` (Cloud Native Buildpacks)
is an alternative to the Dockerfile. It was not run here.

## Configuration reference

Resilience, client (`product-client/src/main/resources/application.properties`):

| Property | Purpose |
|----------|---------|
| `spring.grpc.client.channel.product.service-config.method[i].name[0].service` / `.method` | Which RPC the policy applies to (method omitted = whole service) |
| `...method[i].timeout` | Per-method deadline (`2s`) |
| `...method[i].retry.max-attempts`, `.initial-backoff`, `.max-backoff`, `.backoff-multiplier` | Retry policy (max 5 attempts per gRPC spec) |
| `...method[i].retry.retryable-status-codes` | Only `UNAVAILABLE`; writes are not retried |
| `spring.grpc.client.channel.product.keepalive.time` / `.timeout` / `.without-calls` | Client pings |
| `spring.grpc.client.channel.product.inbound.message.max-size` | Largest accepted reply (`1MB`) |

Resilience, server (`product-service/src/main/resources/application.properties`):
`spring.grpc.server.keepalive.time` (60s), `.timeout`, `.permit.time` (30s, must
not exceed the client's keepalive time) and `.permit.without-calls`, plus
`spring.grpc.server.inbound.message.max-size` (1MB).

Virtual threads: `spring.threads.virtual.enabled=true` covers Tomcat. Boot does
not provide a gRPC executor, so `GrpcExecutorConfig` supplies a
`GrpcServerExecutorProvider` backed by `Executors.newVirtualThreadPerTaskExecutor()`.

Compression and deadlines are per call in code: `stub.withCompression("gzip")`
(request side) and `stub.withDeadlineAfter(3, SECONDS)` (the server reads it
from `Context.current().getDeadline()`). See `ProductDemo` in `product-client`.

Observability (`product-service`):

| Property | Purpose |
|----------|---------|
| `spring.grpc.server.observation.enabled`, `spring.grpc.client.observation.enabled` | gRPC observations (default `true`) |
| `management.tracing.sampling.probability` | Share of traces sampled (default 0.1; 1.0 here) |
| `management.opentelemetry.tracing.export.otlp.endpoint` | OTLP/HTTP collector URL; set via `OTLP_TRACES_URL` here |
| `management.tracing.mdc.trace-id-key` / `span-id-key` | MDC keys (default `traceId`, `spanId`) |
| `logging.pattern.correlation` | Puts `[app,traceId,spanId]` into every log line |

## Chapter-to-module map

| Chapter | Topic                                | Module                    |
|---------|--------------------------------------|---------------------------|
| 2       | First gRPC service                   | `ch02-hello`              |
| 3       | Protocol Buffers                     | `proto`                   |
| 4       | Building the product service         | `product-service`         |
| 5       | Building gRPC clients                | `product-client`          |
| 6       | Persistence and validation           | `product-service`         |
| 7       | Streaming                            | `product-service`, `product-client` |
| 8       | Error handling                       | `product-service` (`grpc/ProductErrorAdvice`) |
| 9       | Interceptors and metadata            | `product-service` (`grpc/RequestIdInterceptor`) |
| 10      | Security (JWT, roles, TLS)           | `product-service` (`security`, `tls` profile) |
| 11      | Resilience (deadlines, health)       | `product-client`, `product-service` |
| 12      | Testing                              | tests in every module     |
| 13      | Observability                        | `product-service` (actuator, Prometheus, tracing) |
| 14      | REST facade over gRPC services       | `product-service` (`web`)                 |
| 15      | Containers, Kubernetes, CI           | `deploy/`, `.github/workflows`            |

## Layout

```
proto/             shared .proto contracts and generated gRPC stubs
ch02-hello/        hello.proto, server, client, test
product-service/   full ProductService: JPA/H2, validation, errors, interceptor,
                   health, reflection, actuator, JWT, TLS profile, tests
product-client/    CLI runner using blocking, async and future stubs
python-client/     grpcio client: stub generator, JWT script, client, offline tests
deploy/            Dockerfile, docker-compose.yml, Kubernetes manifests
.github/workflows/ CI: ./mvnw verify and docker build
```

## Verification status

What was run, and where, for the last commit on this branch.

**Tested (automated, passing)**

- Java, `./mvnw verify` (Maven, JDK 21, Boot 4.2.0): 41 tests run, 0 failures,
  1 skipped (the Docker-gated Testcontainers test). Modules: `ch02-hello` 2,
  `product-service` 38 run plus 1 skipped, `product-client` 1.
- `ResilienceTest` (6): UNAVAILABLE retried until success (3 attempts), retries stop
  at `max-attempts` (4), per-method timeout gives DEADLINE_EXCEEDED, client deadline
  reaches the server, gzip call succeeds, handlers run on virtual threads. These use
  a real Netty server on port 19090, not the in-process test transport.
- `ObservabilityTest`: a gRPC call produces a SERVER span, and the handler's MDC
  `traceId` equals that span's trace ID (in-memory span exporter).
- `ProductRestTest` (MockMvc) and `ProductRestHttpTest` (real HTTP): list, get,
  create, 404, 400, 401, 403 for a read-only token. A live run found unknown IDs
  returning 403 (the `/error` re-dispatch was denied) that MockMvc did not show; the
  real-HTTP test now covers it.
- Python: `python -m unittest test_client` (7 tests) against an in-process fake server.
- Manual run against the live jar, both H2 and the `postgres` profile: the Python
  client's GetProduct, ListProducts, server-streaming reviews, NOT_FOUND and
  UNAUTHENTICATED paths; REST 201/400/403/404; an OTLP/HTTP receiver got trace
  POSTs. The PostgreSQL run used a local PostgreSQL 16, not a container.

**Not tested**

- `ProductPostgresTest` (Testcontainers) did not run: Docker is not available in
  this environment, so the test is skipped. It runs in CI, where Docker exists.
- `docker build`, `docker compose`, and `spring-boot:build-image`: no Docker daemon.
  The Dockerfile and compose file pass a YAML parse only.
- Kubernetes manifests: parsed as YAML, not applied to a cluster, so the native gRPC
  probes and the resource limits were not exercised.
- `ci.yml`: parsed as YAML, not run on GitHub Actions.
- `spring.grpc.server.keepalive.*` and `spring.grpc.client.channel.product.keepalive.*`:
  bound by Boot, but no test checks keepalive pings on the wire.
- `inbound.message.max-size`: bound, not exercised with an oversized message.
- Response compression: only the request side is set (`withCompression`). The
  server does not compress replies.
- Real OpenTelemetry collector: only a stub receiver was used.
- TLS and H2 paths were unchanged and passed their existing tests.


## Protocol Buffers codegen

`proto` and `ch02-hello` use `io.github.ascopes:protobuf-maven-plugin` 5.1.12
with `protoc` 4.36.2 and the `protoc-gen-grpc-java` plugin 1.84.1 (see the POM
`<plugins>` section). The plugin downloads these binaries from Maven Central.

## Dev-only files

- `product-service/src/main/resources/tls/*.p12`: self-signed certificate for
  `localhost`, password `changeit`. For local testing only.
- `PRODUCT_JWT_SECRET`: HMAC key for JWTs. The default in
  `application.properties` is for demos. Set your own value in any real setup.

## License

MIT. See [LICENSE](LICENSE).
