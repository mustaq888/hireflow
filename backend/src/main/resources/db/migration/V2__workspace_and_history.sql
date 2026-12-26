INSERT INTO organizations (name) VALUES ('HireFlow Workspace');
CREATE TABLE stage_history (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    application_id bigint NOT NULL REFERENCES applications(id),
    previous_stage varchar(16) NOT NULL,
    next_stage varchar(16) NOT NULL,
    changed_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX stage_history_application ON stage_history (application_id, id DESC);
