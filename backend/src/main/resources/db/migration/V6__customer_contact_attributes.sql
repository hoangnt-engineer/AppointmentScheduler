-- Contact channels for SMS/email (not public API customerId — party id remains customer.id UUID).

ALTER TABLE customer
    ADD COLUMN phone_number varchar(20),
    ADD COLUMN email varchar(254);

UPDATE customer
SET phone_number = '+447700900021',
    email = 'alex@demo.local'
WHERE id = '550e8400-e29b-41d4-a716-446655440021';

UPDATE customer
SET phone_number = '+447700900022',
    email = 'blair@demo.local'
WHERE id = '550e8400-e29b-41d4-a716-446655440022';

CREATE UNIQUE INDEX uq_customer_phone_number
    ON customer (phone_number)
    WHERE phone_number IS NOT NULL;

CREATE UNIQUE INDEX uq_customer_email
    ON customer (email)
    WHERE email IS NOT NULL;