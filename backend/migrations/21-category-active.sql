ALTER TABLE menu_categories ADD COLUMN IF NOT EXISTS active boolean NOT NULL DEFAULT true;
ALTER TABLE menu_categories DROP CONSTRAINT IF EXISTS menu_categories_shop_id_name_key;
CREATE UNIQUE INDEX IF NOT EXISTS menu_categories_shop_id_active_name_key
    ON menu_categories(shop_id, name) WHERE active;
