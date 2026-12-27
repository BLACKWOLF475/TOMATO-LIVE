# Database schema

Flyway migration: `src/main/resources/db/migration/V1__core_delivery_schema.sql`.

| Table | Purpose | Important constraints |
| --- | --- | --- |
| `app_user` | Account, BCrypt password hash, role | Unique email; role limited to CUSTOMER, RESTAURANT, RIDER, ADMIN |
| `restaurant` | Restaurant owner and pickup coordinates | Owner references `app_user` |
| `menu_item` | Restaurant menu and current price | Positive price; restaurant foreign key |
| `rider` | Rider online state, capacity, last ping | Unique user; positive capacity; nonnegative active order count |
| `food_order` | Customer order and delivery coordinates | State and payment checks; customer and restaurant foreign keys |
| `order_item` | Price snapshots and quantities | Composite order/menu key; quantity 1–50 |
| `order_history` | Append-only status changes | Order and actor foreign keys |
| `dispatch_offer` | Rider offer state and 30-second expiry | Partial unique indexes allow one pending and one accepted offer per order |
| `payment_event` | Verified provider webhook event ledger | Unique event ID and provider payment ID |

The order amount is calculated from the menu price when the order is created, and each order item stores the price snapshot used for that total. Payment processing compares the signed event amount to the stored total before changing payment state.
