CREATE TABLE IF NOT EXISTS reviews (
    order_id text PRIMARY KEY REFERENCES orders(id),
    rating integer NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment text NOT NULL CHECK (char_length(comment) <= 500),
    created_at timestamptz NOT NULL DEFAULT now()
);
