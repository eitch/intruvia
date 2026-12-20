# Connect Pocket ID to Intruvia

Use the administrator runbook below to connect an **already-running** Intruvia deployment to an **already-running**
Pocket ID instance. The local Docker walkthrough is retained at the end for isolated development only. For new Intruvia
installations, start with the [deployment guide](../DEPLOYMENT.md).

## Configure an existing deployment

These steps enable Pocket ID sign-in; they do not install or initialize either service. They assume an administrator can
manage the Pocket ID client and can stop Intruvia, back up its runtime, edit protected configuration and start it again.

Before starting, confirm:

- Intruvia is running a release with OIDC support and you can still sign in with a local Intruvia administrator account.
- Both public services use HTTPS with certificates trusted by users' browsers. The Intruvia server must also reach
  Pocket ID's discovery, token and JWKS endpoints over HTTPS, with certificates trusted by the Java runtime.
- The browser can reach both public origins. `INTRUVIA_ORIGIN` below must be the exact origin configured in Intruvia,
  without a path or trailing slash; `POCKET_ID_ORIGIN` is Pocket ID's public origin.
- Intruvia runs as a single application process. OIDC browser transactions are held in memory and do not support
  multiple application nodes or failover between them.

```text
INTRUVIA_ORIGIN=https://intruvia.example.org
POCKET_ID_ORIGIN=https://id.example.org
```

Do not use the development-only HTTP exception described later for a network deployment.

### 1. Check Pocket ID's issuer and endpoints

Open the Pocket ID discovery document:

```text
https://id.example.org/.well-known/openid-configuration
```

Use the exact value of its `issuer` field for Intruvia's `issuer` setting. For a standard Pocket ID deployment this is
`https://id.example.org`; it is **not** the discovery-document URL. Check that the discovery, token and JWKS endpoint
URLs advertised in the document are reachable from the Intruvia host and have a certificate trusted by its JVM.

