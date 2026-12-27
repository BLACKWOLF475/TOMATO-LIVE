# Test execution report

The suite contains ten API integration test cases. Coverage includes the end-to-end order/payment/dispatch/tracking/delivery/support flow, JWT access and role enforcement, email normalization and login, duplicate registration, order ownership, payment gating, invalid and stale webhook signatures, and coordinate validation.

Final clean run: **10 tests, 0 failures, 0 errors, 0 skipped**. The suite ran with Java 22.0.2 against PostgreSQL 17.12 and Redis 7 using fresh disposable test services on host ports 5434 and 6381. Flyway validated and applied schema version 1.

The earlier 2-test run passed. While expanding coverage, the first ten-test run exposed a 500 response for role-denied requests; access-denied exceptions now map to 403, and the full ten-test run passed after the test stores were reset.
