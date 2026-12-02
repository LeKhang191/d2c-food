SELECT s.id, s.name, COALESCE((
    SELECT jsonb_agg(jsonb_build_object(
        'id', i.id, 'categoryId', c.id, 'name', i.name, 'description', i.description, 'price', i.price,
        'imageUrl', i.image_url, 'maxToppings', i.max_toppings,
        'category', c.name, 'sizes', options.sizes, 'toppings', options.toppings
    ) ORDER BY c.position, c.id, i.position, i.id)
    FROM menu_categories c
    JOIN menu_items i ON i.category_id = c.id
    CROSS JOIN LATERAL (
        SELECT COALESCE(jsonb_agg(choice ORDER BY position, id) FILTER (WHERE kind = 'size'), '[]') AS sizes,
               COALESCE(jsonb_agg(choice ORDER BY position, id) FILTER (WHERE kind = 'topping'), '[]') AS toppings
        FROM (
            SELECT id, kind, position, jsonb_build_object('id', id, 'name', name, 'extraPrice', extra_price) AS choice
            FROM menu_options WHERE item_id = i.id
        ) choices
    ) options
    WHERE c.shop_id = s.id AND c.active AND i.active
), '[]') AS items
FROM shops s WHERE s.id = $1;
