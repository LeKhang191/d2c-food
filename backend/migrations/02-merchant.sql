CREATE TABLE IF NOT EXISTS users (
    id text PRIMARY KEY,
    phone text NOT NULL UNIQUE,
    password_hash text NOT NULL,
    role text NOT NULL CHECK (role IN ('CUSTOMER', 'MERCHANT'))
);
ALTER TABLE shops ADD COLUMN IF NOT EXISTS owner_id text REFERENCES users(id);
-- Seed the coursework demo account. Re-running preserves passwords and menu prices.
INSERT INTO users (id, phone, password_hash, role)
VALUES ('chu-quan-bun', '0900000001', 'e58b215c8e543096bcf17d58d547d35d:6c72b2f73edb424da804b19f3e90623b2434a935f34714536a85f320ada46a37bbf58d3be7032a235aed9666d4c5909b9a9b32ca87de425ce54714e9ecf11eb3', 'MERCHANT')
ON CONFLICT (id) DO NOTHING;
UPDATE shops SET owner_id = 'chu-quan-bun' WHERE id = 'quan-bun' AND owner_id IS NULL;
