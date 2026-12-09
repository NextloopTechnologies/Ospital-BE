-- hospitals and identity: one file because users point at hospitals (ADR-017, ADR-022).
-- Created by Flyway (spring.flyway.create-schemas); listed here so a reader sees the owner.
create schema if not exists hospitals;
create schema if not exists identity;

-- In the PoC a hospital is a User row with role HOSPITAL. Phase 1 keeps the same id in both
-- places: hospitals.hospital.id = identity.app_user.id of that hospital's login.
create table hospitals.hospital (
    id                    uuid primary key,
    name                  varchar(255) not null,
    rate_list_file_names  text[]       not null default '{}',
    rate_list_url         text,
    created_at            timestamptz  not null default now(),
    updated_at            timestamptz  not null default now()
);

create table identity.app_user (
    id                 uuid primary key,
    email              varchar(255) not null,
    password_hash      varchar(100) not null,
    name               varchar(255) not null,
    address            text,
    profile_file_name  text,
    profile_url        text,
    role               varchar(20)  not null
        constraint app_user_role_check
        check (role in ('SUPER_ADMIN', 'ADMIN', 'HOSPITAL_MANAGER', 'HOSPITAL')),
    hospital_id        uuid
        constraint app_user_hospital_fk
        references hospitals.hospital (id) on delete cascade,
    created_at         timestamptz  not null default now(),
    updated_at         timestamptz  not null default now()
);
create unique index app_user_email_key on identity.app_user (email);
create index app_user_hospital_idx on identity.app_user (hospital_id);
create index app_user_role_idx on identity.app_user (role);

create table hospitals.patient (
    id           uuid primary key,
    name         varchar(255) not null,
    age          integer      not null,
    url          text,
    file_name    text,
    hospital_id  uuid
        constraint patient_hospital_fk
        references hospitals.hospital (id) on delete set null,
    created_at   timestamptz  not null default now()
);
create index patient_hospital_idx on hospitals.patient (hospital_id);
