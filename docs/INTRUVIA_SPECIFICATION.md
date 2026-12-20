# Intruvia — implementation specification

Version: 1.8 · Date: 2026-12-08 · State: implementation contract; progress tracked in INTRUVIA_BACKLOG_STATUS.md.

## 1. Purpose and MVP boundary

Intruvia is a self-hosted, read-only security-event viewer. Fail2ban and CrowdSec instances on multiple servers report
security events to authenticated APIs.

Intruvia normalizes and persists each event, enriches its source IP using a local MaxMind database, and pushes it to
authenticated browsers. A world map highlights each newly received, geolocated event immediately.

The implementation uses Java, Strolch, JAX-RS, embedded Jetty, Maven, and a Vanilla JavaScript UI. Keep dependency
versions and integration conventions aligned with the pinned project configuration; do not claim compatibility based on
an unavailable sibling project.

### Included

- Fail2ban BAN notifications and IP-scoped CrowdSec HTTP-plugin alerts, with per-server ingestion credentials.
- Generic, versioned security-event envelope and typed Fail2ban/CrowdSec adapters.
- Durable event history, retry deduplication, bounded history API.
- Authenticated exact IPv4/IPv6 search across retained security events.
- Dynamically generated, token-protected IPv4 and IPv6 firewall feeds for retained recent observations.
- Administrator-managed IP removal from map/live views and optional firewall-feed allowlisting, without deleting event history.
- Local MaxMind GeoLite2 City or GeoIP2 City enrichment for IPv4 and IPv6.
- Authenticated world map, recent-event list, connection state, and live highlighting.
- Browser administration of viewer accounts, producer identities, scoped ingestion tokens, and firewall-feed tokens.
- Reconnect recovery, basic operational diagnostics, bounded storage and queues.
- Installation guidance and an additive Fail2ban notification action.
- Optional generic HTTP event pushes and recurring summaries, including Gotify-compatible JSON.

### Explicitly deferred

Global firewall or blocklist management; ban/unban commands; bidirectional control; unban ingestion and active-ban
state. IP removal from Intruvia map/live views and optional exclusion from Intruvia firewall feeds are administrative
presentation/feed controls only; they do not control external firewalls or delete historical observations. Additional
event sources beyond Fail2ban and CrowdSec; generic public ingestion API; agents beyond the small
notification helper; correlation, advanced analytics, heatmaps, risk scoring, ASN enrichment, threat intelligence;
email; general/full-text search beyond exact IP and machine-identity lookups specified below;
multi-tenancy; HA/clustering; message brokers; mobile apps; automatic historical re-enrichment. A received ban or alert
is an observation, not proof of an attack or the current firewall state.

## 2. Architecture and module boundaries

```text
Fail2ban action → notification helper → HTTPS POST
CrowdSec HTTP notification plugin ────────────────┘
                                      ↓
Jetty / JAX-RS → authentication → source adapter → Strolch ingestion service
                                                       ↓ local GeoIP lookup
                                                       ↓ transactional commit
                                              durable Strolch event store
                                                   ↙               ↘
                                  WebSocket stream component   optional HTTP alert worker
                                         ↓ WSS                       ↓ JSON POST
                            Vanilla JS map + recent events     Gotify / generic endpoint
```

Use one application process and one Strolch realm. Run behind a TLS reverse proxy or configure Jetty TLS; bind to
loopback by default for standalone use.

The Compose deployment explicitly binds on its trusted private network and publishes only the proxy, not Jetty or
PostgreSQL. No external broker or separate frontend server.

| Maven module    | Responsibility                                                                                                                 |
|-----------------|--------------------------------------------------------------------------------------------------------------------------------|
| `intruvia-core` | Domain contracts, normalization, Strolch model/services/commands/searches, persistence, GeoIP component, ordered event reading |
| `intruvia-rest` | JAX-RS resources, input/output DTOs, authentication integration, WebSocket endpoint; depends on core                           |
| `intruvia-web`  | Packaged HTML, CSS, ES modules and pinned local map-library assets; no framework or required Node build                        |
| `intruvia-app`  | Embedded Jetty bootstrap, Strolch configuration, runtime wiring and distribution; assembles other modules                      |

The root POM centralizes dependency management, compiler and test settings, and pins the supported Java, Strolch,
JAX-RS, Jetty and WebSocket versions. Do not mix `javax` and `jakarta` APIs.

Prefer the user's existing Strolch bootstrap, session, privilege and packaging conventions. No Spring or parallel ORM.

Strolch owns component lifecycle and persistence access. REST resources delegate to services; commands perform mutations
inside transactions; searches provide reads.

Before migrations on every startup, validate and synchronize the packaged event model templates into each realm. Keep
only the application-owned templates current; do not reset event, receipt, stream-state, migration-version, or unrelated
realm data. Model object creation must obtain templates from the active Strolch transaction, not parse packaged XML.

Map `SecurityEvent`, `EventStreamState`, and `IngestReceipt` to Strolch Resources with typed parameter bags. Keep
serialization DTOs separate from mutable model elements. Use the supported Strolch PostgreSQL persistence implementation
for production, with transaction rollback and restart recovery verified against the pinned release.

Do not store production events solely in memory or raw log files. This module/design mapping is an Intruvia design
choice, not a claim about existing project code.

## 3. Security-event model

One immutable `SecurityEvent` describes one observation. Repeated bans of the same IP are distinct observations. No
uniqueness rule on IP, jail, or time alone.

