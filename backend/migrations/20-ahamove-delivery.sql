ALTER TABLE delivery_quotes ADD COLUMN IF NOT EXISTS partner text NOT NULL DEFAULT 'DEMO';
ALTER TABLE delivery_quotes ADD COLUMN IF NOT EXISTS service_id text;
ALTER TABLE delivery_quotes ADD COLUMN IF NOT EXISTS quoted_cod integer;
ALTER TABLE ahamove_webhook_events ADD COLUMN IF NOT EXISTS driver_name text;
ALTER TABLE ahamove_webhook_events ADD COLUMN IF NOT EXISTS driver_phone text;
ALTER TABLE ahamove_webhook_events ADD COLUMN IF NOT EXISTS processed_at timestamptz;
CREATE TABLE IF NOT EXISTS ahamove_dispatch_attempts (
    order_id text PRIMARY KEY,
    started_at timestamptz NOT NULL DEFAULT now(),
    partner_order_id text,
    finished_at timestamptz
);
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check CHECK (status IN (
    'PENDING', 'PREPARING', 'REJECTED', 'SEARCHING_DRIVER', 'DRIVER_ASSIGNED',
    'DRIVER_ARRIVED', 'PICKED_UP', 'DELIVERING', 'COMPLETED', 'DELIVERY_FAILED'
));
