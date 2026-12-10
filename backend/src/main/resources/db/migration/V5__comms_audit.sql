-- comms: comments and notifications. audit: activity log.
create schema if not exists comms;
create schema if not exists audit;

create table comms.comment (
    id           uuid primary key,
    text         text         not null,
    type         varchar(20)  not null
        constraint comment_type_check
        check (type in ('NOTE', 'QUERY', 'TPA_REPLY', 'SYSTEM', 'HOSPITAL_NOTE')),
    claim_id     uuid
        constraint comment_claim_fk references claims.claim (id),
    hospital_id  uuid
        constraint comment_hospital_fk references hospitals.hospital (id) on delete set null,
    file_url     text,
    is_read      boolean      not null default false,
    created_by   uuid
        constraint comment_creator_fk references identity.app_user (id) on delete set null,
    created_at   timestamptz  not null default now()
);
create index comment_claim_idx on comms.comment (claim_id, created_at);
create index comment_hospital_idx on comms.comment (hospital_id);

create table comms.notification (
    id          uuid primary key,
    user_id     uuid         not null
        constraint notification_user_fk references identity.app_user (id) on delete cascade,
    message     text         not null,
    is_read     boolean      not null default false,
    created_at  timestamptz  not null default now()
);
create index notification_user_idx on comms.notification (user_id, is_read, created_at);

-- No foreign keys: the log must outlive the rows it describes (the PoC has none either).
create table audit.activity_log (
    id           uuid primary key,
    user_id      uuid         not null,
    action       varchar(255) not null,
    target_type  varchar(100) not null,
    target_id    varchar(100) not null,
    occurred_at  timestamptz  not null default now()
);
create index activity_log_target_idx on audit.activity_log (target_type, target_id);
create index activity_log_user_idx on audit.activity_log (user_id, occurred_at);