| Field                                                              | Type / requirement / meaning                                                               |
|--------------------------------------------------------------------|--------------------------------------------------------------------------------------------|
| `schemaVersion`                                                    | Integer, initially 1                                                                       |
| `id`                                                               | Server-generated UUID                                                                      |
| `sequence`                                                         | Monotonically increasing committed 64-bit integer, exposed as decimal string to JavaScript |
| `source.type`                                                      | Namespaced string; `fail2ban` or `crowdsec`                                                |
| `source.instanceId`                                                | Stable configured server ID, resolved from authenticated credential                        |
| `source.eventId`                                                   | Producer UUID, stable across all retries of the same notification                          |
| `category`                                                         | MVP `network.security`; extensible vocabulary                                              |
| `action`                                                           | `ban` for Fail2ban; `alert` for CrowdSec                                                   |
| `occurredAt`                                                       | Producer RFC 3339 time normalized to UTC                                                   |
| `receivedAt`                                                       | Server UTC time at first successful ingestion                                              |
| `subject.ip`                                                       | Canonical literal IP address; IPv4-mapped IPv6 normalized consistently to IPv4             |
| `observer.id`                                                      | Same configured server ID in MVP; observer means the host that performed the ban           |
| `attributes.fail2ban.jail`                                         | Required string                                                                            |
| `attributes.fail2ban.failures`                                     | Optional nonnegative integer                                                               |
| `attributes.crowdsec.alertId`                                      | Optional positive 64-bit CrowdSec alert ID                                                 |
| `attributes.crowdsec.scenario`                                     | Required CrowdSec scenario, at most 128 code points                                        |
| `geo.status`                                                       | `FOUND`, `NOT_FOUND`, `NON_PUBLIC`, `UNAVAILABLE`, or `ERROR`                              |
| `geo.countryCode`, `countryName`, `region`, `city`                 | Optional strings                                                                           |
| `geo.latitude`, `longitude`                                        | Both nullable; finite numbers in valid geographic ranges when present                      |
| `geo.accuracyRadiusKm`                                             | Optional nonnegative number                                                                |
| `geo.provider`, `databaseEdition`, `databaseBuildAt`, `lookedUpAt` | Provenance; provider `maxmind` for attempted database lookups; nullable where unavailable  |

Use typed bags for envelope/source/subject/observer/geo fields and a versioned, size-limited namespaced attributes
representation, following the supported Strolch Resource model. The CrowdSec adapter accepts only IP-scoped alerts and
retains the normalized IP, start time, scenario and optional alert ID; other producer metadata is discarded.

Do not implement an extension plugin framework now. Unknown future schema versions fail clearly; missing optional fields
are tolerated in the UI. Do not store raw matching log lines, passwords, or arbitrary inbound JSON.

`EventStreamState` persists the last committed sequence and the minimum replay cursor. `IngestReceipt` stores
`(instanceId, source.eventId)`, canonical validated payload digest, event ID, sequence, and expiry. Never include
enrichment or server timestamps in the payload digest.

### Transaction and ordering invariants

Serialize ingestion commits in this single-process MVP using the stream-state lock and supported Strolch transaction
locking. Atomically allocate the next sequence, write event and receipt, and advance stream state. Persist nothing and
emit nothing on failure.

Enrichment occurs before acquiring the write lock. Recheck deduplication under lock. Concurrent identical retries yield
one event; identical keys with changed normalized payload yield conflict.

An original request that committed but lost its HTTP response can safely retry.

The WebSocket dispatcher reads committed events in sequence order from storage. A post-commit wakeup accelerates
delivery; a periodic catch-up check (250 ms default) handles a missed wakeup.

A transaction callback alone is not the durable delivery mechanism. No distributed ordering or exactly-once network
delivery is promised.

## 4. Fail2ban API

`POST /api/v1/fail2ban/events`, `Content-Type: application/json`, `Authorization: Bearer <tokenId>:<tokenValue>`.

```json
{
  "schemaVersion": 1,
  "eventId": "55c42ae2-865b-47b8-bc4b-c166c0344c5c",
  "occurredAt": "2026-09-28T12:00:00Z",
  "action": "ban",
  "ip": "203.0.113.42",
  "jail": "sshd",
  "failures": 7
}
```

This documentation IP is deliberately non-public and must not become a real map location. No caller-supplied server
identity or GeoIP data is accepted. Use Strolch Personal Access Tokens (PATs) for machine authentication.

The administrator UI provisions one dedicated Strolch Producer user per reporting server and persists an explicit
mapping from that user to exactly one stable instance ID. Resolve identity from the authenticated Strolch certificate
and this mapping, never from request data, a token display name, or the token ID. Restrict each PAT to the ingestion
privileges required by Strolch services and `event:ingest`; grant no viewer or administration privileges.

Rotation issues a replacement PAT for the same technical user and preserves the instance ID. Provisioning begins with a
stable, human-readable machine ID that defaults both the Strolch username and instance ID; the token label defaults to
its first 64 characters.

Administrators may override these independently. The instance ID must remain stable because it attributes events and
participates in retry deduplication.

Validation: body at most 16 KiB; exactly supported version/action; eventId UUID; IP literal only (no DNS lookup,
hostname, zone ID or CIDR); nonempty jail at most 128 characters without control characters; failures optional integer
0–2,147,483,647. Reject unknown input fields.

Require a timezone-aware timestamp and reject values more than five minutes in the future or more than seven days old.
Perform authentication before expensive work. Limits are configurable with documented defaults.

New commit returns `201` with `{id, sequence, duplicate:false, geoStatus}`. Identical retry returns `200` with the
original id and sequence and `duplicate:true`, without new enrichment or publication. Receipt deduplication is evaluated
before timestamp-age rejection for a previously accepted event.

Malformed JSON or values return `400`; missing or invalid credentials return `401`; insufficient privilege returns
`403`; a changed payload for the same key returns `409`. An oversized body returns `413`; wrong media type returns
`415`; configured capacity or rate limits return `429` with `Retry-After`; persistence unavailability returns `503`. All
failures return `{error:{code,message,requestId}}`; omit tokens, stack traces and sensitive details.

Authenticate through Strolch's existing PAT/session infrastructure and authorize using its resulting certificate and
privilege checks. Reuse framework token generation, hashed storage, validity periods, revocation and technical-user
state checks. Do not maintain an Intruvia token-verifier registry, custom token cryptography, TSV credential file or
parallel token lifecycle.

Missing, malformed, invalid, expired, not-yet-valid or revoked PATs and disabled owners must fail authentication;
authenticated callers lacking ingestion permission or a configured server identity must be denied. Viewer sessions must
not authenticate ingestion requests. A thin Intruvia HTTP adapter may enforce PAT-only access, map identities and
produce the specified errors, but must delegate credential verification to Strolch.

Provision and rotate PATs through the authenticated administrator UI using supported Strolch management APIs/services.
Expose administration only through separate cookie-session routes; require the explicit administrator privilege, exact
Origin and CSRF checks, and reject machine credentials.

Producer PATs contain only the required `event:ingest` privilege and are shown in plaintext only in the creation
response; listings expose metadata only. Allow validity from 1 through 3650 days; `0` selects practical non-expiry using
Strolch's required finite expiry of `9999-12-31 23:59:59 UTC`, not a null or mathematically infinite expiry.

Display this sentinel distinctly and warn that longer-lived tokens increase compromise exposure; all tokens remain
revocable. Protect framework privilege storage and producer token files.

Honor revocation and expiry even after a token has been cached, according to the verified framework lifecycle; do not
require an Intruvia restart to reload a separate credential snapshot. Record any framework security or compatibility gap
explicitly and resolve it through supported framework integration or an upstream fix, not a replacement verifier.

