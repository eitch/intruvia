# Intruvia — numbered implementation backlog

Version: 2.0 · Date: 2026-12-16

Authoritative contract: [implementation specification](INTRUVIA_SPECIFICATION.md). Execution
ledger: [backlog status](INTRUVIA_BACKLOG_STATUS.md).

## Agent execution rules

1. Read the specification and status before changing code. Work on **one numbered task at a time**. Follow ascending
   task order by default; never start with unmet dependencies.
2. Set that row to `IN_PROGRESS` before editing. Keep changes cohesive and within the task's stated scope. Do not
   implement deferred features.
3. Run the acceptance checks for that task. Record exact commands/results and a commit or artifact reference in the
   status ledger. Planning alone does not complete an implementation task.
4. Mark `DONE` only after all acceptance criteria pass. If blocked, set `BLOCKED`, record the concrete cause and next
   required action, and stop dependent work. Do not invent unavailable Strolch APIs or claim unrun tests passed.
5. Update specification and backlog together if evidence requires a design change. Keep task numbers stable; append new
   tasks rather than renumbering. Any scope expansion requires an explicit user decision.
6. If a task proves too large, add separately numbered follow-ups with explicit dependencies and leave the parent
   incomplete until its acceptance criteria are satisfied. Do not quietly turn it into a broad refactor.

The foundational product and stack decisions are already captured in the specification. Every item below produces or
verifies implementation work, so all start as TODO. Dependencies are minimum prerequisites, not an instruction to run
tasks in parallel.

## 001 — Verify and pin the Strolch runtime baseline

**Dependencies:** None

**Scope:** Inspect an available sibling Strolch project or upstream sample and select compatible Java LTS, Strolch,
JAX-RS provider, Jetty, WebSocket and PostgreSQL driver versions. Record bootstrap, session, privilege and persistence
conventions.

**Acceptance criteria:** Record exact versions and source references in a short architecture decision; compile and start
a minimal Strolch/Jetty compatibility probe; prove the selected API namespace is consistent. If sibling code is
unavailable, record that limitation and use a verified upstream baseline.

**Completion evidence:** Version decision and probe output.

## 002 — Create the Maven modules and application skeleton

**Dependencies:** 001

**Scope:** Create the root POM and core/rest/web/app modules from specification section 2, packaging a minimal static
page and health route.

**Acceptance criteria:** Clean Maven verify succeeds; assembled application starts embedded Jetty and Strolch, serves
the local page, then shuts down cleanly; module dependencies have no cycles and contain no frontend framework.

**Completion evidence:** Build command, result and startup smoke evidence.

## 003 — Define event DTOs and Strolch model mapping

**Dependencies:** 002

**Scope:** Implement the canonical envelope, Fail2ban request/response DTOs, GeoIP status vocabulary, and typed Strolch
model templates for event, receipt and stream state.

**Acceptance criteria:** All section 3 fields have documented storage types/nullability; sequence serializes as a
decimal string; round-trip tests cover IPv6, null coordinates, optional fields and namespaced attributes; publish a v1
API schema and complete event fixture.

**Completion evidence:** Model mapping, schemas and round-trip test results.

## 004 — Configure durable Strolch persistence

**Dependencies:** 003

**Scope:** Wire the selected PostgreSQL persistence, model initialization/migration and repository/search boundary. Keep
access behind Strolch transactions.

**Acceptance criteria:** Real-database integration test writes and reads a model fixture across restart; failed
transaction leaves no partial state; production configuration cannot accidentally use a transient store; tests isolate
their data.

**Completion evidence:** Migration and restart/rollback results.

## 005 — Integrate Strolch PAT machine authentication

**Dependencies:** 002

**Scope:** Reopened by the 2026-09-29 design revision. Replace the custom `MachineCredentials` verifier store and
authentication wiring with Strolch's PAT infrastructure. Inspect the actual resolved framework APIs and existing PAT
tests; use one technical user per reporting server, a protected stable instance-ID mapping and narrowly scoped ingestion
privileges. Delegate verification and token lifecycle to Strolch; adapt only HTTP errors, PAT-only endpoint enforcement
and application identity mapping. Remove obsolete TSV loading/provisioning and custom verification code/tests, update
the architecture decision and README, and preserve historical verification evidence as superseded. Do not implement the
ingestion endpoint (010) or viewer sessions (011) in this task.

**Acceptance criteria:** Real Strolch-issued PATs authenticate through the framework and yield its certificate.
Missing/malformed/invalid/expired/not-yet-valid/revoked PATs and disabled owners yield 401; valid PATs without ingestion
privilege or a server mapping yield 403. Duplicate Authorization headers and viewer-session credentials cannot bypass
the PAT-only boundary. Two technical users resolve distinct configured identities; caller data cannot spoof identity.
Overlapping rotation PATs for one technical user preserve identity; revocation and expiry reject a previously cached PAT
without an Intruvia credential-file reload/restart. Certificates have only intended ingestion privileges and no
viewer/admin access; actual viewer-route isolation is verified in 011/014. No custom verifier store or token
cryptography remains and no secret is logged or returned. Review framework verification/security behavior against the
resolved version and record/resolve any gap rather than silently weakening requirements or adding a parallel verifier.

**Completion evidence:** Framework API/version references, real-PAT HTTP/privilege/lifecycle tests,
provisioning/rotation instructions and fresh full regression results. Earlier custom-token results do not satisfy this
revised task.

## 006 — Implement Fail2ban validation and normalization

**Dependencies:** 003

**Scope:** Validate request shape and limits and map it into the generic event envelope without trusting caller
identity. Separate timestamp-age policy so accepted retries can be checked first.

**Acceptance criteria:** Section 4 valid/invalid boundary cases pass, including unknown fields, oversized input,
IPv4/IPv6 canonicalization, no hostname resolution, timezones and jail bounds; semantic-equivalent payloads have the
same digest; changed payload has a different digest.

**Completion evidence:** Validation table and unit results.

## 007 — Implement local GeoIP enrichment

**Dependencies:** 003

**Scope:** Create a lifecycle-managed MaxMind reader component with deterministic enrichment result mapping and
provenance.

**Acceptance criteria:** Fixture tests cover IPv4/IPv6, non-public addresses, missing records, partial records,
legitimate zero coordinates, missing/corrupt DB; enrichment failure returns a status instead of aborting ingestion;
reader is reused and closed.

**Completion evidence:** Enrichment tests with fixture provenance.

## 008 — Add safe GeoIP database replacement

**Dependencies:** 007

**Scope:** Support staged MMDB replacement and reader swapping; add external geoipupdate configuration examples without
credentials.

**Acceptance criteria:** Concurrent lookup during replacement is safe; invalid replacement retains the working reader;
build/load time and stale state are available to diagnostics; restart without a database remains degraded but usable; no
MMDB or license key is committed.

**Completion evidence:** Replacement/failure tests and update instructions.

## 009 — Implement atomic ingestion and deduplication

**Dependencies:** 004, 006, 007

**Scope:** Create the Strolch ingestion service and command using a serialized stream-state transaction, receipt digest
check and monotonic committed sequence.

**Acceptance criteria:** Concurrent identical submissions produce one event and receipt; conflicts produce no writes;
rollback does not advance committed state; old accepted retries bypass age rejection; retained receipts still resolve
pruned events; enrichment occurs outside the write lock.

**Completion evidence:** Concurrency, rollback and retry integration results.

## 010 — Expose the authenticated ingestion endpoint

**Dependencies:** 005, 009

**Scope:** Wire POST /api/v1/fail2ban/events, body/media limits, rate limits and consistent error/response DTOs.

**Acceptance criteria:** HTTP tests demonstrate 201/200/400/401/403/409/413/415/429/503 as specified; a DB failure is
never acknowledged as success; Retry-After is present for limits; identity is derived from the Strolch PAT certificate
and configured technical-user mapping, the service uses that certificate for authorization, and errors contain no
secrets.

**Completion evidence:** HTTP contract test results.

## 011 — Add authenticated viewer sessions

**Dependencies:** 002, 005

**Scope:** Integrate Strolch viewer authentication, cookie sessions, login/logout, CSRF protection and event:read
authorization using the verified project convention.

**Acceptance criteria:** Session cookie flags and same-origin rules are verified; machine PATs cannot authenticate
viewer routes even via Bearer headers; unauthorized users cannot view events; logout/expiry invalidates the shared
session validation used by future sockets; no credential is stored in browser localStorage.

**Completion evidence:** Session, CSRF and authorization test results.

## 012 — Implement bounded snapshots and cursor history

**Dependencies:** 004, 009, 011

**Scope:** Add snapshot and paginated read endpoints with canonical event DTOs, stable high-water marks and sequence
cursors.

**Acceptance criteria:** Snapshot is consistent during concurrent ingestion; page traversal has no duplicates or skipped
retained events; limit bounds, malformed/ahead cursors and expired cursors return specified results; browser-safe string
sequences are preserved.

**Completion evidence:** Concurrent snapshot and pagination results.

## 013 — Implement bounded retention and receipt cleanup

**Dependencies:** 009, 012

**Scope:** Add age/capacity pruning of a contiguous event prefix, atomic minAfter advancement, independent receipt
expiry and receipt-capacity rejection.

**Acceptance criteria:** Time-controlled tests prove age and count bounds, replay 410 behavior, duplicate resolution
after event pruning, unexpired receipt preservation, and 429 when receipt capacity is full; concurrent reads/pruning
never silently skip deleted ranges.

**Completion evidence:** Retention and concurrency test results.

## 014 — Implement the ordered WebSocket event stream

**Dependencies:** 010, 011, 012, 013

**Scope:** Add authenticated Origin-checked stream endpoint, durable replay/tailing, commit wakeup plus catch-up
polling, bounded outbound queues and session invalidation.

**Acceptance criteria:** Protocol tests prove ascending replay then live delivery across the snapshot connection gap;
commit without wakeup still delivers; expired cursors request resync; slow-client overflow disconnects without blocking
ingestion; invalid Origin and expired sessions are rejected/closed; machine PATs cannot authenticate a WebSocket
connection; no client command changes server state.

**Completion evidence:** Protocol, crash-window and backpressure results.

## 015 — Build the viewer shell and initial map

**Dependencies:** 011, 012

**Scope:** Package pinned Leaflet and a licensed local world-boundary dataset; build login, world map, recent list,
rolling-window labels, safe popups and unmapped states in Vanilla JS.

**Acceptance criteria:** Initial authenticated snapshot renders at most 1000 events without live pulses;
partial/unmapped data is readable; malicious-looking text stays inert; dataset/library attribution is visible and
documented; page works without external tile requests.

**Completion evidence:** Browser screenshots and snapshot/security smoke results.

## 016 — Add immediate per-event visual highlighting

**Dependencies:** 014, 015

**Scope:** Apply event.created frames to the shared model and display three-second marker/list highlights, overlap
handling, off-screen action and reduced-motion behavior.

**Acceptance criteria:** Each unique geolocated event starts its own visible indication on arrival; repeated frames do
not repulse; overlapping points retain event identities; unmapped events highlight in the list; eviction enforces
1000-event bound; foreground receipt-to-highlight p95 is measured against 100 ms.

**Completion evidence:** Browser tests/video or screenshots and latency measurements.

## 017 — Implement browser reconnect and resynchronization

**Dependencies:** 016

**Scope:** Persist cursor in page memory only after applying events; add heartbeat/disconnection handling, bounded
jittered reconnect, replay deduplication and expired-cursor snapshot recovery.

**Acceptance criteria:** Browser tests inject disconnects before/after commit and between snapshot and stream without
losing retained events; duplicates never animate twice; expired/ahead cursor forces visible resnapshot; logout stops
reconnect; hidden-tab behavior and new-event count match section 7.

**Completion evidence:** Reconnect and session-expiry end-to-end results.

## 018 — Ship the Fail2ban action and notification helper

**Dependencies:** 010

**Scope:** Create the additive action template and Python helper with protected Strolch PAT-file loading and Bearer
tokenId:tokenValue transmission, stable UUID/timestamp per invocation, JSON encoding, verified HTTPS and bounded
retries.

**Acceptance criteria:** Mock-server tests prove same payload across retries, 429/5xx/network retry policy, no retry for
other 4xx, overall deadline and safe argument encoding; action installation preserves existing ban action and only
actionban notifies; long-outage loss limitation is explicit.

**Completion evidence:** Helper tests and isolated Fail2ban action smoke evidence.

## 019 — Complete runtime configuration and diagnostics

**Dependencies:** 008, 010, 013, 014

**Scope:** Add validated configuration defaults, safe health endpoints, protected diagnostic counters, request IDs and
graceful shutdown behavior.

**Acceptance criteria:** Missing required settings fail clearly; GeoIP degraded mode remains ready; unavailable DB fails
readiness; secrets/raw payloads never enter logs; shutdown commits or rolls back writes and closes sockets/readers;
queues/logs stay bounded.

**Completion evidence:** Configuration, health and shutdown tests.

## 020 — Verify the full MVP and capacity targets

**Dependencies:** 017, 018, 019

**Scope:** Run the full integration/browser suite against real Strolch persistence and the release runtime; measure the
stated baseline workload.

**Acceptance criteria:** Two server identities produce persisted events and immediate map highlights;
retry/restart/crash/GeoIP failure/IPv6/unmapped/overlap/reduced-motion scenarios pass; run 10 events/s for five minutes
plus 100-event burst with two browsers and 100,000 retained events; record p95 end-to-end <=1 s, hardware and any
failures. Fix defects within their owning task before marking DONE.

