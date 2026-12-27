# API details

All request and response bodies use JSON unless the tracking route is noted as SSE. Private routes require `Authorization: Bearer <JWT>`.

## Order state transitions

| From | To | Allowed actor |
| --- | --- | --- |
| PLACED | ACCEPTED | Restaurant owner / ADMIN; payment must be SUCCEEDED |
| PLACED | CANCELLED | Customer owner, restaurant owner, or ADMIN |
| ACCEPTED | READY | Restaurant owner / ADMIN |
| ACCEPTED | CANCELLED | Restaurant owner / ADMIN |
| READY | PICKED_UP | Assigned rider |
| READY | CANCELLED | ADMIN |
| PICKED_UP | DELIVERED | Assigned rider |
| PICKED_UP | CANCELLED | ADMIN |

## Request shapes

Registration: `{"email":"customer@example.test","password":"long-password-123","role":"CUSTOMER"}`. `ADMIN` cannot be self-registered.

Order creation: `{"restaurantId":"<uuid>","items":[{"menuItemId":"<uuid>","quantity":2}],"deliveryLatitude":12.91,"deliveryLongitude":77.61}`. Include an `Idempotency-Key` header to make client retries return the same order.

Order status: `{"status":"ACCEPTED"}`. Supported states are PLACED, ACCEPTED, READY, PICKED_UP, DELIVERED, and CANCELLED; invalid transitions return 400.

Payment webhook headers: `X-Webhook-Event-Id`, `X-Webhook-Timestamp` (Unix seconds), `X-Webhook-Signature` (lowercase or uppercase hex HMAC-SHA256). The signing input is `timestamp.eventId.rawBody`, and the timestamp must be within 300 seconds.

Support request: `{"orderId":"<uuid>","question":"Where is my order?"}`. The answer is based on that customer's stored order and rider assignment.

Errors return a JSON object with `timestamp`, `status`, and `error`. Authentication failures return 401; role failures return 403; invalid or unauthorized order transitions return 400; unique conflicts return 409.