Default per-instance token-bucket limit: 10 events/second, burst 100; tune during capacity verification. PAT secrets are
framework-generated with at least 256 bits of randomness, never committed or logged. Rate limits and body bounds also
apply to unauthenticated traffic via global connection/request limits.

### Fail2ban integration

Ship a small Python 3 standard-library helper and action template. Add the notification action alongside the host's
existing ban action; preserve its firewall behavior. Only `actionban` notifies.

Pass documented Fail2ban values as arguments without shell evaluation; encode JSON with a serializer. Keep the token in
a root-readable file, never in action arguments, URLs or source control. Verify TLS certificates and set finite
connect/read timeouts.

Offer a copyable, token-free installation command alongside each newly issued machine token in the administrator UI.
Keep the command short: it downloads a credential-free launcher to a private temporary file, requires HTTP 200 over
verified HTTPS, then runs the launcher.

The launcher reads the token from a hidden controlling-terminal prompt and uses it only to fetch the authenticated
installer; do not put the token in command arguments, URLs, shell history or logs. Keep the installer endpoint
machine-authenticated and expose only the credential-free launcher publicly.

For the default setup, the installer creates a separate `/etc/fail2ban/jail.d` configuration for `[sshd]`, enables the
SSH jail, resolves its effective action using Fail2ban's configuration precedence, supports `%(action_)s` and
`%(action_mwl)s`, and adds Intruvia after the preserved action. Present a readable summary of changes, existing `jail.d`
files and load-order warnings, possible targeted-jail restart impact, and default-yes confirmation; pressing Enter
continues, while `n` cancels.

Print success verification commands and sectioned, actionable, secret-safe failures. Leave unrelated settings and files
untouched, reuse identical managed files on rerun, and refuse modified/conflicting managed targets and unsupported
custom actions. Keep manual instructions for custom installations; never offer the download command over plain HTTP.

Generate eventId and timestamp once per invocation; reuse the exact payload for every retry. Retry network failures,
`429`, and `5xx` at most three total attempts with jitter and an overall 15-second deadline; respect Retry-After within
that deadline.

Do not retry other `4xx`. Notification failure must not prevent the normal ban action. Log a concise local failure.

A persistent offline queue and guaranteed delivery through long outages are deferred: events can be lost after bounded
retries. Document this limitation prominently.

### CrowdSec HTTP-plugin integration

`POST /api/v1/crowdsec/events` accepts a bounded JSON array of CrowdSec Alert objects with
`Content-Type: application/json` and the same machine `event:ingest` PAT. Validate the entire batch before processing;
accept only `source.scope: "Ip"`, and retain normalized IP, `start_at`, `scenario` and the optional numeric alert `id`.

Reject ranges, CIDRs and other source scopes; discard other alert metadata. Default limits are 256 KiB and 100 alerts
per request. Commit alerts individually so a retry after a later commit failure deduplicates earlier committed alerts.

Apply the same authenticated per-instance admission limit as Fail2ban.
See [CrowdSec integration](../integrations/crowdsec/README.md) for plugin configuration and delivery limitations.

A valid batch returns `200` with `{accepted, created, duplicates}` counts. An error after an earlier alert committed may
leave that partial progress durable; retry the identical batch to recover safely.

Malformed or unsupported alerts return `400`; changed payload for a previously accepted alert ID returns `409`; body
limit returns `413`; wrong media type returns `415`; rate/capacity rejection returns `429` with `Retry-After`;
persistence failure returns `503`. Error bodies use the same safe format as the Fail2ban endpoint.

## 5. MaxMind enrichment

Use local City MMDB files loaded through MaxMind's Java database reader. Provision/update downloads externally with
`geoipupdate` and protected MaxMind credentials; there is no per-event external lookup or database download.

