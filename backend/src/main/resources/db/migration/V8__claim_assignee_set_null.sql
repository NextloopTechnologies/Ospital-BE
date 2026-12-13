-- PoC rule (Prisma default for an optional relation): deleting the assigned user leaves the claim
-- unassigned instead of blocking the delete.
alter table claims.claim drop constraint claim_assignee_fk;
alter table claims.claim
    add constraint claim_assignee_fk
    foreign key (assigned_to) references identity.app_user (id) on delete set null;
