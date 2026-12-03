INSERT INTO payment_party (party_name, address, contact_no, party_type)
SELECT vendor.name, vendor.address, vendor.contact_number, 'Vendor'
FROM vendors vendor
WHERE NOT EXISTS (
    SELECT 1
    FROM payment_party party
    WHERE party.party_type = 'Vendor'
      AND party.party_name = vendor.name
      AND party.address IS NOT DISTINCT FROM vendor.address
      AND party.contact_no IS NOT DISTINCT FROM vendor.contact_number
);

INSERT INTO payment_party (party_name, address, contact_no, party_type)
SELECT customer.name, customer.address, customer.contact_number, 'Customer'
FROM customers customer
WHERE NOT EXISTS (
    SELECT 1
    FROM payment_party party
    WHERE party.party_type = 'Customer'
      AND party.party_name = customer.name
      AND party.address IS NOT DISTINCT FROM customer.address
      AND party.contact_no IS NOT DISTINCT FROM customer.contact_number
);