**Completion evidence:** Reproducible validation report with measurements and limitations.

## 021 — Document and verify deployment and recovery

**Dependencies:** 018, 019

**Scope:** Write installation, TLS proxy/WSS, PostgreSQL, viewer and technical-user provisioning, scoped Strolch PAT
issuance/expiry/rotation/revocation and stable instance-ID mappings, GeoIP updates, Fail2ban setup, retention,
backup/restore and troubleshooting instructions.

**Acceptance criteria:** A clean-environment rehearsal follows the guide without hidden steps; secrets are placeholders;
backup/restore preserves events/receipts/stream state; older-backup cursor recovery works; data-loss limits and deferred
features are stated.

**Completion evidence:** Deployment and restore rehearsal records.

## 022 — Perform the MVP release review

**Dependencies:** 020, 021

**Scope:** Audit implementation against every specification section, dependency pins, documented defaults and backlog
evidence; package the reproducible distribution.

**Acceptance criteria:** Clean Maven verify and documented browser suite pass on release revision; no unresolved MVP
defects or silently added broader features; tasks 001–021 are DONE with evidence; release notes identify operational
limits and exact artifact/version.

**Completion evidence:** Release revision, artifact checksums and final acceptance checklist.

## 023 — Package a Compose deployment bundle

**Dependencies:** 022

**Scope:** Add a published-image Docker Compose deployment bundle and sanitized versioned runtime tarball for
administrators. Support first-start runtime and schema provisioning from protected templates without replacing existing
state; isolate the private app/database networks; retain a replaceable HTTPS/WSS proxy; and document lifecycle,
credentials, offline PAT operations, upgrades and coordinated recovery. Preserve the Java distribution and standalone
deployment path. Provide a no-argument build-and-push workflow for the changeable `images.strolch.li/intruvia` image
constant, deriving the image and bundle version from the root Maven POM; registry login remains a prerequisite.

**Acceptance criteria:** Jetty uses a validated `INTRUVIA_BIND_ADDRESS` with loopback default; a Java 25 unprivileged
image copies only the prebuilt application and dependency JARs, with offline privilege tooling packaged in the
application JAR. The bundle supplies allowlisted runtime templates separately. A fresh runtime and verified-empty
database initialize exactly once with independent privilege secrets and an enabled Viewer using an owner-only password
file; interrupted, unsafe, partial or existing state fails closed without leaking secrets or replacing data. Compose
uses PostgreSQL 18 with persistent storage, readiness-gated startup, separate database administrator/application
credentials and no published app/database ports. The bundle preserves TLS/WSS through a minimal replaceable proxy,
protects persistent runtime/log/proxy state, and survives restart and image upgrade without replacing existing state.
No-argument release scripts derive the version from the root POM and use the single changeable
`images.strolch.li/intruvia` constant; image building/pushing runs `mvn clean package -DskipTests` by default, while
`--with-tests` opts into the PostgreSQL-backed Maven verification, and prior registry login is required. Skipping tests
is not release acceptance: full `scripts/verify-postgresql.sh` and required acceptance checks must pass before handoff.
The tarball excludes deployed data/secrets, preserves executable modes and licenses, and emits a checksum; explicit
references remain available for isolated tests. The admin guide covers setup, proxy/origin, DB credential rotation
limits, stopped-app PAT management, optional post-install tasks, upgrades and matching DB/runtime backup/restore. JUnit
and `scripts/verify-postgresql.sh` pass; image contents, archive, Compose configuration, clean local-image startup,
fresh/restart/failure-injection, HTTPS/WSS, viewer login, port isolation, PAT and restore checks are recorded, with
unavailable publication/public-CA checks stated as blockers or unrun.

**Completion evidence:** Exact test/build/rehearsal commands and outputs, image identity, sanitized archive/checksum
audit, and explicit release blockers or unrun checks in the status ledger.

**Arbitrary application UID/GID follow-up:** Allow the Compose deployer to select the application container's numeric
UID and GID through the reviewed `.env` template, retaining `10001:10001` as the default. Keep PostgreSQL and proxy
identities unchanged. The application image must allow arbitrary non-root users to read and traverse immutable
application files while runtime state and sensitive files remain private. A root-only, one-shot preparation service may
set ownership for fresh application bind-mount roots using validated numeric UID/GID values; invalid values must fail
clearly and must not be interpreted through shell expansion. Changing `.env` must never recursively rewrite existing
runtime ownership: document a stopped, backed-up, explicit ownership migration and leave existing data untouched
automatically. Preserve standalone deployment. Extend archive-template validation, image checks, and Compose
fresh-start/restart/offline-operation checks to cover default and custom identities, invalid values, and private state.

**Completion evidence:** Exact script syntax/tarball regression results, Java/Maven toolchain and build results,
resolved Compose/invalid-value checks, default/custom identity image and startup/restart/offline-operation results,
ownership/mode evidence, documentation checks, and explicit unavailable or unrun checks in the status ledger.

## 024 — Automate GitHub source releases and announcements

**Dependencies:** 022

**Scope:** Add an explicitly approved release script that updates all five reactor POM versions to the selected release
version, verifies the release revision, commits and creates an annotated tag, pushes the branch and tag, creates the
GitHub release, advances and pushes the next SNAPSHOT version, and publishes a Mastodon announcement. Document
prerequisites, credentials, verified gates, separation from task 023 deployment publication, and recovery from partial
external failures.

**Acceptance criteria:** For the separate source-only workflow, the script requires explicit release and next-SNAPSHOT
versions, reviewed GitHub release notes and Mastodon text; validates the configured branch/remote, clean synchronized
worktree and absent tag before editing; and requires explicit release-gate approval before remote publication. It
verifies all five POM versions and rebuilds the release distribution with `mvn clean package -DskipTests` by default;
`--with-tests` opts into the existing PostgreSQL-backed verification against the release version before creating an
annotated tag and non-forced pushes. Skipping tests does not itself constitute release acceptance: required product and
operational release gates must still pass before handoff. It uses authenticated GitHub tooling and a Mastodon token that
is never placed in command arguments; stops on the first failure without retrying, rolling back or duplicating a public
action; reports completed actions and manual recovery steps; supports an empty release commit when the release version
equals the current version. Isolated tests cover successful order, both build modes, invalid arguments and failure gates
without real GitHub/Mastodon publication. Documentation states that task 023's Docker image/bundle checks are separate
and unresolved blockers are not release approval.

**Unified release follow-up:** For `patch`, a current `MAJOR.MINOR.PATCH-SNAPSHOT` releases as the same numeric version;
a plain version increments its patch. `major` and `minor` retain their component increments and lower-component resets.
After release, the workflow prepares the following patch `-SNAPSHOT`, so consecutive patch releases advance one version
at a time. Before changing POMs, it displays the build mode, version, Git branch/tag pushes, image tags, GitHub assets
and next-SNAPSHOT transition, then asks once for release-gate approval using `[Y/n]` (Enter accepts). `no`, invalid
input and EOF stop without changing POMs or Git refs. Isolated tests cover snapshot/plain/major/minor versions,
consecutive patches, Enter/yes approval, cancellation and preflight failures without external publication.

**Unified release Mastodon follow-up:** The combined release workflow requires an HTTPS Mastodon origin and access token.
Unless `MASTODON_TEXT_FILE` supplies a reviewed UTF-8 override, it generates the default announcement from the selected
version and configured GitHub upstream, including the `vVERSION` release URL. It validates and captures the message
before displaying it in the existing approval plan, then posts that exact message once as the final action after the
next-SNAPSHOT push.

The token must reach `curl` through standard input configuration, never its arguments; invalid settings stop before
release changes. Keep the existing single approval gate and reject a GitHub repository change after approval. If posting
fails, report prior completed actions and direct the operator to inspect the account before any manual retry, since the
server may already have accepted the post.

The separate source-only workflow continues to require reviewed text. Isolated release tests cover generated and
overridden text, release URL/version selection, publication order, invalid inputs, cancellation and post failures
without real Mastodon publication.

**Completion evidence:** Exact isolated test, syntax, whitespace and Maven verification commands/results; reviewed
release instructions and explicitly listed unrun external publication checks.

## 025 — Generate and recover initial account passwords without plaintext files

**Dependencies:** 023

**Scope:** Replace the Compose first-start viewer password file with a high-entropy administrator password generated in
process memory, hashed through Strolch's configured encryption handler without writing plaintext to disk or passing it
in process arguments. Display it once on the attached console only after initialization succeeds. Add a packaged offline
reset command that holds the runtime lock and atomically changes only the initial account password hash. Preserve
already initialized installations, standalone deployment behavior, and any pre-existing legacy password files; do not
delete legacy files automatically.

**Acceptance criteria:** A new Compose installation requires no viewer password file or password-file environment
variable. The generated administrator password is not persisted in a plaintext file, environment, process arguments or
Docker application logs; it is printed exactly once after the initialized marker is committed, and `admin` can
authenticate with viewer and administrative roles. Restart does not generate or print another password and does not
change existing privilege files. The reset command refuses to run while the application owns the runtime lock, rejects
missing/ambiguous initial-account records, atomically replaces only the initial account hash, preserves all other users,
and prints the replacement only after success; the new password works and the old one fails. Initialization/reset
failures disclose no password and preserve fail-closed state. Compose foreground-start instructions, non-retention of
the one-time output, reset/recovery, legacy-file handling and the limitation that published `0.0.2` images do not
contain this change are documented. Unit, PostgreSQL-backed process and Compose startup checks cover success, restart,
reset, lock contention, ambiguous users and failure paths; the Maven verification, script syntax, Compose smoke and
whitespace results are recorded.

**Completion evidence:** Exact verification commands/results, startup/reset output and authentication evidence, plus
explicit unrun checks and compatibility/release limitations in the status ledger.

## 026 — Allow HTTP origins and persist actionable startup diagnostics

**Dependencies:** 023, 025

**Scope:** Accept valid HTTP and HTTPS viewer origins so local and private-network deployments can be tested without a
certificate; HTTPS remains recommended for exposed deployments, while TLS termination belongs to the operator. Preserve
exact Origin/CSRF checks and set session-cookie Secure according to the configured scheme. Record actionable,
secret-safe stage and failure details for provisioning and startup in the protected persistent application log, while
keeping the one-time administrator password and Docker stdout/stderr out of persistent logs. Document origin syntax,
HTTP's transport risk, and where to find diagnostics.

**Acceptance criteria:** HTTP and HTTPS origins with valid authorities are accepted; malformed origins, credentials,
paths, query strings, fragments, and invalid ports are rejected with an explicit configuration diagnostic. HTTP cookies
are not marked Secure and HTTPS cookies remain Secure; Origin/CSRF enforcement is unchanged. Initialization and startup
failures include the failed stage and useful safe diagnostics in the protected application log without leaking
passwords, database credentials, tokens, or arbitrary untrusted exception text; recovery remains fail-closed and
existing initialized state is not silently changed. Compose HTTP testing and TLS risk, origin syntax, log location, and
one-time-password non-retention are documented. Origin unit/session tests, provisioning diagnostics tests with secret
canaries, targeted PostgreSQL-backed process/session tests, Maven/build verification, Compose HTTP configuration checks,
and whitespace checks pass; exact results and unrun checks are recorded in the ledger.

**Completion evidence:** Exact test/build/Compose commands and results, diagnostics confidentiality evidence, HTTP/HTTPS
authentication and cookie evidence, and explicit unrun checks in the status ledger.

**Local-storage follow-up:** The release tarball contains empty, protected `state/postgres`, `state/runtime`,
`state/app-logs`, `state/caddy-data` and `state/caddy-config` directories. Compose uses only explicit bind mounts with
missing-path creation disabled; app-owned paths are initialized before database/application startup without recursively
changing existing contents. Archive tests verify entries and modes, Compose tests verify all mounts and
fresh/restart/persistence behavior, and the guide documents a stopped, backed-up migration from the prior named volumes.
Existing bundles and published images remain unchanged.

**First-install administration follow-up (supersedes the earlier viewer-only/manual-provisioning acceptance above):** A
fresh Compose runtime provisions one high-entropy initial `admin` account with `Viewer`, `Admin` and `TokenOperator`
roles; its password is displayed once after initialization. The authenticated browser UI creates, updates and removes
viewer accounts, provisions Producer users with scoped `event:ingest` PATs, manages unique stable machine-to-instance
mappings, and rotates/revokes tokens without direct runtime-file edits. Mutations require the admin privilege and
exact-origin/CSRF checks; viewer-only sessions are denied. Identity changes are atomically persisted with owner-only
permissions and immediately affect ingestion. Creation failures roll back partial user/token/mapping state where
possible; existing initialized installations are never automatically elevated or overwritten. Integration tests cover
administrator login, viewer denial, CSRF, account/password operations, narrowly scoped tokens, mapping persistence
across restart, token revocation and cleanup; exact test and build evidence, including unavailable checks, is recorded
in the ledger.

## 027 — Publish version-qualified Docker tags

**Dependencies:** 023, 024

**Scope:** Publish the application image under major, minor, and full patch-version tags in both the standalone image
workflow and the unified release workflow. Preserve any version qualifier, including `-SNAPSHOT`, on all three
version-derived tags. Also publish non-SNAPSHOT versions as `latest`; never publish a SNAPSHOT image as `latest`.

