ALTER TABLE shops ADD COLUMN IF NOT EXISTS manual_status text NOT NULL DEFAULT 'OPEN'
    CHECK (manual_status IN ('OPEN', 'BUSY', 'CLOSED'));
ALTER TABLE shops ADD COLUMN IF NOT EXISTS busy_until timestamptz;
