# Run Pocket ID locally with Intruvia

This walkthrough connects a **host-run** Intruvia to Pocket ID in Docker on the same machine. It uses
`http://localhost:8080` for Intruvia and `http://localhost:1411` for Pocket ID; the browser must also run on that host.
It is for isolated development, not a production deployment.

HTTP exposes credentials and session cookies to local observers. Intruvia omits the cookie `Secure` attribute on HTTP;
do not expose either service to a network, reuse real credentials, or enable this HTTP exception in production. For
production use trusted HTTPS, the [OIDC deployment guidance](../ADVANCED_DEPLOYMENT.md#optional-openid-connect-sign-in)
and [Pocket ID's installation guide](https://pocket-id.org/docs/setup/installation).

## Prerequisites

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

## Start Pocket ID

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

## Create an Intruvia client

1. In Pocket ID, open **Administration → Clients → Add client**. Choose a confidential client named `Intruvia`.
2. Register exactly `http://localhost:8080/api/v1/strolch/oidc/callback` as the callback URL and create the client.
   This is the Intruvia origin plus `/api/v1/strolch/oidc/callback`; it is not a Pocket ID endpoint.
3. Copy the generated client ID and one-time client secret to protected storage. Enable PKCE in the client security
   settings and use `RS256` for ID-token signing. Intruvia also accepts `PS256`, `ES256` and `EdDSA`, not ML-DSA.
4. On the client **Access** tab, permit your test account, either through a selected group or **All users** for this
   disposable instance. Pocket ID's client access and Intruvia's role grants are separate decisions.

Pocket ID's current [client setup instructions](https://pocket-id.org/docs/setup/connect-an-app) describe its UI.
Names and screens can change between versions. Do not use the discovery URL as Intruvia's issuer.

## Configure Intruvia while stopped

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
3. Create `$RUNTIME/config/oidc.properties` with mode `0600`, owned by the application user, using a protected editor.
   Replace the placeholders with the actual client ID and secret; do not put real secrets in shell history or Git.

   ```properties
   issuer=http://localhost:1411
   clientId=PASTE_CLIENT_ID
   clientSecret=PASTE_CLIENT_SECRET
   displayName=Pocket ID
   allowHttpLoopback=true
   scopes=openid profile groups
   groupsClaim=groups
   viewerGroups=
   adminGroups=
   tokenOperatorGroups=
   ```

   `allowHttpLoopback=true` is a development-only exception. With empty mappings, no Pocket ID user gets an Intruvia
   role automatically, even a Pocket ID administrator. The extra `groups` scope requests groups in the signed ID token;
   Intruvia does not call UserInfo.
4. Start Intruvia using its usual host service or startup command, then check readiness and the local administrator
   password login. For a service installed using the standalone guide, for example:

   ```bash
   sudo systemctl start intruvia
   curl --fail http://localhost:8080/health/ready
   ```

## Sign in and approve access

1. Open `http://localhost:8080` in the same browser and choose **Sign in with Pocket ID**. Authenticate with the
   Pocket ID passkey and approve any consent screen. The first successful verification returns to Intruvia as **pending**:
   no viewer session or event access is granted.
2. Sign in with the local Intruvia administrator. Open **Administration → Users → External identities**, identify the
   pending account by its exact issuer and subject, choose **Manage access**, enable a manual override and grant
   **Viewer**, then save. Do not rely on email or display name to identify an account.
3. Sign out locally, choose **Sign in with Pocket ID** again, and verify that the viewer can open Intruvia. Starting
   OIDC sign-in revokes the existing Intruvia session; keep the local administrator password for recovery.

### Optional automatic group mapping

In Pocket ID, create an `intruvia-viewers` group and add a test user. Ensure the client allows that user and consent
includes the `groups` scope. Stop Intruvia, set `viewerGroups=intruvia-viewers` in `oidc.properties`, and restart it.
The next sign-in maps that exact, case-sensitive group to Viewer when the verified ID token contains it.

A manual override, including an empty override, takes precedence over group mappings; clear it under **Manage access**
to test mapping. A block always denies access. If needed, separately configure `adminGroups` or
`tokenOperatorGroups`; `Admin` includes Viewer but never implicitly grants TokenOperator. Only trusted IdP group
administrators should be able to change mapped memberships. Existing sessions can last until expiry; updated mappings
are evaluated at the next sign-in. Local blocks and role changes revoke sessions immediately.

## Troubleshooting and shutdown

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