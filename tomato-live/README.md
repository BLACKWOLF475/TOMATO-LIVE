# Tomato Live

Tomato Live is a Java 21 food delivery backend built with Spring Boot 4, PostgreSQL, Redis, Spring Security, JWT, and Docker Compose.

## Run locally

From `C:\Users\Irfan\Downloads\tomato-live`:

```powershell
Copy-Item .env.example .env
docker compose up --build -d
docker compose ps
```

The API listens at `http://localhost:8082`. PostgreSQL and Redis use host ports 5433 and 6380 so existing local services on 5432 and 6379 are left alone. To stop the stack while retaining its data, run `docker compose down`.

For production, set `SPRING_PROFILES_ACTIVE=prod`, replace both secret values with unique random values of at least 32 bytes, and provide database credentials through the deployment secret manager. Never commit `.env`.

## Implemented modules

- **Authentication:** JWT login and registration, BCrypt password hashes, CUSTOMER/RESTAURANT/RIDER roles, optional one-time admin bootstrap. Public admin self-registration is blocked.
- **Orders:** restaurant and menu creation, menu-priced orders, PostgreSQL idempotency keys, ownership checks, order history, and guarded order transitions. Restaurant acceptance requires a successful payment.
- **Rider location:** Redis GEO coordinates and 60-second heartbeat keys. A scheduled task marks riders offline after 60 seconds without a ping.
- **Dispatch:** nearest available rider search, one pending offer per order, 30-second expiry, rider capacity guard, and retry after rejection or expiry.
- **Tracking:** JSON snapshot and SSE endpoints with current status, rider coordinates, and Haversine ETA.
- **Payments:** timestamped HMAC-SHA256 webhooks, constant-time signature comparison, replay-window checks, event ID idempotency, and amount validation.
- **Support:** order-owned, backend-grounded status answers. It reports stored order facts and does not invent a delivery state.

See [API.md](API.md), [ARCHITECTURE.md](ARCHITECTURE.md), [DATABASE.md](DATABASE.md), and [FEATURE_COMPLETION_CHECKLIST.md](FEATURE_COMPLETION_CHECKLIST.md) for details and requirement status.

## API quick reference

| Method | Path | Access |
| --- | --- | --- |
| POST | `/api/auth/register`, `/api/auth/login` | Public |
| POST | `/api/restaurants` | RESTAURANT / ADMIN |
| POST | `/api/restaurants/{id}/menu` | Owning RESTAURANT / ADMIN |
| POST | `/api/orders` | CUSTOMER; send `Idempotency-Key` |
| GET | `/api/orders/{id}`, `/api/orders/{id}/history` | Owner, restaurant, assigned rider, ADMIN |
| PATCH | `/api/orders/{id}/status` | State and role checked |
| PATCH | `/api/riders/availability` | RIDER |
| POST | `/api/riders/location` | RIDER |
| GET | `/api/riders/offers` | RIDER |
| POST | `/api/offers/{id}/accept`, `/api/offers/{id}/reject` | Target RIDER |
| GET | `/api/orders/{id}/track`, `/api/orders/{id}/track/snapshot` | Customer owner / ADMIN |
| POST | `/api/payments/webhook` | Signed provider request |
| GET | `/api/payments/orders/{id}` | Customer owner / ADMIN |
| POST | `/api/support/ask` | Customer owner / ADMIN |

## Demo and test logins

The application does not seed shared accounts or ship a default admin password. Create CUSTOMER, RESTAURANT, and RIDER test accounts with `POST /api/auth/register`, then sign in with `POST /api/auth/login`. Use a password of at least 10 characters. For a shared hosted demo, create low-privilege accounts after deployment and add their demo-only credentials here; never use production credentials in this repository.

## Tests

Use JDK 21 and run `./mvnw test` (Windows: `./mvnw.cmd test`). The application integration tests use PostgreSQL and Redis. Start the Compose services first, or set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `SPRING_DATA_REDIS_HOST`, and `SPRING_DATA_REDIS_PORT` to a disposable test stack. See [TEST_EXECUTION_REPORT.md](TEST_EXECUTION_REPORT.md) for results from this workspace.

## AI disclosure

AI assistance was used for requirements review, implementation, test construction, and documentation. The shareable project folder was treated as a high-level reference only; no source code was copied from it. See [AI_USAGE_DISCLOSURE.md](AI_USAGE_DISCLOSURE.md).
