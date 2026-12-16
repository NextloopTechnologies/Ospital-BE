-- The same made-up data as sample-data.sql, as it looks in the Java schemas after the import
-- (money cleaned, hospital split from its login, emails lower-cased). Load it into an EMPTY
-- Flyway-migrated database to try queries by hand. SchemaAndSeedTests loads it and rolls back.
-- The password hash is a made-up bcrypt-looking string: nobody can log in with it.
-- Run it in ONE transaction (psql --single-transaction): the hospital/login keys are checked at commit.
insert into hospitals.hospital (id, name, hospital_name, rate_list_file_names) values
 ('33333333-3333-4333-8333-333333333333', 'City Care Login', 'City Care Hospital', '{rates1.pdf,rates2.pdf}');

insert into identity.app_user (id, email, password_hash, name, role, hospital_id) values
 ('11111111-1111-4111-8111-111111111111', 'super@example.test', '$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012', 'Super Admin', 'SUPER_ADMIN', null),
 ('22222222-2222-4222-8222-222222222222', 'admin@example.test', '$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012', 'Admin', 'ADMIN', null),
 ('33333333-3333-4333-8333-333333333333', 'city@example.test', '$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012', 'City Care Login', 'HOSPITAL', '33333333-3333-4333-8333-333333333333'),
 ('44444444-4444-4444-8444-444444444444', 'mgr@example.test', '$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012', 'City Manager', 'HOSPITAL_MANAGER', '33333333-3333-4333-8333-333333333333');

insert into hospitals.patient (id, name, age, hospital_id) values
 ('55555555-5555-4555-8555-555555555555', 'Asha Rao', 54, '33333333-3333-4333-8333-333333333333'),
 ('66666666-6666-4666-8666-666666666666', 'Ravi Kumar', 61, null);

insert into claims.claim (id, ref_number, patient_id, hospital_id, doctor_name, insurance_company, tpa_name, assigned_to, status, total_bill, settlement_amount, tds, provisional_amount) values
 ('77777777-7777-4777-8777-777777777777', 'CLM-00001', '55555555-5555-4555-8555-555555555555', '33333333-3333-4333-8333-333333333333', 'Dr. Rao', 'Star Health', 'MediAssist', '22222222-2222-4222-8222-222222222222', 'SETTLED', 150000.00, 120000.00, 2500.00, null),
 ('88888888-8888-4888-8888-888888888888', 'CLM-00002', '66666666-6666-4666-8666-666666666666', null, 'Dr. Iyer', 'HDFC Ergo', 'Paramount', null, 'PENDING', null, null, null, null);

insert into claims.enhancement (id, claim_id, number_of_days, status) values
 ('99999999-9999-4999-8999-999999999999', '77777777-7777-4777-8777-777777777777', 3, 'APPROVED');

insert into claims.query (id, claim_id, enhancement_id, notes) values
 ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', '77777777-7777-4777-8777-777777777777', '99999999-9999-4999-8999-999999999999', 'Need discharge note');

insert into claims.document (id, file_name, type, uploaded_by, claim_id, query_id) values
 ('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', 'bill.pdf', 'ICP', '33333333-3333-4333-8333-333333333333', '77777777-7777-4777-8777-777777777777', null),
 ('cccccccc-cccc-4ccc-8ccc-cccccccccccc', 'note.pdf', 'DISCHARGE_OTHER', null, null, 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa');

insert into comms.comment (id, text, type, claim_id, hospital_id) values
 ('dddddddd-dddd-4ddd-8ddd-dddddddddddd', 'Claim created', 'SYSTEM', '77777777-7777-4777-8777-777777777777', '33333333-3333-4333-8333-333333333333');

insert into comms.notification (id, user_id, message) values
 ('eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee', '33333333-3333-4333-8333-333333333333', 'Claim CLM-00001 created');

insert into audit.activity_log (id, user_id, action, target_type, target_id) values
 ('ffffffff-ffff-4fff-8fff-ffffffffffff', '33333333-3333-4333-8333-333333333333', 'created claim', 'InsuranceRequest', '77777777-7777-4777-8777-777777777777');

insert into leads.lead (id, name, hospital, phone) values
 ('12121212-1212-4212-8212-121212121212', 'Dr. Mehta', 'Sunrise', '+91 98765 43210');