City enrichment is sufficient for MVP; ASN requires a separate dataset and is deferred.
See [Java API](https://maxmind.github.io/GeoIP2-java/)
and [database updates](https://dev.maxmind.com/geoip/updating-databases/).

Reuse a reader across lookups. Never overwrite an actively mapped database in place. Download to a staging path,
validate it, atomically switch the configured file, then replace the reader while allowing existing lookups to finish.

A failed update retains the last working reader; startup with no usable database enters degraded mode and still accepts
events as `UNAVAILABLE`. Corrupt/read failures yield `ERROR` and diagnostics, not failed ingestion. Classify
non-global/private/reserved addresses using a documented tested IPv4/IPv6 policy; return `NON_PUBLIC` without lookup.

Missing records yield `NOT_FOUND`. Partial records may be `FOUND` without coordinates and remain unmapped.

Store the enrichment snapshot and database build metadata on each event. Missing coordinates remain null, never `(0,0)`.

Do not exclude legitimate zero coordinates. GeoIP is an approximate IP-network location, not a person's physical
location.

Display this explanation and dataset/map attribution. Deployments obtain their own licensed database; do not commit or
redistribute MMDB files.

Track last successful load and database age; the default stale warning begins after 14 days. Updating the database does
not rewrite event history.

## 6. Browser authentication and read API

Use Strolch-backed viewer sessions and privileges. Machine PATs and viewer sessions share Strolch infrastructure but
remain separated by credential usage, privileges and endpoint enforcement: machine PATs must not authenticate viewer
REST routes or WebSocket connections.

Implement same-origin session login/logout using the pinned project's session convention; expose it through
`/api/v1/session` if no existing project route is available. Require `event:read` for history and WebSocket connections.
Cookies must be HttpOnly, Secure in production, SameSite=Strict, and restricted by path.

Use CSRF protection for session-changing requests and Origin checks. Do not put tokens in localStorage or WebSocket
URLs.

The authenticated browser administration UI allows administrators to create/update/delete viewer users, provision
machine identities and manage scoped PATs; viewer-only accounts cannot access these operations. Session expiry/logout
closes active sockets and returns the UI to login.

The authenticated account menu offers an About dialog to both viewers and administrators. It displays the packaged
Intruvia and Strolch versions, product description, `AGPL-3.0-only` license, and project source link. Keep this static
build metadata free of host configuration and private operational details; opening and closing About does not change
browser navigation history, and session loss closes the dialog.

Record authenticated map, Dashboard, IP-search, machine-search, and authorized administration transitions in same-URL
browser history state so Back and Forward restore the selected view and search term without adding a public deep-link
contract or exposing search terms in URLs. Restoring any view requires an active viewer session; restoring administration
must wait for the current administrator privilege check and fall back safely if access is denied. Logout and session
expiry return to login and must not reveal a prior authenticated view. Do not put one-time secrets in history state.

`GET /api/v1/events/snapshot?limit=1000` returns latest events ascending by sequence, `cursor` (last committed sequence
at snapshot), `minAfter`, and `truncated`. Default/max limit is 1000; bounds and capture are consistent under the
ingestion/retention lock. Each event uses the canonical DTO above.

Snapshot cursor is a high-water mark even when older events were omitted. `minAfter` is the lowest accepted exclusive
replay cursor; it is `0` before anything is removed. The map uses this endpoint to capture a head and retention floor,
then requests all matching history pages through that head.

`GET /api/v1/events?after=<sequence>&limit=500` returns ascending `items`, `nextAfter`, `hasMore`, and fixed `through`
high-water mark. Subsequent pages include `through` to finish the same catch-up window. An optional `since` query value
is an inclusive UTC RFC 3339 lower bound on `occurredAt`; sequence cursors still advance independently of event time.
For map/history reads, an empty page advances `nextAfter` through the captured head, including when removed-IP filtering
leaves it empty; pages containing events retain the last emitted sequence, and search-filtered pages retain their
matching-event cursor behavior.

Default 500, max 1000. `after` is exclusive; no offsets. Beyond-current or malformed cursors return `400`; a cursor
below `minAfter` returns `410 resync_required`.

`GET /api/v1/events/search?ip=<literal>&limit=100` or `GET /api/v1/events/search?machine=<instance-id>&limit=100` is the
only supported event search. Require exactly one filter: an IPv4/IPv6 literal, normalized with ingestion's literal-only
rules and matched against the stored subject IP, or a machine instance ID validated by `MachineIdentities.validId` and
matched against the stored source instance ID.

The initial request omits both cursor parameters and captures the retained-history floor and committed head under the
stream lock. It returns ascending `items`, `nextAfter`, `hasMore`, and fixed `through`; subsequent pages must include
both `after` and the original `through`.

Default 500, max 1000. Malformed/duplicate/unknown parameters or invalid cursors return `400`; if pruning overtakes a
later page cursor, return `410 resync_required` and require a new search. The endpoint does not resolve hostnames,
accept CIDRs, or provide a general search/filter engine.

Browser search requests may opt into `order=occurred-desc`. This returns each bounded page ordered by `occurredAt`
descending, then sequence descending for equal timestamps, with `items` and `hasMore`; when another page is available,
the response also includes `nextCursor`. The initial request omits `cursor`, `after` and `through`; subsequent requests
repeat the same exact IP or machine filter and order and send the returned opaque `cursor`. The cursor binds that filter,
the initial committed head and retention floor, and the last `(occurredAt, sequence)` key. Later writes above the captured
head are excluded. Existing search requests without `order` keep their ascending sequence-based `after`/`through` contract.
Malformed or filter-mismatched cursors and mixed cursor styles return `400`; if the retention floor advances before a
later page, return `410 resync_required` so the client starts a fresh search rather than silently skipping retained data.

### Optional OpenID Connect sign-in

Deployments may enable one OIDC provider with an optional top-level `<Oidc>` element in `config/PrivilegeConfig.xml`.
Its allowed attributes are `issuer`, `clientId`, optional `clientSecret`, `displayName`, `allowHttpLoopback`, `scopes`,
`groupsClaim`, `viewerGroups`, `adminGroups` and `tokenOperatorGroups`; `issuer` and `clientId` are required, and unknown
attributes, duplicate or nested elements, and malformed XML fail startup. OIDC is disabled when the element is absent.
The legacy `config/oidc.properties` is rejected at startup and must be explicitly migrated and removed. Since the XML
contains the optional client secret, deployments must protect `PrivilegeConfig.xml` accordingly. `scopes` is a
space-separated ordered list of valid, unique OAuth scope tokens, defaults to `openid`, and has `openid` prepended if
omitted; at most 32 tokens of up to 256 characters each are accepted. The full list is sent in the authorization
request; it is not repeated in the authorization-code token request. Additional scopes do not trigger UserInfo calls or
change identity/role sources; access and refresh tokens are discarded. OIDC requires a configured viewer origin and
either the monolithic or per-element Strolch XML privilege store with
`externalIdentitiesEnabled=true`. Local password login, the local administrator recovery path, machine PATs and
firewall-feed tokens remain unchanged.

New installations use per-element XML privilege persistence. Automatic conversion preserves the monolithic source
files in a checksum-verified backup before migration; incomplete conversion fails closed. Restoration returns the
store to its pre-migration state and does not include subsequent changes. Both XML handlers require an exclusive
single-writer upgrade boundary; older binaries and external file editors cannot be constrained by advisory locks.

Strolch's `strolch-oidc` module performs authorization-code verification with PKCE S256 and checks the issuer, HTTPS
discovery, authorization, token and JWKS endpoints (HTTP only for explicit loopback development), the fixed redirect URI
`<origin>/api/v1/strolch/oidc/callback`, an asymmetric signature algorithm, audience, `azp`, expiry, `iat`/`nbf` and nonce.
The optional `strolch-oidc-web` module supplies the reusable JAX-RS browser initiation/callback flow under the
framework-owned `/strolch` prefix; Intruvia provides the application hook for verified-identity linking, role policy,
CSRF, prior-session revocation and viewer-session issuance. With Intruvia's `/api/v1` JAX-RS base, the shared browser
routes are `/api/v1/strolch/oidc/login` and `/api/v1/strolch/oidc/callback`. Other applications can register that
resource and implement their own authorization/session hook without copying Intruvia code. The separate
`GET /api/v1/oidc/config` remains an Intruvia application API and reports whether OIDC is enabled and the provider name.
`POST /api/v1/strolch/oidc/login` requires exact Origin and CSRF, revokes and clears any current viewer session, stores a
bounded five-minute single-use transaction server-side and binds it with a separate HttpOnly, SameSite=Lax cookie
restricted to `/api/v1/strolch/oidc/callback` (Secure for HTTPS). Local issuer and redirect URI validation precedes
startup. Discovery remains lazy.
`GET /api/v1/strolch/oidc/callback` atomically consumes only a transaction matching both cookie and state
so stale callbacks leave a newer sign-in intact. It rejects missing, duplicate, replayed or mismatched bindings
and redirects to one of four local URLs, `/`, `/#sso-pending`, `/#sso-denied` or
`/#sso-failed`. These web transactions are process-local and are lost at restart; clustered deployments need a shared
atomic transaction store. Strolch diagnostics/audits omit callback query values and redact cookies and credential
headers, but reverse-proxy and ingress logs must be configured separately. Codes, tokens, state, verifiers and secrets
must not be logged by application or infrastructure components.

Identities are bound only by exact `(issuer, subject)` to an immutable local user ID and the username
`oidc-` followed by the first 24 lowercase hex digits of SHA-256 over UTF-8 issuer, LF and subject.
Provider usernames, email addresses and names are display data and never link to,
rename or replace local, system, disabled or other external accounts. Effective roles are: blocked → none;
administrator override present → exactly that set (including empty); otherwise → exact-match group mappings from the
signed ID-token claim. `viewerGroups` grant `Viewer`, `adminGroups` grant `Admin` and `Viewer`, and
`tokenOperatorGroups` grant `TokenOperator` only together with viewer access; all mappings are empty by default.
Identities without effective roles are pending and receive no viewer session. Only a successful sign-in with
effective roles issues the existing Strict viewer cookie, so REST and WebSocket authorization stay unchanged.

`GET /api/v1/admin/external-identities` lists identities, and `PUT /api/v1/admin/external-identities/{userId}/access`
requires the listed `authorizationVersion` (decimal string), `blocked`, `override`, `viewer`, `admin` and `tokenOperator`.
Strolch checks the version under the user lock. Stale writes return HTTP 409. Both require an administrator session, and the
mutation requires exact Origin and CSRF. Overrides may contain only `Viewer`, `Admin` and `TokenOperator`; `Admin`
adds `Viewer`, and `TokenOperator` requires viewer access. Local access changes and effective-role changes observed at
sign-in increment the identity's authorization version, revoking its live and persisted sessions; IdP-side changes
apply at the next sign-in and otherwise no later than normal session expiry. Persisted sessions restore only for a
matching stable user ID and authorization version, so pre-upgrade sessions are discarded once. Local logout does not log
the user out of the IdP.

### Administrator-managed IP state

Administrators may manage state for one canonical literal IPv4 or IPv6 address at a time; hostnames, CIDRs, and
IPv4-mapped IPv6 values follow the same normalization rules as ingestion. `GET /api/v1/admin/ip-state?ip=<literal>`
returns the address, administrator comment, `removed` flag, and `allowlisted` flag. `PUT /api/v1/admin/ip-state` accepts
those same values as JSON and requires a nonblank comment of at most 500 Unicode code points with no control characters.
Require an authenticated administrator session, exact Origin validation, and CSRF protection for the mutation.

`GET /api/v1/admin/ip-state/allowlisted` returns `{"items":[...]}` for currently allowlisted addresses in numeric order:
IPv4 addresses first, followed by IPv6 addresses, each family sorted by unsigned address bytes. Sorting uses canonical
literal addresses and does not perform DNS lookups. Each item includes its current comment and the UTC timestamp and
authenticated administrator username recorded when its current allowlist entry began. Editing the comment or changing
the independent removal flag does not change that attribution; disabling and later re-enabling allowlisting records a
new transition.
Existing records without these audit fields remain valid and expose unknown attribution rather than an invented
timestamp or actor. The authenticated administration UI presents this list separately from IP search. An administrator
may remove an address with `DELETE /api/v1/admin/ip-state/allowlisted?ip=<literal>`; require exactly one canonicalizable
IPv4 or IPv6 literal, an administrator session, exact Origin validation, and CSRF protection. This clears allowlist
attribution but preserves the state record, comment, independent removal flag, and retained events. Repeating the
operation is safe, and an address with no prior state remains absent. Both feed families become eligible to include the
address on their next client refresh.

Administrators may add any literal IPv4/IPv6 address, including one with no retained event, or edit an existing entry
with `PUT /api/v1/admin/ip-state/allowlisted` and JSON fields `ip` and `comment`. The optional `originalIp` identifies
the existing active entry being edited. Require a nonblank comment of at most 500 Unicode code points without control
characters, an administrator session, exact Origin validation, and CSRF protection. The response is the updated IP
state. Canonical-equivalent source and destination addresses update only the comment and preserve allowlist attribution.
When changing the address, require the source to remain active and reject stale/missing sources or an already-allowlisted
destination with `409`; do not overwrite another entry. The source remains as a non-allowlisted state with its original
comment and `removed` flag, while the destination keeps its own `removed` flag and receives the submitted comment. The
destination's allowlist attribution begins with this transition; the old source attribution is cleared.

The two flags are independent and reversible. A removed address is omitted from map snapshots/history and subsequent
live event delivery, but its retained events remain available in exact-IP and machine searches. Removal does not delete
events or receipts, change stream sequence allocation/retention cursors, or alter event metrics. Filtered-only stream
pages must still advance the client's sequence cursor so replay can continue without gaps; connected viewers must
resynchronize after an administrator changes IP state so already-rendered entries disappear or reappear consistently.

An allowlisted address is omitted from both IPv4 and IPv6 firewall feeds, regardless of the observation's age within
the requested feed window. Allowlisting does not remove observations from the map, live stream, searches, or metrics.
Neither flag unbans an address from Fail2ban, CrowdSec, or another firewall; feed consumers apply allowlisting only when
they next refresh their feed. Persist administrator-managed state in the Strolch model and serialize mutations with
event/feed reads using the stream-state lock; persistence errors fail closed for affected reads and updates.
The web application shows either the IP-search table or the machine-search table at a time; navigating between them
replaces the visible search view while browser Back and Forward restore the selected search.

In machine-search results, valid source IP literals are directly searchable through IP search and offer optional fixed
CrowdSec CTI and Shodan links. These provider links are opened only by explicit user selection and disclose the IP to
the selected provider; malformed or missing source IP values remain text-only.

### Firewall IP feeds

Expose `GET /api/v1/firewall/ips/ipv4[?days=7]` and the corresponding `ipv6` path for firewall pull clients. Authenticate
only through exactly one `Authorization: Bearer <token>` header with a token no longer than 512 characters. Newly issued
tokens are unpadded Base64URL encodings of the complete UTF-8 Strolch PAT (`tokenId:tokenValue`); accept only canonical
Base64URL and strictly decode it before Strolch authentication. Continue accepting the legacy raw
`<tokenId>:<tokenValue>` form for existing clients. Reject missing, malformed, duplicate or non-Bearer authorization
headers, and reject `token` query parameters even when a valid header is present. A token in a query string is never
accepted. Authenticate the underlying PAT through Strolch and require the sole `firewall-feed:read` privilege. These
credentials must not authenticate ingestion, viewer, WebSocket, or administration routes. Base64URL is not encryption:
require TLS, never log Authorization headers or token values, and return `Cache-Control: no-store` and `Pragma: no-cache`.

`days` is optional, defaults to 7, and accepts only decimal integers from 1 through 30; malformed, duplicate, or
out-of-range values return `400`. Clients select a longer window by appending a query such as `?days=30` to either
family URL. This feed look-back is independent of the PAT's validity period. Recompute each response from retained events
on every request, selecting observations whose `occurredAt` is at or after the UTC cutoff `now - days`. Include Fail2ban
and CrowdSec observations; this is not an active-ban list or a guarantee of delivery completeness. Existing event
retention and capacity limits may remove older observations before the requested cutoff. Other query parameters,
including `token`, are invalid; `days` is the only supported query parameter.

Classify the canonical subject IP by address family, deduplicate identical IPs, sort the literal addresses in a stable
ascending order, and return `text/plain` with one address per line and a final newline when nonempty. An empty feed is
an empty body. Administrator-only session routes issue, list as metadata only, and revoke PATs; each token has exactly
the `firewall-feed:read` privilege and authenticates only as the dedicated `intruvia-firewall-feed` identity. The
identity has only the `FirewallFeed` role, is managed by the feed-token routes rather than ordinary user administration,
and cannot authenticate browser sessions or event ingestion. Allow multiple overlapping tokens for independently
configured clients; disclose each secret only at issuance, separately from credential-free IPv4/IPv6 URLs. The UI shows
the Base64URL token for new clients; older raw PATs remain valid for compatible clients but OPNsense rejects their colon.
Show both credential-free feed URLs on every visit to the administrator feed tab, independently of token issuance and
dismissal; URLs can be used with any active feed token. Dismissing a newly issued token clears only its one-time secret.
Clients must support a custom Authorization header. For OPNsense, choose Bearer authorization and paste the shown token
exactly into its token field without a redundant `Bearer ` prefix; issue and verify a replacement before revoking an
existing token.

Provision the `FirewallFeed` role with only `firewall-feed:read` in the packaged privilege-role template. Existing
installations must add the role to their runtime `PrivilegeRoles.xml` while stopped and restart before issuing tokens;
do not overwrite other configured roles. The previous query-token URL format is no longer accepted; rotate tokens
previously used in URLs if they may have been recorded in access logs. Treat feed PATs as bearer secrets: use TLS, never
log Authorization headers, and do not cache responses.

## 7. WebSocket protocol and recovery

Endpoint `/api/v1/events/stream?after=<sequence>`. Authenticate the session and validate exact allowed Origin before
upgrade; require the same read privilege as REST.

The cursor is not a credential. Version every frame with `version:1`.

Server sends `hello` containing `head` and `minAfter`, then committed event frames ascending by sequence:

```json
{"version":1,"type":"event.created","sequence":"42","event":{"schemaVersion":1,"id":"<uuid>","sequence":"42"}}
```

The example omits the remaining event fields for brevity; actual frames include the full canonical event DTO. Client
messages do not implement application commands. The server also supports `resync_required` and non-sensitive `error`
frames.

Use transport ping/pong and close dead connections; reconnect with jittered exponential delay from 1 to 30 seconds. The
default per-connection outbound queue is 1000 frames, message cap is 64 KiB, and send timeout is 10 seconds. Disconnect
a slow consumer instead of dropping individual events silently or blocking ingestion.

Bootstrap: capture the snapshot cursor and retention floor, load matching map history pages through that fixed cursor,
render them without new-event animation, then open the stream after the captured cursor. The map uses an inclusive UTC
`since` bound on `occurredAt`; if pruning overtakes a history page, restart from a fresh snapshot. The server replays
retained events after the cursor and continues tailing the same ordered durable log; never subscribe only to future
transient notifications.

Capture/retention and replay reads coordinate so deleted ranges produce an explicit resync, not silent gaps. A reconnect
resumes after the last fully applied sequence. Deduplicate by sequence/event ID.

Duplicates do not highlight twice. Replayed events missing from the browser do highlight. Update the cursor only after
applying each event to the browser model.

An expired cursor triggers a fresh snapshot and a visible “Some older live updates are no longer available” notice; do
not imply gap-free history beyond retention. On restart, persisted sequences and events support recovery. When the
browser is hidden or animations are throttled, retain data and show a new-events count on return; do not claim
background rendering guarantees.

## 8. World-map UI

Use Vanilla JS ES modules and a pinned, locally packaged Leaflet build. Use a locally packaged, licensed simplified
world-boundary GeoJSON layer as the default basemap, avoiding mandatory third-party tile traffic and secrets.

Retain provenance and attribution for the chosen boundary dataset. No map build service is required.

Show a full-world map, recent-event list, logged-in state, live/reconnecting/offline indicator, and unmapped count for
the bounded event window. Default the rolling window to the previous 24 hours and offer 7-day and 30-day choices; use
`occurredAt` UTC, not sequence order, to decide whether an event is in the window. Keep each event's GeoIP result and
unmapped reason visible in its list entry and details; do not infer current GeoIP health from historical event results.

Show current GeoIP health in the administrator diagnostics panel. Distinguish Fail2ban and CrowdSec events visually and
with text labels/legend; each marker popup safely renders IP, server, source, jail or scenario, occurred/received time,
location and accuracy when available.

Use text nodes rather than injecting event HTML. Provide keyboard-accessible list entries and readable contrast.

Render the source IP in each recent-event entry as a keyboard-accessible action; activating it opens the authenticated
exact-IP search and immediately searches retained history, rather than only the bounded map window. Keep events without
an IP noninteractive and render event content as text.

Render each source key in the Dashboard's Most active IPs ranking as a keyboard-accessible action that opens the same
exact-IP search and immediately searches retained history. Pass the original IP key, not its display label or a
synthetic fallback; entries without an IP key remain noninteractive. Keep other rankings and their metrics unchanged.

Present exact-IP search results as a shared IP header and a semantic event table rather than repeating the stream
layout. The header includes safe CrowdSec CTI/Shodan links and the first matching event's GeoIP observation explicitly
labeled as a reference; it is not a universal or current location.

Display IP-search rows newest to oldest by event occurrence time, using descending sequence as a stable tie-breaker.

Table rows show source, server, source-specific fields and occurred time; omit received time and do not repeat GeoIP
observations in the table. Keep all event values as text, and preserve the search's bounded cursor paging, cancellation
and retention-expiry behavior.

Provide a separate authenticated retained-event search by exact reporting machine instance ID (`source.instanceId`),
distinct from IP search and machine account usernames. The machine view supports manual entry and bounded fixed-head
paging, and presents the matched machine context with a semantic table of source IP, each event's location,
source-specific details, server identity and occurred time; omit received time.
Display machine-search rows newest to oldest by event occurrence time, using descending sequence as a stable tie-breaker.

Show `Location unavailable` when an event has no location fields. Machine IDs in the map event stream, Dashboard server
ranking and machine administration are accessible actions that open and immediately run this search; missing IDs remain
noninteractive.

Match historical event source IDs exactly and return the existing retention-expiry behavior if pruning overtakes a page
cursor. Preserve IP search, map and live-stream behavior.

The authenticated Dashboard summarizes retained events by source, ranks CrowdSec scenarios separately from Fail2ban
jails, and shows the existing IP, geography, server, GeoIP-status and hourly-activity metrics. Source-specific counters
remain distinct; CrowdSec alerts do not increment Fail2ban jail or failure metrics.

On every newly applied geolocated event, immediately add its marker and start a conspicuous three-second pulse. Several
events at identical coordinates retain independent identities and pulses; use staggered/concentric rings and a count at
the shared location. Do not cluster away the new-event indication.

Do not recenter the user's map on every event. Off-screen arrivals get an immediate list highlight and a “show on map”
action. Under prefers-reduced-motion, use a three-second high-contrast static halo instead of animation.

Unmapped events enter the list immediately with a reason and increment the unmapped count; never manufacture a map
point. Map counts include every matching retained observation in the selected rolling window; retention may remove
observations before the cutoff, and capacity is bounded by the configured event limit.

Render all matching retained events on the map, including events loaded through bounded fixed-head history pages; live
events outside the selected window still advance the sequence cursor but are not rendered. Keep the detailed recent-event
list to the latest 100 events by sequence, independently of map counts. Age events out as the rolling cutoff advances,
and show an explicit rolling-window label. Snapshot and live paths use the same occurrence-time predicate.

At visible foreground baseline load, target receipt-to-highlight <=100 ms at p95 and commit-to-highlight <=1 second at
p95; these are acceptance targets, not measured claims.

## 9. Storage, configuration and operations

Default event retention is 30 days and a maximum of 100,000 events, whichever bound is reached first. A scheduled daily
age sweep and admission-time capacity pruning remove only the oldest contiguous sequence prefix. Advance `minAfter`
atomically with removal.

Receipts survive at least 30 days from ingestion, independently of event capacity pruning; a duplicate whose event was
pruned still returns the original id/sequence. After receipt expiry, the old producer timestamp is outside the seven-day
acceptance window and is rejected.

Bound receipt storage at 1,000,000 records. If full after expired-receipt cleanup, reject new ingestion with `429`
rather than evicting unexpired receipts. Reassess defaults during capacity testing.

Configure DB connection, realm, bind/proxy/TLS settings, GeoIP path, time/size/rate/retention/queue limits, and initial
environment through documented external configuration. Administrators manage viewer users, producer users, stable
server-identity mappings and scoped PATs in the authenticated UI.

Accept valid HTTP or HTTPS public viewer origins; HTTPS is recommended for exposed deployments, while local testing need
not have a certificate and TLS termination is the operator's responsibility.

Reject unsafe/malformed settings at startup. Never bundle production credentials. Production schema/model changes have
versioned Strolch migrations and a documented backup/restore procedure.

Support both the existing standalone Java distribution and a Compose bundle with a JAR-only application image,
separately supplied runtime templates, PostgreSQL and a replaceable TLS proxy. First-start provisioning must initialize
only an empty runtime and database, keep secrets protected, and fail closed on partial state; restarts and upgrades must
preserve persistent state.

Environment changes do not rotate initialized database credentials or existing users. The initial HTTP or HTTPS public
origin is persisted in runtime `config/viewer.properties`; changing the Compose origin later requires coordinated
stopped-app updates to that file and `.env`, and any applicable DNS/proxy configuration. Protect runtime ownership and
modes throughout.

Persist actionable, secret-safe startup and provisioning diagnostics in the protected application log; do not rely on
Docker stdout/stderr retention. Offline privilege operations and application use must serialize access to privilege
files.

Back up and restore the whole database and matching runtime together. See the
[advanced deployment guide](ADVANCED_DEPLOYMENT.md).

Compose release bundles use only relative bind mounts for persistent state and include the empty protected local
directories before extraction completes: `state/postgres`, `state/runtime`, `state/app-logs`, `state/caddy-data` and
`state/caddy-config`. Bind mounts must not silently create missing host paths.

The deployer may select non-zero numeric `INTRUVIA_UID` and `INTRUVIA_GID` values in `.env`; both default to `10001`.
Immutable application files are root-owned and readable/traversable by arbitrary non-root IDs, while runtime state and
sensitive files remain private. A root-only one-shot initializer sets ownership and mode only on application bind-mount
directory roots; it never recursively changes existing files.

Changing IDs for initialized state requires a deliberate, stopped, backed-up ownership migration. PostgreSQL and proxy
identities are unchanged.

Existing named-volume installations require an explicit stopped, backed-up, ownership-preserving migration; no release
or Compose startup migrates them automatically. Standalone deployment remains unchanged.

Compose first start generates a high-entropy administrator password in memory, stores only its Strolch password hash,
and prints the plaintext once to the attached startup console only after successful initialization. The first-start
`docker compose run --rm --no-deps -T app` command exits successfully after displaying the password and releasing the
runtime lock; the subsequent `docker compose up -d` starts all services.

An initialized app start serves normally without regenerating or redisplaying the password. The initial account has
`Viewer`, `Admin` and `TokenOperator` roles; it does not add privileges to any pre-existing account. The password must
not be written to a file, environment variable, process argument or persistent application log; configure the Docker
application logging driver so it does not retain stdout/stderr.

Provide a stopped-application, runtime-lock-protected reset that atomically replaces only the initial account hash and
displays the new password once; it must not modify other users or delete legacy password files. Document that the
one-time output is not recoverable from logs and requires attached first start or the offline reset.

`/health/live` exposes only process liveness; `/health/ready` reports readiness without sensitive data. DB failure makes
readiness fail; unavailable GeoIP is degraded but ingestion-ready. Authenticated operator diagnostics show last
successful GeoIP load, build age, ingest failures/duplicates, stream connections and queue disconnects.

Use structured request IDs and bounded logs, excluding tokens and raw payloads. IPs appear only in protected event data
and explicitly enabled restricted diagnostics. Do not expose generic Strolch write/management endpoints to viewers.

Graceful shutdown stops accepting writes, completes or rolls back in-flight transactions, closes sockets and components,
and closes GeoIP readers. PostgreSQL unavailable means no successful acknowledgement and no live event.

Crash after commit before push is repaired by durable replay. Backup/restore preserves events, receipts and stream state
together; restoring an older backup requires clients to resnapshot when their cursor exceeds head.

### Optional HTTP alerting

Alerting is disabled by default and adds no database schema. Administrators configure per-event push, recurring
summaries, or both in the existing administration UI; there is no manual backend configuration or restart.

A same-origin, CSRF-protected, administrator-only settings API returns non-secret settings and accepts validated
updates. The credential is never returned; the UI explicitly supports keeping, replacing, or clearing it. Settings
persist atomically in protected runtime storage and apply immediately.

The endpoint must be HTTP(S); the optional authentication header is validated against unsafe names/values. Gotify uses
`POST /message` with `X-Gotify-Key` and JSON fields `title`, `message`, and numeric `priority`. Request connect timeout
is three seconds, request timeout is five seconds, and redirects are disabled.

Event messages include fixed CrowdSec Threat Intelligence and Shodan links for a valid normalized IP, and Gotify
receives the `client::display` Markdown extra only for those messages. All event-derived Markdown text is escaped;
summaries and test notifications remain plain messages. Generic JSON consumers may show Markdown literally.

The map and timeline event details expose the same links using safe external anchors. No lookup is requested
automatically; clicking a link discloses the IP to CrowdSec or Shodan. The worker never logs destination URLs,
credentials, response bodies, or event details.

The supported settings are:

| Setting                                 | Default                  | Bounds / meaning                                                                                  |
|-----------------------------------------|--------------------------|---------------------------------------------------------------------------------------------------|
| `endpoint`                              | unset                    | Required when either alert mode is enabled; HTTP or HTTPS URL with host, no user-info or fragment |
| `authentication.header.name` / `.value` | unset                    | Both omitted for no authentication, otherwise a safe HTTP header and ASCII value                  |
| `push.enabled`                          | `false`                  | Independently sends one JSON message for each newly observed committed event                      |
| `push.title` / `push.priority`          | `Intruvia event` / `5`   | Title up to 100 characters; priority 0–10                                                         |
| `summary.enabled`                       | `false`                  | Independently sends recurring event-count summaries                                               |
| `summary.title` / `summary.priority`    | `Intruvia summary` / `5` | Title up to 100 characters; priority 0–10                                                         |
| `summary.intervalHours`                 | `24`                     | Rolling interval from activation/last successful summary; 1–720 hours                             |
| `pollIntervalSeconds`                   | `5`                      | Worker poll period; 1–300 seconds                                                                 |

The lifecycle-managed worker polls committed ordered event pages using the existing
locked `EventReadSearch` path as a trusted internal reader; it needs no
operator-managed agent privilege. First activation, and re-enabling after a disabled
period, starts at the current event head, avoiding historical or disabled-period
replay. Subsequent pages contain only committed events, and the cursor plus summary
checkpoint are atomically stored in owner-only `data/alerts.state`.

Event sends are best effort: after an HTTP/network failure the cursor still advances, so that individual notification is
not retried; ingestion never waits on or fails because of alert delivery. Failed summaries retain their count and retry
on
later polls.

A successful send followed by a crash before checkpoint persistence can produce a duplicate. Retention gaps and restored
databases whose head is behind the saved cursor resynchronize to the current head with a warning; skipped events are
lost,
and no exactly-once or durable offline-delivery guarantee is made.

Preserve the runtime state with the matching database backup. The full operator procedure is in the
[advanced deployment guide](ADVANCED_DEPLOYMENT.md#optional-http-alerting).

## 11. Verification and release gate

Unit tests cover normalization, schema validation, timestamps, GeoIP partial/missing results, digest equivalence and
authorization decisions. Use deterministic enrichment fixtures and licensed/test MMDB fixtures; tests never need live
MaxMind credentials.

Integration tests use actual Strolch persistence and embedded Jetty: concurrent duplicate requests, Fail2ban and
CrowdSec ingestion, full-batch validation, partial-batch retry recovery, conflicting alert IDs, rollback, restart,
retained receipts, strict read privileges, Origin rejection, session expiry, ordered replay, slow clients, and retention
resync. A crash-window test commits without a dispatcher wakeup and proves catch-up delivery.

Browser end-to-end test: two server credentials submit distinct public-IP fixture events; each produces exactly one
persisted event and visible highlight without refresh; a repeated retry does not produce another pulse. Test overlapping
points, IPv6, unmapped addresses, reconnect between snapshot and stream, reduced motion, and payload text that resembles
HTML.

Test foreground latency with 10 events/second sustained for five minutes, 100-event burst, two browsers and 100,000
retained events; record hardware, browser and measured p95. Backpressure must preserve durable events even if a browser
needs to reconnect.

Release requires completion of the defined MVP scope, successful clean Maven verification, restart/backup/restore
evidence, reproducible deployment, documented credentials/database provisioning, and explicit notification-delivery
limitations. This specification does not claim implementation or tests already exist.

The unified GitHub release body includes a commit-based changelog with commit subjects, short hashes, commit links, and a
comparison link from the latest reachable stable release tag to the synchronized pre-release branch head. Show this
complete changelog before asking the operator to approve the release, then verify the approved branch head and remote
stable-tag history still match the preview before editing release POM versions. A first stable release includes all
reachable commits. Reject shallow history and remote stable tags that are absent locally or do not match the remote;
prerelease and unreachable tags do not define the changelog boundary.

## 12. Reference basis and unresolved implementation details

The user has fixed the scope and stack. This document selects concrete MVP defaults for persistence, retention,
transport and UI to remove ambiguity.

Exact versions and integration APIs are selected in the Maven configuration; the Strolch parameter mapping follows the
supported framework API. Neither decision broadens scope silently.

Strolch's [architecture](https://strolch.li/documentation/architecture/) separates REST, services/commands, searches and
components. Its [transaction documentation](https://strolch.li/documentation/transactions/) describes transaction
outcomes and explicit locking, and [realm documentation](https://strolch.li/documentation/realms/) describes PostgreSQL
persistence configuration.

Consult the pinned release when implementing those mechanisms.
Jetty's [WebSocket server documentation](https://jetty.org/docs/jetty/12/programming-guide/server/websocket.html)
provides the integration reference if a compatible Jetty 12 line is selected. These references were checked on
2026-09-28; they do not select dependency versions for the project.
