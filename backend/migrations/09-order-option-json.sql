UPDATE order_items
SET selected_options = (selected_options #>> '{}')::jsonb
WHERE jsonb_typeof(selected_options) = 'string';
