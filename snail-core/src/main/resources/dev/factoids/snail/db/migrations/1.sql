create table job_payloads
(
    job_id          bigint generated always as identity primary key,
    idempotency_key text        not null unique,
    payload         json        not null,
    created_at      timestamptz not null default now()
);

create table jobs
(
    job_id       bigint primary key references job_payloads,
    attempt      int         not null default 1,
    scheduled_at timestamptz not null
) with (autovacuum_vacuum_scale_factor = 0, autovacuum_vacuum_threshold = 10000);

create index jobs_scheduled_at on jobs (scheduled_at);

create table in_progress_jobs
(
    job_id     bigint primary key references job_payloads,
    attempt    int         not null,
    started_at timestamptz not null default now(),
    expires_at timestamptz not null
) with (autovacuum_vacuum_scale_factor = 0, autovacuum_vacuum_threshold = 10000);

create table completed_jobs
(
    job_id       bigint primary key references job_payloads,
    attempt      int         not null,
    started_at   timestamptz not null,
    completed_at timestamptz not null default now()
);

create table failed_jobs
(
    job_id     bigint primary key references job_payloads,
    attempt    int         not null,
    started_at timestamptz not null,
    failed_at  timestamptz not null default now(),
    error      text        not null
);
