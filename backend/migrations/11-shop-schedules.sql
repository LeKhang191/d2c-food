CREATE TABLE IF NOT EXISTS shop_schedules (
    shop_id text NOT NULL REFERENCES shops(id),
    weekday smallint NOT NULL CHECK (weekday BETWEEN 0 AND 6),
    is_open boolean NOT NULL,
    open_time time,
    close_time time,
    PRIMARY KEY (shop_id, weekday),
    CHECK ((NOT is_open AND open_time IS NULL AND close_time IS NULL) OR
           (is_open AND open_time IS NOT NULL AND close_time IS NOT NULL AND open_time < close_time))
);

CREATE TABLE IF NOT EXISTS shop_overrides (
    shop_id text NOT NULL REFERENCES shops(id),
    date date NOT NULL,
    is_open boolean NOT NULL,
    open_time time,
    close_time time,
    PRIMARY KEY (shop_id, date),
    CHECK ((NOT is_open AND open_time IS NULL AND close_time IS NULL) OR
           (is_open AND open_time IS NOT NULL AND close_time IS NOT NULL AND open_time < close_time))
);
