ALTER TABLE cashbook
    ADD COLUMN party_source VARCHAR(20);

UPDATE cashbook
SET party_source = 'vendor'
WHERE party_id IS NOT NULL
  AND lower(transaction_type) = 'payment';

UPDATE cashbook
SET party_source = 'customer'
WHERE party_id IS NOT NULL
  AND lower(transaction_type) = 'receipt';