**Acceptance criteria:** A valid `MAJOR.MINOR.PATCH` POM version produces major, major.minor, and full-version tags; a
qualified version keeps its qualifier on each version-derived tag. A version without a `-SNAPSHOT` suffix also produces
a `latest` tag, while SNAPSHOT suffix matching is case-insensitive and never produces `latest`. The image is built once
and all applicable references are tagged and pushed. Invalid versions fail before build/publication. The unified release
still checks that the immutable full-version image does not already exist, and reports successfully pushed tags if a
later push fails. Isolated tests cover stable and SNAPSHOT versions, build/tag/push order, invalid versions and failure
short-circuiting; release documentation and README describe the tag policy and mutable `latest` recovery. Record exact
checks and unrun external publication checks in the status ledger.

**Completion evidence:** Exact isolated test, shell syntax and whitespace commands/results; explicit confirmation that
no real image was published.

## 028 — Simplify deployment onboarding and Fail2ban setup

**Dependencies:** 018, 021

**Scope:** Make the deployment guide a concise release-bundle installation procedure: download and verify the versioned
GitHub archive, unpack it, set fresh database passwords and the public origin, pull the paired image, initialize the
database and administrator, then start all services. Make the attached first-start command exit successfully after
printing the one-time administrator password, while initialized starts continue serving normally. Keep operational
exceptions, recovery and troubleshooting after the happy path; retain the guarded Fail2ban setup and its packaged
installer.

**Acceptance criteria:** Deployment documentation follows the user's release flow in order: download the versioned
bundle and checksum, verify and unpack it, generate distinct PostgreSQL passwords with the simple documented OpenSSL
commands, set `INTRUVIA_PUBLIC_ORIGIN`, pull the release image, run `docker compose up -d --wait db`, run
`docker compose run --rm --no-deps -T app` to initialize and capture the one-time administrator password, and then run
`docker compose up -d`. No build, Python setup script, or extra first-start command is required. The first-start app
command exits zero only after successful provisioning and password output, releasing its runtime lock; initialized runs
continue to serve normally and do not print another password. Tests verify first-run exit, one-time password, successful
subsequent service startup/login, persisted state and recovery behavior. HTTPS and secret-handling cautions remain
beside setup; existing Fail2ban guidance/installer, standalone deployment, backup/restore, operational exceptions and
troubleshooting remain documented. The guarded Fail2ban setup preserves the default firewall action, warns about
existing `jail.d` files that may override its SSH configuration, and refuses unsafe or conflicting managed targets
without overwriting unrelated files or leaking secrets. Record exact checks and unrun checks in the status ledger.

**Completion evidence:** Exact first-start and PostgreSQL/Compose acceptance checks, Fail2ban tests and package/archive
checks, documentation/link/shell-syntax checks, and confirmation that normal setup precedes troubleshooting and recovery
guidance in the status ledger.

## 029 — Downloadable Fail2ban onboarding

**Dependencies:** 018, 023, 028

**Scope:** Serve a self-contained Fail2ban setup from the Intruvia host, authenticated by the machine's ingestion token,
and show an installation command next to newly issued tokens in the administration UI. Document the same flow and retain
manual setup for custom configurations.

**Acceptance criteria:** A scoped, mapped, active producer PAT can download the packaged installer; missing, invalid,
insufficient and revoked credentials are rejected. The UI provides a short, copyable command without embedding the
token; it downloads a credential-free public launcher to a private temporary file, requires HTTP 200 over verified
HTTPS, and runs it only after the complete download. The launcher reads the token through a hidden controlling-terminal
prompt and uses it only for the authenticated installer download and root setup input. Keep the installer endpoint
machine-authenticated; expose only the credential-free launcher. The default setup creates a separate
`/etc/fail2ban/jail.d` SSH configuration, enables `sshd` without requiring an already-running jail, and resolves its
action using Fail2ban's file precedence and jail-specific-over-default precedence. It supports `%(action_)s` and
`%(action_mwl)s`, adds Intruvia after the preserved action, and leaves unrelated jail and `fail2ban.d` settings
untouched. Present readable sections for proposed changes, existing files/load-order warnings, restart impact,
confirmation and success verification; Enter accepts defaults and `n` cancels. Reuse identical managed files on rerun,
safely reuse/rotate the protected PAT, and refuse unsafe paths, modified/conflicting managed targets and unsupported
custom actions without overwriting unrelated configuration. Validate and reload Fail2ban, verify the `sshd` action list,
and, only if a successful reload leaves Intruvia absent, restart and verify only `sshd`. If rollback is needed after a
targeted restart, remove only owned files and restart `sshd` to restore the previous configuration; restore the prior
PAT only when rollback is confirmed, otherwise retain a usable credential. Warn that the targeted restart can
temporarily remove and restore bans and that restored bans do not notify Intruvia. Provide actionable, secret-safe
failure diagnostics. Cover endpoint authorization, launcher/installer packaging, command length and presentation,
supported custom defaults, terminal/token security, defaults/cancellation, configuration warnings, idempotency,
successful setup and failure/rollback paths. Record exact checks and unrun checks in the ledger.

**Completion evidence:** Focused HTTP, installer, UI and packaging checks and exact results in the status ledger.

## 030 — Machine-first provisioning and long-lived tokens

**Dependencies:** 005, 023, 029

**Scope:** Simplify machine creation to a required, administrator-chosen machine ID, defaulting the Strolch username and
instance ID to that stable value and the token name to its first 64 characters. Keep optional overrides for all three
derived values. Allow token issuance and rotation for 1–3650 days or explicit practical non-expiry, without changing
existing API field names or mappings.

**Acceptance criteria:** The admin form needs only a valid machine ID by default; advanced optional overrides can be
changed independently, retain entered values, and reset after successful creation. A human-readable machine ID is used
as the default stable instance ID; it is not randomly regenerated and changing an existing mapping remains an explicit
operation. Both token creation paths reject malformed/out-of-range values, accept 1–3650 days, and treat 0 as practical
non-expiry using the documented 9999-12-31 UTC sentinel required by Strolch. Token listings clearly distinguish this
sentinel from ordinary expiries. Tests verify default and override behavior, token metadata, authentication, persistence
across restart, and revocation. Documentation explains stability, the sentinel's finite end date, and the increased
exposure risk and continued revocability of long-lived tokens.

**Completion evidence:** Exact admin browser and PostgreSQL-backed token lifecycle checks, build/lint results,
documentation checks, and any unrun checks in the status ledger.

## 031 — Usable access administration

**Dependencies:** 023, 029, 030

**Scope:** Redesign access administration as clear, separate user and machine lists with tabs. Keep existing account and
machine operations, make each machine's Fail2ban installation command available after creation, and make token rotation
easy to find. Preserve one-time token disclosure and existing secure installation command generation.

**Acceptance criteria:** Accessible tabs separate user and machine lists, with creation and management actions available
without obscuring the lists. Every listed machine offers the token-free installation command on HTTPS and clear HTTPS
guidance otherwise; explain that an unrecoverable token must be newly issued. Token rotation is readily available,
continues to show its secret only once, and preserves existing API and identity behavior. Browser tests cover tabs,
subsequent installation access, rotation, secret lifecycle and HTTP/HTTPS handling; document the workflow and record
exact checks and limitations.

**Completion evidence:** Focused browser/UI checks, build and documentation results, and any unrun checks in the status
ledger.

## 032 — Refresh the Intruvia web interface

**Dependencies:** 031

**Scope:** Redesign the existing Vanilla JavaScript login, event viewer, map, recent-event list and
access-administration screens with a cohesive, responsive visual system. Add a compact event summary and visual styling
hooks while preserving existing behavior, API contracts, IDs, labels, accessibility semantics and security boundaries.
Use local assets and system fonts only; do not add inline styles or external dependencies.

**Acceptance criteria:** Login, viewer and administration have a polished, consistent appearance at desktop and mobile
widths, including clear status/notice treatments, readable event rows, map and Leaflet controls, admin tabs/cards and
primary/secondary/destructive actions. The event summary reports rolling-window event count, mapped count, unique source
IPs and servers. Existing IDs and button labels, safe text rendering, `[hidden]` behavior, reduced-motion support,
keyboard focus visibility, admin tab behavior and direct `details` children of the user/machine panels remain intact. No
external fonts/CDNs or inline style attributes are introduced. Existing application/browser checks and the Fail2ban
installer UI test pass; capture visual evidence for login, viewer and administration, and record exact checks and any
unrun checks in the status ledger.

**Completion evidence:** Exact focused browser, UI and package checks, screenshots for the three screens, and any unrun
checks recorded in the status ledger.

## 033 — Clarify user and machine administration

**Dependencies:** 032

**Scope:** Present users and machines as readable tables with a polished title and description, and move creation,
details and management into accessible overlay dialogs. Preserve all existing account, machine, token and Fail2ban
installation behavior.

**Acceptance criteria:** The administration page has a clear heading and description, with separate user and machine
table panels, descriptions, item counts and create actions. Each row opens an overlay detail dialog that supports the
existing account/machine operations and reports action status. Creation forms are native dialogs; edit/detail actions
use safe text rendering. Confirmations use a shared in-page dialog rather than browser prompts, with cancellation
preserving entered values, correct initial focus for destructive actions, Escape cancellation and focus restoration;
dialogs never stack. Existing API contracts, self-disable/delete restrictions, admin-delete restrictions, machine-token
removal restrictions, one-time secret protection, install command behavior and abort-on-destroy semantics remain intact.
Missing machines and unassigned instance IDs have clear status labels. Tables become cards on mobile without horizontal
overflow. Unit and browser checks cover formatting, table rendering, dialog behavior, mobile layout and every existing
admin action; existing admin, UI-redesign and Fail2ban installer checks pass, and screenshots plus exact results are
recorded in the status ledger.

**Completion evidence:** Exact Node, browser, Maven/package and whitespace checks, screenshots for the administration
interface, and any unavailable or unrun checks recorded in the status ledger.

## 034 — Show GeoIP database status in administration

**Dependencies:** 008, 031

**Scope:** Add an administrator-only GeoIP panel showing configured/available state, database metadata, known network
count, build and last-load times, age/staleness, update status and lookup outcomes. Count database networks in the
background on startup, while counting validated replacement candidates during their existing full validation pass. Keep
the existing operator diagnostics contract unchanged and do not expose filesystem paths.

**Acceptance criteria:** The GeoIP component exposes an immutable, lock-consistent status snapshot with
configured/available flags, edition, description, IP version, languages, node/network counts, build/load times, age,
stale threshold/state, update interval/failure state/time and counters by `GeoStatus`. Initial counting does not delay
startup, is interruptible and its result is discarded if its reader has been replaced; replacement count is available
immediately after a successful swap. A protected `GET /api/v1/admin/geoip` returns uncached JSON to administrators,
denies anonymous sessions and viewer-only sessions, and contains no local paths or exception details. The administration
UI adds an independently loaded/refreshed GeoIP tab, handles unavailable/unconfigured/error states, and renders all
status values as text. Core tests cover asynchronous and replacement counts, metadata, counters, update failures and
unconfigured state; REST integration tests cover 401/403/200; pure UI-format tests cover counts, age and status labels.
README and developer reference document the panel and endpoint; exact checks and any unavailable tests are recorded in
the ledger.

**Completion evidence:** Focused core, REST/application integration and Node tests, relevant Maven verification,
documentation review, and whitespace checks, with exact commands/results and any unrun checks recorded in the ledger.

## 035 — Persist viewer sessions by default

**Dependencies:** 011, 021

**Scope:** Enable Strolch viewer-session persistence in shipped runtime templates and first-start provisioning. Preserve
existing operator-owned runtime configurations and document the manual change for existing deployments.

**Acceptance criteria:** New and first-start-provisioned `PrivilegeConfig.xml` files contain exactly one
`persistSessions=true` parameter. Viewer sessions survive application restarts by default; operators can disable this by
setting the parameter to `false`. Existing runtime configuration is not rewritten automatically. Manual provisioning and
coordinated backup documentation explain the protected `config/sessions.xml` file and its live session tokens. Unit and
PostgreSQL-backed provisioning checks pass where available, and exact results and unavailable checks are recorded in the
ledger.

**Completion evidence:** Exact focused unit and integration test results, relevant Maven verification, documentation
review, and whitespace checks, including explicit unrun checks.

## 036 — Add a security metrics dashboard

**Dependencies:** 012, 015, 034

**Scope:** Add an authenticated dashboard over retained security events with totals, most active
IPs/countries/cities/jails/servers, GeoIP outcomes, time windows and hourly activity. Add a protected metrics API using
the existing event-read privilege, a dashboard view with automatic refresh, and clear map/dashboard navigation; the
Intruvia brand navigates to the map.

**Acceptance criteria:** Core aggregation is deterministic and covers totals, unique values, rankings, first/last
occurrence, last-24-hour and last-7-day totals, GeoIP status counts and 24 hourly buckets; absent country/city data is
excluded from those rankings, and future events do not enter hourly buckets. `GET /api/v1/events/metrics` rejects all
query parameters, requires viewer authentication and `event:read`, returns no-store JSON, and maps invalid/unavailable
results to 400/503. Dashboard rendering uses text-only DOM APIs, displays useful empty/loading/error states, treats
401/403 as an ended session, aborts timed-out work and refreshes only while visible. The brand navigates to the map and
accessible navigation switches between map and dashboard without breaking administration or login/logout. Core unit
tests cover aggregation edge cases, REST integration tests cover 401/403/200/400 and seeded GeoIP metrics, and Node
tests cover dashboard formatting; relevant module tests and PostgreSQL-backed `EventReadIT` pass where available.
README, developer reference, and exact checks/unrun checks are recorded in the status ledger.

