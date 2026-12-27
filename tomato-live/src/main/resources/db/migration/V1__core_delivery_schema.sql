CREATE TABLE app_user (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('CUSTOMER','RESTAURANT','RIDER','ADMIN')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE restaurant (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES app_user(id),
    name VARCHAR(160) NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL
);

CREATE TABLE rider (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES app_user(id),
    online BOOLEAN NOT NULL DEFAULT false,
    capacity INTEGER NOT NULL DEFAULT 2 CHECK (capacity > 0),
    active_orders INTEGER NOT NULL DEFAULT 0 CHECK (active_orders >= 0),
    last_ping_at TIMESTAMPTZ
);

CREATE TABLE menu_item (
    id UUID PRIMARY KEY,
    restaurant_id UUID NOT NULL REFERENCES restaurant(id) ON DELETE CASCADE,
    name VARCHAR(160) NOT NULL,
    price NUMERIC(12,2) NOT NULL CHECK (price > 0),
    available BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE food_order (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES app_user(id),
    restaurant_id UUID NOT NULL REFERENCES restaurant(id),
    rider_id UUID REFERENCES rider(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PLACED','ACCEPTED','READY','PICKED_UP','DELIVERED','CANCELLED')),
    payment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (payment_status IN ('PENDING','SUCCEEDED','FAILED')),
    total_amount NUMERIC(12,2) NOT NULL CHECK (total_amount >= 0),
    delivery_latitude DOUBLE PRECISION NOT NULL CHECK (delivery_latitude BETWEEN -90 AND 90),
    delivery_longitude DOUBLE PRECISION NOT NULL CHECK (delivery_longitude BETWEEN -180 AND 180),
    idempotency_key VARCHAR(160),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_order_idempotency ON food_order(customer_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

CREATE TABLE order_item (
    order_id UUID NOT NULL REFERENCES food_order(id) ON DELETE CASCADE,
    menu_item_id UUID NOT NULL REFERENCES menu_item(id),
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 50),
    unit_price NUMERIC(12,2) NOT NULL,
    PRIMARY KEY(order_id, menu_item_id)
);

CREATE TABLE order_history (
    id BIGSERIAL PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES food_order(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL,
    changed_by UUID NOT NULL REFERENCES app_user(id),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE dispatch_offer (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES food_order(id) ON DELETE CASCADE,
    rider_id UUID NOT NULL REFERENCES rider(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING','ACCEPTED','REJECTED','EXPIRED')),
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_one_pending_offer_per_order ON dispatch_offer(order_id) WHERE status='PENDING';
CREATE UNIQUE INDEX uq_one_accepted_offer_per_order ON dispatch_offer(order_id) WHERE status='ACCEPTED';

CREATE TABLE payment_event (
    event_id VARCHAR(180) PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES food_order(id),
    provider_payment_id VARCHAR(180) NOT NULL UNIQUE,
    amount NUMERIC(12,2) NOT NULL,
    status VARCHAR(20) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
