ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check CHECK (status IN (
    'PENDING', 'PREPARING', 'REJECTED', 'SEARCHING_DRIVER', 'DRIVER_ASSIGNED',
    'DRIVER_ARRIVED', 'PICKED_UP', 'DELIVERING', 'COMPLETED', 'DELIVERY_FAILED'
));
ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_note text NOT NULL DEFAULT '';
ALTER TABLE shops ADD COLUMN IF NOT EXISTS address text;
UPDATE shops SET address = '12 Nguyễn Huệ, Quận 1, TP.HCM' WHERE id = 'quan-bun' AND address IS NULL;

CREATE TABLE IF NOT EXISTS deliveries (
    order_id text PRIMARY KEY REFERENCES orders(id),
    partner text NOT NULL,
    partner_order_id text NOT NULL UNIQUE,
    pickup_address text NOT NULL,
    dropoff_address text NOT NULL,
    cod_amount integer NOT NULL CHECK (cod_amount >= 0),
    delivery_note text NOT NULL,
    status text NOT NULL,
    driver_name text,
    driver_phone text,
    plate text
);

ALTER TABLE order_events ADD COLUMN IF NOT EXISTS partner_event_id text;
ALTER TABLE order_events ADD COLUMN IF NOT EXISTS partner_event_hash text;
CREATE UNIQUE INDEX IF NOT EXISTS order_events_partner_event_id_key
    ON order_events(partner_event_id) WHERE partner_event_id IS NOT NULL;
