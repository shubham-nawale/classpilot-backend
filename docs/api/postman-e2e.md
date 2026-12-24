# Postman end-to-end flow

The collection
[`classpilot-organization-api.postman_collection.json`](../../postman/classpilot-organization-api.postman_collection.json)
contains organization API positive/negative cases and the end-to-end
registration, organization setup, and role-request workflow.

## Prerequisites

- Start the backend and set `CLASSPILOT_ADMIN_USERNAME` and
  `CLASSPILOT_ADMIN_PASSWORD`. Instructions are in
  [Super Admin bootstrap](../security/super-admin-bootstrap.md).
- In Postman, set collection variables `baseUrl` (default
  `http://localhost:8080`), `adminUsername`, and `adminPassword`.
- Use a disposable local/test database. The run creates accounts,
  organizations, institutions, classes, and memberships; it does not clean
  them up.

## Run the complete flow

Run the collection in request order. The **Login (prerequisite)** request
stores the bootstrap bearer token. The **End-to-End Flow** folder then runs
these stages:

1. Register a regular user and verify signup, login, and authorization.
2. Log in as Super Admin, create an organization, and create its institution.
3. Submit an organization administrator request, verify its Super Admin
   inbox routing, and approve it.
4. Log in as the approved Organization Admin, approve an Institution Admin
   request, and create a class.
5. Log in as the approved Institution Admin and review an institution-scoped
   student request. Teacher and parent/guardian requests use the same
   institution-scoped reviewer authorization. The workflow also exercises
   requesting more information and the applicant's reply.
6. Exercise negative cases, including duplicate role requests and a student
   request without a class.

Run the requests in order so IDs, tokens, and request versions are captured
into collection variables. The flow generates unique usernames, emails, and
organization/class codes to reduce collisions between runs. Re-running
against the same database still creates additional test data.
