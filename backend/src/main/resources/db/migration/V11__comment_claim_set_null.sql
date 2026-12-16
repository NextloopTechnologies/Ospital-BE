-- PoC rule: deleting a claim keeps its chat lines and only clears their claim link (Prisma's
-- ON DELETE SET NULL on Comment.insuranceRequestId).
alter table comms.comment drop constraint comment_claim_fk;
alter table comms.comment
    add constraint comment_claim_fk
    foreign key (claim_id) references claims.claim (id) on delete set null;