If Pocket ID uses `INTERNAL_APP_URL`, check the endpoint URLs it advertises: an internal hostname or plain HTTP endpoint
that the Intruvia host cannot reach will prevent sign-in even when both web pages open in a browser. Use reachable,
trusted HTTPS endpoints. Avoid changing `APP_URL` on an initialized Pocket ID instance without planning the impact;
Pocket ID binds passkeys to its domain. See [Pocket ID's installation guidance](https://pocket-id.org/docs/setup/installation)
and Intruvia's [OIDC troubleshooting notes](../ADVANCED_DEPLOYMENT.md#sign-in-and-recovery).

### 2. Register Intruvia in Pocket ID

1. In Pocket ID, open **Administration → Clients → Add client**. Create a confidential client for Intruvia; the server
   stores its secret. Keep PKCE enabled where the client settings offer it.
2. Set the callback URL to the exact Intruvia origin followed by
   `/api/v1/strolch/oidc/callback`. For example:
   `https://intruvia.example.org/api/v1/strolch/oidc/callback`. This callback belongs to Intruvia, not Pocket ID.
3. Save Pocket ID's generated client ID and client secret in protected storage. The client ID is a UUID; the client
   name `Intruvia` is not the ID. Use the UUID as `clientId` in Intruvia's configuration. Pocket ID displays the secret
   only once; if it is lost, generate a replacement and update Intruvia's configuration. Do not put secrets in shell
   commands, tickets or Git.
4. Open the client's **Access** tab and allow only the intended users or groups. A new client allows nobody by default,
   so explicitly select who may sign in. Pocket ID client access controls who can authenticate; Intruvia role grants are
   a separate decision below.

Use `RS256`, `PS256`, `ES256` or `EdDSA` for ID-token signing; Intruvia rejects other algorithms, including ML-DSA.
Pocket ID's current [client setup guide](https://pocket-id.org/docs/setup/connect-an-app) describes its UI.

### 3. Configure Intruvia while stopped

Stop Intruvia and all other privilege-store writers before changing its runtime. Take a coordinated backup first. Do not
replace an existing runtime configuration or persistence handler with a template. Follow the detailed
[OIDC enablement, migration and backup procedure](../ADVANCED_DEPLOYMENT.md#enable-oidc-while-stopped), especially when
the existing handler is the legacy monolithic XML handler.

Runtime configuration paths are:

| Installation | Host path to the runtime configuration |
| --- | --- |
| Compose bundle | `state/runtime/config/` from the directory containing `compose.yaml` (mounted in the app as `/var/lib/intruvia/runtime/config/`) |
| Standalone distribution | `$RUNTIME/config/`, where `RUNTIME` is the runtime directory used by the Intruvia service |

For Compose, confirm `origin` in `state/runtime/config/viewer.properties` matches `INTRUVIA_PUBLIC_ORIGIN` in the bundle's
`.env` exactly. For standalone, confirm `origin` in `$RUNTIME/config/viewer.properties`. If the origin needs changing,
update it using the procedure for that deployment, then update Pocket ID's callback to match. Compose operators should
follow the [public-origin procedure](../ADVANCED_DEPLOYMENT.md#change-the-public-origin).

In the existing `PrivilegeConfig.xml` under that configuration directory, ensure the active persistence handler has
`externalIdentitiesEnabled=true`. Add that parameter to the existing handler; do not replace the handler blindly. The
application will not start with OIDC enabled if external identities are disabled. Keep the store on a supported local
filesystem with one writer, and preserve its lock files.

Update the existing `config/PrivilegeConfig.xml`; do not replace its privilege-store configuration. OIDC is disabled
when no top-level `<Oidc>` element is present. If migrating an installation from `config/oidc.properties`, copy all
settings into the XML element and remove the old file while Intruvia is stopped; startup rejects a leftover properties
file. Keep `PrivilegeConfig.xml` owned by the Intruvia service account with mode `0600`, since it now contains the
client secret. In a Compose bundle, preserve the configured application UID/GID and private directory ownership. Set
`clientId` to the Pocket ID client's generated UUID, not its name `Intruvia`, and use the matching client secret:

```xml
<Oidc issuer="https://id.example.org"
    clientId="PASTE_CLIENT_ID"
    clientSecret="PASTE_CLIENT_SECRET"
    displayName="Pocket ID"
    scopes="openid profile groups"
    groupsClaim="groups"
    viewerGroups=""
    adminGroups=""
    tokenOperatorGroups="" />
```

The issuer must match Pocket ID's discovery metadata exactly. Do not append `/.well-known/openid-configuration`. Empty
group mappings are intentional for first-time manual approval. Leave `allowHttpLoopback` unset; its default is `false`
and it is only for local development. Put the element directly inside the existing `<Privilege>` root. XML-special
characters in attribute values must be escaped (for example, `&` becomes `&amp;`). If using a public PKCE client instead,
omit the `clientSecret` attribute.

For Compose, run `docker compose stop app` from the bundle directory before editing, then start the app with
`docker compose start app` after the configuration is saved. For a standalone systemd installation, use its service
controls, for example `sudo systemctl stop intruvia` before editing and `sudo systemctl start intruvia` afterward.
Follow the deployment's normal procedure if it uses a different service manager.

Check readiness and local password login before testing OIDC. For a public Compose installation, for example:

```bash
curl --fail --silent --show-error https://intruvia.example.org/health/ready
```

### 4. Sign in and grant Intruvia access

1. In a separate browser profile or private window, open Intruvia and choose **Sign in with Pocket ID**. Authenticate
   with an account allowed by the Pocket ID client and approve consent if requested. On first successful verification,
   Intruvia records the external identity as **pending**; authentication alone grants no Intruvia role or event access.
2. In a local Intruvia administrator session, open **Administration → Users → External identities**. Find the pending
   identity and verify its exact issuer and subject. Do not identify or link it by email or display name. Choose
   **Manage access**, enable a manual override, grant **Viewer**, and save.
3. Sign out of the test session and sign in with Pocket ID again. Verify the account can open Intruvia. Keep the local
   administrator password for recovery; starting OIDC sign-in revokes the current Intruvia browser session, even if the
   attempt is cancelled.

### Optional automatic group mapping

Instead of manual approval, map trusted Pocket ID groups in `PrivilegeConfig.xml`. Set the exact, case-sensitive group
names in the `viewerGroups`, `adminGroups` or `tokenOperatorGroups` attributes of `<Oidc>`, then restart Intruvia to load
the change. Pocket ID must allow
the user to access this client, and the `groups` scope must put group names in a JSON string array in the **signed ID
token**. Intruvia does not call UserInfo. Check the first sign-in and the resulting identity in Intruvia before relying
on a mapping operationally.

`viewerGroups` grants Viewer; `adminGroups` grants Admin and Viewer; `tokenOperatorGroups` grants TokenOperator only when
a viewer or admin mapping also matches. A local manual override, including an empty override, takes precedence over
group mappings; clear it to test mappings. A block always denies access. Group changes take effect at the next sign-in;
block an identity locally to revoke access immediately. Only trusted administrators should manage mapped group
membership. See [access and recovery details](../ADVANCED_DEPLOYMENT.md#manage-access).

### Troubleshooting and disablement

- **Provider unavailable / HTTP 503:** Check Intruvia's `oidc_discovery_failed reason=... diagnostic=...` log; the
  fixed codes identify what to check without logging exception messages or provider response details. For network
  failures, `diagnostic` distinguishes DNS, TLS/certificate, timeout, connection and other I/O problems. The configured
  issuer must exactly match the discovery document's `issuer`; verify the discovery, authorization, token and
  JWKS endpoints are reachable from the Intruvia host over JVM-trusted HTTPS. Review `INTERNAL_APP_URL` if Pocket ID
  advertises internal endpoints. For `metadata_http_status`, use the logged `discovery_http_status` to check the
  provider or reverse-proxy access policy; the status is from the upstream discovery request, while Intruvia returns
  HTTP 503 to the browser. Intruvia does not log the provider response body or headers and retries after 30 seconds.
  See the [discovery reason-code guide](../ADVANCED_DEPLOYMENT.md#sign-in-and-recovery).
- **Callback rejected:** Compare Pocket ID's registered callback with the configured Intruvia origin plus
  `/api/v1/strolch/oidc/callback`, including scheme, hostname and port. Check that the latest login attempt is used and
  PKCE and a supported signing algorithm are enabled.
- **Sign-in succeeds but the account is pending:** This is the expected first-login behavior with empty group mappings.
  Grant a role through **External identities**, or check the user's Pocket ID client access and exact group claim and
  mapping. No match grants no role.
- **Client secret lost or rotated:** Replace the `clientSecret` attribute in `PrivilegeConfig.xml` while Intruvia is
  stopped, keep the file protected, and restart Intruvia.
- **Disable Pocket ID sign-in:** Keep the local Intruvia administrator account. Stop Intruvia, remove the `<Oidc>`
  element from `config/PrivilegeConfig.xml` and restart it. Keep `externalIdentitiesEnabled=true`; removing OIDC settings
  does not require deleting external-identity data. For immediate access revocation, block the identity in Intruvia
  first. See [sign-in and recovery](../ADVANCED_DEPLOYMENT.md#sign-in-and-recovery).

## Local development walkthrough

This walkthrough connects a **host-run** Intruvia to Pocket ID in Docker on the same machine. It uses
`http://localhost:8080` for Intruvia and `http://localhost:1411` for Pocket ID; the browser must also run on that host.
It is for isolated development, not a production deployment.

HTTP exposes credentials and session cookies to local observers. Intruvia omits the cookie `Secure` attribute on HTTP;
do not expose either service to a network, reuse real credentials, or enable this HTTP exception in production. For
production use trusted HTTPS, the [OIDC deployment guidance](../ADVANCED_DEPLOYMENT.md#optional-openid-connect-sign-in)
and [Pocket ID's installation guide](https://pocket-id.org/docs/setup/installation).

### Prerequisites

- Docker with Compose, OpenSSL, and a browser capable of registering a passkey on `localhost`. Ports `8080` and `1411`
  must be available for these services.
- An existing, initialized Intruvia installation **running directly on the host**, using Java 25+, PostgreSQL and a
  compatible build containing the OIDC changes. You need its runtime directory and a working local administrator
  login. See [standalone setup](../ADVANCED_DEPLOYMENT.md#standalone-deployment-advanced) and the
  [OIDC development baseline](../verification/README.md#oidc-development-baseline).
- Stop Intruvia and all other privilege-store writers before editing its runtime configuration. Back up existing data;
  preferably use a separate disposable development runtime and database. These instructions do not initialize them.

In this topology `localhost` means the same host for Intruvia, Pocket ID's published port and the browser. The standard
Intruvia Compose app is in another network namespace: its `localhost:1411` is **not** the host's Pocket ID. A Docker
service name using plain HTTP is also rejected by Intruvia's loopback-only exception; use a deliberately configured
trusted HTTPS topology instead. Merely changing the issuer to a container hostname is not a solution.

### Start Pocket ID

Create a new private directory outside the repository. The command creates a new `.env` only in that fresh directory;
keep its encryption key with the data volume if you want to restart or restore the same Pocket ID instance.

```bash
mkdir -m 700 pocket-id-local && cd pocket-id-local && umask 077 && \
  key=$(openssl rand -base64 32) && \
  printf 'APP_URL=http://localhost:1411\nENCRYPTION_KEY=%s\n' "$key" > .env && \
  unset key && chmod 600 .env
```

If the directory already exists or any command fails, stop and inspect it instead of overwriting an existing key.

Create `compose.yaml` in that directory. If `intruvia-pocket-id-local` is already used by another Compose project,
choose a different project name to avoid reusing its volumes:

```yaml
name: intruvia-pocket-id-local
services:
  pocket-id:
    image: ghcr.io/pocket-id/pocket-id:v3.1.0
    env_file: .env
    ports:
      - "127.0.0.1:1411:1411"
    volumes:
      - pocket-id-data:/app/data
      - pocket-id-cache:/app/cache

volumes:
  pocket-id-data:
  pocket-id-cache:
```

This pins the version used in the earlier HTTPS provider verification; use a currently supported patched version for
anything beyond disposable testing. Docker administrators can inspect container configuration, including environment
variables. Do not commit `.env`, share Docker access, or print the encryption key.

```bash
docker compose up -d
docker compose ps
curl --fail http://localhost:1411/.well-known/openid-configuration
```

The discovery document's `issuer` should be exactly `http://localhost:1411`. If the service is still starting, retry;
see [Pocket ID troubleshooting](https://pocket-id.org/docs/setup/installation#if-it-doesnt-start). Leave
`INTERNAL_APP_URL` unset so the token and JWKS endpoints use the same reachable loopback address.

Open `http://localhost:1411` immediately: the first visitor can create the administrator. Follow the setup wizard and
register a passkey; without one, later sign-in requires the [account recovery procedure](https://pocket-id.org/docs/setup/first-admin).
The literal `localhost` is important for browser passkey support; do not substitute a LAN address.

### Create an Intruvia client

1. In Pocket ID, open **Administration → Clients → Add client**. Choose a confidential client named `Intruvia`.
2. Register exactly `http://localhost:8080/api/v1/strolch/oidc/callback` as the callback URL and create the client.
   This is the Intruvia origin plus `/api/v1/strolch/oidc/callback`; it is not a Pocket ID endpoint.
3. Copy the generated client ID and one-time client secret to protected storage. The client ID is a UUID; `Intruvia` is
   only its name. Enable PKCE in the client security settings and use `RS256` for ID-token signing. Intruvia also accepts
   `PS256`, `ES256` and `EdDSA`, not ML-DSA.
4. On the client **Access** tab, permit your test account, either through a selected group or **All users** for this
   disposable instance. Pocket ID's client access and Intruvia's role grants are separate decisions.

Pocket ID's current [client setup instructions](https://pocket-id.org/docs/setup/connect-an-app) describe its UI.
Names and screens can change between versions. Do not use the discovery URL as Intruvia's issuer.

### Configure Intruvia while stopped

Use the initialized host-run Intruvia runtime, not the distribution's example templates. Below `RUNTIME` denotes its
actual runtime directory. It and its configuration must remain private and writable/readable by the Intruvia service
user as appropriate.

1. In `$RUNTIME/config/viewer.properties`, set `origin=http://localhost:8080` with no trailing slash. Ensure the
   host-run application binds only to loopback on port `8080`; use the same origin in the browser and callback URL.
2. In `$RUNTIME/config/PrivilegeConfig.xml`, enable external identities in the existing persistence handler's
   parameters. For a new per-element store this is:

   ```xml
   <PersistenceHandler class="li.strolch.privilege.handler.PerElementXmlPersistenceHandler">
       <Parameters>
           <Parameter name="modelDir" value="model"/>
           <Parameter name="stateDir" value="state"/>
           <Parameter name="autoMigrateMonolithic" value="true"/>
           <Parameter name="externalIdentitiesEnabled" value="true"/>
       </Parameters>
   </PersistenceHandler>
   ```

   Do not replace an existing handler blindly: review the [migration and backup instructions](../ADVANCED_DEPLOYMENT.md#enable-oidc-while-stopped)
   first. Use a single writer and a supported local filesystem.
3. Add a top-level `<Oidc>` element to the existing `$RUNTIME/config/PrivilegeConfig.xml`; do not replace the rest of
   the configuration. Keep the file owned by the application user with mode `0600`. Replace the placeholders with the
   generated UUID client ID and secret; do not put real secrets in shell history or Git.

   ```xml
   <Oidc issuer="http://localhost:1411"
       clientId="PASTE_CLIENT_ID"
       clientSecret="PASTE_CLIENT_SECRET"
       displayName="Pocket ID"
       allowHttpLoopback="true"
       scopes="openid profile groups"
       groupsClaim="groups"
       viewerGroups=""
       adminGroups=""
       tokenOperatorGroups="" />
   ```

   Put the element directly inside the existing `<Privilege>` root. `allowHttpLoopback="true"` is a development-only
   exception. With empty mappings, no Pocket ID user gets an Intruvia
   role automatically, even a Pocket ID administrator. The extra `groups` scope requests groups in the signed ID token;
   Intruvia does not call UserInfo.
4. Start Intruvia using its usual host service or startup command, then check readiness and the local administrator
   password login. For a service installed using the standalone guide, for example:

   ```bash
   sudo systemctl start intruvia
   curl --fail http://localhost:8080/health/ready
   ```

### Sign in and approve access

1. Open `http://localhost:8080` in the same browser and choose **Sign in with Pocket ID**. Authenticate with the
   Pocket ID passkey and approve any consent screen. The first successful verification returns to Intruvia as **pending**:
   no viewer session or event access is granted.
2. Sign in with the local Intruvia administrator. Open **Administration → Users → External identities**, identify the
   pending account by its exact issuer and subject, choose **Manage access**, enable a manual override and grant
   **Viewer**, then save. Do not rely on email or display name to identify an account.
3. Sign out locally, choose **Sign in with Pocket ID** again, and verify that the viewer can open Intruvia. Starting
   OIDC sign-in revokes the existing Intruvia session; keep the local administrator password for recovery.

#### Optional automatic group mapping

In Pocket ID, create an `intruvia-viewers` group and add a test user. Ensure the client allows that user and consent
includes the `groups` scope. Stop Intruvia, set `viewerGroups="intruvia-viewers"` on the `<Oidc>` element in
`PrivilegeConfig.xml`, and restart it. The next sign-in maps that exact, case-sensitive group to Viewer when the verified
ID token contains it.

A manual override, including an empty override, takes precedence over group mappings; clear it under **Manage access**
to test mapping. A block always denies access. If needed, separately configure `adminGroups` or
`tokenOperatorGroups`; `Admin` includes Viewer but never implicitly grants TokenOperator. Only trusted IdP group
administrators should be able to change mapped memberships. Existing sessions can last until expiry; updated mappings
are evaluated at the next sign-in. Local blocks and role changes revoke sessions immediately.

### Troubleshooting and shutdown

- **Provider unavailable / 503:** Check Pocket ID is running, the discovery issuer is exact, and both discovery and its
  token/JWKS URLs use reachable `localhost` HTTP endpoints. `allowHttpLoopback` must be `true`; container hostnames and
  non-loopback HTTP remain prohibited. Intruvia retries discovery after 30 seconds.
- **Callback rejected:** Check the registered callback exactly matches `viewer.properties` plus
  `/api/v1/strolch/oidc/callback`;
  use the latest login attempt and the same browser. Check PKCE and select a supported signing algorithm.
- **Still pending:** Confirm the account was allowed by Pocket ID, then check the exact identity, Intruvia override and
  block state. For group mapping, check the exact group name and consent to `groups`; missing claims grant nothing.
- **Passkey or account recovery:** Use a supported browser on literal `localhost`; see [Pocket ID's first-admin guide](https://pocket-id.org/docs/setup/first-admin).
  For Intruvia, use the local administrator login. Do not paste credentials, authorization URLs or callback queries in
  logs or issue reports.

To stop Pocket ID without deleting its database, run `docker compose down` from `pocket-id-local`. Restart it with
`docker compose up -d`; retain the `.env` key and data volume. Stop Intruvia using its usual service controls. To remove
the integration from an existing Intruvia runtime, follow the [disable and recovery instructions](../ADVANCED_DEPLOYMENT.md#sign-in-and-recovery).
Do not delete volumes or privilege data unless you intentionally want to discard the test instance.