**Completion evidence:** Exact focused core, REST/application integration and Node test results, relevant Maven
verification, documentation review, and whitespace checks, including explicit unrun checks.

## 037 — Add configurable HTTP alerting

**Dependencies:** 002, 004, 012

**Scope:** Add optional HTTP delivery for each newly committed event, recurring summaries on a configurable interval, or
both. Support Gotify's message endpoint and other JSON HTTP services with a configurable endpoint and optional
authentication header; do not add an unauthenticated public API or database schema. Task 038 supplies the protected
administration UI for these settings.

**Acceptance criteria:** Alerting is disabled by default and existing runtimes remain valid without new files. When
enabled, configuration validates an HTTP(S) endpoint, optional safe authentication header, independent push/summary
switches, title/priority and a 1–720 hour summary interval. A lifecycle-managed background worker polls committed event
pages through the existing locked trusted `EventReadSearch` path; no operator-managed agent privilege is required.
First activation starts at the current head, so old retained events are not replayed. Gotify-compatible JSON contains
`title`, `message` and numeric `priority`. HTTP uses bounded timeouts, does not follow redirects, never logs
URL/credentials/response bodies/event details, and failures never block ingestion. Persist cursor and summary checkpoint
atomically in protected runtime state; retry failed summaries, while per-event delivery remains best effort. Retention
gaps and restored database cursors resynchronize safely with warnings, and crash-window loss/duplication bounds are
documented. Tests cover validation, HTTP payload/authentication, mode combinations, interval boundaries, failures,
restart, cursor gaps, and application lifecycle. README, deployment guide, implementation specification, backlog status
and exact verification results are updated.

**Completion evidence:** Focused JUnit and local-HTTP tests, application integration where PostgreSQL is available,
Maven verification, documentation review, and whitespace checks, with exact commands/results and any unrun checks.

## 038 — Configure HTTP alerting in the administration UI

**Dependencies:** 032, 037

**Scope:** Let an administrator configure, enable, disable, and update the optional HTTP event pushes and recurring
summaries entirely from the existing administration UI. Do not require manual backend configuration or an application
restart.

**Acceptance criteria:** An administrator-only, same-origin/CSRF-protected settings API returns non-secret alert
settings and accepts validated updates; stored authentication credentials are never returned, and the UI has explicit
keep, replace, and clear behavior. Valid updates are persisted in protected runtime storage and applied immediately,
with invalid input or persistence failures leaving active settings unchanged. Enabling after a disabled period starts at
the current event head; disabling advances the checkpoint so events observed while disabled are not delivered later.
Internal alert polling reuses the event stream lock/read semantics without requiring an operator-managed agent
privilege. Accessible administration controls cover endpoint/authentication, independent push and summary modes, titles,
priorities and intervals. Deployment documentation no longer asks administrators to edit backend files.
REST/authentication, settings persistence/secrets, reconfiguration, disabled-period cursor handling, no-agent-privilege
polling, and UI syntax/tests are verified; exact checks and any unrun checks are recorded in the ledger.

**Completion evidence:** Focused settings and lifecycle tests, PostgreSQL-backed authenticated API/delivery integration
where available, Node checks, relevant Maven verification, documentation review, and whitespace checks, including
explicit unrun checks.

## 039 — Simplify the header account controls

**Dependencies:** 032

**Scope:** Keep Map and Dashboard navigation directly visible and group Administration and Log out in a compact account
disclosure under the signed-in username. Preserve existing actions and authorization boundaries while modernizing the
responsive top-right header.

**Acceptance criteria:** The native account disclosure is keyboard accessible and closes on outside interaction, Escape,
navigation, and session changes; Escape restores focus to its trigger. Administration remains hidden unless the existing
administrator check succeeds, and administration state is indicated when active. The header and menu fit 320px screens
and safely truncate long usernames. Existing Map, Dashboard, Administration, Log out, session, and navigation behavior
remains intact. Focused Node tests cover close/focus behavior, and Chromium checks viewer/admin access, dismissal, focus
and 320px overflow. All web Node tests, the project build, JavaScript syntax checks, README guidance review, and
whitespace checks are recorded, including any unavailable checks.

**Completion evidence:** Exact focused/full Node results, Maven reactor and application-integration results, Chromium
account-menu/320px checks, JavaScript and shell syntax, documentation review, and whitespace checks are recorded in the
ledger, including subsequent unrelated-worktree verification failures.

## 040 — Add IP lookup links to event details and alert pushes

**Dependencies:** 015, 037

**Scope:** Make CrowdSec Threat Intelligence and Shodan lookups directly available from Intruvia's shared event details
and HTTP event notifications. Keep external lookup destinations fixed and do not send any requests to third parties
automatically.

**Acceptance criteria:** Event details in both the map and timeline provide accessible links to CrowdSec CTI and Shodan
for valid IPv4 and IPv6 addresses. HTTP event pushes append the same links and enable Gotify Markdown rendering only for
event notifications that include validated IPs; recurring summaries and test notifications retain their existing plain
messages and payload shape. All event-derived Markdown is escaped, links encode IPs as path segments, web anchors are
built with DOM APIs and use `noopener noreferrer`, and invalid/missing addresses do not produce links. README and
implementation specification document that a user click discloses the IP to the selected external provider and that
generic JSON consumers may display Markdown literally. Focused Java tests cover IPv4/IPv6, Fail2ban/CrowdSec, hostile
content, invalid IPs and Gotify extras; Node tests cover safe event-detail anchors; relevant Maven, web and whitespace
checks are recorded.

**Completion evidence:** Exact focused JUnit/local-HTTP and Node results, IDE build, documentation review, JavaScript
syntax and whitespace checks are recorded in the status ledger, including any unavailable checks.

## 041 — Highlight event sources in the map event stream

**Dependencies:** 015, 036

**Scope:** Make Fail2ban and CrowdSec source labels in the map event stream visually match the corresponding map-marker
fill colors. Keep source values safely rendered and do not change event data or backend behavior.

**Acceptance criteria:** Event rows render the source as a separate text element with a source class selected only from
the known Fail2ban and CrowdSec types; unknown or missing sources use neutral styling and existing fallback labels.
Fail2ban labels use the map's teal marker fill (`#42d4c2`) and CrowdSec labels use its orange marker fill (`#ec8b43`),
while map legend swatches retain their existing styles. Snapshot and live events use the same row renderer, and
scenario, time, location, details, and live highlighting remain intact. Node tests cover both known sources, unknown
sources, snapshot/live rendering, safe text and consistency with map/legend colors. JavaScript syntax, full web Node
tests, IDE build, and whitespace checks are recorded.

**Completion evidence:** Exact Node, syntax, IDE build and whitespace results are recorded in the status ledger.

## 042 — Remove the historical GeoIP degradation banner

**Dependencies:** 015, 034

**Scope:** Remove the map-wide warning that is derived from degraded GeoIP statuses among retained events. Keep the
bounded-window unmapped count, event details and their individual GeoIP status reasons, and the current GeoIP health
diagnostics available to administrators.

**Acceptance criteria:** Snapshot events and subsequently received `ERROR`/`UNAVAILABLE` events remain visible, their
per-event reasons and rolling-window mapped/unmapped metrics remain intact, and no history-derived GeoIP degradation
notice is rendered. The current GeoIP health state remains available in the administrator GeoIP panel. Remove the unused
map notice element and update product/developer documentation and the browser smoke check without weakening its existing
unmapped-reason assertions. Focused and full web Node tests, JavaScript syntax, IDE build, and whitespace checks are
recorded; run the browser smoke check if its existing fixture prerequisites are available.

**Completion evidence:** Exact focused/full Node, syntax, IDE build, browser smoke availability/result, documentation
review, and whitespace results are recorded in the status ledger.

## 043 — Search retained events by IP address

**Dependencies:** 012, 013, 015, 032

**Scope:** Add an authenticated, dedicated viewer page for exact IPv4/IPv6 address searches across retained security
events. Keep the feature limited to literal IP matching; do not add a general query language or alter snapshot, replay,
or live-stream behavior.

**Acceptance criteria:** The authenticated read API accepts exactly one strict IP literal, canonicalizes it with
ingestion's literal-only rules, and matches the stored subject IP exactly. Initial searches begin at the current
retention floor and capture a fixed committed head; bounded sequence-ordered pages retain that through cursor, exclude
later events, and return `410 resync_required` if pruning overtakes a page cursor. Invalid literals, duplicate/unknown
parameters, invalid limits/cursors, and expired sessions use existing safe API error/authentication semantics. The new
accessible view handles submission, replacement/cancellation, empty results, errors, pagination and session expiry; uses
text-safe shared event details; and does not change the live map state. PostgreSQL-backed integration and Node tests
cover matches outside the map snapshot, IPv4/IPv6 canonicalization, exact matching, pagination/head stability, retention
expiry, validation, authorization and UI states. README and specification explain use and retained-history limits; exact
checks and unrun checks are recorded in the ledger.

**Completion evidence:** Exact focused/full Node, authenticated PostgreSQL integration, JavaScript syntax, IDE build,
documentation review, and whitespace results are recorded in the status ledger.

## 049 — Add location to machine event search and omit received time from search tables

**Dependencies:** 046, 048

**Scope:** Show the location associated with each event in the machine-search table. Remove the Received column from
both IP-search and machine-search tables while preserving the IP overview's reference GeoIP observation.

**Acceptance criteria:** The IP-search table has aligned Source, Server, Event details and Occurred headings/cells only.
The machine-search table has aligned Source, Source IP, Location, Event details and Occurred headings/cells only;
location uses the event's GeoIP observation and falls back to `Location unavailable` when fields are absent. Location
and all other event values remain text-safe. Pagination, responsive labels, the IP overview reference location, and
search/session/retention behavior remain unchanged. Node tests cover both table heading/row alignments, differing event
locations, missing location data, safe rendering and paging. README and specification describe the resulting tables;
exact checks and any unrun checks are recorded in the status ledger.

**Completion evidence:** Exact focused/full Node, JavaScript syntax, IDE build, documentation review, and whitespace
results are recorded in the status ledger.

## 044 — Navigate from event IPs to retained-event search

**Dependencies:** 043

**Scope:** Make each event IP in the map's recent-event stream an accessible action that opens the existing IP-search
view and immediately searches retained history for that exact address. Preserve safe text rendering, map behavior and
the existing search page's bounded pagination and request cancellation.

**Acceptance criteria:** Snapshot and live events with IPv4/IPv6 addresses render a keyboard-accessible IP action;
activating it navigates to IP search and starts a fresh search for the selected address. Missing IP values remain
noninteractive. Event content continues to use text nodes. The existing header navigation and search form remain
functional, new searches replace/abort prior requests, and a delayed map snapshot cannot make the map reappear after
navigation to search. Tests cover event rendering/callbacks, navigation/search handoff, safe rendering, request
replacement and delayed map loading. README and specification describe the interaction; exact checks and any unrun
checks are recorded in the status ledger.

**Completion evidence:** Focused/full Node, JavaScript syntax, IDE build, documentation review and whitespace results
are recorded in the status ledger.

## 045 — Present IP-search event details in a header and table

**Dependencies:** 043, 044

**Scope:** Reshape the retained-event IP search results around the single searched address. Show shared IP context,
including validated CrowdSec/Shodan links and an explicitly labeled reference GeoIP observation, in a header; present
event-specific source, server, jail/scenario, occurred/received times and each event's GeoIP observation in a semantic
table below it.

**Acceptance criteria:** A successful non-empty search shows the searched IP and safe external links in a shared header,
with the first event's GeoIP result labeled as a reference rather than a universal or current location. Each retained
event is one accessible table row with source-specific fields and its own location, map status and accuracy; differences
from the reference remain visible. Empty, new, failed, replaced, and expired searches do not leave a stale header or
rows. Paging appends rows without changing the existing fixed-cursor, cancellation, timeout, authorization or retention
behavior. Event values are rendered as text and links use the existing literal-IP validation and safe target/rel
settings. Node coverage exercises header/link rendering, Fail2ban/CrowdSec fields, changed GeoIP observations, paging,
empty/replacement/error and session states. README and specification describe the presentation; exact checks and unrun
checks are recorded in the status ledger.

**Completion evidence:** Exact focused/full Node, JavaScript syntax, IDE build, documentation review, and whitespace
results are recorded in the status ledger.

## 048 — Search retained events by machine

**Dependencies:** 043, 047

**Scope:** Add an authenticated machine-search view for retained security events matching an exact reporting machine
instance ID. Allow users to open the search from machine identities in the map event stream, Dashboard server ranking
and machine administration, and retain manual machine-ID search; use `source.instanceId`, not a machine account
username.

**Acceptance criteria:** The authenticated read API accepts exactly one of an IP literal or machine instance ID,
validates machine IDs with `MachineIdentities.validId`, and matches the stored source instance ID exactly. Initial
machine searches start at the retention floor and capture a fixed committed head; bounded sequence-ordered pages retain
that cursor and return `410 resync_required` if pruning overtakes pagination. Invalid, duplicate, ambiguous or unknown
query parameters, invalid limits/cursors, and expired sessions use existing safe validation and authentication behavior.
The dedicated view supports manual submission, replacement/cancellation, empty results, errors, pagination and session
expiry, and shows machine context and event source IP, source-specific fields, server identity and timestamps in an
accessible table. Event-stream, Dashboard and administration machine actions use the original nonempty instance ID,
remain keyboard accessible, and missing IDs remain noninteractive. Historical events remain searchable after machine
mapping changes or removal. Preserve existing IP search and map/stream contracts. PostgreSQL integration and Node tests
cover both event sources, exact matching, fixed-head pagination, retention expiry, validation, authorization and
UI/navigation states. README and specification describe machine search; exact checks and unrun checks are recorded in
the ledger.

