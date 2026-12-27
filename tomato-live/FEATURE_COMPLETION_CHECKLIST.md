# Competition feature checklist

Status reflects the implementation in this folder and the tests recorded in [TEST_EXECUTION_REPORT.md](TEST_EXECUTION_REPORT.md). “Partial” means a requirement has a working baseline but still has an identified gap.

| Requirement | Status | Evidence or remaining gap |
| --- | --- | --- |
| JWT authentication and customer, restaurant, rider, and admin roles | Implemented | JWT register/login, role checks, admin bootstrap; public admin registration is blocked. |
| Order creation, valid state transitions, and idempotency | Implemented | Menu-priced creation, transition/ownership checks, history, customer-scoped idempotency. |
| Rider location in Redis GEO and offline after 60 seconds | Implemented | Location and heartbeat storage plus scheduled offline cleanup. |
| Location updates every five seconds | Partial | Client can post location updates; the service does not enforce a five-second cadence. |
| Nearest eligible rider, 30-second offer, retry, capacity, concurrency | Implemented | Offer expiry/retry and transactional rider locking/capacity checks. Dedicated concurrent-dispatch stress coverage is still missing. |
| Order tracking with status, rider location, ETA, and SSE | Implemented | Snapshot and SSE endpoints; ETA is approximate and SSE fan-out is single-instance. |
| HMAC-SHA256 payment verification and idempotent replay handling | Implemented | Timestamp window, constant-time signature check, event dedupe, amount validation. |
| Grounded support endpoint | Partial | Returns answers from stored order/rider facts; no generative AI model is integrated. |
| PostgreSQL, Redis, Docker deployment | Implemented | Compose build and health check passed in the recorded smoke run. |
| Automated critical-path and security tests | Partial | Ten integration tests pass, including order/payment/dispatch/delivery, auth and role checks, ownership, replay validation, and coordinate validation. Dedicated concurrent-dispatch stress and full transition-matrix tests remain. |
| Submission documentation | Implemented | README, API, architecture diagram, database notes, this checklist, test report, and AI disclosure. |

## Recommended before submission

1. Confirm the competition accepts deterministic, database-grounded support for its “AI support” requirement.
2. Add tests for dispatch concurrency and the full order transition matrix if time allows.
3. State clearly in the presentation/demo that rider location cadence is client-driven and ETA is approximate.
