# Super Admin bootstrap

ClassPilot provides one platform-level bootstrap administrator through Spring
Security configuration. This account is not created by public signup and is
not a regular database user. Its configured credentials grant
`ROLE_ADMIN` and `ROLE_SUPER_ADMIN` and are used for initial platform
administration, including creating organizations and reviewing organization
administrator requests.

## Configure and run locally

Set both environment variables in the same PowerShell session used to launch
the application:

```powershell
$env:CLASSPILOT_ADMIN_USERNAME = "platform-admin"
$env:CLASSPILOT_ADMIN_PASSWORD = "<strong-unique-password>"
.\gradlew bootRun
```

The username defaults to `platform-admin` when `CLASSPILOT_ADMIN_USERNAME` is not
set. A non-blank password is required; the application fails startup
validation if the password is missing. There is intentionally no default
password. Do not commit credentials, place real credentials in
source-controlled configuration, or reuse a production password in
local/test environments. If a password has ever been committed or shared,
rotate it immediately.

Environment variables set this way apply to the current PowerShell session.
For other launch methods, configure the same variables in that process's
environment (for example, your IDE run configuration or deployment secret
store), then restart the application. IDEs may run with a different
environment than a terminal; verify the variables are configured for the
backend run configuration itself.

## Sign in

Send a `POST` request to `/api/v1/auth/login`:

```json
{
  "username": "platform-admin",
  "password": "<the-configured-password>"
}
```

Use the returned `data.token` as a bearer token. This identity is intended for
platform bootstrap and administration; it does not represent a persisted
person account with organization memberships.

In the ClassPilot UI, choose **Sign in** (not **Create an account**) and enter
the configured username and password. The login field expects a username,
not an email address. A successful UI login should open the Platform
administration workspace.

## Postman

Import `postman/classpilot-organization-api.postman_collection.json`. Set the
collection's `adminUsername` and `adminPassword` variables to match the
backend configuration, preferably as local/current values rather than saved
or shared values. Run **Login (prerequisite)** first to acquire the bootstrap
token. The **End-to-End Flow** folder also logs in with these credentials
where necessary. See [the full Postman flow guide](../api/postman-e2e.md).