**Completion evidence:** Exact focused/full Node, authenticated PostgreSQL integration, JavaScript syntax, IDE build,
documentation review, and whitespace results are recorded in the status ledger.

## 047 — Navigate from dashboard IP rankings to retained-event search

**Dependencies:** 036, 043

**Scope:** Make IPs in the authenticated Dashboard's Most active IPs ranking accessible actions that open the existing
IP-search view and immediately search retained history. Preserve all other dashboard rankings, metrics and refresh
behavior.

**Acceptance criteria:** Dashboard IP entries with an original nonempty key render as keyboard-accessible buttons;
activation passes that original key to the existing search-navigation callback, even when the display label differs.
Entries without an IP key stay noninteractive, including synthetic ranking fallback labels. Event values remain
text-safe; counts and details remain visible; only the IP ranking changes interaction, and repeated renders replace
stale actions. Tests cover IPv4/IPv6, missing keys, label/key mismatch, hostile text, repeated rendering and unchanged
non-IP rankings, plus app callback wiring to existing immediate search navigation. README and specification describe the
shortcut; exact checks and unrun checks are recorded in the status ledger.

**Completion evidence:** Exact focused/full Node, JavaScript syntax, IDE build, documentation review, and whitespace
results are recorded in the status ledger.

## 046 — Remove GeoIP observations from IP-search event rows

**Dependencies:** 045

**Scope:** Simplify IP-search event rows by removing their per-event GeoIP observation while retaining the first-match
reference GeoIP observation in the shared overview.

**Acceptance criteria:** The semantic responsive table contains aligned source, server, event-details, occurred and
received columns only; no row renders a GeoIP observation. The shared overview continues to show its clearly labeled
first-match reference GeoIP observation and safe threat-intelligence links. Paging, source-specific fields, safe text
rendering, empty/replacement/error/session/expiry states and responsive labels remain unchanged. Node coverage verifies
five matching table headings/cells across paginated results and that reference GeoIP remains in the overview. README and
specification describe the revised presentation; exact checks and any unrun checks are recorded in the ledger.

**Completion evidence:** Exact focused/full Node, JavaScript syntax, IDE build, documentation review, and whitespace
results are recorded in the status ledger.

## 050 — Simplify README prose and audit documentation paragraphs

**Dependencies:** None

**Scope:** Simplify dense prose in the README and audit tracked Markdown documentation. Split or tighten affected
paragraphs without changing technical meaning, structured content or recorded evidence.

**Acceptance criteria:** README prose is concise, with paragraphs kept to two or three sentences. Audit all tracked
Markdown files and revise prose paragraphs that are overlong, dense or exceed three sentences; preserve commands,
warnings, tables, lists and historical results. Validate paragraph structure, local Markdown links and whitespace, then
record exact checks and any exceptions in the status ledger.

**Completion evidence:** Documentation paragraph audit, local-link validation, IDE build and whitespace results are
recorded in the status ledger.

## 051 — Separate advanced deployment guidance

**Dependencies:** None

**Scope:** Keep `docs/DEPLOYMENT.md` focused on a straightforward Compose deployment and first login. Move detailed
Compose operations, optional setup, standalone deployment, backup/restore, troubleshooting and recovery procedures to
`docs/ADVANCED_DEPLOYMENT.md`, preserving their technical details and safety warnings. Retarget references to moved
sections and include the advanced guide in release bundles.

**Acceptance criteria:** The short deployment guide clearly directs readers to the advanced guide for optional or
operational procedures. Moved procedures and safety warnings remain available with valid internal links; inbound links
from project documentation point to the correct guide. The release archive contains both guides and its isolated
tarball test verifies the advanced guide's contents. Local Markdown links/anchors, the tarball test, and whitespace
checks pass; exact results and any unrun checks are recorded in the status ledger.

**Completion evidence:** Documentation link/anchor validation, deployment tarball test, and whitespace results are
recorded in the status ledger.

## 052 — Add CrowdSec deployment onboarding

**Dependencies:** None

**Scope:** Add concise CrowdSec host onboarding beside Fail2ban in `docs/DEPLOYMENT.md`, covering machine and scoped
token setup, the generated host command, required profile configuration, validation and service reload. Link to the
repository-only CrowdSec integration guide for manual setup and operational details.

**Acceptance criteria:** The instructions match the machine setup UI and CrowdSec integration guide; protect the token,
require HTTPS and private interactive input, explain that the command creates a protected file without overwriting or
changing profiles/reloading CrowdSec, and require IP-scope filtering, plugin validation and a distribution-appropriate
reload. Profile changes must be merged without replacing existing decisions or plugins, and the documentation must note
that a batch containing non-IP alerts is rejected. Local Markdown links and `git diff --check` pass; exact results and
unrun checks are recorded in the status ledger.

**Completion evidence:** Documentation review, local-link validation, and whitespace results are recorded in the status
ledger.

## 053 — Configure unified release credentials and Mastodon visibility

**Dependencies:** 024

**Scope:** Configure the unified release script through flags, environment variables, or a trusted automatically loaded
`${HOME}/.config/intruvia/release.env` file. Add explicit config-file selection, preserve existing release gates and
authenticated `gh` fallback, and support choosing Mastodon status visibility.

**Acceptance criteria:** CLI flags override environment values, which override the default or explicitly selected
release environment file. Support `GITHUB_TOKEN`, `MASTODON_INSTANCE`, `MASTODON_ACCESS_TOKEN`, `MASTODON_VISIBILITY`,
and the existing announcement-file setting; validate visibility and default it to `public`. A configured GitHub token is
passed to `gh` through `GH_TOKEN`, while existing `gh` authentication still works when no token is configured. The
review plan displays visibility and the final Mastodon request sends it; secrets are never printed or passed to `curl` as
arguments. Missing explicit files, invalid settings and unreadable announcement files stop before release changes.
Regression coverage verifies file, environment and flag precedence, GitHub token propagation, public/default and
selected visibility, secret non-disclosure and existing release ordering. Update release documentation and README;
record exact checks and unrun checks in the status ledger.

**Completion evidence:** Exact shell syntax, unified release regression, documentation review, and whitespace results are
recorded in the status ledger.

## 054 — Publish administrator-managed firewall IP feeds

**Dependencies:** 005, 013, 031, 043

**Scope:** Add dynamically generated, plain-text IPv4 and IPv6 firewall feeds for retained recent security-event
observations. Administrators issue, list and revoke multiple overlapping, narrowly scoped Strolch PATs and receive
one-time client credentials and credential-free feed URLs. The feed age defaults to 7 days and is capped at 30 days.

**Acceptance criteria:** Separate IPv4 and IPv6 `GET /api/v1/firewall/ips/{family}` paths accept a required PAT only in
an `Authorization: Bearer` header; query-string credentials are rejected. Authenticate through Strolch and accept only a
dedicated `firewall-feed:read` privilege. The PAT must not authenticate ingestion, viewer, WebSocket or administrator
routes. Admin session routes issue/list/revoke tokens, allow multiple tokens concurrently and disclose a secret only
once; the UI presents credential-free family URLs separately from the token and supports revocation. Feed tokens have
no producer, viewer or administrator privileges, and privilege provisioning supports both fresh installs and existing
installations without requiring a custom verifier or secret store.

Every request re-reads retained events and selects by `occurredAt` at or after the UTC cutoff. `days` defaults to 7 and
accepts only integers 1–30; invalid, duplicate or out-of-range values return `400`. Include Fail2ban and CrowdSec
observations, canonicalize and deduplicate literal addresses, select only the requested family, sort deterministically,
and return one address per line as uncached `text/plain`. Test age boundaries, duplicate addresses, family selection,
invalid arguments, authentication/authorization isolation, concurrent token rotation and revocation. Do not claim that
retained history is complete or that observations represent active bans. Document TLS, Authorization-header protection
and the retention limit in the README and specification; record exact checks and any unrun checks in the status ledger.

**Completion evidence:** Focused core and REST tests, authenticated runtime/HTTP integration for PAT authorization and
lifecycle, web administration tests, JavaScript/build checks, README/specification review, and whitespace results are
recorded in the status ledger.

## 055 — Fix firewall feed token provisioning and operational logging

**Dependencies:** 054

**Scope:** Make firewall-feed token issuance work on existing installations without overwriting operator-owned
privilege files. Replace misleading administration errors with a safe operation-specific response and log unexpected
failures with request-ID correlation. Configure ordinary SLF4J/Logback INFO logging for the application and framework,
including JUL output, while preserving bounded log rotation and protecting secrets.

**Acceptance criteria:** Token issuance works when an upgraded runtime lacks the `FirewallFeed` role, creates or
repairs only the required framework state without modifying unrelated roles, and remains correct across overlapping
tokens and restart. Incompatible operator-defined role state fails safely and diagnostically. Unexpected administration
exceptions are logged with the request ID and stack trace, without logging request bodies, tokens, URL queries, or
credential-bearing exception data; the client receives a specific safe failure code/message that does not imply the
whole application is unavailable. Shipped logging emits application and framework INFO/error output through SLF4J/
Logback and captures JUL without globally disabling it; bounded rolling behavior remains covered. Document role
migration/log access precautions and record exact tests, failures, and unrun checks.

**Completion evidence:** PostgreSQL-backed existing-role-absent issuance/authentication/overlap/restart coverage,
fresh-install regression, request-correlated failure/logging checks, Logback framework/JUL/rotation tests, Java 25/Maven
verification, documentation review, and whitespace results are recorded in the status ledger.

## 056 — Suppress repetitive Strolch timing summaries

**Dependencies:** 055

**Scope:** Keep application and framework logging at root `INFO`, but filter the repetitive successful transaction and
service-duration summaries reported from Strolch's `AbstractTransaction` and `StrolchComponent` loggers. Do not modify
the Strolch repository or suppress its SAX parser message.

**Acceptance criteria:** The shipped console and rolling-file appenders suppress only the matching INFO timing-summary
messages from the two exact Strolch loggers. Other messages from those loggers, warnings/errors and stack traces,
unrelated framework INFO and the `XmlModelSaxReader` SAX INFO remain visible. Existing JUL forwarding, bounded
rotation and root INFO behavior remain unchanged. Tests exercise filtering through the shipped Logback configuration,
documentation describes the filter's scope and deployment/restart behavior, and exact Java/Maven and whitespace results
are recorded in the status ledger.

**Completion evidence:** Focused operational logging tests, Java 25/Maven verification, documentation review and
whitespace results are recorded in the status ledger.

## 057 — Require Bearer authorization for firewall feeds

**Dependencies:** 054

**Scope:** Replace query-string firewall-feed authentication with the standard `Authorization: Bearer <PAT>` header.
Reject query-string credentials, present credential-free IPv4/IPv6 feed URLs in administration, and show the one-time
token separately for client configuration.

**Acceptance criteria:** Feed requests authenticate only from exactly one well-formed Bearer authorization header;
missing, duplicate, malformed and query-only credentials are rejected. A token in any query string is rejected even
when a valid header is also present. The existing feed-only PAT privilege, family routes, `days` validation, cache
headers, overlap and revocation behavior remain intact. The UI shows the one-time PAT separately from plain feed URLs,
clears the secret on dismissal, and explains that clients must support Authorization headers. Update the specification,
README, deployment guidance and task status to explain that legacy query-token URLs stop working and exposed tokens
should be rotated. Record focused web/PostgreSQL test results, Java/Maven versions, and whitespace results.

**Completion evidence:** Focused Bearer-authenticated PostgreSQL runtime tests, web administration tests, documentation
review and whitespace results are recorded in the status ledger.

## 058 — Synchronize event model templates into Strolch realms

**Dependencies:** 004

**Scope:** Keep the current packaged event model templates in every Strolch realm before versioned migrations run. Use
the active transaction's template API for all event model resource creation instead of parsing the XML in each mapper.

**Acceptance criteria:** Validate the packaged template set and synchronize only the three Intruvia-owned templates on
every startup, including when the initial migration has already run. Repeated startup repairs missing or stale managed
templates without replacing unrelated templates, events, receipts, stream state, or migration versions. The initial
migration creates its stream state from the transaction template. Mapper construction and read mapping do not load or
parse packaged template XML; resource creation uses transaction templates. Tests exercise mapping with real Strolch
transactions and PostgreSQL restart/upgrade behavior, including retained model data and migration version. Missing or
malformed packaged templates fail startup. Record exact Java/Maven versions, checks, failures and unrun checks.

**Completion evidence:** Real-transaction mapping tests, PostgreSQL startup/restart template-repair and retained-data
coverage, documentation review, Java/Maven verification and whitespace results are recorded in the status ledger.

## 059 — Show map events in a configurable rolling time window

**Dependencies:** 012, 013, 015, 016, 017

**Scope:** Replace the map's implicit latest-1,000-event view with a rolling occurrence-time window. Default to 24 hours
and let viewers choose 7 or 30 days. Bootstrap every matching retained event through one captured sequence head using
bounded fixed-head pages; keep the detailed recent-event list independently bounded.

