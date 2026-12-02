ALTER TABLE orders ADD COLUMN IF NOT EXISTS customer_id text REFERENCES users(id);
CREATE INDEX IF NOT EXISTS orders_customer_id_created_at_idx ON orders(customer_id, created_at DESC);
