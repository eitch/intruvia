# Intruvia advanced deployment and recovery

For a new Compose installation, start with the [deployment guide](DEPLOYMENT.md). This reference covers detailed
Compose operations, optional services, standalone deployment, backups, troubleshooting and recovery. For a system
overview, see the [architecture guide](ARCHITECTURE.md).

In the release bundle, this guide and `deployment/compose-initialization-recovery.md` are included. Links to the
source-only `ARCHITECTURE.md`, `architecture/` references, `INTRUVIA_SPECIFICATION.md`, and standalone examples under
`deployment/` require the project repository.

## Compose deployment

Set `INTRUVIA_VERSION` to the release version to deploy. Run these commands in the
directory where you want a new `intruvia/` folder; the archive includes the matching
Compose configuration and application image reference.

```bash
export INTRUVIA_VERSION=XXX
wget https://github.com/eitch/intruvia/releases/download/v$INTRUVIA_VERSION/intruvia-deployment-$INTRUVIA_VERSION.tar.gz
wget https://github.com/eitch/intruvia/releases/download/v$INTRUVIA_VERSION/intruvia-deployment-$INTRUVIA_VERSION.tar.gz.sha256
sha256sum -c "intruvia-deployment-$INTRUVIA_VERSION.tar.gz.sha256"

tar -xpzf intruvia-deployment-$INTRUVIA_VERSION.tar.gz --one-top-level=intruvia
chmod 0700 intruvia
cd intruvia

# Run only once for a fresh bundle; OpenSSL is included with Git for Windows and standard on macOS/Linux.
sed -i "s/POSTGRES_ADMIN_PASSWORD=/POSTGRES_ADMIN_PASSWORD=$(openssl rand -hex 16)/" .env
sed -i "s/INTRUVIA_DB_PASSWORD=/INTRUVIA_DB_PASSWORD=$(openssl rand -hex 16)/" .env
```

The two `sed` commands are for a fresh bundle whose database password fields are empty; do not rerun them or use them on
an existing deployment. Keep `.env` private.