**Acceptance criteria:** The history API accepts an optional validated UTC `since` bound and preserves stable
sequence-based pagination, cursor validation and `410 resync_required` behavior. The viewer captures snapshot cursor and
retention floor, loads all matching retained events through that fixed head, then streams from the captured cursor.
Window changes and overlapping requests cannot display stale data; live events outside the selected occurrence-time
window are not counted, and events age out as the rolling cutoff advances. Events are matched by `occurredAt`, not
sequence/time ordering. The map summary counts all matching retained events even when the recent-event list is capped.
Update specification and README to explain the 24-hour default, 7/30-day choices, and retention/capacity limitations.
Test more than 1,000 events, selection changes, pagination and invalid bounds, stable cursor progression, live events,
rolling expiry and retention expiry; record exact checks and unrun checks in the status ledger.

**Completion evidence:** Focused PostgreSQL-backed event-read integration, viewer Node tests, Java 25/Maven
verification, documentation review and whitespace checks are recorded in the status ledger.

## 060 — Make firewall feed tokens compatible with OPNsense

**Dependencies:** 057

**Scope:** Issue firewall-feed credentials in an OPNsense-compatible URL-safe Bearer-token representation while
continuing to authenticate existing raw Strolch PATs. Keep feed tokens scoped to `firewall-feed:read` and never expose
them in URLs or logs.

**Acceptance criteria:** Newly issued firewall tokens contain only Base64URL-safe characters, are no longer than 512
characters, and authenticate successfully for IPv4 and IPv6. The authentication boundary strictly decodes canonical
unpadded Base64URL before authenticating the underlying PAT, while retaining the legacy raw `id:secret` Bearer form.
Malformed, tampered, duplicate, query-string and non-Bearer credentials remain rejected; feed privilege isolation,
overlap, restart and revocation behavior remain intact. Explain the token's OPNsense setup and safe rotation of existing
tokens in the UI, README and specification; record exact Java/Maven versions, tests, limitations and whitespace results.

**Completion evidence:** Focused PostgreSQL-backed issue/authentication/lifecycle tests, OPNsense-compatible token
validation, web administration tests, documentation review, Java/Maven verification and whitespace results are recorded
in the status ledger.

## 061 — Keep firewall feed URLs available after token issuance

**Dependencies:** 060

**Scope:** Keep the credential-free IPv4 and IPv6 feed URLs visible and copyable in the administrator firewall-feeds tab,
independently of the one-time display of a newly issued token. Generate the URLs from the current application origin;
never persist or redisplay token secrets.

**Acceptance criteria:** Both family URLs are available on every visit to the tab, before and after token creation or
dismissal, including when there are no tokens. Dismissing a newly issued token clears only the secret; it does not hide
or clear either URL. Token issuance confirmation and revocation wording accurately distinguishes a token from shared
feed URLs. Tests cover URL initialization, copying, dismissal, later visits and one-time secret protection; update the
specification and README and record exact Node/toolchain checks and whitespace results.

**Completion evidence:** Focused and full web tests, JavaScript syntax checks, documentation review and whitespace
results are recorded in the status ledger.

## 062 — Align the map-window label and dropdown

**Dependencies:** 059

**Scope:** Correct the map-window picker layout so its label and dropdown sit neatly together beside the Refresh map
button without conflicting with the shared form-label styles.

**Acceptance criteria:** The map-window label and dropdown are aligned with each other and the Refresh map button on
desktop. At a 320px viewport, the picker and button remain visible without horizontal overflow, even if the toolbar wraps;
the label does not break awkwardly and the window selector remains usable. Preserve the existing semantic label and
selector options. Add real-browser geometry and selection checks, and record exact results and unrun checks in the status
ledger.

**Completion evidence:** Focused Chromium viewer-browser checks for desktop and 320px layouts, selection behavior,
JavaScript/style verification where applicable, and `git diff --check` results are recorded in the status ledger.

## 063 — Explain firewall feed window configuration

**Dependencies:** 061

**Scope:** Explain how firewall clients can select the age window for either IPv4 or IPv6 feed by adding the `days`
query parameter to its URL.

**Acceptance criteria:** The administrator feed UI shows an explicit example such as `?days=30`, states that decimal
integer values 1–30 are accepted and that the default is 7, and clarifies that feed-window days are independent of
token validity. README and specification explain the same URL contract while retaining the occurrence-time, retention,
and not-an-active-ban caveats. Record documentation review, checks run, and unrun checks in the status ledger.

**Completion evidence:** UI and documentation review and `git diff --check` results are recorded in the status ledger;
automated tests may be skipped for this text-only change.

## 064 — Restore browser navigation between Intruvia views

**Dependencies:** 039, 044, 048

**Scope:** Record authenticated view transitions in the browser's same-URL history state and restore them on Back and
Forward, including IP and machine search terms. Keep search terms out of URLs and retain existing session and admin
authorization boundaries.

**Acceptance criteria:** Map, Dashboard, IP search, machine search and authorized administration transitions can be
traversed with browser Back and Forward. Search submissions, including empty searches and distinct terms, create
restorable entries; duplicate states do not create redundant entries. Restoring a protected or search view must wait for
the active session and required admin privilege checks, denied admin state falls back safely, and logout/session expiry
must never reveal a previous authenticated view. Initial state and browser navigation do not rewrite the application
URL or expose search terms or one-time secrets in URLs/history state. Focused Node coverage exercises view/search
restoration, duplicate/empty states, initial state, login/logout and admin authorization; full web tests, syntax checks,
and whitespace results are recorded in the status ledger, with Chromium smoke results or limitations noted.

**Completion evidence:** Browser-history regression tests, full web Node suite, JavaScript syntax checks, documentation
review and whitespace results are recorded in the status ledger, including any unavailable browser verification.

## 065 — Add IP actions to machine-search results

**Dependencies:** 040, 048, 064

**Scope:** Make valid source IPs in machine-search result rows actionable: navigate to retained-event IP search and
offer the existing CrowdSec CTI and Shodan reference links. Keep invalid or missing IP values as safe text.

**Acceptance criteria:** IPv4 and IPv6 values in both Fail2ban and CrowdSec rows can be searched directly through the
existing history-aware IP navigation. Valid literals show the fixed CrowdSec CTI and Shodan links, opening independently
in a new tab with safe `rel` attributes; malformed or missing values remain text-only. Results remain safe text, paging
continues to render actions for later rows, and no provider requests occur until a user clicks a link. Cover callback,
provider URLs, target/rel, invalid/missing values, and pagination in Node tests; verify Back/Forward after machine-row IP
navigation. Update the README and specification with the row actions and provider disclosure, and record exact focused
and full web tests, syntax checks, and whitespace results in the status ledger.

**Completion evidence:** Machine-search rendering/navigation regressions, focused and full web Node suites, JavaScript
syntax checks, documentation review and whitespace results are recorded in the status ledger.

## 066 — Show search results newest first

**Dependencies:** 043, 048, 049

**Scope:** Add opt-in occurrence-time-descending cursor pagination for exact-IP and machine searches, then use it in
both search pages. Preserve the existing ascending sequence-based search behavior for other clients and history reads.

**Acceptance criteria:** Initial and subsequent search pages return matching retained events ordered by `occurredAt`
descending, with sequence descending as a deterministic tie-breaker. Pagination is bounded and fixes a committed head
and retention floor on the initial request; cursors carry the head, floor and last occurrence-time/sequence key. Reject
malformed or mismatched cursors, exclude events committed after the captured head, and return `410 resync_required` if
the retention floor advances before a later page. Both IP and machine search pages request this order and append rows
without reordering; existing ascending APIs remain unchanged. PostgreSQL-backed integration tests cover late/out-of-order
occurrences, equal timestamps, fixed head, both filters, empty results, invalid cursors and retention expiry. Node tests
cover newest-first requests, cursor paging and rendered ordering. Update the README and specification with the user-facing
ordering and API contract, and record exact focused/full checks and unrun checks in the status ledger.

**Completion evidence:** Exact PostgreSQL-backed `EventReadIT`, focused and full web Node tests, JavaScript syntax,
Java/Maven verification, documentation review and whitespace results are recorded in the status ledger.

## 067 — Redact database URLs in operational logs

**Dependencies:** 055, 056

**Scope:** Prevent PostgreSQL JDBC URLs from appearing in console and rolling-file operational output, including
formatted log messages and exception traces. Preserve useful non-URL diagnostics and the existing Strolch timing filters.

**Acceptance criteria:** Exercise the shipped Logback configuration with plain and credential/query-bearing PostgreSQL
JDBC URLs in formatted messages and nested exception messages. Neither console nor file output may contain those URLs;
unrelated INFO messages, warnings, exception text and stack traces remain visible. Keep the existing runtime sensitive-log
assertion unchanged. Update developer and advanced deployment guidance to describe the redaction scope, existing log
protection precautions and the fact that previously written/archived logs are not rewritten; record exact checks and any
unrun checks in the status ledger.

**Completion evidence:** Focused operational-logging tests, isolated and full PostgreSQL-backed verification, Java/Maven
versions, documentation review and whitespace checks are recorded in the status ledger.

## 068 — Restore reviewed administrator bundle packaging

**Dependencies:** 024, 051

**Scope:** Refresh the exact-byte baseline for the reviewed `PrivilegeRoles.xml.example` change that adds the narrowly
scoped `FirewallFeed` role, and keep administrator bundle verification ahead of release publication. Document safe
baseline review and partial-release recovery without weakening the fail-closed template guard.

**Acceptance criteria:** The baseline update is limited to the reviewed feed-only role and does not auto-accept future
template edits. The packaged role grants only `firewall-feed:read`; the tarball regression continues to verify archive
allowlisting, exact copies, checksums, secret canaries, and rejection of modified templates. Release guidance requires
the bundle regression before release and explains reviewing all changed template bytes before updating a hash. Failure
recovery directs operators to inspect all five POMs, local/remote Git refs, local/registry image tags and GitHub release
assets before a retry, and forbids overwriting a published version. Record exact checks and any unrun checks in the
status ledger.

**Completion evidence:** Targeted tarball regression, unified release regression, shell syntax and whitespace checks,
safe-release-state inspection, and toolchain versions are recorded in the status ledger.

## 069 — Update Jetty for reported security advisories

**Dependencies:** None

**Scope:** Upgrade the embedded Jetty runtime used by the application and runtime-baseline probe to a patched 12.0.x
release. Keep all Jetty modules on the same release line and version.

**Acceptance criteria:** Both Maven manifests use Jetty 12.0.42 or later in the 12.0.x release line. The application's
resolved runtime dependency tree and the probe's resolved dependency tree contain no Jetty modules below 12.0.36 and
have no mixed Jetty versions. The existing REST/WebSocket/lifecycle probe tests and the PostgreSQL-backed reactor
verification pass, or exact blockers and unrun checks are recorded in the status ledger.

**Completion evidence:** Exact resolved Jetty module versions, Java/Maven versions, probe and PostgreSQL verification
results, and `git diff --check` are recorded in the status ledger.

## 070 — Manage removed and allowlisted IP addresses

**Dependencies:** 054, 057, 059, 064, 066

**Scope:** Add persistent, administrator-managed state for canonical IPv4/IPv6 addresses, including a required
administrator comment and independent reversible `removed` and `allowlisted` flags. Removed addresses disappear from map
snapshots/history and live delivery but remain in retained IP/machine searches. Allowlisted addresses are omitted from
both firewall-feed families. This is not external firewall control, event deletion, or an active-ban/unban feature.

**Acceptance criteria:** Strolch model templates and startup synchronization add the state model without resetting event,
receipt, stream-state, migration-version, or unrelated realm data. State mutations normalize IP literals with ingestion's
rules, reject hostnames/CIDRs/invalid comments, require administrator session + exact Origin + CSRF, persist atomically
under the stream lock, and support independently setting/unsetting both flags. State survives application restart and
database-backed integration tests cover canonical IPv4/IPv6, IPv4-mapped IPv6, required comments, persistence, rollback,
and independent/reversible flags. Removed addresses are excluded from map snapshots/history and new live/replay event
frames, while exact-IP and machine searches and event metrics continue to include their retained events. Filtered-only
history/replay pages advance safely through a fixed head without changing retention cursors or causing gaps; connected
map viewers refresh after state changes and remove/reload affected rendered observations. Both IPv4 and IPv6 firewall
feeds omit allowlisted addresses regardless of feed window, while non-allowlisted feeds retain their existing behavior.
The IP-search/admin UI exposes current state, a required comment and reversible controls with safe rendering and
actionable errors. README and specification explain retention/search visibility, feed refresh timing, external ban state,
and the fact that no firewall ban/unban command is issued. PostgreSQL-backed REST/feed/stream tests, focused/full web
tests, JavaScript syntax, Java 25/Maven verification and whitespace checks are recorded, including unrun checks.

**Completion evidence:** State model/service/REST/UI coverage, exact targeted and broader test results, toolchain versions,
documentation review, and `git diff --check` are recorded in the status ledger.

## 071 — Review allowlisted IPs and keep search views exclusive

**Dependencies:** 070

**Scope:** Give administrators a dedicated view of currently allowlisted IP addresses with each current comment and
the timestamp and administrator responsible for the active allowlist entry. Ensure IP search and machine search tables
cannot remain visible together when navigating between views.

