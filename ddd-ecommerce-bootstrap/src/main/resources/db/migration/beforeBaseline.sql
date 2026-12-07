DO $$
DECLARE
    required_table text;
BEGIN
    FOREACH required_table IN ARRAY ARRAY[
        't_product', 't_sku', 't_inventory', 't_inventory_reservation',
        't_order', 't_order_item', 't_payment'
    ] LOOP
        IF NOT EXISTS (
            SELECT 1
            FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name = required_table
              AND table_type = 'BASE TABLE'
        ) THEN
            RAISE EXCEPTION 'Cannot baseline ecommerce: missing %.%', current_schema(), required_table;
        END IF;
    END LOOP;
END
$$;