Do not extract over existing data. See [backup and restore](#backup-and-restore) before replacing or migrating a
deployment.

Compose runs the application as a non-root numeric user. Set `INTRUVIA_UID` and `INTRUVIA_GID` in `.env` before starting
services; both default to `10001` and must be non-zero decimal IDs. PostgreSQL and proxy identities are unchanged.

For an initialized bundle, follow
the [offline ownership migration](deployment/compose-initialization-recovery.md#change-the-application-uid-and-gid)
before starting with a different identity. Startup never recursively changes existing files.

Set the existing `INTRUVIA_PUBLIC_ORIGIN=` line in `.env` to the exact origin, such as `https://intruvia.example.org`
(public service) or `http://localhost` (local use). Do not include credentials, a path, trailing slash, query, or
fragment.

For public HTTPS, point DNS at this host and allow inbound ports 80 and 443 for the bundled proxy. Never expose plain
HTTP to an untrusted network. Protect the terminal and `.env`; do not print resolved Compose configuration or grant
Docker
access to unauthorized users.

Then pull the image paired with this release and prepare the database:

```bash
vi .env
chmod 0600 .env
docker compose pull
docker compose up -d --wait db
```

Run the first start attached to the terminal. It initializes the empty runtime and database, prints the initial `admin`
password once, and exits successfully; save that password in a protected password manager before continuing.

Docker does not retain app stdout/stderr, so `docker compose logs` cannot recover the password. If this command fails or
its output is missed, use the [troubleshooting and recovery](#troubleshooting-and-recovery) instructions rather than
deleting runtime or database state.

```bash
docker compose run --rm --no-deps -T app
```

Start the full deployment:

```bash
docker compose up -d
```

Sign in at the configured origin with the saved administrator password. Only the proxy publishes ports 80 and 443; the
app and PostgreSQL stay on private Docker networks.

Use **Administration** to create viewer accounts, add machines and stable instance IDs, issue scoped ingestion tokens,
and rotate or revoke them. Each new token is displayed once.
See [troubleshooting and recovery](#troubleshooting-and-recovery)
before changing credentials on an initialized database.

### Connect a Fail2ban host

After the first administrator login, use **Administration** to create a machine for each reporting server and assign its
stable instance ID. Copy the displayed installation command to the Fail2ban host and run it in Bash from an interactive
shell or SSH session.

The short command downloads the credential-free launcher to a private temporary file over verified HTTPS and runs it
only after HTTP 200. The launcher prompts for the token without echoing it, downloads the authenticated installer, then
starts the guided setup with `sudo`.

The token is not added to shell history or passed in a command argument or URL. Run from a controlling terminal; the
host
needs Bash, curl, Python 3, sudo, and trusted HTTPS access to Intruvia.

The displayed command contains the configured origin. For reference, this is the same
command with an example origin (the UI command should be copied exactly):

```bash
(set +x; umask 077; t=$(mktemp) || exit 1; trap 'rm -f -- "$t"' EXIT; s=$(curl -qfsS --proto '=https' --max-time 60 -o "$t" -w '%{http_code}' 'https://intruvia.example.org/api/v1/fail2ban/setup.sh') && [ "$s" = 200 ] || { echo 'Launcher download failed; setup not run.' >&2; exit 1; }; bash "$t" 'https://intruvia.example.org')
```

The setup presents **WHAT WILL CHANGE**, **EXISTING CONFIGURATION**, **POSSIBLE SERVICE IMPACT**, and **CONFIRMATION**
sections. It creates a new SSH jail configuration in `/etc/fail2ban/jail.d`, enables `sshd`, and does not require the
jail
to be running already.

Review listed `jail.d` files because load order may override Intruvia's settings; the installer does not replace
unrelated
files. Press Enter to accept the defaults or type `n` to cancel.

If reload does not load Intruvia, only `sshd` may be restarted; this can temporarily remove and restore bans, and
restored
bans do not send Intruvia notifications.

The authenticated self-contained installer creates the root-only PAT file. It reads Fail2ban's effective SSH action
using
configuration precedence, supports `%(action_)s` and `%(action_mwl)s`, preserves that action (including firewall and
mail
behavior), and appends Intruvia last.

It leaves unrelated settings and files untouched, reuses identical managed files on rerun, and refuses
modified/conflicting Intruvia targets or unsupported custom actions. It validates and reloads Fail2ban, verifies the
`sshd` action list and, if reload leaves Intruvia absent, restarts only `sshd` and verifies again.

Failures give fixed, stage-specific guidance without exposing credentials. If setup does not complete, check the printed
diagnostic, then inspect `sudo fail2ban-client status sshd` and the Fail2ban service logs; existing jail files are not
changed automatically. Success prints commands to verify the jail and its actions.

For custom-action, dedicated-user or private-CA alternatives, see the
[Fail2ban integration guide](../integrations/fail2ban/README.md).
Notifications are best-effort and have no offline queue.

#### Test ingestion connectivity

After creating the machine in **Administration**, run this Bash example on a host with Python 3 and curl. Replace the
example origin with the exact configured public origin (no path prefix or trailing slash).

Paste the machine's one-time `tokenId:tokenValue` when prompted; it is read silently and passed to curl through its
config
input, not a command argument or shell history. Keep shell tracing disabled, and do not use `curl -k`: curl must verify
the server's TLS certificate.

```bash
(
  set +x
  INTRUVIA_ORIGIN=https://intruvia.example.org
  read -r -s -p 'Machine token (tokenId:tokenValue): ' INTRUVIA_TOKEN
  printf '\n'
  EVENT_ID=$(python3 -c 'import uuid; print(uuid.uuid4())')
  OCCURRED_AT=$(date -u +'%Y-%m-%dT%H:%M:%SZ')
  PAYLOAD=$(printf '{"schemaVersion":1,"eventId":"%s","occurredAt":"%s","action":"ban","ip":"203.0.113.42","jail":"intruvia-connectivity-test"}' "$EVENT_ID" "$OCCURRED_AT")
  printf 'header = "Authorization: Bearer %s"\n' "$INTRUVIA_TOKEN" |
    curl --config - --silent --show-error --fail-with-body \
      --header 'Content-Type: application/json' \
      --data-binary "$PAYLOAD" \
      --write-out '\nHTTP %{http_code}\n' \
      "$INTRUVIA_ORIGIN/api/v1/fail2ban/events"
)
```

A successful new event returns `201` and its event ID and sequence. Each run generates a new UUID, so it creates another
persistent event that may appear in the viewer.

The reserved `203.0.113.42` documentation address should not produce a real map location. Intruvia attributes the event
to
the machine ID mapped to the token, not to an identity in the request. Keep the host clock synchronized: timestamps more
than five minutes in the future or seven days old are rejected.

### Configure the MaxMind GeoIP database

Compose does not include a database. Obtain your own licensed GeoLite2 City or GeoIP2 City MMDB.

After first start, stop the app and place it at `state/runtime/geoip/GeoLite2-City.mmdb` on the host. Ensure the
directory and file are accessible to the configured app UID (`INTRUVIA_UID`, default `10001`); the app needs write
access
to the directory for staged updates.

In `state/runtime/config/StrolchConfiguration.xml`, set the `GeoIp` component's `databasePath` to its container path and
restart the app:

```xml
<databasePath>/var/lib/intruvia/runtime/geoip/GeoLite2-City.mmdb</databasePath>
```

Without a usable database, the app remains ready and accepts events, but GeoIP enrichment
is unavailable. For later updates, follow the [staged update procedure](architecture/geoip-database-updates.md);
never overwrite the active database in place.

### Persistent data

The bundle includes these persistent, bundle-relative directories before first start: `state/postgres`, `state/runtime`,
`state/app-logs`, `state/caddy-data` and `state/caddy-config`. Compose uses bind mounts only; it does not create Docker
named volumes. Keep the whole bundle directory on protected storage and include these paths in backups.

The one-shot `prepare-state` service sets `state/runtime`, `state/app-logs` and `secrets/` to the configured app UID/GID
(default `10001:10001`) and mode `0700` before PostgreSQL starts; it changes only those directory roots, not their
contents. Existing files therefore keep their owners and modes unless an administrator deliberately migrates them
offline.

PostgreSQL prepares its own data directory. Do not move or delete the bundle while services use it.

### Operate the Compose deployment

#### Change the public origin

Changing `.env` alone does **not** update the persistent viewer origin. Keep ingress
paused until the new origin is verified.

1. Stop the app and confirm no app or offline privilege writer is running:

   ```bash
   docker compose stop app
   ```

2. While the app is stopped, set the same exact HTTP or HTTPS origin (no credentials,
   path, trailing slash, query or fragment) in both files. Use HTTPS for exposed services;
   HTTP remains suitable for certificate-free local access only:

   ```properties
   # /var/lib/intruvia/runtime/config/viewer.properties
   origin=https://intruvia.example.org

   # .env
   INTRUVIA_PUBLIC_ORIGIN=https://intruvia.example.org
   ```

   Preserve runtime file ownership for the configured app UID/GID, mode `0600`, private
   directory modes, and `.env` mode `0600`.

3. Coordinate DNS, certificates, and proxy configuration. The browser Origin and the
   configured value must match exactly, including any port.
4. Recreate services and verify HTTPS, viewer login, and WSS before reopening ingress:

   ```bash
   docker compose up -d
   ```

This does not rotate existing users or credentials.

#### Manage viewer users, machines, and tokens

For fresh installations, use **Administration** in the browser. The **Users** tab lists accounts; expand **Create user**
or
a user's **Manage user** action to make changes. Create viewer accounts, set or reset their passwords, enable or disable
accounts, and remove accounts that are no longer needed.

Add each machine with a stable, human-readable machine ID; by default, it becomes both the unique Strolch username and
the
instance ID, while the token name uses the first 64 characters. Optional advanced overrides let you change those values
independently. Keep the machine ID and instance mapping stable: instance IDs attribute events and participate in retry
deduplication.

The application creates an ingestion-only Strolch user and issues a token limited to `event:ingest`. The mapping is
saved immediately, so no runtime file edit or restart is required. The **Machines** tab lists reporting hosts and
provides **Add machine**, **Install Fail2ban**, and **Rotate token** actions.

The installation command is available later from the machine's list entry over HTTPS; it never contains a token. If the
original token is unavailable, create and copy a new one.

Tokens can be valid for 1–3650 days. Enter `0` for practical non-expiry: Strolch requires an expiry, so Intruvia stores
the finite sentinel `9999-12-31 23:59:59 UTC`, not a truly infinite lifetime.

Long-lived tokens increase exposure if a host is compromised and remain revocable; securely transfer each newly
displayed
token, and revoke old tokens after a replacement is installed. Rotation creates an additional token; it does not revoke
the old one automatically. Plaintext PAT values are shown only once and are never included in the machine list.

The browser administration endpoints require the initial administrator session and
the same exact-origin/CSRF checks as other session-changing requests. Viewer-only
accounts cannot manage users, machines, or tokens. The `admin` account created on a
fresh install also has viewer access, so it can immediately sign in to the map.

When [OpenID Connect sign-in](#optional-openid-connect-sign-in) is enabled, the **Users** tab additionally lists
verified **External identities** for approval, manual role overrides and blocking.

#### Backup and restore

##### Create a coordinated backup

1. Pause producer ingress, stop the app gracefully, and verify it has exited. Stop all
   other database and privilege-file writers.
2. Set `umask 077` and use a private, encrypted backup location.
3. Back up the whole application database and matching runtime, not selected tables.
   This example omits object ownership and ACLs; PostgreSQL cluster roles/settings are
   also excluded. Separately back up site-specific roles, grants, ownership, and
   database settings. If the app role cannot read every object, use a privileged backup
   role and verify the restore.

```bash
umask 077
docker compose exec -T db sh -c 'export PGPASSWORD="$INTRUVIA_DB_PASSWORD"; \
  exec pg_dump -h 127.0.0.1 -U "$INTRUVIA_DB_USERNAME" -d "$POSTGRES_DB" \
  --format=custom --no-owner --no-acl' > /protected/backup/database.dump
docker compose run --rm --no-deps -T --entrypoint tar app \
  -C /var/lib/intruvia -czf - runtime > /protected/backup/runtime.tar.gz
sha256sum /protected/backup/database.dump /protected/backup/runtime.tar.gz > /protected/backup/SHA256SUMS
```

Check every exit status. Keep `.env`, proxy settings/state, and bundle/image identity separately in the encrypted backup
set. Record time, release/JAR hashes, and `snapshot cursor/minAfter`.

Protect IP history, password/PAT hashes, and privilege secrets. When session persistence is enabled,
`runtime/config/sessions.xml` contains live session tokens; protect it like the other privilege files and include it in
the
encrypted, access-restricted backup.

Back up or reprovision licensed MMDB files. Restart the app and reopen ingress only after readiness.

##### Restore into a fresh project

Restore into a **fresh, isolated** Compose project with empty `state/postgres` and `state/runtime` directories, matching
release/bundle, and protected `.env`. Keep the old installation and all writers stopped.

Verify checksums, then start only the new `db`:

```bash
docker compose up -d db
```

Wait for the database health check. Confirm the new `state/runtime` directory is empty and owned by the configured app
UID/GID.

Restore the whole dump as the application role into its empty database, then extract the matching runtime. Run each
command separately; stop if one fails:

```bash
docker compose exec -T db sh -c 'export PGPASSWORD="$INTRUVIA_DB_PASSWORD"; \
  exec pg_restore -h 127.0.0.1 -U "$INTRUVIA_DB_USERNAME" -d "$POSTGRES_DB" \
  --exit-on-error --single-transaction --no-owner --no-acl' < /protected/backup/database.dump
docker compose run --rm --no-deps -T --entrypoint tar app \
  -C /var/lib/intruvia/runtime --strip-components=1 --no-same-owner -xzf - < /protected/backup/runtime.tar.gz
```

Check both exit statuses. Preserve private modes and initialization markers; never merge with an existing runtime or
database. Restore proxy/configuration state as needed and match database credentials and public origin to the runtime.

Then start one app and verify readiness, login, snapshot IDs/cursors, and identical-retry behavior. Reconcile
revocations
before reopening ingress.

An older backup may lose acknowledged events/receipts, resurrect revoked PATs, and reuse sequence numbers. Rotate
potentially resurrected credentials and require viewers to reload and sign in; even a cursor at or below the restored
head
may represent a different history.

Backups cannot recover later events, and Fail2ban has no persistent notification queue.

#### Rotate database and application credentials

Bootstrap values apply only to a new PostgreSQL data directory; editing `.env` does **not** rotate existing roles.
During backed-up maintenance:

1. Change each role password through protected PostgreSQL administration; `psql`
   prompts for the new value:

   ```text
   \password ADMIN_ROLE
   \password APPLICATION_ROLE
   ```

2. Update the matching `.env` values with distinct passwords within the initialization
   constraints.
3. Recreate services and verify both credentials and readiness:

   ```bash
   docker compose up -d
   ```

Manage viewer passwords, users, machines, and PATs through the browser administration
panel or a protected offline Strolch procedure, not bootstrap environment values.

#### Optional GeoIP and Fail2ban

For optional GeoIP, provide a licensed MMDB through a protected readable mount and configure the runtime; use the staged
update procedure in the source/Java distribution. Without one, GeoIP remains degraded but ingestion is ready.

Install the bundled `integrations/fail2ban/` helper on each reporting host as an additive action; preserve the existing
firewall action. Delivery is best effort (three attempts within 15 seconds, no persistent queue). Review the packaged
integration guide before use.

## Optional OpenID Connect sign-in

Intruvia supports one provider using the authorization-code flow with PKCE. Local password login remains available
for recovery. Machine PATs and firewall-feed tokens are unaffected. Without a mapping or manual grant, a verified
identity stays pending and receives no session.

Strolch's optional `strolch-oidc-web` module provides the shared JAX-RS initiation and callback endpoints over the
`strolch-oidc` protocol verifier. Intruvia supplies its own identity-linking and role/session policy through the module's
application hook; other applications can reuse the browser flow without copying Intruvia's AGPL-licensed code.

For administrators connecting an existing Pocket ID instance, see the
[Pocket ID integration runbook](https://github.com/eitch/intruvia/blob/main/docs/pocket-id/README.md). The runbook is
maintained in the source repository and is not included in the release bundle. Its separate
[local development walkthrough](https://github.com/eitch/intruvia/blob/main/docs/pocket-id/README.md#local-development-walkthrough)
is loopback-only and is not for production.

### Configure the provider

- Register a confidential client or a public PKCE client. Set the exact redirect URI to the origin in
  `viewer.properties` plus `/api/v1/strolch/oidc/callback`, for example
  `https://intruvia.example.org/api/v1/strolch/oidc/callback`. The shared Strolch OIDC endpoints use this framework
  prefix so they remain separate from application APIs.
- Use HTTPS for the viewer, issuer, discovery, authorization, token and JWKS endpoints. Development HTTP requires
  `allowHttpLoopback=true` and a loopback address or `localhost` for each HTTP endpoint.
- Choose `RS256`, `PS256`, `ES256` or `EdDSA` for ID tokens. Other algorithms, including ML-DSA, are rejected.
  The JWKS may contain additional key types.
- For automatic access, include groups as a JSON string array in the **signed ID token**. Intruvia discards access
  and refresh tokens and never calls UserInfo. Only map groups managed by trusted administrators.

**Pocket ID 3.1.0** — Keep PKCE enabled and request `groups` as shown below to receive group names.
**Keycloak 26.4** — Add a Group Membership mapper with *Add to ID token* enabled. Disable *Full group path*
to match names such as `intruvia-viewers` without a leading slash.

### Enable OIDC while stopped

1. Stop the app and all offline privilege writers. Take a [coordinated backup](#backup-and-restore) before
   enabling the external-identity store. New installations use `PerElementXmlPersistenceHandler`; existing
   installations that still use `XmlPersistenceHandler` must switch deliberately while stopped. On the first
   per-element startup, monolithic files are copied to `config/monolithic-backups/migration-*/` with a SHA-256 manifest.
   The migration journal is `config/.per-element-migration.properties`; original files are removed only after the new
   model has loaded successfully and only when they still match the archive.
2. In `config/PrivilegeConfig.xml`, update the persistence handler and enable external identities.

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

   Use a local filesystem with one writer. Keep `PrivilegeUsers.xml.external-identities.lock` and
   `.per-element.strolch-store.lock` in place. The automatic archive allows restoration to the pre-migration point,
   not recovery of changes made after migration; retain a separate current backup before reverting. If conversion fails
   or source identifiers collide after filename sanitization, startup stops without deleting the sources; resolve the
   conflict before retrying. If an authorization write or sync fails, stop and reconcile the stored access state before
   restarting, because the failed change may not have been committed.
3. Add one top-level `<Oidc>` element to the existing `config/PrivilegeConfig.xml`; do not replace the rest of the
   privilege configuration. OIDC is disabled when the element is absent. Existing installations must migrate every
   setting from `config/oidc.properties` into this element and remove the old file while stopped; startup rejects a
   leftover properties file rather than silently ignoring it. The privilege configuration file must remain owned by
   the app user and protected with mode `0600`, because it now contains the client secret. The commented example in
   `PrivilegeConfig.xml.example` shows the supported element. Set `clientId` to the UUID generated by Pocket ID; the
   client name `Intruvia` is not the ID.

   Place this directly inside `<Privilege>` (for example, before `<Container>`):

   ```xml
   <Oidc issuer="https://id.example.org"
       clientId="PASTE_CLIENT_ID"
       clientSecret="CHANGE-ME"
       displayName="Pocket ID"
       scopes="openid profile groups"
       groupsClaim="groups"
       viewerGroups="intruvia-viewers,intruvia-support"
       adminGroups="intruvia-admins"
       tokenOperatorGroups="" />
   ```

   Omit the `clientSecret` attribute for a public client. Use just the provider name for `displayName`. Scopes are
   space-separated and unique (32 maximum, 256 characters each). Intruvia always includes `openid`, the default scope.
   Group lists are comma-separated, case-sensitive and empty by default. Omit all three lists for manual approval.
   XML-special characters in attribute values must be escaped (for example, `&` becomes `&amp;`).
4. Restart and verify readiness, local administrator login and **Sign in with Pocket ID**. Invalid local settings
   fail startup. Provider discovery runs on the first sign-in attempt.

The web module keeps short-lived, single-use browser transactions in memory in the registered resource instance. This
is a single-process boundary: do not run multiple application nodes or rely on load-balancer stickiness for failover.
Strolch diagnostics and audit records omit callback query values and redact cookie and credential headers, but ingress
and reverse-proxy access logs are outside that control; configure them not to record OIDC callback queries or credentials.

### Manage access

Under **Administration → Users → External identities**, verify the exact issuer and subject before selecting
**Manage access**. Names and emails never link accounts. A block denies access. Otherwise a manual override,
including an empty role set, takes precedence over group mappings. Clear the override to use the latest mappings.
If a save conflicts, refresh the list and review the changes before retrying. Updates are logged as
`oidc_admin_access_changed`.

| Group setting | Granted roles |
| --- | --- |
| `viewerGroups` | Viewer |
| `adminGroups` | Admin and Viewer |
| `tokenOperatorGroups` | TokenOperator only when a viewer or admin group also matches |

Local access changes revoke live and persisted sessions immediately. WebSockets close on revalidation.
Provider group changes apply at the next sign-in and revoke older sessions if effective roles change.
Until then, sessions can last until normal expiry. Block the identity locally for immediate removal.

### Sign-in and recovery

- **Upgrade the callback URI:** update the provider's registered redirect URI from
  `<origin>/api/v1/oidc/callback` to `<origin>/api/v1/strolch/oidc/callback` before enabling this build. The old shared
  login and callback routes are no longer available; any in-flight sign-in must be started again.
- Starting sign-in revokes the current browser session even if cancelled. Complete the latest attempt when using
  multiple tabs. Signing out of Intruvia leaves the provider session active.
- **Discovery fails (HTTP 503)** — Check `oidc_discovery_failed reason=... diagnostic=...`; both fields are fixed safe
  codes, and exception messages are not logged. The configured issuer must exactly match the discovery document's
  `issuer` value.
  The discovery, authorization, token and JWKS endpoints must be reachable from the Intruvia host, and their TLS
  certificates trusted by the JVM. Internal token or JWKS URLs advertised through Pocket ID's `INTERNAL_APP_URL` or
  Keycloak's back-channel hostname must also meet those requirements. Plain HTTP on a non-loopback hostname is rejected
  before code exchange. Use reachable trusted HTTPS endpoints. Intruvia retries discovery after 30 seconds; local login
  remains available.

  | Discovery reason | Check |
  | --- | --- |
  | `issuer_mismatch` | The configured issuer must exactly match discovery metadata. |
  | `authorization_endpoint_https_required`, `token_endpoint_https_required`, `jwks_endpoint_https_required` | The advertised endpoint must use HTTPS; development HTTP is allowed only for explicitly enabled loopback. |
  | `authorization_code_unsupported`, `pkce_s256_unsupported` | The provider must advertise authorization-code flow and PKCE S256. |
  | `client_auth_method_unsupported` | The provider must support the configured confidential or public client authentication method. |
  | `signing_algorithm_unsupported` | Enable an ID-token signing algorithm allowed by Intruvia. |
  | `metadata_http_status` | Check the logged `discovery_http_status` and the provider or reverse-proxy access policy; the response may come from an intermediary. |
  | `metadata_too_large`, `metadata_interrupted`, `metadata_request_failed`, `metadata_invalid` | Check provider availability, discovery response size and format, connectivity, TLS trust and timeouts. |
  | `unknown` | An unclassified failure; inspect provider and host health without sharing credentials or response contents. |

  `discovery_http_status` is the upstream discovery response status, not the browser response status. Intruvia continues to
  return a generic HTTP 503 for unavailable sign-in; it never logs the upstream response body or headers. The sign-in
  error advises users to contact an administrator.

  For `metadata_request_failed`, `diagnostic` describes the JVM-side cause without logging exception text:
  `dns_failure` indicates hostname resolution, `tls_certificate_failure` or `tls_failure` indicates TLS setup,
  `connect_timeout` or `request_timeout` indicates a network/provider timeout, `connection_failed` indicates a refused
  or unreachable connection, and `io_failure` is another transport error. `unknown` means the cause was not
  classified.
  Check DNS, routing, provider health and the JVM trust store from the app container; a successful host-side `curl` does
  not prove the container JVM can reach or trust the same endpoint.

- **Upgrade to Strolch 2.9** — Older persisted sessions lack stable user IDs and authorization versions.
  All users sign in again once, even with OIDC disabled.
- **Disable sign-in** — Block identities whose existing sessions must end, stop the app, remove the `<Oidc>` element
  from `config/PrivilegeConfig.xml` and restart. Keep `externalIdentitiesEnabled=true`. This preserves the store.

### Revert a privilege-store migration

Stop Intruvia and every writer before restoring an archive. Use the `manifest.properties` in the matching
`config/monolithic-backups/migration-*` directory to copy each preserved `Privilege*.xml` file back to its recorded
source path, then restore the previous `<PersistenceHandler>` configuration. The archive is a point-in-time copy from
before conversion: it does not contain local user, PAT, role or session changes made afterwards. Restoring it discards
those later changes; preserve a separate backup and reconcile them first. Keep the migration archive until the new store
has been backed up and verified. An archive containing OIDC identities requires a Strolch version that supports them;
restoring it does not make an older incompatible version safe.

## Optional HTTP alerting

Configure alert delivery in the authenticated administration UI under **Alerts**.
No backend configuration file, privilege-file edit, manual restart, or separate
service is required. Alerting is disabled by default; enable per-event push, recurring summaries, or both, and save to
apply changes immediately.

Settings are persisted in protected runtime storage automatically; administrators should not edit the generated
`config/alerts.properties` file.

The Alerts page shows every configured destination in one table. Add a destination, edit or delete an existing row, and
configure event pushes and summaries separately for each endpoint.

Use **Test notification** while adding or editing to send a sample message with the current form values; testing neither
saves the form nor changes a delivery cursor. Validation, endpoint rejection and runtime-storage failures are shown in
the administration page with corrective guidance. A failed save keeps the entered values in the form and does not
replace the active settings.

For Gotify, use its [`POST /message` API](https://gotify.net/api-docs), the application-token header (`X-Gotify-Key`),
and the `/message` endpoint rather than putting a token in the URL. Use HTTPS unless the destination is on a trusted
local
network.

The generic HTTP(S) endpoint may omit authentication or use a custom header name and value. The credential field is
write-only: leaving it blank keeps the stored credential when its header name is unchanged; use the explicit clear
control to remove it. Saved settings and API responses never reveal the stored credential.

Push and summary modes are independent and both default to disabled. When enabled, event pushes include the event
sequence, action/category, source, subject IP, Fail2ban jail or CrowdSec scenario, and occurrence time.

Summaries count events since activation or the last successful summary; the interval is rolling (1–720 hours, default
24), not a calendar-time schedule. Priorities are 0–10 (default 5). Polling is every 1–300 seconds (default 5).

The worker reads only committed ordered event pages through the internal locked event-read path. First activation starts
at the current event head, so old retained events are not sent. Enabling after a disabled period likewise starts at the
then-current head; events observed while disabled are not delivered later.

Its cursor and summary checkpoint are atomically persisted in the protected runtime file `data/alerts.state`; preserve
it
with the matching database backup. If retention removes events before the cursor, or a restored database has a lower
head
than the saved cursor, the worker warns and resynchronizes to the current head; alerts for skipped events cannot be
recovered.

Each destination has its own cursor and summary checkpoint. Existing single-endpoint
installations keep using `data/alerts.state`; additional UI-managed destinations use
separate generated `data/alerts-<id>.state` files. Preserve all of these state files
with the matching database backup.

HTTP requests have bounded connect/request timeouts and redirects are not followed. An unsuccessful event push is best
effort: the event cursor advances and that push is not retried. Failed summaries retain their count and are retried on
later polls.

A crash after a successful send but before its checkpoint is saved can duplicate a push or summary; delivery is neither
exactly-once nor a persistent offline queue. Failures never block ingestion.

Logs omit destination URLs, credentials, response bodies and event details.

## Standalone deployment (advanced)

Use this path to run one Intruvia process with PostgreSQL and a same-host TLS reverse proxy, without Compose. Run it as
a
dedicated unprivileged `intruvia` account.

Paths and `intruvia.example.org` are examples; secrets below are placeholders, never usable credentials. For the
standard
first-start path, use [Compose deployment](#compose-deployment).

### Prepare the distribution and database

Install and configure these host prerequisites using your OS procedures:

- Java 25; PostgreSQL 18 server/client tools; nginx with TLS support.
- Python 3 and Fail2ban on reporting hosts; Maven only on the build machine.
- A certificate for the real DNS name; keep its private key readable only by nginx.
- A private PostgreSQL connection using a dedicated role/database; use TLS with server
  verification for a remote database.

Create the service account and install host services using your OS procedures; this
guide does not install them. The browser needs no Node build or internet map provider.
Build the application distribution from the project root with JDK 25+ and Maven 3.10+:

```bash
mvn -B clean package
```

Copy the complete `intruvia-app/target/intruvia/` directory to the host; keep its JAR,
`lib/`, runtime template, integrations and documentation together. On the host, create
the service account and install the distribution into a protected application directory.
Use an authenticated transfer and verify the transferred files before starting services.

For a new standalone deployment, prepare the build output and runtime template:

```bash
sudo install -d -o root -g root -m 0755 /opt/intruvia
sudo cp -a intruvia-app/target/intruvia/. /opt/intruvia/
sudo install -d -o intruvia -g intruvia -m 0700 /var/lib/intruvia/runtime
sudo cp -a /opt/intruvia/runtime/. /var/lib/intruvia/runtime/
sudo chown -R intruvia:intruvia /var/lib/intruvia
```

Keep `/var/lib/intruvia` owned by the service account with mode `0700`; release files
can be read-only.

As a PostgreSQL administrator, create a LOGIN role without superuser, CREATEDB, or
CREATEROLE; set its password interactively. Create the database owned by that role.
Restrict `pg_hba.conf` to the service host and role/database; do not grant PUBLIC access
to a sensitive database.

```text
CREATE ROLE intruvia LOGIN;
\password intruvia
CREATE DATABASE intruvia OWNER intruvia;
```

Create `/etc/intruvia/database.env` as root-owned mode `0600`, then edit it:

```bash
sudo install -d -o root -g root -m 0755 /etc/intruvia
sudo install -o root -g root -m 0600 /dev/null /etc/intruvia/database.env
vi /etc/intruvia/database.env
```

```text
DB_URL=jdbc:postgresql://127.0.0.1:5432/intruvia
DB_USERNAME=intruvia
DB_PASSWORD=REPLACE_WITH_DATABASE_SECRET
DB_POOL_maximumPoolSize=10
DB_POOL_connectionTimeout=30000
DB_POOL_validationTimeout=5000
```

Keep real secrets out of shell history and process arguments. Environment variables are visible to the service
owner/root;
protect that account.

For a remote database, use JDBC `sslmode=verify-full` and a configured trusted root certificate. The XML pool values are
ignored when `db.useEnv=true`; the environment names above are case sensitive. See [all settings and
bounds](architecture/runtime-configuration.md).

### Provision the external runtime while stopped

Use `umask 077`. Copy `PrivilegeConfig.xml.example`, `PrivilegeRoles.xml.example` and `PrivilegeUsers.xml.example` in
`runtime/config` to their `.xml` names. Retain third-party notices.

Replace the two `CHANGE-ME` values with independent random secrets (for example, generate them with
`openssl rand -hex 32`)
using a protected editor. Preserve these values across upgrades/restores.

Keep configuration files at mode `0600` and directories at mode `0700`. Escape XML values when editing.

In `PrivilegeConfig.xml`, set `<Parameter name="persistSessions" value="true"/>` inside the container's `<Parameters>`
element to retain viewer sessions across restarts; set it to `false` if this is not desired. Existing runtimes are not
updated automatically when installing a new release, so apply this change manually while Intruvia is stopped.

Add these roles inside `PrivilegeRoles.xml`'s existing `<Roles>` element:

```xml
<Role name="Producer">
  <Privilege name="event:ingest" policy="DefaultPrivilege"><Allow>event:ingest</Allow></Privilege>
</Role>
<Role name="FirewallFeed">
  <Privilege name="firewall-feed:read" policy="DefaultPrivilege"><Allow>firewall-feed:read</Allow></Privilege>
</Role>
<Role name="TokenOperator">
  <Privilege name="PrivilegePersonalAccessToken" policy="DefaultPrivilege"><AllAllowed>true</AllAllowed></Privilege>
  <Privilege name="PrivilegePersonalAccessTokenUser" policy="UserAccessPrivilege"><AllAllowed>true</AllAllowed></Privilege>
  <Privilege name="PrivilegeAction" policy="DefaultPrivilege"><Allow>Persist</Allow></Privilege>
</Role>
```

Keep the supplied SYSTEM agent and its roles. Add ENABLED users with unique userId and username: `viewer` with `Viewer`,
optionally `Operator` for diagnostics; `producer-a` with `Producer`; and `token-admin` with `TokenOperator`.

Do not assign viewer, agent or operator roles to producers. The token operator is an offline credential administrator,
never a browser user or PAT owner for ingestion.

#### Firewall feed role on upgraded installations

The runtime creates its dedicated `intruvia-firewall-feed` identity the first time an administrator issues a feed token.
At startup, Intruvia adds the missing feed-only `FirewallFeed` role to the configured `PrivilegeRoles.xml` or the
per-element `model/roles/FirewallFeed.xml` without changing other roles. If a role with that name already exists but grants anything other than
`firewall-feed:read`, startup fails with a safe diagnostic; reconcile that role manually rather than broadening its
privileges. Other runtime privilege changes are not automatically merged, and the application never copies templates
over an initialized runtime.

Do not grant this role to viewer, producer, or administrator accounts; the application assigns it only to its dedicated
feed identity.

The included source-mode Java [PrivilegeTool](deployment/PrivilegeTool.java) uses the configured Strolch encryption and
management APIs. It requires no compilation or additional libraries beyond the distribution.

**Stop Intruvia before running it**: a second XML privilege handler must never write concurrently with a live one. Run
from the distribution root as the runtime owner. Create temporary password files using a protected editor (one password,
no trailing whitespace), mode `0600`:

```bash
java --class-path 'lib/*' docs/deployment/PrivilegeTool.java \
  /var/lib/intruvia/runtime/config hash /protected/new-password /protected/password-hash
```

Put the generated hash in the user's password attribute; it is sensitive too:

```xml
<User userId="viewer-1" username="viewer" password="REPLACE_WITH_GENERATED_HASH">
  <Firstname>Local</Firstname><Lastname>Viewer</Lastname><Locale>en-GB</Locale>
  <State>ENABLED</State><Roles><Role>Viewer</Role></Roles>
</User>
```

Repeat hashing with distinct strong passwords for the technical user and token operator, adjusting ID/name/role. Remove
temporary plaintext password/hash files after provisioning.

The tool writes outputs with `CREATE_NEW` and mode `0600`; it never prints passwords or PATs. Protect its whole working
directory. A failed issuance may have persisted a token before output failed; inspect/revoke the orphan through
authorized
Strolch tooling before retrying.

Never erase privilege files to recover from such a failure.

Copy `viewer.properties.example` to `viewer.properties` and set exactly `origin=https://intruvia.example.org` (no
slash).
Add mode-`0600` `config/machine-identities.conf`:

```text
producer-a=server-a
```

The stable instance ID is mapped from the authenticated username, never a caller field or token label. Do not duplicate
names/IDs; changes require a restart.

Rotation keeps the same owner and mapping. A missing origin or mapping disables that access.

Issue a PAT while stopped, with explicit UTC validity dates appropriate to your
policy (the dates here are syntax examples, replace before running):

```bash
java --class-path 'lib/*' docs/deployment/PrivilegeTool.java \
  /var/lib/intruvia/runtime/config issue token-admin /protected/operator-password \
  producer-a initial REPLACE_WITH_START_UTC REPLACE_WITH_EXPIRY_UTC /protected/producer.pat
```

The tool always requests only `event:ingest`, persists `PrivilegeTokens.xml` and writes the one-time
`tokenId:tokenValue`
secret to the new protected file. Back up all privilege files together.

Install the file on its reporting host using an authenticated secure channel with no console output; root owns it, mode
`0600`. Neither the technical-user password nor operator password belongs on that host.

For rotation, stop Intruvia, issue a second PAT for the same owner to a different
output path, restart, replace the producer file atomically, and verify delivery.
Then stop, revoke the OLD token ID (the portion before `:`; do not pass the secret),
and restart:

```bash
java --class-path 'lib/*' docs/deployment/PrivilegeTool.java \
  /var/lib/intruvia/runtime/config revoke token-admin /protected/operator-password OLD_TOKEN_ID
```

This offline recipe entails maintenance downtime. Supported Strolch management APIs on the same running handler can
instead rotate/revoke without downtime; Intruvia exposes no public management endpoint.

Revocation/expiry is checked on every request, including cached PATs. An already accepted request may finish.

Disabling a user blocks all its PATs; privilege scope changes require reissue. Expired/revoked secrets cannot be
recovered; issue replacements.

### First start and TLS/WSS

On the dedicated empty database, set only `allowSchemaCreation` to `true` in
`runtime/config/StrolchConfiguration.xml`. Keep schema drop, data initialization, and
schema migration disabled:

```xml
<allowSchemaCreation>true</allowSchemaCreation>
<allowSchemaMigration>false</allowSchemaMigration>
<allowSchemaDrop>false</allowSchemaDrop>
<allowDataInitOnSchemaCreate>false</allowDataInitOnSchemaCreate>
```

Start as the service user and verify readiness. Then stop cleanly, set
`allowSchemaCreation` back to `false`, start again, and verify readiness:

```bash
sudo systemctl start intruvia
curl --fail http://127.0.0.1:8080/health/ready
sudo systemctl stop intruvia
# Set allowSchemaCreation to false in StrolchConfiguration.xml before starting again.
sudo systemctl start intruvia
curl --fail http://127.0.0.1:8080/health/ready
```

Strolch creates its schema and Intruvia initializes the initial event-stream state; no
manual model import is needed.

Before enabling the [systemd example](deployment/intruvia.service.example):

- Adjust Java, application, and runtime paths; it sets the umask, restart policy, and
  120-second shutdown budget.
- Configure bounded journal retention. SLF4J/Logback writes INFO and higher to stdout and the configured
  `intruvia.log.dir` (`/var/lib/intruvia/logs/intruvia.log` in the systemd example); it rotates at 10 MB, five days, or
  50 MB total. Docker uses `/var/log/intruvia/intruvia.log`. Restrict access to both destinations, do not enable SQL or
  request logging, and never log Authorization headers or feed PATs. Feed requests authenticate with a Bearer header,
  not a URL token. The shipped formatter replaces whitespace-delimited `jdbc:postgresql:` URL tokens in current
  messages and exception traces with `[REDACTED JDBC URL]`; it does not sanitize arbitrary secrets in other log text or
  rewrite existing or archived logs. Appender filters suppress only successful transaction/service timing summaries
  from Strolch's `AbstractTransaction` and `StrolchComponent` loggers; SAX parser INFO output and other messages remain
  visible. Deploy the updated application and restart Intruvia to apply this behavior.

After the first-start checks pass, enable the unit:

```bash
sudo systemctl enable intruvia
```

Adapt [nginx.conf.example](deployment/nginx.conf.example) for the hostname, TLS files, and loopback app port. Jetty
binds
`127.0.0.1`, so nginx must share its host/network namespace.

Permit inbound 443 only; keep 8080 and PostgreSQL private. Serve `/` and `/api/v1` on the configured origin (no URL
prefix).

The proxy preserves Origin/Cookie/Authorization, forwards WSS upgrade headers, disables buffering, and allows 75-second
heartbeat traffic. Review [nginx WebSocket proxying](https://nginx.org/en/docs/http/websocket.html).

Health is loopback-only. Proxy 413/429/502 responses may differ from the app's JSON contract; proxy limits supplement,
not replace, app rate limits. Review local logging overrides: the example suppresses access logs and limits error logs
to avoid secrets. Never record Authorization headers. The previous query-token format is rejected; rotate any token used
in a URL if it may have appeared in access logs.

Test and reload nginx:

```bash
sudo nginx -t -c /absolute/config
sudo systemctl reload nginx
```

Verify the deployment:

1. Sign in at the HTTPS origin. Confirm the Secure/HttpOnly/SameSite=Strict cookie
   uses path `/api/v1`; check WSS returns a 101 upgrade and `hello` frame.
2. With a protected client that reads the PAT file, POST one event (201), then repeat
   the identical body (200 duplicate, same ID/sequence). Never put Authorization in
   a shell command.
3. Confirm the browser contains no machine tokens and stores no session credentials
   in `localStorage`.

### GeoIP, Fail2ban and retention

Obtain your own licensed MaxMind City MMDB externally. Empty/missing databasePath keeps readiness UP but stores
UNAVAILABLE geography. Configure an absolute readable path in the GeoIp component.

Follow the [staged update procedure](architecture/geoip-database-updates.md). Keep external `geoipupdate` credentials
protected, and publish a complete file by atomic rename to `<databasePath>.staged` on the same filesystem. The component
validates and replaces it; failed updates retain the working reader.

Never overwrite the active file in place. Diagnostics report load/build age and a 14-day stale flag.

Historical enrichment does not change. GeoIP is approximate network location.

Follow [Fail2ban installation](../integrations/fail2ban/README.md) to install the packaged Python helper/action and
append
it LAST alongside each jail's existing firewall action. Only new `actionban` callbacks notify; never replace the ban
action.

Use the real HTTPS URL and the private PAT file. Test in an isolated jail first. **Best effort only: three attempts
within 15 seconds, no persistent offline queue; events can be lost during outages or this guide's maintenance windows.**

Failures do not fail the normal firewall action. Monitor the concise local failure log.

Events default to 30 days/100,000 records, receipts at least 30 days/1,000,000. Retention prunes an oldest prefix and
advances `minAfter`; full unexpired receipt storage rejects new events with 429/Retry-After instead of evicting
receipts.
See [retention settings](architecture/event-retention.md); do not delete rows manually.

Readiness validates DB connectivity and may temporarily fail under pool saturation. Operator diagnostics require
Viewer+Operator; counters reset on restart.

### Consistent backup and restore

Use PostgreSQL 18 client tools, an owner-only `.pgpass`/`PGPASSFILE` for credentials, and ordinary
`PGHOST`/`PGPORT`/`PGUSER`/`PGDATABASE` environment settings. Backups contain protected IP/history and password/PAT
hashes.

Encrypt backups at rest, restrict access, keep off-host copies, and routinely restore to an isolated database. Preserve
the exact release tree and checksum manifest as part of the backup set.

1. Pause producer notification traffic at the proxy, stop Intruvia gracefully and
   verify process exit. Never start another process on the same realm. If shutdown
   fails, resolve in-flight work before backup; do not copy a live XML privilege set.
2. With umask 077, capture the **whole database**, not selected tables/resources:

   ```bash
   umask 077
   pg_dump --format=custom --no-owner --no-acl --file=/protected/backup/database.dump
   tar -C /var/lib/intruvia -czf /protected/backup/runtime.tar.gz runtime
   sha256sum /protected/backup/database.dump /protected/backup/runtime.tar.gz \
     > /protected/backup/SHA256SUMS
   ```

   Preserve protected DB/service/proxy settings, TLS key/certificate and the release
   separately in the encrypted backup set. runtime.tar.gz includes users/roles,
   PrivilegeConfig.xml, PrivilegeTokens.xml, mappings, configuration, templates/migrations
   and any staged updates. An external MMDB must be backed up
   separately subject to its license or reprovisioned. Never commit these backups.
3. Record UTC time, release/JDK/Strolch binary hashes and the last observed
   snapshot cursor/minAfter with the backup. Restart, verify ready and unpause.
   PostgreSQL [pg_dump](https://www.postgresql.org/docs/18/app-pgdump.html) provides
   a consistent database export; stopping also coordinates the external XML files.
4. Restore with ingress paused and Intruvia stopped. Verify checksums. Create a NEW
   empty database owned by the application role; recreate that role/password via
   protected administration because pg_dump does not include cluster roles. Restore:

   ```bash
   pg_restore --exit-on-error --single-transaction --no-owner --no-acl \
     --dbname=intruvia_restored /protected/backup/database.dump
   ```

   Use [pg_restore](https://www.postgresql.org/docs/18/app-pgrestore.html), inspect its
   exit status, and keep a failed restore isolated. Extract the runtime archive into
   a new protected directory, preserve owner/modes, restore the matching release and
   runtime configuration, and point DB_URL at the new database. Keep all schema flags
   false; restoring does not require schema creation/drop/migration. Do not merge
   live and restored event tables or restore only events without receipts/state.
5. Start one application process. Verify ready, viewer login, snapshot IDs/sequences,
   cursor/minAfter, and identical ingestion retry returns its original ID/sequence.
   Test an intentional changed-payload conflict. A client with cursor greater than
   restored head must receive resync_required and load a new snapshot; UI recovery
   shows the data-gap notice. Reauthenticate after restart (sessions are not backups).
   Open browser pages may need reload/login before recovery; a snapshot cannot recover
   events absent from the backup. Only unpause producers after these checks.

RPO is the last successful backup, not zero: later acknowledged events/receipts and revocations may be lost. Restoring
can
resurrect revoked PATs and reuse sequence numbers assigned after the backup. Keep ingress paused, reconcile token
revocations, rotate potentially resurrected credentials, and require every viewer to reload and sign in before
reopening;
a cursor at/below the restored head cannot detect all alternate histories.

Recovery time depends on database size and operator actions; no RTO, point-in-time recovery or HA guarantee is provided.
Long producer outages lose notifications independently of backups. Retention also deliberately loses old history.

The [specification's deferred features](INTRUVIA_SPECIFICATION.md#explicitly-deferred) include control/unban, offline
queue, analytics, export, multi-tenancy and clustering.

## Troubleshooting and recovery

| Symptom                        | Check / action                                                                                                                                                                                                                                      |
|--------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Startup fails                  | Inspect `/var/log/intruvia/startup-failures.log` in `state/app-logs` for the failed stage and safe stack details; verify HTTP/HTTPS origin syntax, required XML/privilege settings, DB health and schema flags without deleting runtime or database |
| Firewall token creation fails  | Match the response `requestId` to `/var/log/intruvia/intruvia.log` (Docker) or `${intruvia.log.dir}/intruvia.log`; check for a conflicting `FirewallFeed` role and preserve the original exception message as protected information |
| Ready 503                      | DB network/authentication, finite pool acquisition/validation budget; retry a busy probe with a monitor timeout above 35 seconds for defaults                                                                                                       |
| Viewer 403 / WebSocket refused | Exact configured HTTP/HTTPS origin including port, Origin/CSRF headers, Viewer role, cookie Secure flag for HTTPS, proxy upgrade headers; PATs cannot authenticate viewers                                                                          |
| Ingestion 401 / 403            | PAT validity/owner enabled/revocation, exact event:ingest scope, stable mapping; viewer cookies never ingest                                                                                                                                        |
| 409                            | Same producer UUID used with changed normalized payload; retries must reuse exact bytes                                                                                                                                                             |
| 429                            | Per-instance/global/proxy rate limit or receipt_capacity; honor Retry-After; do not delete unexpired receipts                                                                                                                                       |
| No mapped point                | Stored geo status, MMDB permissions/City edition/age, non-public or missing IP; never invent coordinates                                                                                                                                            |
| Stream disconnect / gap        | Session expiry, queue/deadline, retention or restored head; reauthenticate/resnapshot and inspect operator diagnostics                                                                                                                              |
| No notifications               | Confirm additive action, private token file, HTTPS trust and helper logs; no replay queue exists                                                                                                                                                    |

### Inspect startup diagnostics

Startup and first-start provisioning failures are written to the protected persistent file
`/var/log/intruvia/startup-failures.log` in `state/app-logs`. It records the failed stage, safe diagnostic details and
stack locations; it omits arbitrary exception messages and credentials. Normal SLF4J/Logback application logs are
separate: unexpected administration failures include the request ID, operation, exception class and stack locations,
but omit exception messages, request bodies and credentials. Protect them as operational data; do not share raw logs
without reviewing them first.

Docker's `none` logging driver discards app stdout/stderr. Read the log without starting the app or its dependencies:

```bash
docker compose run --rm --no-deps -T --entrypoint sh app -c \
  'cat /var/log/intruvia/startup-failures.log'
```

Keep the database and runtime intact while investigating. In particular, `.intruvia-initializing` means initialization
was interrupted or is ambiguous; never delete markers, staging data or schema objects to force a retry.

Follow the bundled [initialization and recovery guide](deployment/compose-initialization-recovery.md), restore a
matching
database/runtime backup, or deliberately create new empty state only for a disposable new deployment.

### Recover a missed initial administrator password

The initial `admin` password cannot be recovered from the initialized runtime or Docker
logs. Stop the app before resetting it; the reset command takes the runtime lock and
fails without changing credentials if the app still owns it. Protect the one-time output:

```bash
docker compose stop app
docker compose run --rm --no-deps -T --entrypoint /usr/local/bin/intruvia-reset-viewer-password app
docker compose up -d app caddy
```

The reset tool atomically replaces the initial login account's password hash and prints
the replacement once. The previous password stops working. A missing or ambiguous account
is rejected; do not edit or delete the runtime marker to bypass that failure.

### Repair database credentials

Bootstrap values apply only to a new PostgreSQL data directory; editing `.env` does not
rotate initialized roles. Preserve `state/postgres` and use the bundled
[database credential recovery procedure](deployment/compose-initialization-recovery.md#repair-a-database-credential-mismatch).

### Offline credential recovery (advanced)

Use offline commands only for break-glass recovery or planned maintenance; routine user, machine, mapping, and token
changes belong in **Administration**. Pause ingress, stop the app, and back up the matching database and runtime.

Use an owner-only password file in `secrets/` owned by the configured app UID/GID. Never put passwords in command
arguments or environment variables. Do not edit initialized privilege files; the initial administrator has the
`TokenOperator` role.

With a protected password file for an enabled token operator, issue a scoped token to a
new protected file or revoke it by token ID (the portion before `:`):

```bash
docker compose run --rm --no-deps app offline issue admin /run/secrets/admin-password \
  producer-a fail2ban REPLACE_WITH_START_UTC REPLACE_WITH_EXPIRY_UTC /run/secrets/producer.pat
docker compose run --rm --no-deps app offline revoke admin /run/secrets/admin-password OLD_TOKEN_ID
```

Replace the UTC values with dates required by your policy. Transfer the one-time `tokenId:tokenValue` securely; never
expose it in commands or logs.

A failed issue may persist an orphan token before output fails; inspect/revoke it through authorized Strolch tooling
before retrying. Offline token commands do not configure a machine mapping; use the UI for that. Never copy fresh
templates over an initialized runtime or erase privilege files.
