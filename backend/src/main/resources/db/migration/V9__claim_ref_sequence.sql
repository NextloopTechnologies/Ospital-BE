-- Claim reference numbers (CLM-00001) come from a sequence instead of "newest number + 1", so two
-- claims created at the same moment can never get the same number (decision Q1, defect D1).
-- The sequence starts after the highest number that already exists; the data import runs the
-- same statement after it has loaded the claims.
create sequence claims.claim_ref_seq;

select setval(
    'claims.claim_ref_seq',
    coalesce((select max(substring(ref_number from 5)::bigint)
                from claims.claim where ref_number ~ '^CLM-[0-9]+$'), 1),
    exists (select 1 from claims.claim where ref_number ~ '^CLM-[0-9]+$'));
