create schema if not exists platform;

create table platform.system_event (
    id         uuid primary key,
    name       varchar(100) not null,
    created_at timestamptz  not null
);
