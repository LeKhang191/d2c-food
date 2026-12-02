CREATE TABLE IF NOT EXISTS delivery_quotes (
    id text PRIMARY KEY,
    shop_id text NOT NULL REFERENCES shops(id),
    address text NOT NULL,
    fee integer NOT NULL CHECK (fee >= 0),
    expires_at timestamptz NOT NULL,
    used boolean NOT NULL DEFAULT false
);
CREATE TABLE IF NOT EXISTS orders (
    id text PRIMARY KEY,
    shop_id text NOT NULL REFERENCES shops(id),
    quote_id text NOT NULL UNIQUE REFERENCES delivery_quotes(id),
    status text NOT NULL CHECK (status IN ('PENDING', 'PREPARING', 'REJECTED')),
    reject_reason text,
    customer_name text NOT NULL,
    customer_phone text NOT NULL,
    address text NOT NULL,
    voucher_id bigint REFERENCES vouchers(id),
    subtotal integer NOT NULL,
    discount integer NOT NULL,
    shipping_fee integer NOT NULL,
    total integer NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS order_items (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id text NOT NULL REFERENCES orders(id),
    item_id text NOT NULL,
    item_name text NOT NULL,
    unit_price integer NOT NULL,
    quantity integer NOT NULL CHECK (quantity > 0),
    note text NOT NULL,
    selected_options jsonb NOT NULL
);
CREATE TABLE IF NOT EXISTS order_events (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id text NOT NULL REFERENCES orders(id),
    status text NOT NULL,
    at timestamptz NOT NULL DEFAULT now()
);
