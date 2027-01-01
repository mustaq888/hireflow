# HireFlow

HireFlow is a recruitment workspace for managing open roles, candidates, and application stages. This is an in-development portfolio project built with AI assistance. Use synthetic candidate information.

## Live demo

[Explore the public demo](https://hireflow-lilac-three.vercel.app/?demo=1). Review the dashboard, browse sample jobs and candidates, and open an application's stage history. The demo uses fictional records and requires no password.

For hands-on recruiting, open the [workspace sign-in](https://hireflow-lilac-three.vercel.app/). The deployment owner can retrieve the value of `HIRING_PASSWORD : 850f7ac10604fc3f40b6c7e036b3fb0b` from the [Render Environment page](https://dashboard.render.com/web/srv-dcrt7hss728c73dukbbg/env).


## Current checkpoint

React routes provide an overview, job list, candidate list and pipeline. The Java API persists records in PostgreSQL with Flyway migrations. Recruiters can close or reopen a job without removing existing applications, and closed jobs reject new applications. A stage change checks the record version and writes an audit entry in the same transaction. The hosted demo has been verified for recruiter sign-in, job and candidate creation, application stage changes, and audit history. Registration, multi-user administration, and expanded job editing are pending.

```mermaid
flowchart LR
    UI["React workspace"] --> API["Spring Boot REST API"]
    API --> DB["PostgreSQL"]
```

The schema links organizations to jobs and candidates. Applications connect a candidate to one job and enforce uniqueness. Composite foreign keys prevent cross-organization references. Each valid stage change creates a history entry and increments the application version. The current application uses a single workspace and a configured recruiter login.

## Local setup

1. Start a local PostgreSQL service and create a dedicated empty database and role. Use the connection settings in `.env.example` as a guide. Export the variables in your shell before running Maven. Set a recruiter password of at least 16 characters and no more than 72 UTF-8 bytes.
2. With Java 21 and Maven installed, run `mvn -f backend/pom.xml spring-boot:run`. Flyway creates the workspace schema.
3. In `frontend`, run `npm ci` and `npm run dev`. Use `VITE_API_URL` if the API is not on port 8080. Make sure `FRONTEND_ORIGIN` exactly matches the frontend URL.
4. Sign in with the configured workspace password. Create a synthetic job and candidate, use their IDs to create an application, then move the application from Applied to Screening.

Run `mvn -f backend/pom.xml verify` for Java integration checks and `npm run build` from `frontend` for a production bundle. The integration tests use a temporary PostgreSQL instance.

See [API reference](docs/API.md) for routes, request bodies and status codes.
