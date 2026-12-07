create schema if not exists leads;

create table leads.lead (
    id         uuid primary key,
    name       varchar(100)  not null,
    hospital   varchar(150)  not null,
    phone      varchar(20)   not null,
    email      varchar(150),
    city       varchar(80),
    volume     varchar(40),
    message    varchar(2000),
    source     varchar(40)   not null default 'website',
    status     varchar(20)   not null default 'NEW'
               check (status in ('NEW', 'CONTACTED', 'CONVERTED', 'CLOSED')),
    created_at timestamptz   not null default now(),
    updated_at timestamptz   not null default now()
);

create index lead_status_created_idx on leads.lead (status, created_at);
