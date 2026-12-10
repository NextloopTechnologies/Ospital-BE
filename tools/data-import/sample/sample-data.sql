-- Small made-up data set in the PoC (Prisma) shape, for trying the import tool.
-- Includes the messy cases the import must cope with: mixed-case email, money as text with
-- commas, "/-" and words, a manager pointing nowhere. Load it after the Prisma migrations.
insert into "User" (id, email, password, name, role, "hospitalName", "rateListFileNames", "updatedAt") values
 ('11111111-1111-4111-8111-111111111111','Super@Example.test','$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012','Super Admin','SUPER_ADMIN',null,'{}',now()),
 ('22222222-2222-4222-8222-222222222222','admin@example.test','$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012','Admin','ADMIN',null,'{}',now()),
 ('33333333-3333-4333-8333-333333333333','city@example.test','$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012','City Care Login','HOSPITAL','City Care Hospital','{rates1.pdf,rates2.pdf}',now());
insert into "User" (id, email, password, name, role, "hospitalId", "updatedAt") values
 ('44444444-4444-4444-8444-444444444444','mgr@example.test','$2b$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012','City Manager','HOSPITAL_MANAGER','33333333-3333-4333-8333-333333333333',now());
insert into "Patient" (id, name, age, "hospitalUserId") values
 ('55555555-5555-4555-8555-555555555555','Asha Rao',54,'33333333-3333-4333-8333-333333333333'),
 ('66666666-6666-4666-8666-666666666666','Ravi Kumar',61,null);
insert into "InsuranceRequest" (id, "refNumber", "patientId", "doctorName", "insuranceCompany", "tpaName", "assignedTo", status, "totalBill", "settlementAmount", "tds", "provisionalAmount", "updatedAt") values
 ('77777777-7777-4777-8777-777777777777','CLM-00001','55555555-5555-4555-8555-555555555555','Dr. Rao','Star Health','MediAssist','22222222-2222-4222-8222-222222222222','SETTLED','1,50,000','₹ 1,20,000/-','2500','about 2 lakh',now()),
 ('88888888-8888-4888-8888-888888888888','CLM-00002','66666666-6666-4666-8666-666666666666','Dr. Iyer','HDFC Ergo','Paramount',null,'PENDING',null,null,null,null,now());
insert into "Enhancement" (id, "insuranceRequestId", "numberOfDays", status) values
 ('99999999-9999-4999-8999-999999999999','77777777-7777-4777-8777-777777777777',3,'APPROVED');
insert into "Query" (id, "insuranceRequestId", "enhancementId", notes) values
 ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa','77777777-7777-4777-8777-777777777777','99999999-9999-4999-8999-999999999999','Need discharge note');
insert into "Document" (id, "fileName", type, "uploadedBy", "insuranceRequestId", "queryId") values
 ('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb','bill.pdf','ICP','33333333-3333-4333-8333-333333333333','77777777-7777-4777-8777-777777777777',null),
 ('cccccccc-cccc-4ccc-8ccc-cccccccccccc','note.pdf','DISCHARGE_OTHER',null,null,'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa');
insert into "Comment" (id, text, type, "insuranceRequestId", "hospitalId", "createdBy") values
 ('dddddddd-dddd-4ddd-8ddd-dddddddddddd','Claim created','SYSTEM','77777777-7777-4777-8777-777777777777','33333333-3333-4333-8333-333333333333',null);
insert into "Notification" (id, "userId", message) values
 ('eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee','33333333-3333-4333-8333-333333333333','Claim CLM-00001 created');
insert into "ActivityLog" (id, "userId", action, "targetType", "targetId") values
 ('ffffffff-ffff-4fff-8fff-ffffffffffff','33333333-3333-4333-8333-333333333333','created claim','InsuranceRequest','77777777-7777-4777-8777-777777777777');
insert into "Lead" (id, name, hospital, phone, "updatedAt") values
 ('12121212-1212-4212-8212-121212121212','Dr. Mehta','Sunrise','+91 98765 43210',now());
