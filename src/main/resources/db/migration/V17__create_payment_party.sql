CREATE TABLE payment_party (
    party_id BIGSERIAL PRIMARY KEY,
    party_name VARCHAR(200) NOT NULL,
    address VARCHAR(500),
    contact_no VARCHAR(30),
    state_code VARCHAR(10),
    party_type VARCHAR(30) NOT NULL
);

INSERT INTO payment_party (party_name, address, contact_no, state_code, party_type) VALUES
    ('Meera Traders', '12 Market Road, Pune', '9876543210', '27', 'Customer'),
    ('Apex Supplies', '44 Industrial Estate, Mumbai', '9820011122', '27', 'Vendor'),
    ('Greenfield Estates', '8 Lake View, Nashik', '9012345678', '27', 'Landlord'),
    ('Rahul Kulkarni', 'Staff quarters, Pune', '9898989898', '27', 'Employee'),
    ('City Utilities', 'Civic Centre, Pune', '02025550000', '27', 'Other');
