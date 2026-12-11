ALTER TABLE purchase_order_items
    ADD COLUMN rate_excluding_gst NUMERIC(14, 2) NOT NULL DEFAULT 0.00;

UPDATE purchase_order_items
SET rate_excluding_gst = rate,
    rate = ROUND(rate * (1 + gst_percent / 100.0), 2);
