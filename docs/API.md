# HireFlow API

Send JSON to write endpoints. Except for health, requests use HTTP Basic with username `recruiter` and the configured workspace password. Host publicly only behind HTTPS. List endpoints return at most 20 rows per page, using a zero-based page index.

| Method | Resource | Request or response |
|---|---|---|
| GET | /api/health | Checks PostgreSQL and returns a status |
| GET | /api/jobs | Optional page and q query parameters |
| POST | /api/jobs | title and description. Returns the new ID |
| PATCH | /api/jobs/{id}/state | expectedState and state (OPEN or CLOSED). Returns 204 on success, 409 for stale state |
| GET | /api/candidates | Optional page and q query parameters |
| POST | /api/candidates | name and email. Returns the new ID |
| GET | /api/applications | Optional page and stage query parameters |
| POST | /api/applications | jobId and candidateId. Returns the new ID |
| PATCH | /api/applications/{id}/stage | stage and expected version. Returns 204 on success |
| GET | /api/applications/{id}/history | Up to 100 latest stage changes |
| GET | /api/metrics | Application counts grouped by stage |

An application starts at Applied. The forward stages are Screening, Interview, Offer and Hired. Rejection is allowed before a hire. Hired and Rejected are terminal. A stale version or unavailable transition returns 409. A duplicate application or candidate email also returns 409.

Closing a job blocks new applications. Existing applications stay in the pipeline. Reopening the job allows new applications again.
