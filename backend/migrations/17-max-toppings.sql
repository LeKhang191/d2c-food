ALTER TABLE menu_items ADD COLUMN IF NOT EXISTS max_toppings integer NOT NULL DEFAULT 10
  CHECK (max_toppings BETWEEN 0 AND 10);
