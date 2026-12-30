# Quarkus React Todo App

This project combines a Quarkus REST backend with a Vite/React Todo UI using the Quarkiverse Quinoa extension. DynamoDB is used as the data store backing the Todo API.

## Architecture at a Glance
- **Backend**: Quarkus 4 + Quarkus REST + AWS SDK for Java 2.x. The Java code is organized into domain, application, infrastructure, and presentation packages under `src/main/java/io/github/yuokada/practice`.
- **Frontend**: React (Vite) with the main logic in `src/main/webui/src/App.jsx`.
- **Storage**: DynamoDB in production and DynamoDB Local for development and tests. Tasks are stored as the `TodoTask` record.
- **Quinoa**: Bridges Quarkus and the Vite app. In dev mode it proxies the Vite dev server; in prod it serves the built `dist/index.html` and assets.

## Package Structure
The backend now follows a simple Clean Architecture-style package split.

- `io.github.yuokada.practice.domain.model`
  Holds business data types such as `TodoTask`, `Status`, and `Increment`. These classes do not depend on Quarkus or DynamoDB APIs.
- `io.github.yuokada.practice.domain.repository`
  Defines repository interfaces used by the application layer, such as `TodoRepository`, `TodoAsyncRepository`, and `IncrementRepository`.
- `io.github.yuokada.practice.application.service`
  Contains use-case services like `TodoService`, `TodoAsyncService`, and `IncrementService`. These services depend on repository interfaces, not on DynamoDB-specific implementations.
- `io.github.yuokada.practice.infrastructure.dynamodb`
  Contains DynamoDB-backed implementations such as `DynamoDbTodoRepository`, `DynamoDbTodoAsyncRepository`, `DynamoDbIncrementRepository`, and `DynamoDbClientProducer`. AWS SDK v2 access is isolated here.
- `io.github.yuokada.practice.presentation.rest`
  Contains JAX-RS resource interfaces and implementations such as `TodoResourceImpl`, `TodoAsyncResourceImpl`, and `IncrementResource`. This layer maps HTTP requests and responses to application services.

Dependency direction:
- `presentation` -> `application` -> `domain`
- `infrastructure` -> `domain`

In practice, this means REST resources do not talk to DynamoDB directly, and application services do not import AWS SDK APIs.

## Common Commands
| Purpose | Command | Notes |
| --- | --- | --- |
| Backend + frontend live coding | `./mvnw compile quarkus:dev` | Launches Quarkus dev mode and Quinoa-managed Vite dev server at `http://localhost:8080`. Dev UI at `/q/dev`. |
| Backend tests | `./mvnw test` | Starts DynamoDB Local through Testcontainers. |
| Package JAR | `./mvnw package` | The runnable JAR is generated at `target/*-runner.jar`. |
| Native build | `./mvnw package -Pnative` | Add `-Dquarkus.native.container-build=true` to build via container. |
| Start DynamoDB Local | `docker compose up dynamodb-local -d` | Exposes DynamoDB Local on `localhost:8000`. |
| Init DynamoDB tables | `./scripts/init-dynamodb.sh` | Creates `todo_tasks` and `app_counters` tables. Requires AWS CLI. |
| Frontend lint/check | `cd src/main/webui && npm run biome:check` | Runs Biome without modifying files. |
| Frontend dev only | `cd src/main/webui && npm run dev` | Runs Vite standalone (default port 5173). |
| Frontend build | `cd src/main/webui && npm run build` | Updates Quinoa’s source `dist/` folder. |
| Build container image (Jib) | `./mvnw package -Dquarkus.container-image.build=true` | Produces an OCI image via Jib; append `-Dquarkus.container-image.push=true` to push. |

Toolchain:
- Java: Temurin 25 (managed by `mise.toml`). The Maven build targets Java 21 bytecode.
- Node.js: 26 LTS (managed by `mise.toml`)
- Quarkus CLI: matches the Quarkus platform version in `pom.xml` (managed by `mise.toml`)

