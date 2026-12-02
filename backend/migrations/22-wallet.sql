ALTER TABLE users ADD COLUMN IF NOT EXISTS wallet_balance integer NOT NULL DEFAULT 500000
    CHECK (wallet_balance >= 0);

ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_method_check;
ALTER TABLE orders ADD CONSTRAINT orders_payment_method_check
    CHECK (payment_method IN ('COD', 'PREPAID_DEMO', 'WALLET'));

ALTER TABLE orders ADD COLUMN IF NOT EXISTS refund_note text;

CREATE TABLE IF NOT EXISTS wallet_transactions (
    id text PRIMARY KEY,
    user_id text NOT NULL REFERENCES users(id),
    order_id text REFERENCES orders(id),
    type text NOT NULL CHECK (type IN ('TOPUP', 'PAYMENT', 'REFUND')),
    amount integer NOT NULL CHECK (amount > 0),
    balance_after integer NOT NULL CHECK (balance_after >= 0),
    note text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS wallet_transactions_user_created_idx
    ON wallet_transactions(user_id, created_at DESC);

-- Seed coursework demo customer account (0900000002 / test1234). Re-running preserves custom passwords.
INSERT INTO users (id, phone, password_hash, role, name)
VALUES (
    'khach-hang-mau',
    '0900000002',
    'e71972a8ad2d87675e90b6604838a646:bb494cf8e5961cf0b5157576f364d3dd70844f7be9ff89a85ce3b98435df1fb400719eb3feb9f5c5891750c9bedb3032b07a277fea53eb753eb58f58b3fb0af3',
    'CUSTOMER',
    'Khách hàng mẫu'
)
ON CONFLICT (phone) DO NOTHING;

-- Seed sample vouchers for Quán bún so ShopeeFood-style voucher picker works out of the box.
INSERT INTO vouchers (shop_id, code, type, value, min_order, starts_on, expires_on, max_uses)
SELECT 'quan-bun', v.code, v.type, v.value, v.min_order, v.starts_on::date, v.expires_on::date, v.max_uses
FROM (VALUES
    ('GIAM10', 'PERCENT', 10, 50000, '2026-01-01', '2027-12-31', 100),
    ('GIAM20K', 'FIXED', 20000, 100000, '2026-01-01', '2027-12-31', 100)
) AS v(code, type, value, min_order, starts_on, expires_on, max_uses)
WHERE EXISTS (SELECT 1 FROM shops WHERE id = 'quan-bun')
ON CONFLICT (shop_id, code) DO NOTHING;