**Acceptance criteria:** Persist the UTC time and authenticated administrator username when an address transitions into
the allowlist. Preserve attribution when the comment or removal flag changes while allowlisting remains enabled; clear
attribution when disabled and record a new transition on re-allowlisting. Older state records without audit fields remain
readable and show unknown attribution without fabricated values. Add an administrator-only, uncached endpoint returning
the active allowlist in numeric IP order (IPv4 first, then IPv6, each family sorted by unsigned address bytes), with IP,
current comment, transition time, and actor;
require no CSRF for this read endpoint. The administration UI has an accessible allowlist tab,
refresh/loading/empty/error states, and safe text rendering of all returned values. IP and machine search navigation hides the inactive search table while browser
Back/Forward continues to restore the requested search. Integration tests cover authorization, attribution, comment
edits, clear/re-add transitions, persistence and legacy records; web tests cover rendering, empty/error states, safe
output and navigation. README and specification describe the list and attribution contract. Record exact checks and any
unrun checks in the status ledger.

**Completion evidence:** Targeted PostgreSQL integration, full web tests, syntax/toolchain and whitespace results, and
documentation review are recorded in the status ledger.

## 072 — Recover map layout when returning to the map

**Dependencies:** 015, 064

**Scope:** Refocus the Leaflet map layout whenever navigation makes the map view visible, including browser history and
administrator fallback navigation. If the map was initialized while hidden, complete its initial world fit once it has
a measurable size; preserve the user's viewport on later returns.

**Acceptance criteria:** Every transition to the visible map view invalidates Leaflet's size without reloading event
data or resetting an established map position. A map constructed with zero dimensions completes its initial world fit
on the first visible layout, whether map data loads before or after navigation. Navigation, Back/Forward, hidden
initialization and viewport preservation have regression coverage; JavaScript syntax and whitespace checks pass, and
browser smoke availability and any unrun checks are recorded in the status ledger.

**Completion evidence:** Focused map/navigation tests, full web suite, JavaScript syntax, browser smoke availability,
and whitespace results are recorded in the status ledger.

## 073 — Remove IPs from the allowlist

**Dependencies:** 070, 071

**Scope:** Let administrators remove an IP from the active allowlist directly from the allowlist view, so both firewall
feed families include it on their next refresh. Preserve its IP-management record, comment, independent map-removal
flag, and retained event history.

**Acceptance criteria:** Add an administrator-only endpoint protected by exact Origin and CSRF that atomically disables
only allowlisting and clears allowlist attribution under the existing stream lock. Normalize IPv4/IPv6 literals, make
repeated removal safe, and do not create a state record for an address that does not exist. The allowlist view exposes
an accessible per-address removal action with confirmation, cancellation, loading/error handling, and refresh after
success. PostgreSQL integration covers authorization, CSRF, canonical addresses, independent removed state, repeated
removal, legacy attribution and feed eligibility; web tests cover action behavior. README and specification explain
that removal affects feed output on the next client refresh and does not modify external ban state. Record exact checks,
toolchain versions, and any unrun checks in the status ledger.

**Completion evidence:** Targeted PostgreSQL integration and firewall-feed tests, focused/full web tests, syntax,
toolchain and whitespace results, and documentation review are recorded in the status ledger.

## 074 — Add an About menu item with system details

**Dependencies:** 011, 039, 064

**Scope:** Add an authenticated About action to the account menu for viewers and administrators. Show the packaged
Intruvia version and Strolch framework version, concise product details, the `AGPL-3.0-only` license, and the project
source link without exposing host configuration or private operational data.

**Acceptance criteria:** Maven build metadata supplies the application and Strolch versions by filtering only
`index.html`; vendor assets and JavaScript remain unfiltered. A source-only unfiltered page displays a development
fallback rather than unresolved placeholder tokens. The accessible dialog opens and closes without changing browser
navigation history, restores usable focus after dismissal, and closes on logout or session expiry. Viewers and
administrators can both access it; no privileged or unauthenticated system-information endpoint is added. README and
specification document the menu item and its contents. Focused web coverage, the full Node web suite, JavaScript syntax,
packaged version checks, static delivery when integration prerequisites permit, Java 25/Maven versions, and whitespace
results are recorded in the status ledger.

**Completion evidence:** Focused/full web tests, packaged HTML metadata and static delivery evidence, documentation
review, toolchain versions, and `git diff --check` are recorded in the status ledger.

## 075 — Add and edit allowlisted IPs

**Dependencies:** 070, 071, 073

**Scope:** Let administrators add an arbitrary canonical IPv4/IPv6 address with a required description from the
allowlist page and edit the IP or description of an existing entry.

**Acceptance criteria:** Add a protected, administrator-only mutation that validates and canonicalizes literal IPs and
comments, serializes state changes under the event stream lock, and rejects duplicate destinations and missing/stale
sources without overwriting existing state. Same-address edits update only the comment. Changing an address moves the
active allowlist entry while preserving each address's independent map-removal state and existing comment/state; update
allowlist attribution only when transitioning into the allowlist. The allowlist UI provides accessible add/edit controls,
safe form prefill, validation/request feedback, and list refresh after successful saves. Integration coverage includes
authorization, CSRF/Origin, IPv4/IPv6 canonicalization, create/edit/same-IP, replacement, conflicts, and preservation of
independent flags and attribution. Web coverage exercises add/edit/cancel, protected requests, refresh and errors.
README and specification document the administrator workflow and API contract. Record exact checks and unrun checks in
the status ledger.

**Completion evidence:** Targeted PostgreSQL integration and web tests, full Node suite, JavaScript syntax, Java 25/Maven
verification, documentation review, and `git diff --check` are recorded in the status ledger.

## 076 — Sort allowlisted IPs numerically

**Dependencies:** 075

**Scope:** Return and display active allowlisted addresses in stable numeric IP order, with IPv4 before IPv6.

**Acceptance criteria:** Sort canonical literal addresses by address family and unsigned address bytes without DNS
lookups; IPv4 sorts before IPv6. The administrator API and table retain associated comments, attribution, and actions in
that order after additions and edits. PostgreSQL integration coverage includes mixed families, IPv4 octets, IPv6
hextets, compressed addresses, high bytes, and reordering after an edit; web coverage confirms the table preserves the
server's order and associated actions/metadata. Update the specification contract and record exact focused/full web,
PostgreSQL, toolchain, and whitespace checks, including any unrun checks.

**Completion evidence:** Targeted PostgreSQL integration, focused/full web tests, JavaScript syntax, Java 25/Maven
verification, documentation review, and `git diff --check` are recorded in the status ledger.

## 077 — Include a commit changelog in unified GitHub releases

**Dependencies:** 024

**Scope:** Generate an explicit commit-based changelog from the previous reachable stable release tag to the current
branch head and publish it in the unified GitHub release body.

**Acceptance criteria:** Select the latest reachable stable `vMAJOR.MINOR.PATCH` tag, ignoring unrelated and
prerelease tags; include commits after that tag through the pre-release branch head, with commit subjects, short hashes,
and links plus a GitHub comparison link. For the first stable release, include all available reachable commits. Reject
shallow history or remote tags that are not available locally before changing POMs. Pass the generated notes through
`gh release create` so direct commits appear even when they are not merged pull requests. Add regression coverage for
first and subsequent releases, boundaries, unrelated/prerelease tags, missing remote tags, shallow history, and the exact
GitHub notes body. Update release documentation and record exact checks and any unrun checks in the status ledger.

**Completion evidence:** Isolated unified-release regression cases, shell syntax, documentation review, and
`git diff --check` are recorded in the status ledger.

## 078 — Preview release notes before release approval

**Dependencies:** 077

**Scope:** Show the exact commit-based GitHub release notes in the unified release plan before asking the operator to
approve the release.

**Acceptance criteria:** Generate the preview from the current branch head and remote release-tag history before the
confirmation prompt; display the complete notes before approval is read. After approval, revalidate branch/head and
remote tag history and ensure the notes to publish are identical to the preview before any POM edits. Cancellation must
not perform release actions. Regression coverage verifies first and subsequent release previews match the exact notes
sent to GitHub and rejects changed HEAD or tag history after approval. Update release documentation and record exact
checks and any unrun checks in the status ledger.

**Completion evidence:** Unified release preview/consistency regressions, shell syntax, documentation review, and
`git diff --check` are recorded in the status ledger.

## 079 — Log long-running unified release actions

**Dependencies:** 078

**Scope:** Keep the operator informed by logging concise progress messages immediately before potentially long-running
checks, builds, and publication actions in the unified release workflow.

**Acceptance criteria:** Progress appears before remote/history checks, Maven verification or packaging, image and
deployment-bundle creation, Git pushes, GitHub release operations, and Mastodon posting. Messages are written directly
to the operator and contain no credentials; they do not contaminate captured command output or the GitHub notes input,
and they do not reorder release actions. Regression coverage verifies representative messages are visible before
commands start in both Maven modes and failure paths while preserving preview, exact-notes, secret, and recovery
assertions. Release documentation and the status ledger record behavior, exact checks, and any unrun checks.

**Completion evidence:** Unified release regressions, shell syntax, documentation review, and `git diff --check` are
recorded in the status ledger.

## 080 — Equalize version cards in the About dialog

**Dependencies:** 074

**Scope:** Give the Intruvia and Strolch version cards in the About dialog equal widths, including when the application
version contains a `SNAPSHOT` suffix.

**Acceptance criteria:** The two version cards have equal widths and matching font sizes at desktop and narrow mobile
widths, without changing unrelated dialogs. Longer version strings wrap safely and remain within the dialog. Record
headless Chromium measurements at desktop and 320px widths and `git diff --check` in the status ledger.

**Completion evidence:** Desktop and 320px Chromium geometry/font/overflow checks and `git diff --check` are recorded in
the status ledger.

## 081 — Adopt Strolch 2.9.0-SNAPSHOT for OIDC development

**Dependencies:** —

**Scope:** Switch the application and standalone runtime-baseline probe from the Strolch release to `2.9.0-SNAPSHOT`.
Resolve published artifacts from the Strolch snapshot repository and document how to build and install the sibling Strolch
source locally when developing against uncommitted framework changes. Do not implement OIDC in this task.

**Acceptance criteria:** Root and probe POMs use the same `2.9.0-SNAPSHOT` coordinate and enable the official Strolch
snapshot repository while retaining release resolution. Development and release guidance accurately explain published
snapshot resolution, local framework installation, and the fact that Intruvia releases must be reviewed against stable
Strolch artifacts. Clean reactor verification and the runtime-baseline probe pass; run PostgreSQL-backed verification
when Docker or a dedicated test database is available, and record exact outcomes and unrun checks in the status ledger.

**Completion evidence:** Resolved framework coordinates, Java 25/Maven versions, clean reactor and probe results,
PostgreSQL-backed verification status, documentation review, and `git diff --check` are recorded in the status ledger.

## 082 — Secure optional OpenID Connect login

**Dependencies:** 081

**Scope:** Add optional OIDC verification in Strolch and browser integration in Intruvia, retaining local recovery,
viewer authorization, machine tokens and WebSocket protection. Register verified, unmapped identities as pending;
support administrator overrides and explicitly configured group mappings without implicit privileged grants.

**Acceptance criteria:** Enforce collision-safe issuer/subject binding, durable session revocation and stable session
identity. Verify the authorization-code flow, PKCE, tokens, endpoint security, browser-bound single-use transactions,
and denial of unauthorized access. Provide administrator-only role and block controls, preserve existing authentication,
and document deployment and upgrade behavior. Complete the security, concurrency, restart, browser, PostgreSQL, and
provider checks in the execution plan; record exact results and unavailable checks in the ledger.

**Completion evidence:** Framework, application, browser and provider verification against the locally built attached
Strolch checkout, documentation review and whitespace checks are recorded in the status ledger.

## 083 — Add configurable OIDC scopes

**Dependencies:** 082

**Scope:** Let operators request additional OAuth scopes from the configured OIDC provider while retaining a safe
`openid`-only default. This changes authorization-request scopes only; it does not add UserInfo fetching or
change identity and role sources.

**Acceptance criteria:** Strolch `strolch-oidc` accepts an ordered, bounded list of valid RFC 6749 scope tokens, requires
`openid`, rejects duplicates and invalid tokens, and uses configured scopes in the authorization request. Do not repeat
scope in the token request: Nimbus declares it disallowed for the authorization-code grant, and the authorization code
already represents the granted authorization scope. Existing constructors and defaults continue to request only
`openid`. Intruvia accepts a whitespace-separated `scopes` property, defaults to `openid`, prepends `openid` when
omitted, and rejects duplicate/invalid tokens or unknown properties at startup. Tests cover defaults, configured
ordering, invalid/missing/duplicate cases, and authorization-request scope serialization. Update the example, deployment
guide, specification and Strolch OIDC README; record exact tests and any unavailable checks in the status ledger.

**Completion evidence:** Strolch OIDC tests and offline install, Intruvia configuration and PostgreSQL-backed OIDC/viewer
integration checks, documentation review, and `git diff --check` are recorded in the status ledger.

## 084 — Verify Pocket ID and document OIDC provider limits

**Dependencies:** 083

**Scope:** Verify the existing OIDC integration against a real Pocket ID instance and document provider limits operators
can hit: discovery documents that advertise internal back-channel endpoints, and ID-token signing algorithms that
Intruvia does not accept. No application or framework code changes.

**Acceptance criteria:** A real browser signs in through Pocket ID over HTTPS without `allowHttpLoopback`, using
`scopes=openid profile groups`. Group mappings for viewers and admins, a literal unmapped `Admin` group, pending
approval, block revocation, group removal observed at the next sign-in, restart behavior, local administrator recovery
and the cross-site callback cookie behavior are verified. Accepted and rejected Pocket ID signing algorithms, including
ML-DSA, and rejection of a non-loopback HTTP `INTERNAL_APP_URL` are observed. The deployment guide documents internal
endpoint requirements, the supported algorithm list with the ML-DSA status, and a Pocket ID example. Exact results and
unrun checks are recorded in the status ledger.

