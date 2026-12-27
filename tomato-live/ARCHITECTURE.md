# Architecture

```mermaid
flowchart LR
    Customer[Customer client] --> API[Spring Boot API]
    Restaurant[Restaurant client] --> API
    Rider[Rider client] --> API
    Provider[Payment provider] -->|HMAC webhook| API
    API --> Security[JWT and role checks]
    Security --> Services[Domain services]
    Services --> PG[(PostgreSQL)]
    Services --> Redis[(Redis GEO and heartbeat)]
    Services --> SSE[SSE tracking stream]
    Services --> Support[Grounded support answers]
```

PostgreSQL stores users, restaurants, menus, orders, order history, rider capacity and freshness, dispatch offers, and verified payment events. Flyway owns the schema. Hibernate is set to `validate`, and the application does not use Hibernate auto-update in production.

Redis stores recent rider coordinates and heartbeat keys. PostgreSQL remains the source of truth for rider capacity, order status, ownership, offer status, and payment status. Dispatch checks Redis for nearby candidates and rechecks rider eligibility in PostgreSQL before creating an offer.

Order creation calculates the amount from menu prices in PostgreSQL. A customer-scoped idempotency key is protected by a PostgreSQL transaction advisory lock and a unique index. Order status changes run in transactions and append an order history row.

The payment webhook checks the timestamp and HMAC over `timestamp + "." + eventId + "." + rawBody` before parsing. A unique event ID and provider payment ID protect retries. The payment amount must equal the stored order amount.

The SSE hub is in-process. Rider location changes and status transitions publish to local emitters. Multi-instance deployments need a shared event transport for cross-instance SSE fan-out; Redis Pub/Sub is not wired for this first implementation.

ETA uses a straight-line Haversine estimate with a 1.3 distance multiplier, 25 km/h assumed speed, and a three-minute buffer. It does not use road routing or live traffic.

The rider client is expected to send location updates periodically. The service records a timestamp and marks a rider offline after the configured heartbeat timeout, but it does not enforce a client-side update cadence.
