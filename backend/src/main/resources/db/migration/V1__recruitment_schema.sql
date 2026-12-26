CREATE TABLE organizations (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(160) NOT NULL CHECK (btrim(name) <> '')
);

CREATE TABLE jobs (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id bigint NOT NULL REFERENCES organizations(id),
    title varchar(160) NOT NULL CHECK (btrim(title) <> ''),
    description text NOT NULL,
    state varchar(12) NOT NULL DEFAULT 'DRAFT'
        CHECK (state IN ('DRAFT', 'OPEN', 'CLOSED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (organization_id, id)
);

CREATE TABLE candidates (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id bigint NOT NULL REFERENCES organizations(id),
    full_name varchar(160) NOT NULL CHECK (btrim(full_name) <> ''),
    email varchar(254) NOT NULL CHECK (btrim(email) <> ''),
    UNIQUE (organization_id, id)
);

CREATE UNIQUE INDEX candidate_email_per_organization
    ON candidates (organization_id, lower(email));

CREATE TABLE applications (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id bigint NOT NULL,
    job_id bigint NOT NULL,
    candidate_id bigint NOT NULL,
    stage varchar(16) NOT NULL DEFAULT 'APPLIED'
        CHECK (stage IN ('APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'HIRED', 'REJECTED')),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (organization_id, job_id) REFERENCES jobs (organization_id, id),
    FOREIGN KEY (organization_id, candidate_id) REFERENCES candidates (organization_id, id),
    UNIQUE (job_id, candidate_id)
);

CREATE INDEX application_pipeline
    ON applications (organization_id, job_id, stage, created_at DESC);
