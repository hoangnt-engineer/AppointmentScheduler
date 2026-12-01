-- Frozen demo seed. UUIDs are constants shared with README and DemoIds (tests).
-- Tie-break narrative: technician 0051 sorts before 0052; bay 0061 before 0062.

INSERT INTO dealership (id, name, timezone) VALUES
    ('550e8400-e29b-41d4-a716-446655440010', 'Keyloop Demo Dealership', 'Europe/London');

INSERT INTO customer (id, external_id, display_name) VALUES
    ('550e8400-e29b-41d4-a716-446655440021', 'demo-alex',  'Alex Morgan'),
    ('550e8400-e29b-41d4-a716-446655440022', 'demo-blair', 'Blair Chen');

INSERT INTO vehicle (id, customer_id, dealership_id, vin) VALUES
    ('550e8400-e29b-41d4-a716-446655440031', '550e8400-e29b-41d4-a716-446655440021',
     '550e8400-e29b-41d4-a716-446655440010', '1HGCM82633A004352'),
    ('550e8400-e29b-41d4-a716-446655440032', '550e8400-e29b-41d4-a716-446655440022',
     '550e8400-e29b-41d4-a716-446655440010', '1FTFW1ET5DFC10312');

INSERT INTO skill (id, code) VALUES
    ('550e8400-e29b-41d4-a716-446655440071', 'OIL_CHANGE'),
    ('550e8400-e29b-41d4-a716-446655440072', 'DIESEL');

INSERT INTO service_type (id, dealership_id, code, duration_minutes) VALUES
    ('550e8400-e29b-41d4-a716-446655440041', '550e8400-e29b-41d4-a716-446655440010', 'OIL_CHANGE', 60),
    ('550e8400-e29b-41d4-a716-446655440042', '550e8400-e29b-41d4-a716-446655440010', 'DIESEL_SERVICE', 120);

INSERT INTO service_type_skill (service_type_id, skill_id) VALUES
    ('550e8400-e29b-41d4-a716-446655440041', '550e8400-e29b-41d4-a716-446655440071'),
    ('550e8400-e29b-41d4-a716-446655440042', '550e8400-e29b-41d4-a716-446655440072');

INSERT INTO technician (id, dealership_id, display_name) VALUES
    ('550e8400-e29b-41d4-a716-446655440051', '550e8400-e29b-41d4-a716-446655440010', 'Tech Alpha'),
    ('550e8400-e29b-41d4-a716-446655440052', '550e8400-e29b-41d4-a716-446655440010', 'Tech Beta');

INSERT INTO technician_skill (technician_id, skill_id) VALUES
    ('550e8400-e29b-41d4-a716-446655440051', '550e8400-e29b-41d4-a716-446655440071'),
    ('550e8400-e29b-41d4-a716-446655440052', '550e8400-e29b-41d4-a716-446655440071'),
    ('550e8400-e29b-41d4-a716-446655440052', '550e8400-e29b-41d4-a716-446655440072');

INSERT INTO service_bay (id, dealership_id, code) VALUES
    ('550e8400-e29b-41d4-a716-446655440061', '550e8400-e29b-41d4-a716-446655440010', 'BAY-1'),
    ('550e8400-e29b-41d4-a716-446655440062', '550e8400-e29b-41d4-a716-446655440010', 'BAY-2');

INSERT INTO bay_service_type (service_bay_id, service_type_id) VALUES
    ('550e8400-e29b-41d4-a716-446655440061', '550e8400-e29b-41d4-a716-446655440041'),
    ('550e8400-e29b-41d4-a716-446655440061', '550e8400-e29b-41d4-a716-446655440042'),
    ('550e8400-e29b-41d4-a716-446655440062', '550e8400-e29b-41d4-a716-446655440041'),
    ('550e8400-e29b-41d4-a716-446655440062', '550e8400-e29b-41d4-a716-446655440042');
