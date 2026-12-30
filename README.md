# ClassPilot Backend

ClassPilot is a configurable, multi-tenant SaaS platform for schools and education organizations. This repository contains the backend foundation for the modular monolith architecture that will later serve a web/mobile front end.

## Repository metadata

- Name: `classpilot-backend`
- Language: Java 25
- Framework: Spring Boot 3.5.x
- Build tool: Gradle with Kotlin DSL
- Persistence: MySQL 8.x with Hibernate-managed schema updates; Flyway migrations are optional
- API documentation: springdoc-openapi + Swagger UI
- Tests: JUnit 5, Mockito, Spring Boot Test, Testcontainers

## Why this foundation

This first increment creates the engineering foundation, not business domain modules. It intentionally focuses on a secure, verifiable platform design so later features can build safely on a stable base.

## Prerequisites

- Java 25 JDK
- Docker Desktop or Docker Engine
- Git

## Local setup

```bash
./gradlew clean test
./gradlew bootRun --args='--spring.profiles.active=local'
```

For MySQL locally:

```bash
cp .env.example .env
# edit .env with local values if needed
docker compose up -d mysql
```

Then open:

- Swagger UI: http://localhost:8080/swagger-ui.html
- Actuator health: http://localhost:8080/actuator/health

## Local end-to-end seed data

Generate CSV manifests and the six student-import workbooks without making API
calls:

```powershell
python scripts/e2e_seed.py --prepare-only
```

To seed a running local backend, run the same script without `--prepare-only`.
It creates three organizations, one school and one coaching center per
organization, one organization admin and one institution admin per institution,
and 15 students per institution. The script creates accounts, submits and
approves admin role requests, creates a class and division in each institution,
then previews and imports each student workbook through the REST API.

The script prompts for the configured Super Admin password and one password for
the generated admin accounts; it does not save either password. Set
`CLASSPILOT_ADMIN_USERNAME`, `CLASSPILOT_ADMIN_PASSWORD`, or
`E2E_USER_PASSWORD` in the environment to avoid the corresponding prompt. CSV
files and workbooks are written under `build/e2e-seed/<run-id>/` before API
calls. Imported student temporary passwords are returned once by the API and
saved to `seed-results.json` in that directory. Keep that file private. By
default the script refuses to write to any host except localhost.

## Project layout

```text
classpilot-backend/
├── .github/workflows
├── docs/
├── gradle/
├── scripts/
├── src/
├── .env.example
├── .gitignore
├── build.gradle
├── CHANGELOG.md
├── compose.yaml
├── CONTRIBUTING.md
├── Dockerfile
├── README.md
├── settings.gradle
└── gradlew
```

## Architecture decisions

See the ADRs under `docs/architecture/adr/`.

## Google and phone authentication

Google sign-in and phone-number OTP use Firebase Authentication in the frontend.
The backend verifies Firebase ID tokens and exchanges them for ClassPilot bearer
tokens through `POST /api/v1/auth/firebase`. First-time identities receive a
standard user account; Firebase identities are not automatically linked to an
existing password account just because the email addresses match.

To enable the feature:

1. Configure Google and Phone providers in Firebase Authentication and add the
   frontend's development/production domains to Firebase's authorized domains.
2. Set `VITE_FIREBASE_API_KEY`, `VITE_FIREBASE_AUTH_DOMAIN`,
   `VITE_FIREBASE_PROJECT_ID`, `VITE_FIREBASE_APP_ID`, and optionally
   `VITE_FIREBASE_MESSAGING_SENDER_ID` in the frontend environment.
3. Set `FIREBASE_AUTH_ENABLED=true` and `FIREBASE_PROJECT_ID` for the backend.
   Provide service-account credentials through Application Default Credentials
   (for local development, set `GOOGLE_APPLICATION_CREDENTIALS` to the JSON
   credential file path). Do not commit the service-account file.

Firebase authentication remains disabled by default; the application starts
without Firebase credentials and the endpoint returns `503` until configured.