**Completion evidence:** Browser, restart, signing-algorithm and discovery checks against Pocket ID, documentation review
and `git diff --check` are recorded in the status ledger.

## 085 — Harden OIDC administration and sign-in

**Dependencies:** 084

**Scope and acceptance:** Reject stale access updates atomically, validate endpoint configuration before serving
requests, preserve the latest browser transaction across stale callbacks, and correct Unicode and UI handling.
Add regression tests, shorten deployment guidance and identify the compatible Strolch sources for offline builds.
Verify with the PostgreSQL OIDC/viewer suites, web tests and whitespace checks.

## 086 — Preserve monolithic privilege data and support OIDC with per-element XML

**Dependencies:** 085

**Scope:** Make migration from monolithic XML recoverable and enable the collision-safe OIDC identity, role, block,
revocation and session persistence behavior with `PerElementXmlPersistenceHandler`. Evaluate making this handler the
default only after migration and OIDC compatibility checks pass.

**Acceptance criteria:** Before migration changes or removes any monolithic source file, preserve every existing source
file in a non-overwriting backup that is documented and sufficient to restore the previous store. A failed or partial
migration leaves the backup intact and does not report completion. The per-element backend atomically enforces exact
issuer/subject and normalized username uniqueness against local account creation and other external identities,
persists external identity metadata and nullable role override/block state, applies role changes with durable session
revocation, and fails closed on unsupported or corrupted data. Restart, migration rollback, concurrency, role changes,
session revocation, local authentication, PAT and ordinary per-element behavior are tested. Switch the default handler
only if these criteria pass; document single-writer limits and the restore procedure. Record exact checks and any
unavailable tests in the status ledger.

**Completion evidence:** Migration backup/recovery, per-element external identity and session tests, applicable Intruvia
OIDC/viewer integration checks, configuration/documentation review and whitespace checks are recorded in the ledger.

## 087 — Extract shared XML persistence helpers

**Dependencies:** 086

**Scope:** Reduce duplicated identity-policy, store-lock and durable-write mechanics shared by the monolithic and
per-element XML persistence handlers. Preserve backend-specific locking, migration, lifecycle, commit ordering and
failure behavior.

**Acceptance criteria:** Both handlers delegate shared external-identity validation and effective-role calculation to
common helpers. New or unchanged mappings cannot bypass role validation, pre-populated mapped roles are rejected at
registration, and control/mapping precedence, blocking and authorization-version behavior remain equivalent. Common
lock acquisition and durable atomic replacement mechanics are extracted without weakening each backend's lock-file
opening policy, partial-acquisition cleanup, release behavior, atomicity or fail-closed storage handling. Focused tests
cover both stores and the known divergences; exact checks, failures and unavailable checks are recorded in the status
ledger.

**Completion evidence:** Strolch XML persistence tests, relevant privilege verification and repository whitespace
checks are recorded in the status ledger.

## 088 — Extract challenge expiration checks into a shared helper

**Dependencies:** —

**Scope:** Replace the repeated one-hour challenge-certificate expiration logic in Strolch's token and certificate
validation paths with one private helper. Preserve each call site's position relative to stable-session validation,
session invalidation, and subsequent source checks.

**Acceptance criteria:** `SINGLE` and `SET_PASSWORD` certificates expire only when their login time plus one hour is
before the current time; expired certificates invalidate their session and throw the existing
`NotAuthenticatedException` message. Ordinary sessions remain unaffected. Tests cover expired and unexpired challenges
through cached-token, cold-token, and certificate validation paths, as well as ordinary-session behavior.

**Completion evidence:** Focused certificate-token tests, the Strolch privilege suite, Java/Maven versions, and
`git diff --check` in both repositories are recorded in the status ledger.

## 089 — Serialize XML reloads and fail closed on persistence uncertainty

**Dependencies:** 086, 087

**Scope:** Prevent per-element XML reload from overlapping in-process model reads or mutations, reject unreadable model
directories instead of loading empty indexes, and fail closed after monolithic external-identity user writes fail.

**Acceptance criteria:** Reload is serialized with the handler's model operations and publishes a complete snapshot only
after every required directory has been read successfully. A failed reload leaves the last valid indexes intact. In
external-identity mode, a failed durable monolithic user write marks the store unusable for subsequent user lookups,
authentication and session validation until restart/recovery; no caller can interpret an uncertain write as a successful
authorization change. Deterministic regressions cover registration and authorization updates racing reload, readers,
directory listing failures, write failures and subsequent session validation. Record exact tests, failures, unavailable
checks, Java/Maven versions and whitespace results in the status ledger.

**Completion evidence:** Focused XML-handler regressions, the Strolch privilege suite, applicable Intruvia OIDC/viewer
integration checks and `git diff --check` in both repositories are recorded in the status ledger.

## 090 — Extract duplicated external-identity validation

**Dependencies:** 087, 089

**Scope:** Extract the duplicated external-identity control and role validation in Strolch's per-element XML
`replaceUser` and `updateUserState` methods into one private helper.

**Acceptance criteria:** Both call sites use the shared helper without changing validation order, exception types or
messages, locking, persistence, or authorization-version behavior. In particular, `updateUserState` retains its stale
authorization-version early return before validation. Focused tests cover valid local/external updates, mismatched
controls, invalid roles/groups, and the stale-version path. Exact test outcomes, Java/Maven versions, and whitespace
checks in both repositories are recorded in the status ledger.

**Completion evidence:** Focused per-element persistence tests, the Strolch privilege suite, Java/Maven versions, and
`git diff --check` in both repositories are recorded in the status ledger.

## 091 — Document third-party OIDC integration

**Dependencies:** 082, 083, 084

**Scope:** Expand the Strolch OIDC module README with an application-facing authorization-code integration guide and a
Pocket ID configuration example. No application or framework behavior changes.

**Acceptance criteria:** Describe the application's initiation and callback endpoints, browser redirects and back-channel
requests; demonstrate the actual client API and transaction lifecycle; explain identity authorization, session handling,
security boundaries, failure cases and Pocket ID configuration. Review examples against the current implementation and
record checks and unrun tests in the status ledger.

**Completion evidence:** Source and documentation review and whitespace checks in both repositories are recorded in the
status ledger.

## 092 — Document local Pocket ID and Intruvia setup

**Dependencies:** 082, 083, 084

**Scope:** Provide a local-development README for running Pocket ID and configuring Intruvia OIDC sign-in without
changing application behavior.

**Acceptance criteria:** Explain prerequisites, isolated local networking, Pocket ID initialization and client setup,
Intruvia configuration, pending approval, optional group mappings, troubleshooting and safe shutdown. Review examples
against current configuration and provider documentation; record exact checks and unrun live tests in the status ledger.

**Completion evidence:** Documentation/source review and whitespace checks are recorded in the status ledger.

## 093 — Add a reusable Strolch OIDC web module

**Dependencies:** 082, 089, 091

**Scope:** Provide optional Strolch JAX-RS browser endpoints over `strolch-oidc` so applications can reuse a secure
authorization-code + PKCE flow and supply their own verified-identity authorization/session policy. Adapt Intruvia to
use the shared flow while retaining its identity binding, role policy, local recovery, viewer cookie and REST/WebSocket
authorization.

**Acceptance criteria:** Applications can register the optional resource and provide a hook that receives only a
verified identity; the default hook grants no roles or application access. The module uses bounded, short-lived,
server-side, browser-bound, single-use transactions; a separate Secure/HttpOnly/SameSite=Lax transaction cookie;
duplicate/replay rejection; fixed clean outcome redirects; and safe handling of OAuth errors. Strolch request/audit
logging does not expose callback query strings, cookies, authorization headers, codes, state, tokens or secrets. Intruvia
reuses the module without changing its callback URLs, CSRF policy, initiation-time old-session revocation, strict viewer
cookie, pending-user behavior, identity/role policy, local recovery or PAT/WebSocket protections. Document module
registration, hooks, single-process/in-memory transaction limitations and proxy logging responsibilities. Tests cover
transaction binding, capacity, expiry, replay, cookie attributes, outcomes, no-default-grants and sensitive-log redaction;
relevant Strolch and Intruvia integration checks and unavailable browser/provider checks are recorded in the status
ledger.

**Completion evidence:** Strolch web-module and logging tests, locally installed-artifact Intruvia OIDC/viewer checks,
documentation review, Java/Maven versions, and whitespace checks in both repositories are recorded in the ledger.

## 094 — Keep shared OIDC REST routes under the Strolch prefix

**Dependencies:** 093

**Scope:** Mount the reusable Strolch OIDC browser API below the framework's `/strolch` prefix so it remains separate
from application APIs. Update Intruvia's fixed callback and initiation URLs without changing its other `/api/v1` routes.

**Acceptance criteria:** The shared login and callback endpoints are only available below `/strolch/oidc`; old
unprefixed routes are not registered or exempted from authentication. Intruvia's configured callback URI, browser
initiation request and transaction-cookie path use the prefixed route; `GET /api/v1/oidc/config` and unrelated
application APIs remain unchanged. Tests assert resource/filter routing, callback URI validation, cookie path, old-route
rejection and unchanged application endpoints. Deployment examples explain the exact IdP redirect-URI update required
for existing deployments. Record exact Java/Maven versions, Strolch and PostgreSQL-backed Intruvia checks, JavaScript
syntax, whitespace results and any unavailable checks in the status ledger.

**Completion evidence:** Focused Strolch web/filter tests, locally installed-artifact Intruvia OIDC/viewer integration
tests, documentation review, and whitespace checks in both repositories are recorded in the ledger.

## 095 — Share XML session persistence implementation

**Dependencies:** —

**Scope:** Remove duplicate session-map update logic in Strolch's `XmlPersistenceHandler.addSession` and
`updateSession` by delegating both methods to one private helper.

**Acceptance criteria:** Preserve store-open validation, disabled-persistence no-op behavior, synchronization on the
session map, certificate-stub replacement, dirty-state handling, and public method behavior. Tests cover add of a new
session, add replacing an existing session, update of an existing or missing session, persistence/reload, disabled
session persistence and closed-handler rejection. Record exact Strolch test outcomes, Java/Maven versions and
whitespace checks in both repositories.

**Completion evidence:** Focused `XmlPersistenceHandlerTest`, `PersistSessionsTest`, the Strolch privilege suite, and
whitespace checks in both repositories are recorded in the status ledger.

## 096 — Remove obsolete privilege secret requirements

**Dependencies:** —

**Scope:** Remove Intruvia's first-start generation/requirement and existing-install validation of Strolch privilege
`secretKey`/`secretSalt`, which are no longer used by the configured default encryption handler. Preserve any legacy
parameters already present in custom runtime templates/configurations; do not rewrite existing installations.

**Acceptance criteria:** Keyless privilege configuration passes runtime validation while malformed XML and DOCTYPE remain
rejected with safe diagnostics, and existing role/user checks remain effective. First-start provisioning neither creates
nor requires the obsolete parameters, leaves legacy values unchanged, and continues enabling session persistence.
The packaged template, deployment-image smoke check, and runtime/backup guidance no longer require these secrets.
Focused unit and PostgreSQL-backed first-start tests, shell syntax, exact Java/Maven versions, and whitespace results
are recorded in the status ledger; unavailable checks and failures are recorded without claiming completion.

**Completion evidence:** Runtime/provisioner regressions, first-start integration, deployment smoke verification where
available, documentation review, Java/Maven versions, and `git diff --check` are recorded in the status ledger.

## 097 — Adopt the released Strolch 2.9.0 baseline

**Dependencies:** 081, 082, 093, 094, 096

**Scope:** Upgrade the root application and standalone runtime-baseline probe from `2.9.0-SNAPSHOT` to the published
Strolch `2.9.0` release, which includes the OIDC features used by Intruvia. Update development, release, and verification
guidance so routine builds and release candidates use the stable version while local framework development remains an
explicit opt-in override. Do not publish an Intruvia release.

**Acceptance criteria:** Both POMs resolve the same stable `2.9.0` release, including `strolch-oidc` and
`strolch-oidc-web`; resolved release artifacts match the official repository, and no Strolch snapshot appears in the
resolved application dependency tree or packaged runtime. The clean runtime-baseline probe and PostgreSQL-backed
`OidcSessionIT`/`ViewerSessionIT` pass against the released artifacts. Updated guidance describes stable release use,
local source-checkout verification/overrides, and the fact that dependency upgrade does not itself publish or approve an
Intruvia release. Record exact Java/Maven versions, commands/results, unrun checks, and whitespace validation in the
status ledger.

**Completion evidence:** Official-versus-resolved artifact checksums, dependency tree and packaged-version checks,
runtime-baseline probe, PostgreSQL OIDC/viewer integrations, documentation review, Java/Maven versions, and
`git diff --check` are recorded in the status ledger.

## 098 — Update the Intruvia Docker registry location

**Dependencies:** —

**Scope:** Update active release configuration, operator guidance, deployment-bundle defaults and isolated regression
expectations to use `images.strolch.li/intruvia`. Preserve Strolch Maven repository URLs and historical execution records.

**Acceptance criteria:** Release workflows and generated deployment bundles use the new image repository; Docker login
and publication guidance names `images.strolch.li`; isolated release and tarball regressions pass without publishing
images or changing deployed installations.

**Completion evidence:** Exact focused regression, shell syntax, reference audit and whitespace-check results are
recorded in the status ledger; external image publication remains unrun.
