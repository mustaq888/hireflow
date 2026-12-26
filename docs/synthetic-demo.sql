-- Run once on an empty demo workspace. Do not use real candidate information.
BEGIN;
WITH demo_job AS (
    INSERT INTO jobs (organization_id,title,description,state)
    VALUES (1,'Backend Engineer','Own API reliability and PostgreSQL data workflows.','OPEN')
    RETURNING id
), demo_candidate AS (
    INSERT INTO candidates (organization_id,full_name,email)
    VALUES (1,'Asha Example','asha@example.com')
    RETURNING id
)
INSERT INTO applications (organization_id,job_id,candidate_id)
SELECT 1,demo_job.id,demo_candidate.id FROM demo_job CROSS JOIN demo_candidate;
COMMIT;