Bearer tokens contain `userId`, platform roles, the active organization and
its effective roles, and the user's active organization/institution
memberships. Users with multiple organizations start without elevated
organization authorities and can exchange their token at
`POST /api/v1/auth/organization-context` to select an authorized organization.
The configured administrator and `PLATFORM_ADMIN` role receive the
`ROLE_SUPER_ADMIN` authority; organization-owner/admin memberships map to
`ROLE_ADMIN`, and institution roles map to `ROLE_TEACHER`, `ROLE_STUDENT`, or
`ROLE_PARENT`.

### Super Admin bootstrap

The platform Super Admin account is configured at application startup rather
than created through public signup. Set `CLASSPILOT_ADMIN_USERNAME` and
`CLASSPILOT_ADMIN_PASSWORD` before starting the backend. See
[Super Admin bootstrap](docs/security/super-admin-bootstrap.md) for setup,
login, security notes, and Postman configuration.

## Role requests and class routing

Authenticated users can submit a role request with an organization ID.
Organization Admin requests are reviewed by Super Admins. Institution Admin
requests are available to all Organization Admins in the selected organization,
with platform Super Admin oversight. Applicants can search active institutions
by name or code. Approved Institution Admins receive an institution-scoped
authority; they can review teacher, student, and parent/guardian requests only
for institutions where they have an active membership. Student requests
require a class but no longer depend on a teacher assignment. Reviewers can
approve, decline, or request more information.
Requester replies return an information-requested item to the review queue.
Request messages are retained, and optimistic locking prevents stale decisions.

The authenticated API is:

- `POST /api/v1/role-requests` and `GET /api/v1/role-requests/mine`
- `GET /api/v1/role-requests/inbox`
- `GET /api/v1/role-requests/organization-admin` (Super Admin request history)
- `POST /api/v1/role-requests/{requestId}/messages`
- `POST /api/v1/role-requests/{requestId}/review`
- `GET /api/v1/role-requests/organizations/{organizationId}/institutions`
- `GET /api/v1/role-requests/institutions/{institutionId}/classes`
- `POST /api/v1/institutions/{institutionId}/classes`
- `POST /api/v1/classes/{classId}/teachers`

Organization administrators create classes and assign active institution
teachers before students can request placement in those classes. Approved
requests grant the corresponding organization/institution membership; users
should sign in again to receive a token containing the new role. Hibernate
creates these tables when Flyway is disabled; optional migration V14 creates
the role-request and class-routing schema.

For the Postman collection and its complete signup-to-role-approval run, see
[End-to-end Postman flow](docs/api/postman-e2e.md).

## Security note

The application is not yet exposing full tenant-scoped business APIs. The next increments will add identity, security, and tenant isolation before production-facing student or financial data is introduced.

## Troubleshooting: Gradle clean/build fails on Windows

If `./gradlew clean build` fails with a message like:

```text
Unable to delete directory '.../classpilot-framework/build'
Failed to delete some children
```

then the usual cause is a stale Java or Gradle process still holding the generated jar file open on Windows.

### Fix

Run the following from the project root:

```powershell
cd "C:\Users\Shubham\Desktop\Projects\classpilot-backend"
.\gradlew --stop
Get-Process java,gradle -ErrorAction SilentlyContinue | Stop-Process -Force
Remove-Item -Recurse -Force .\classpilot-framework\build -ErrorAction SilentlyContinue
.\gradlew clean build --console=plain
```

### Why this happens

Gradle sometimes keeps a daemon or lock on the framework module’s generated `.jar` while the IDE or an earlier build process is still active. On Windows, that prevents the `build` directory from being deleted during `clean`.

### Project rule for the framework module

The local framework project is a shared library, not a runnable Spring Boot app, so it must stay in library mode:

```gradle
tasks.named('bootJar') {
    enabled = false
}

tasks.named('jar') {
    enabled = true
}
```

This is important because the main application depends on `project(':classpilot-framework')`, and the framework module should not resolve or package a `mainClass` as an executable jar.

## Contract-first API workflow

The backend uses a source-controlled OpenAPI contract at `src/main/openapi/classpilot-openapi.yaml`.

```bash
./gradlew openApiGenerate
```

Generated Spring interfaces are emitted under `build/generated/openapi` and are included in the Java source set during compilation.

This keeps the API contract versioned with the codebase and makes it easier to evolve the backend safely.
