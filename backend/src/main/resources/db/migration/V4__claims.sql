-- claims: claim (PoC InsuranceRequest), enhancement, query, document.
create schema if not exists claims;

create table claims.claim (
    id                       uuid primary key,
    ref_number               varchar(30)   not null,
    patient_id               uuid          not null
        constraint claim_patient_fk references hospitals.patient (id),
    hospital_id              uuid
        constraint claim_hospital_fk references hospitals.hospital (id) on delete set null,
    description              text,
    doctor_name              varchar(255)  not null,
    is_pre_auth              boolean       not null default false,
    insurance_company        varchar(255)  not null,
    tpa_name                 varchar(255)  not null,
    assigned_to              uuid
        constraint claim_assignee_fk references identity.app_user (id),
    status                   varchar(20)   not null default 'PENDING'
        constraint claim_status_check check (status in
            ('PENDING', 'SENT_TO_TPA', 'DRAFT', 'QUERIED', 'APPROVED', 'DENIED',
             'ENHANCEMENT', 'DISCHARGED', 'SETTLED')),
    additional_notes         text,
    discharge_summary        text,
    settlement_summary       text,
    -- money: numeric(14,2) in the database, strings in the API (ADR-015)
    settlement_amount        numeric(14,2),
    actual_quoted_amount     numeric(14,2),
    total_bill               numeric(14,2),
    total_approval           numeric(14,2),
    tds                      numeric(14,2),
    deduction                numeric(14,2),
    provisional_amount       numeric(14,2),
    transaction_id           varchar(255),
    settlement_date          timestamptz,
    updated_settlement_date  timestamptz,
    date_of_admission        timestamptz,
    date_of_discharge        timestamptz,
    diagnosis                text,
    created_at               timestamptz   not null default now(),
    updated_at               timestamptz   not null default now()
);
create unique index claim_ref_number_key on claims.claim (ref_number);
create index claim_patient_idx on claims.claim (patient_id);
create index claim_hospital_idx on claims.claim (hospital_id);
create index claim_assigned_to_idx on claims.claim (assigned_to);
create index claim_status_created_idx on claims.claim (status, created_at);

create table claims.enhancement (
    id                  uuid primary key,
    claim_id            uuid         not null
        constraint enhancement_claim_fk references claims.claim (id),
    number_of_days      integer      not null,
    doctor_name         varchar(255),
    raised_at           timestamptz  not null default now(),
    responded_at        timestamptz,
    notes               text,
    discharge_summary   text,
    settlement_summary  text,
    status              varchar(20)  not null default 'PENDING'
        constraint enhancement_status_check check (status in
            ('PENDING', 'SENT_TO_TPA', 'DRAFT', 'QUERIED', 'APPROVED', 'DENIED',
             'ENHANCEMENT', 'DISCHARGED', 'SETTLED'))
);
create index enhancement_claim_idx on claims.enhancement (claim_id);

create table claims.query (
    id               uuid primary key,
    claim_id         uuid         not null
        constraint query_claim_fk references claims.claim (id),
    enhancement_id   uuid
        constraint query_enhancement_fk references claims.enhancement (id),
    notes            text,
    resolved_remarks text,
    is_resolved      boolean      not null default false,
    raised_at        timestamptz  not null default now()
);
create index query_claim_idx on claims.query (claim_id);
create index query_enhancement_idx on claims.query (enhancement_id);

create table claims.document (
    id             uuid primary key,
    url            text,
    file_name      text         not null,
    type           varchar(30)  not null
        constraint document_type_check check (type in
            ('ICP', 'CLINIC_PAPER', 'PAST_INVESTIGATION', 'CURRENT_INVESTIGATION', 'DIAGNOSTIC',
             'ENHANCEMENT_ESTIMATE', 'DISCHARGE_SUMMARY', 'DISCHARGE_OTHER', 'SETTLEMENT_LETTER',
             'SETTLEMENT_OTHER', 'EXCEL_REPORT', 'OTHER', 'PRE_AUTH')),
    remark         text,
    uploaded_by    uuid
        constraint document_uploader_fk references identity.app_user (id) on delete set null,
    claim_id       uuid
        constraint document_claim_fk references claims.claim (id) on delete set null,
    enhancement_id uuid
        constraint document_enhancement_fk references claims.enhancement (id) on delete set null,
    query_id       uuid
        constraint document_query_fk references claims.query (id) on delete set null,
    uploaded_at    timestamptz  not null default now()
);
create index document_claim_idx on claims.document (claim_id);
create index document_enhancement_idx on claims.document (enhancement_id);
create index document_query_idx on claims.document (query_id);
