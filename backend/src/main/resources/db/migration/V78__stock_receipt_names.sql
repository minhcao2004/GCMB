ALTER TABLE gcmb.stock_receipt ADD COLUMN receipt_name varchar(200) NOT NULL DEFAULT 'Phiếu nhập kho';

WITH receipt_items AS (
    SELECT line.receipt_id, array_agg(DISTINCT btrim(item.name) ORDER BY btrim(item.name)) AS names
    FROM gcmb.stock_receipt_line line
    JOIN gcmb.inventory_item item ON item.id = line.inventory_item_id
    WHERE btrim(item.name) <> ''
    GROUP BY line.receipt_id
)
UPDATE gcmb.stock_receipt receipt
SET receipt_name = 'Nhập ' || left(items.names[1], 80)
    || COALESCE(', ' || left(items.names[2], 80), '')
    || CASE WHEN cardinality(items.names) > 2 THEN ' +' || (cardinality(items.names) - 2) || ' mặt hàng' ELSE '' END
FROM receipt_items items
WHERE receipt.id = items.receipt_id;