## Quinoa Configuration
`src/main/resources/application.properties` contains:
```properties
quarkus.quinoa.dev-server.port=5173
quarkus.quinoa.build-dir=dist
quarkus.quinoa.enable-spa-routing=true
%dev.quarkus.quinoa.dev-server.index-page=/
```
This mimics the setup recommended in the [Advanced Guides](https://docs.quarkiverse.io/quarkus-quinoa/dev/advanced-guides.html). Dev mode proxies Vite, while prod serves the generated `dist/index.html` and falls back to it for SPA routing.

## REST API Summary
Base URL: `http://localhost:8080/api/todos`

| Method | Path | Description |
| --- | --- | --- |
| `GET /` | Fetch all tasks |
| `GET /{id}` | Fetch a single task |
| `POST /` | Create a task (`{"title":"...", "completed":false}`) |
| `PUT /{id}` | Update title/completed |
| `DELETE /{id}` | Delete a task (404 when missing) |

Additional async endpoints (`/api/async/todos`) and increment examples are exposed from the presentation layer. OpenAPI definitions are emitted into `openapi-definition/`.

see also: http://localhost:8080/q/swagger-ui/

## Frontend Highlights
- `App.jsx` implements list rendering, creation form, completion toggles, and deletion, all backed by fetch calls to `/api/todos`.
- `App.css` provides a lightweight card-style layout with responsive tweaks.
- Error/loading states feed back to the UI via status messages.

## DynamoDB Local

To use DynamoDB Local in dev mode:
```properties
%dev.app.dynamodb.endpoint-override=http://localhost:8000
```

Steps:
1. `docker compose up dynamodb-local -d`
2. `./scripts/init-dynamodb.sh`
3. `./mvnw compile quarkus:dev`

## Testing
- Tests live under `src/test/java/...` and rely on Quarkus JUnit5 + RestAssured.
- `DynamoDbLocalResource` starts DynamoDB Local and creates the required tables before tests run.

## Container Image (Jib)
- The dependency `quarkus-container-image-jib` is included and configured via `application.properties`.
- Default image coordinates: `io.github.yuokada.practice/quarkus-react-todo-app:latest-jib`.
- Build locally: `./mvnw package -Dquarkus.container-image.build=true`
- Push to a registry: `./mvnw package -Dquarkus.container-image.build=true -Dquarkus.container-image.push=true`
- Override registry/name/tag as needed with `quarkus.container-image.*` properties or system properties (see [Quarkus container image guide](https://quarkus.io/guides/container-image)).

## Related Guides

- RESTEasy Reactive ([guide](https://quarkus.io/guides/resteasy-reactive)): Build reactive REST services with Quarkus.
- Quinoa ([guide](https://quarkiverse.github.io/quarkiverse-docs/quarkus-quinoa/dev/index.html)): Develop, build, and serve SPA frontends alongside Quarkus services.
- Quarkus ArC usage and conditional beans: [`docs/quarkus-arc.md`](docs/quarkus-arc.md)

Live code the backend and frontend together with minimal configuration—Quinoa proxies the framework dev server during development and serves the generated assets in production.

## Provided Code

### Quinoa

This project uses Quinoa to wire a Vite/React frontend into the Quarkus application lifecycle.

[Related guide section...](https://quarkiverse.github.io/quarkiverse-docs/quarkus-quinoa/dev/index.html)

### React + Vite

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react/README.md) uses [Babel](https://babeljs.io/) for Fast Refresh
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react-swc) uses [SWC](https://swc.rs/) for Fast Refresh

### RESTEasy Reactive

Easily start your Reactive RESTful Web Services

[Related guide section...](https://quarkus.io/guides/getting-started-reactive#reactive-jax-rs-resources)

For more contributor-oriented details (naming, linting, etc.), see `AGENTS.md`.
