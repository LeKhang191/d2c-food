BEGIN;
CREATE TABLE shops (
    id text PRIMARY KEY,
    name text NOT NULL
);
CREATE TABLE menu_categories (
    id text PRIMARY KEY,
    shop_id text NOT NULL REFERENCES shops,
    name text NOT NULL,
    position integer NOT NULL,
    UNIQUE (shop_id, name)
);
CREATE TABLE menu_items (
    id text PRIMARY KEY,
    category_id text NOT NULL REFERENCES menu_categories,
    name text NOT NULL,
    description text NOT NULL,
    price integer NOT NULL CHECK (price >= 0),
    position integer NOT NULL
);
CREATE TABLE menu_options (
    item_id text NOT NULL REFERENCES menu_items,
    kind text NOT NULL CHECK (kind IN ('size', 'topping')),
    id text NOT NULL,
    name text NOT NULL,
    extra_price integer NOT NULL CHECK (extra_price >= 0),
    position integer NOT NULL,
    PRIMARY KEY (item_id, kind, id)
);
INSERT INTO shops VALUES ('quan-bun', 'Quán bún');
INSERT INTO menu_categories VALUES ('mon-chinh', 'quan-bun', 'Món chính', 1);
INSERT INTO menu_items VALUES
    ('bun-rieu', 'mon-chinh', 'Bún riêu', 'Bún với riêu cua, đậu hũ và cà chua.', 35000, 1),
    ('bun-cha-ca', 'mon-chinh', 'Bún chả cá', 'Bún với chả cá và nước dùng cà chua.', 40000, 2);
INSERT INTO menu_options
SELECT item.id, 'size', size.id, size.name, size.price, size.position
FROM menu_items item CROSS JOIN (VALUES
    ('regular', 'Tô thường', 0, 1),
    ('large', 'Tô lớn', 10000, 2),
    ('child', 'Trẻ em', 0, 3)
) AS size(id, name, price, position);
INSERT INTO menu_options VALUES
    ('bun-rieu', 'topping', 'cha', 'Thêm chả', 8000, 1),
    ('bun-rieu', 'topping', 'gio', 'Thêm giò', 12000, 2),
    ('bun-rieu', 'topping', 'mam-tom', 'Mắm tôm riêng', 0, 3),
    ('bun-cha-ca', 'topping', 'cha-ca', 'Thêm chả cá', 10000, 1),
    ('bun-cha-ca', 'topping', 'bun', 'Thêm bún', 5000, 2);
COMMIT;
