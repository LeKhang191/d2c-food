CREATE TABLE IF NOT EXISTS vouchers (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id text NOT NULL REFERENCES shops(id),
    code text NOT NULL,
    type text NOT NULL CHECK (type IN ('PERCENT', 'FIXED')),
    value integer NOT NULL CHECK (value > 0),
    min_order integer NOT NULL CHECK (min_order >= 0),
    starts_on date NOT NULL,
    expires_on date NOT NULL,
    max_uses integer NOT NULL CHECK (max_uses > 0),
    used_count integer NOT NULL DEFAULT 0 CHECK (used_count >= 0),
    CHECK (expires_on >= starts_on),
    CHECK (type <> 'PERCENT' OR value <= 100),
    UNIQUE (shop_id, code)
);
