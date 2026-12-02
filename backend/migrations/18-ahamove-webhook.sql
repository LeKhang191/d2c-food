CREATE TABLE IF NOT EXISTS ahamove_webhook_events (
    event_hash text PRIMARY KEY,
    partner_order_id text NOT NULL,
    status text NOT NULL,
    sub_status text NOT NULL,
    dropoff_statuses jsonb NOT NULL,
    received_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ahamove_webhook_order_idx
    ON ahamove_webhook_events(partner_order_id, received_at DESC);
