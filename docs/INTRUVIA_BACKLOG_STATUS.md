# Intruvia — backlog status

Updated: 2026-12-21 · Task 098 done

Generated reports, logs, checksums, and screenshots have been removed from the current
tree; runnable verification harnesses and the recorded outcomes below remain. Historical
artifact contents can be recovered from repository history.

Links: [specification](INTRUVIA_SPECIFICATION.md) · [numbered backlog](INTRUVIA_BACKLOG.md)

## Execution state

- Current task: **None**.
- Next task: **None**.
- Completed: **98 / 98**. TODO: **0**. IN_PROGRESS: **0**. BLOCKED: **0**.
- Strolch PAT integration replaces the custom verifier; the published 2.8.0-1 release contains the previously verified
  PAT persistence fixes. Task 081 moved the development baseline to 2.9.0-SNAPSHOT; task 097 promoted it to the
  published OIDC-capable 2.9.0 release. Historical custom-token results are superseded. Completed implementation and
  release follow-ups remain recorded in the ledger and execution log below, including application UID/GID handling,
  first-start administration, version-qualified Docker tags, unified
  release/Mastodon flow, metrics, optional HTTP alerting, alert administration, and responsive account controls.
- Foundational decisions specify the MVP boundary, Strolch/Java/JAX-RS/embedded Jetty/Vanilla JS stack, module
  boundaries, generic event model, local MaxMind enrichment, authenticated ingestion/viewing, durable replay and map
  highlighting.
- Dependency pins, application bootstrap, event contracts, persistence, ingestion, viewer sessions, snapshot/history
  reads, WebSocket streaming, browser recovery, deployment and release procedures have recorded verification evidence.
  Historical failures, environment limits and later follow-ups are described in the execution log.

## Status conventions

`TODO` = not started; `IN_PROGRESS` = the single active task; `BLOCKED` = cannot proceed, with a recorded reason and
next action; `DONE` = acceptance criteria passed and evidence recorded. At most one task may be IN_PROGRESS. Change the
summary counts, current/next task and update date whenever status changes.

## Task ledger

| Task | Title                                                                          | Dependencies       | Status | Evidence / blocker                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
|------|--------------------------------------------------------------------------------|--------------------|--------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 001  | Verify and pin the Strolch runtime baseline                                    | —                  | DONE   | Decision (retired task note; see the architecture guide and Git history), [probe](../probes/runtime-baseline/pom.xml), verification (historical output retained in Git history), checksums (historical output retained in Git history). Clean verify: 2 tests passed; REST/WebSocket/lifecycle and Jakarta namespace verified.                                                                                                                                                                                                                                                                                          |
| 002  | Create the Maven modules and application skeleton                              | 001                | DONE   | Architecture (retired task note; see the architecture guide and Git history), clean verify (historical output retained in Git history), process smoke (historical output retained in Git history). Four modules; 2 integration tests passed; packaged page/health and Strolch/Jetty shutdown verified.                                                                                                                                                                                                                                                                                                                  |
| 003  | Define event DTOs and Strolch model mapping                                    | 002                | DONE   | Mapping (retired task note; see the architecture guide and Git history), [schema](api/v1.schema.json), [fixture](api/event-v1.json), clean verify (historical output retained in Git history). 7 contract tests and 2 existing integration tests passed.                                                                                                                                                                                                                                                                                                                                                                |
| 004  | Configure durable Strolch persistence                                          | 003                | DONE   | Local snapshot verification (historical output retained in Git history), binary checksums (historical output retained in Git history), design (retired task note; see the architecture guide and Git history). 7 contract tests and 4 PostgreSQL integration tests passed; restart, rollback, migration, isolation and configuration guards verified.                                                                                                                                                                                                                                                                   |
| 005  | Integrate Strolch PAT machine authentication                                   | 002                | DONE   | Design/provisioning (retired task note; see the architecture guide and Git history), real-PAT and full regression (historical output retained in Git history), lifecycle probe (historical output retained in Git history), source review (historical output retained in Git history), hashes (historical output retained in Git history). 9 unit/HTTP + 4 integration + 2 probe tests pass; historical race resolved upstream.                                                                                                                                                                                         |
| 006  | Implement Fail2ban validation and normalization                                | 003                | DONE   | Validation table/design (retired task note; see the architecture guide and Git history), full verify (historical output retained in Git history), framework hashes (historical output retained in Git history). Strict bounded parsing, canonical IP/time/digest, trusted envelope mapping and separate age policy; 15 unit/HTTP + 4 PostgreSQL integration tests pass.                                                                                                                                                                                                                                                 |
| 007  | Implement local GeoIP enrichment                                               | 003                | DONE   | Design/fixture provenance (retired task note; see the architecture guide and Git history), full acceptance (historical output retained in Git history), review (historical output retained in Git history), artifact hashes (historical output retained in Git history). Real MaxMind reader, lifecycle/configuration, address policy and safe result mapping; 24 unit/HTTP + 4 PostgreSQL/application tests passed.                                                                                                                                                                                                    |
| 008  | Add safe GeoIP database replacement                                            | 007                | DONE   | [Design/update procedure](architecture/geoip-database-updates.md), full verification (historical output retained in Git history), review (historical output retained in Git history), hashes (historical output retained in Git history). Validated staged atomic replacement, concurrent lookup safety, diagnostics and external update example; 30 unit/HTTP + 4 integration tests passed.                                                                                                                                                                                                                            |
| 009  | Implement atomic ingestion and deduplication                                   | 004, 006, 007      | DONE   | Design (retired task note; see the architecture guide and Git history), full verification (historical output retained in Git history), review (historical output retained in Git history), hashes (historical output retained in Git history). Serialized Strolch service/command with receipt recheck and atomic sequence; 30 unit/HTTP + 10 integration tests passed.                                                                                                                                                                                                                                                 |
| 010  | Expose the authenticated ingestion endpoint                                    | 005, 009           | DONE   | Design/configuration (retired task note; see the architecture guide and Git history), full verification (historical output retained in Git history), review (historical output retained in Git history), hashes (historical output retained in Git history). PAT-authenticated POST, bounded parsing, global/instance admission and safe responses; 33 unit/HTTP + 14 PostgreSQL/application integration tests passed.                                                                                                                                                                                                  |
| 011  | Add authenticated viewer sessions                                              | 002, 005           | DONE   | Design/provisioning (retired task note; see the architecture guide and Git history), full acceptance (historical output retained in Git history), review (historical output retained in Git history), hashes (historical output retained in Git history). Framework cookie sessions, exact Origin/CSRF, read authorization, PAT separation, logout/expiry; 34 unit/HTTP + 17 PostgreSQL/application tests passed.                                                                                                                                                                                                       |
| 012  | Implement bounded snapshots and cursor history                                 | 004, 009, 011      | DONE   | Design (retired task note; see the architecture guide and Git history), full acceptance (historical output retained in Git history), review (historical output retained in Git history), hashes (historical output retained in Git history). Locked bounded snapshots, fixed-through pagination, strict/expired cursors and viewer-only reads; 34 unit/HTTP + 22 PostgreSQL/application tests passed.                                                                                                                                                                                                                   |
| 013  | Implement bounded retention and receipt cleanup                                | 009, 012           | DONE   | [Design/configuration](architecture/event-retention.md), full acceptance (historical output retained in Git history), review (historical output retained in Git history), artifact hashes (historical output retained in Git history). Atomic prefix pruning/minAfter, independent receipt expiry/capacity, daily lifecycle sweep; 36 unit/HTTP + 28 PostgreSQL/application tests passed.                                                                                                                                                                                                                               |
| 014  | Implement the ordered WebSocket event stream                                   | 010, 011, 012, 013 | DONE   | Design/protocol (retired task note; see the architecture guide and Git history), full verification (historical output retained in Git history), review (historical output retained in Git history), hashes (historical output retained in Git history). Origin/session/PAT boundary, ordered durable replay/live polling, post-commit wakeup, bounded async queue/deadlines, retention resync and shutdown; 40 unit/HTTP + 35 PostgreSQL/application integration tests passed.                                                                                                                                          |
| 015  | Build the viewer shell and initial map                                         | 011, 012           | DONE   | Design/provenance (retired task note; see the architecture guide and Git history), acceptance (historical output retained in Git history), clean verify (historical output retained in Git history), browser results (historical output retained in Git history), screenshot (historical output retained in Git history), hashes (historical output retained in Git history). Local Leaflet/Natural Earth, authenticated bounded snapshot, safe details, unmapped/empty/error states; 40 unit/HTTP + 35 integration tests and real-session Chromium smoke pass.                                                         |
| 016  | Add immediate per-event visual highlighting                                    | 014, 015           | DONE   | Design (retired task note; see the architecture guide and Git history), acceptance (historical output retained in Git history), clean verify (historical output retained in Git history), browser (historical output retained in Git history), overlap (historical output retained in Git history), hashes (historical output retained in Git history). Incremental live model, independent three-second halos/list highlights, overlap count, reduced motion, off-screen action and 1000-event eviction; 75 Maven tests pass; foreground receipt-to-next-frame p95 40.1 ms (30 arrivals).                              |
| 017  | Implement browser reconnect and resynchronization                              | 016                | DONE   | Design (retired task note; see the architecture guide and Git history), acceptance (historical output retained in Git history), clean verify (historical output retained in Git history), browser (historical output retained in Git history), recovered view (historical output retained in Git history), hashes (historical output retained in Git history). Applied-cursor replay, bounded jitter, session/hello deadlines, visible resnapshot, hidden-event count and lifecycle cleanup; 75 Maven tests and recovery/snapshot/live browser suites pass.                                                             |
| 018  | Ship the Fail2ban action and notification helper                               | 010                | DONE   | Design (retired task note; see the architecture guide and Git history), [installation](../integrations/fail2ban/README.md), acceptance (historical output retained in Git history), helper tests (historical output retained in Git history), deadline setup (historical output retained in Git history), real Fail2ban smoke (historical output retained in Git history), Maven verify (historical output retained in Git history), review (historical output retained in Git history), hashes (historical output retained in Git history).                                                                            |
| 019  | Complete runtime configuration and diagnostics                                 | 008, 010, 013, 014 | DONE   | [Design](architecture/runtime-configuration.md), acceptance (historical output retained in Git history), clean verify (historical output retained in Git history), review (historical output retained in Git history), application hashes (historical output retained in Git history), framework hashes (historical output retained in Git history). 85 tests pass; real DB outage/recovery, operator authorization, counters/IDs, draining commit/restart, socket/reader closure and scaled log rollover.                                                                                                              |
| 020  | Verify the full MVP and capacity targets                                       | 017, 018, 019      | DONE   | Report/limits (historical output retained in Git history), method (retired task note; see the architecture guide and Git history), clean verify (historical output retained in Git history), capacity (historical output retained in Git history), raw audit (historical output retained in Git history), browser (historical output retained in Git history), hashes (historical output retained in Git history). 87 Maven tests and browser/helper/action suites pass; 3100 commits, two browsers/identities, 100000 retained. Combined p95 951/961ms; burst-only p95 9171/9163ms (separate 1s burst target not met). |
| 021  | Document and verify deployment and recovery                                    | 018, 019           | DONE   | [Guide](DEPLOYMENT.md), design (retired task note; see the architecture guide and Git history), acceptance/limits (historical output retained in Git history), clean verify (historical output retained in Git history), rehearsal (historical output retained in Git history), browser (historical output retained in Git history), hashes (historical output retained in Git history). 87 Maven tests pass; fresh packaged runtime, TLS/WSS, scoped PAT rotation/revocation, whole-database/runtime restore and ahead-cursor browser resnapshot pass.                                                                 |
| 022  | Perform the MVP release review                                                 | 020, 021           | DONE   | Release review completed; 87 Maven tests, all three browser suites and 10 helper tests passed. Exact release checks, capacity caveats and historical outcomes are summarized in this ledger.                                                                                                                                                                                                                                                                                                                                                                                                                            |
| 023  | Package a Compose deployment bundle                                            | 022                | DONE   | Prior first-install/admin, release, upgrade, bind-storage, auth and recovery evidence is retained. Arbitrary application UID/GID follow-up passed for default `10001:10001` and custom `23456:34567`, including private ownership/modes, invalid values, startup/restart, password reset and offline operations; exact checks below.                                                                                                                                                                                                                                                                                    |
| 024  | Automate GitHub source releases and announcements                              | 022                | DONE   | Both workflows append the selected release version and canonical tag-specific GitHub URL to custom text; final posts are limited to 500 characters. The source-only path captures composed text before release changes, while unified release previews the exact post. Isolated suites cover version/repository selection, length boundaries, file mutation and failure gates without external publication; follow-up checks below.                                                                                                      |
| 025  | Generate and recover initial account passwords without plaintext files         | 023                | DONE   | Generated initial credential, protected one-time console output, runtime-locked reset and compatibility guide; historical viewer-baseline verification is retained and fresh-install administrator semantics are updated under task 023. See execution log below; published `0.0.2` does not contain this change.                                                                                                                                                                                                                                                                                                       |
| 026  | Allow HTTP origins and persist actionable startup diagnostics                  | 023, 025           | DONE   | HTTP/HTTPS origin and cookie tests, safe persistent startup diagnostics, packaged-entrypoint failure checks, PostgreSQL-backed Maven verify and HTTP Compose/Caddy configuration checks passed; see execution log below.                                                                                                                                                                                                                                                                                                                                                                                                |
| 027  | Publish version-qualified Docker tags                                          | 023, 024           | DONE   | Both workflows publish major, minor and full-version tags, plus mutable `latest` only for non-SNAPSHOT versions; SNAPSHOT suffix detection is case-insensitive. Stable/SNAPSHOT/qualified versions and tag/push failures are covered. Prior and follow-up evidence is retained below.                                                                                                                                                                                                                                                                                                                                   |
| 028  | Simplify deployment onboarding and Fail2ban setup                              | 018, 021           | DONE   | Release-bundle setup sequence, attached first-start exit/password behavior, subsequent Compose startup, PostgreSQL integration and packaged Compose checks passed; no release was published; see execution log.                                                                                                                                                                                                                                                                                                                                                                                                         |
| 029  | Downloadable Fail2ban onboarding                                               | 018, 023, 028      | DONE   | Short token-free browser command downloads a credential-free public launcher; readable setup sections, protected installer flow, and default SSH setup are covered by Python, Node, REST packaging, and app authentication tests. See latest execution-log entry.                                                                                                                                                                                                                                                                                                                                                       |
| 030  | Machine-first provisioning and long-lived tokens                               | 005, 023, 029      | DONE   | Machine-ID defaults, optional overrides, 3650-day/practical non-expiring PAT issuance and rotation, browser flows, and PostgreSQL restart/revocation lifecycle passed; see execution log.                                                                                                                                                                                                                                                                                                                                                                                                                               |
| 031  | Usable access administration                                                   | 023, 029, 030      | DONE   | Separate accessible user/machine lists, later installer access, additive token rotation and one-time secret protection; browser and installer checks passed, see execution log.                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| 032  | Refresh the Intruvia web interface                                             | 031                | DONE   | Design (retired task note; see the architecture guide and Git history), verification and screenshots (historical output retained in Git history), login (historical output retained in Git history), viewer (historical output retained in Git history), admin (historical output retained in Git history). Dark responsive login/viewer/access console, four bounded-snapshot metrics, themed map/event details, and differentiated admin actions; Maven, installer and 015/016/023/032 browser checks passed.                                                                                                         |
| 033  | Clarify user and machine administration                                        | 032                | DONE   | Desktop screenshot (historical output retained in Git history), mobile screenshot (historical output retained in Git history). Responsive user/machine tables, create/detail dialogs and shared confirmation dialog; Maven, Node, admin/UI browser regressions and whitespace checks passed. See execution log.                                                                                                                                                                                                                                                                                                         |
| 034  | Show GeoIP database status in administration                                   | 008, 031           | DONE   | Immutable GeoIP status snapshot, guarded asynchronous startup count, immediate replacement count, admin-only uncached status API and independent safe-rendering GeoIP tab. 14 core tests, 5 PostgreSQL-backed `ViewerSessionIT` tests and 9 Node tests pass; Maven unit reactor and whitespace checks pass. Broad integration run had one unrelated session-limit threshold mismatch; see execution log.                                                                                                                                                                                                                |
| 035  | Persist viewer sessions by default                                             | 011, 021           | DONE   | Template and first-start provisioning enable persistence; absent and false template cases are covered by unit tests, with PostgreSQL-backed provisioner coverage. Existing runtimes remain untouched; manual opt-in/out and session-token backup protection are documented. Exact evidence follows.                                                                                                                                                                                                                                                                                                                     |
| 036  | Add a security metrics dashboard                                               | 012, 015, 034      | DONE   | Authenticated event metrics API, deterministic aggregation, safe auto-refresh dashboard and map/dashboard navigation; unit, Node and PostgreSQL-backed `EventReadIT` checks pass. See execution log.                                                                                                                                                                                                                                                                                                                                                                                                                    |
| 037  | Add configurable HTTP alerting                                                 | 002, 004, 012      | DONE   | Optional Gotify-compatible event pushes and recurring summaries, protected state, and lifecycle-managed event polling; unit and PostgreSQL-backed delivery/lifecycle checks pass. See execution log below.                                                                                                                                                                                                                                                                                                                                                                                                              |
| 038  | Configure HTTP alerting in the administration UI                               | 032, 037           | DONE   | Authenticated UI/API settings, protected persistence and immediate runtime updates require no backend edits or restarts. Native checkbox JSON is accepted, validation feedback is actionable, and failures appear in an accessible global dialog; see execution log below.                                                                                                                                                                                                                                                                                                                                              |
| 039  | Simplify the header account controls                                           | 032                | DONE   | Map/Dashboard remain visible; Manage access and Log out are grouped under the username with admin-only access, keyboard/outside/navigation/session dismissal, active-admin indication and 320px support. See execution log for focused tests, browser evidence and subsequent unrelated-worktree failures.                                                                                                                                                                                                                                                                                                              |
| 040  | Add IP lookup links to event details and alert pushes                          | 015, 037           | DONE   | Safe CrowdSec CTI and Shodan links in event details and Gotify event pushes; Java, Node, IDE build, syntax and whitespace checks passed. See execution log.                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 041  | Highlight event sources in the map event stream                                | 015, 036           | DONE   | Event stream labels safely use allowlisted Fail2ban teal and CrowdSec orange classes matching map markers and legend swatches; unknown sources remain neutral. Node, syntax, IDE build and whitespace checks passed. See execution log.                                                                                                                                                                                                                                                                                                                                                                                 |
| 042  | Remove the historical GeoIP degradation banner                                 | 015, 034           | DONE   | Removed the history-derived map warning while preserving individual GeoIP reasons, rolling metrics and administrator diagnostics. Node, syntax, IDE build and whitespace checks passed; browser smoke prerequisites were unavailable. See execution log.                                                                                                                                                                                                                                                                                                                                                                |
| 043  | Search retained events by IP address                                           | 012, 013, 015, 032 | DONE   | Authenticated exact-IP search, fixed-through pagination and retention expiry; focused PostgreSQL-backed integration, Node, IDE build, syntax and whitespace evidence recorded below.                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| 044  | Navigate from event IPs to retained-event search                               | 043                | DONE   | Accessible snapshot/live IP actions open and run retained-history search; safe text, missing-IP, callback/navigation and delayed-snapshot behavior covered. Full web suite (57), IDE build, syntax and whitespace checks passed; no browser E2E run. See execution log.                                                                                                                                                                                                                                                                                                                                                 |
| 045  | Present IP-search event details in a header and table                          | 043, 044           | DONE   | Shared IP overview with validated CrowdSec/Shodan links and labeled reference GeoIP; accessible paginated table preserves per-event source details/times/GeoIP and safe text, while replaced/expired searches clear stale results. Full web suite (57), syntax, IDE build and whitespace checks passed; no browser E2E. See execution log.                                                                                                                                                                                                                                                                              |
| 046  | Remove GeoIP observations from IP-search event rows                            | 045                | DONE   | Five-column event table omits per-event GeoIP while the overview retains its labeled reference observation; focused/full Node, syntax, IDE build and whitespace checks passed. No browser E2E. See execution log.                                                                                                                                                                                                                                                                                                                                                                                                       |
| 047  | Navigate from dashboard IP rankings to retained-event search                   | 036, 043           | DONE   | Most active IP entries with original keys are accessible buttons that navigate to and immediately run retained-event search; missing keys and non-IP rankings stay noninteractive. Focused/full web tests, syntax, IDE build and whitespace checks passed. No browser E2E. See execution log.                                                                                                                                                                                                                                                                                                                           |
| 048  | Search retained events by machine                                              | 043, 047           | DONE   | Authenticated exact `source.instanceId` search uses fixed-head pagination and expiry semantics; machine actions navigate from the event stream, Dashboard and administration. PostgreSQL integration, web tests, syntax, IDE build and whitespace checks passed; no browser E2E. See execution log.                                                                                                                                                                                                                                                                                                                     |
| 049  | Add location to machine event search and omit received time from search tables | 046, 048           | DONE   | Machine rows include safe per-event location with unavailable fallback; both IP and machine tables omit Received while IP overview reference GeoIP remains. Focused/full web tests, syntax, whitespace and ledger checks passed; no browser E2E. See execution log.                                                                                                                                                                                                                                                                                                                                                     |
| 050  | Simplify README prose and audit documentation paragraphs                       | None               | DONE   | Simplified README sections and split dense prose in project guides. Audited 18 tracked Markdown files: 646 prose paragraphs, none over three sentences; structured list continuations and historical log entries preserved. 133 local links/heading anchors resolve; 12 external links skipped. IDE build and `git diff --check` passed; no browser verification (documentation-only). See execution log.                                                                                                                                                                                                               |
| 051  | Separate advanced deployment guidance                                         | None               | DONE   | Concise Compose first-start guide, preserved advanced reference, retargeted links, and packaged both guides. Markdown link/anchor audit, shell syntax, tarball regression, and whitespace checks passed; stale runtime-template baselines refreshed from unchanged tracked files. See execution log.                                                                                                                                                                                                                                                                                                  |
| 052  | Add CrowdSec deployment onboarding                                            | None               | DONE   | Concise machine/token setup, protected HTTPS command, profile merge/IP filter, plugin test and service reload added beside Fail2ban. Source behavior and local links verified; `git diff --check` passed. See execution log.                                                                                                                                                                                                                                                                                                                                                                                               |
| 053  | Configure unified release credentials and Mastodon visibility                 | 024                | DONE   | Added flags, automatic/explicit trusted environment-file loading, file → environment → flag precedence, `GITHUB_TOKEN` to `GH_TOKEN` mapping, visibility validation/posting, approval-plan preview, tests and operator documentation. JDK/Maven prerequisites, shell syntax, unified regression and whitespace checks passed; no release was published. See execution log.                                                                                                                                                                                                                                      |
| 054  | Publish administrator-managed firewall IP feeds                              | 005, 013, 031, 043 | DONE   | Dynamically generated, uncached IPv4/IPv6 feeds use dedicated Strolch PATs; admin UI issues, lists and revokes overlapping tokens. PostgreSQL runtime integration, core/web targeted tests and whitespace checks pass. Full web suite: 68/71; three pre-existing CSS-format regex assertions fail despite the expected multiline rules being present. Exact evidence below.                                                                                                                                                                                              |
| 055  | Fix firewall feed token provisioning and operational logging                 | 054                | DONE   | Existing runtimes add only the missing feed-only role without replacing unrelated XML; incompatible roles fail safely. Token creation returns a feed-specific error and logs request-correlated, message-sanitized stack traces. SLF4J/Logback INFO, JUL forwarding, bounded rotation and operator guidance are covered by focused Maven and PostgreSQL integration checks; see execution log.                                                                                                                                                                            |
| 056  | Suppress repetitive Strolch timing summaries                                 | 055                | DONE   | Appender-level filtering suppresses only matching INFO timing summaries from `AbstractTransaction` and `StrolchComponent`; console/file regression tests retain unrelated INFO, warnings/errors and SAX output. Java 25/Maven focused suite (3 tests), negative control and whitespace check passed; see execution log.                                                                                                                                                                                                                                      |
| 057  | Require Bearer authorization for firewall feeds                              | 054                | DONE   | Firewall feeds require one Bearer header and reject token query parameters; the UI presents the token separately from credential-free URLs. PostgreSQL integration passed (3 tests), focused web tests passed (2), and whitespace checks passed; see execution log.                                                                                                                                                                                                                                                                                               |
| 058  | Synchronize event model templates into Strolch realms                         | 004                | DONE   | Startup validates and synchronizes only the three packaged Intruvia templates before migrations; model creation reads transaction templates. Real-transaction mapper/parser tests and PostgreSQL restart repair, retained-data and migration-version checks pass; exact evidence follows.                                                                                                                                                                                                                                                                             |
| 059  | Show map events in a configurable rolling time window                         | 012, 013, 015, 016, 017 | DONE   | Occurrence-time `since` history paging, 24-hour default and 7/30-day selector, complete fixed-head map bootstrap, rolling expiry and a 100-row recent list. PostgreSQL `EventReadIT` (8), full web suite (79), Java 25/Maven verification and whitespace checks pass; exact results below.                                                                                                                                                                                                                      |
| 060  | Make firewall feed tokens compatible with OPNsense                             | 057                | DONE   | Newly issued feed PATs use canonical unpadded Base64URL and pass OPNsense's URL-safe 512-character token constraint; raw PAT Bearer compatibility, strict decoding, tamper rejection, feed isolation and lifecycle are verified. PostgreSQL integration (3), focused web tests (2), Node syntax and whitespace checks passed; no live OPNsense device test. See execution log.                                                                                                                                                            |
| 061  | Keep firewall feed URLs available after token issuance                          | 060                | DONE   | Credential-free URLs initialize on each admin-page visit and remain visible/copyable outside the one-time token panel; dismissal clears only the secret, and confirmation/revocation wording distinguishes shared URLs from credentials. URL layout styling is preserved. Focused web tests (4) and full web suite (81) pass; JavaScript syntax and whitespace checks pass. See execution log.                                                                                                                                                                            |
| 062  | Align the map-window label and dropdown                                     | 059                | DONE   | Shared label margin/full-width select overrides align the picker with Refresh map; desktop and 320px Chromium geometry, selector options, focused viewer-window tests (8), syntax and whitespace checks pass. Full fixture browser run was blocked before build by missing Playwright; see execution log.                                                                                                                                                                                                                                                                                         |
| 063  | Explain firewall feed window configuration                                   | 061                | DONE   | Admin UI, README and specification explain `?days=30`, decimal integer values 1–30, the 7-day default and independence from token validity; occurrence-time selection, retention limits and not-an-active-ban caveats remain clear. Reviewed against the REST validation contract; `git diff --check` passed. Automated tests skipped for text-only changes. See execution log.                                                                                                                                                                            |
| 064  | Restore browser navigation between Intruvia views                            | 039, 044, 048      | DONE   | Same-URL browser history restores map, Dashboard, IP/machine searches and authorized administration; normalized/empty search, duplicate-state, brand-home hash prevention, login/logout, session/admin authorization, denied fallback and history-state isolation tests pass. Focused app-navigation 6/6 and full web suite 89/89; syntax and whitespace checks pass. Chromium loaded packaged modules and rendered login against the static server; authenticated E2E was unavailable without a backend and Playwright/Puppeteer. See execution log. |
| 065  | Add IP actions to machine-search results                                    | 040, 048, 064      | DONE   | Valid IPv4/IPv6 source IPs in Fail2ban and CrowdSec rows navigate to retained IP search and expose fixed CrowdSec CTI/Shodan links; malformed/missing values remain text-only. Paging, safe target/rel, no-background-provider-request behavior and Back/Forward are covered. Focused web tests 15/15, full suite 92/92, JavaScript syntax checks and `git diff --check` pass. See execution log. |
| 066  | Show search results newest first                                             | 043, 048, 049      | DONE   | IP and machine search pages use occurrence-descending bounded cursors with sequence-descending ties, fixed head/floor, filter binding and retention expiry. PostgreSQL `EventReadIT` 9/9, full web Node suite 92/92, syntax and whitespace checks pass. Full Maven verification has one unrelated `RuntimeOperationsIT` sensitive-log assertion failure, reproduced in isolation; see execution log. |
| 067  | Redact database URLs in operational logs                                     | 055, 056           | DONE   | Shipped console/file formatters redact JDBC URLs in messages and exception traces without weakening sensitive-log assertions. Focused logging tests 4/4, isolated `RuntimeOperationsIT` 5/5, full PostgreSQL verification 66/66, documentation and whitespace checks passed; see execution log. |
| 068  | Restore reviewed administrator bundle packaging                              | 024, 051           | DONE   | Reviewed feed-only template baseline, package-role assertion, release gate and recovery procedure; tarball and unified release regressions, shell syntax and whitespace checks pass. No POMs or release artifacts changed. See execution log. |
| 069  | Update Jetty for reported security advisories                               | —                  | DONE   | Root and runtime-baseline manifests now pin Jetty 12.0.42; both complete runtime trees resolve all Jetty modules at 12.0.42. PostgreSQL reactor verification passed 66/66. The probe's API/classpath test passed; REST/WebSocket/lifecycle setup is blocked by its pre-existing non-empty fixed destination and is recorded in the execution log. `git diff --check` passed. |
| 070  | Manage removed and allowlisted IP addresses                                   | 054, 057, 059, 064, 066 | DONE   | Persistent canonical-IP state, required comments, independent reversible map removal/feed allowlisting, administrator API/UI, resync, retention/search preservation, and docs are verified. Full PostgreSQL reactor 69/69 and full web suite 93/93 pass; exact history and toolchain evidence follows. |
| 071  | Review allowlisted IPs and keep search views exclusive                        | 070                | DONE   | Active allowlist entries show the current comment and transition time/administrator; legacy records remain unknown, and IP/machine search views are exclusive. PostgreSQL `IpManagementIT` 1/1, full web suite 96/96, JavaScript syntax, and whitespace checks pass; exact evidence follows. |
| 072  | Recover map layout when returning to the map                                  | 015, 064           | DONE   | Map layout invalidates on navigation/history/admin fallback; deferred initial fit handles hidden construction without resetting later viewport. Focused 12/12 and full web 100/100 pass; JavaScript syntax and whitespace checks pass. Browser E2E unavailable because Playwright/Puppeteer are absent. See execution log. |
| 073  | Remove IPs from the allowlist                                                | 070, 071           | DONE   | Administrator-only, exact-Origin/CSRF-protected removal clears allowlisting and attribution while preserving comments, independent removal, and events. PostgreSQL checks 3/3, web suite 102/102, focused web 4/4, syntax and whitespace pass; exact results and initial failures are recorded below. |
| 074  | Add an About menu item with system details                                    | 011, 039, 064      | DONE   | Authenticated About dialog, packaged Intruvia/Strolch versions, product/license/source details, focus/session/history coverage, and README/spec updates. Web suite 105/105 and Maven package (45 app tests) pass; exact package versions, syntax and whitespace verified. PostgreSQL-backed static HTTP check unavailable because test DB variables are missing; see execution log. |
| 075  | Add and edit allowlisted IPs                                                 | 070, 071, 073      | DONE   | Administrator-only add/edit API and accessible allowlist form preserve independent map-removal state and attribution; canonical IPv4/IPv6, conflict, stale-source, authorization, CSRF, refresh, and error behavior verified. PostgreSQL integration 3/3, full web suite 108/108, syntax, Java 25/Maven, and whitespace checks passed; see execution log. |
| 076  | Sort allowlisted IPs numerically                                               | 075                | DONE   | Administrator allowlist is sorted by address family and unsigned canonical bytes; additions and address edits retain that order. PostgreSQL `IpManagementIT` 4/4, full Node suite 109/109, JavaScript syntax, Java 25/Maven, and whitespace checks passed; see execution log. |
| 077  | Include a commit changelog in unified GitHub releases                         | 024                | DONE   | Commit-linked changelog notes use the latest reachable stable tag or all history for a first release; shallow or incomplete remote tag history fails before POM edits. First/subsequent release boundaries, ignored prerelease/unreachable tags, exact notes input, and history failures pass the unified regression suite. Java 25.0.5.1, Maven 3.10.2, shell syntax, GitHub CLI stdin option, and whitespace checks verified; no live release published. See execution log. |
| 078  | Preview release notes before release approval                                 | 077                | DONE   | The complete changelog is shown before confirmation, then branch head and stable-tag history are revalidated before POM edits; first/subsequent preview equality, cancellation, changed-head/tag-history failures, shell syntax, Java 25.0.5.1, Maven 3.10.2, docs, and whitespace checks passed. No live release was published. See execution log. |
| 079  | Log long-running unified release actions                                      | 078                | DONE   | Operator-visible progress precedes remote/history checks, both Maven modes, image/bundle builds, Git/registry pushes, GitHub operations, and Mastodon posting. Command-start ordering, both build modes, failure paths, exact notes, secrets, and recovery are covered; Java 25.0.5.1, Maven 3.10.2, shell syntax, unified regression, docs, and whitespace checks passed. No live release published; see execution log. |
| 080  | Equalize version cards in the About dialog                                    | 074                | DONE   | About version cards have equal widths and matching font sizes at 1440px and 320px; an extended SNAPSHOT value wraps without overflow, and an unrelated dialog retains its prior grid. `git diff --check` passed; Maven and automated suites were not run for this CSS-only change. See execution log. |
| 081  | Adopt Strolch 2.9.0-SNAPSHOT for OIDC development                              | —                  | DONE   | Root/probe resolve `2.9.0-SNAPSHOT` from the official snapshot repository. PostgreSQL reactor: 72/72; runtime probe: 2/2; packaged About metadata and Strolch agent JAR show the snapshot version. Java 25.0.5.1, Maven 3.10.2, and `git diff --check` passed; see execution log. |
| 082  | Secure optional OpenID Connect login                                          | 081                | DONE   | Collision-safe Strolch identity/session binding, `strolch-oidc`, Intruvia login/pending flow, explicit group mappings, admin overrides/blocking and deployment/upgrade documentation. Full local Strolch reactor 1046 tests (0 failures, 20 skipped); clean PostgreSQL Intruvia reactor 120 unit + 77 integration; web 109/109; real Chromium + Keycloak 26.4 cross-site run 26/26 plus restart 3/3; tarball regression passed. See execution log. |
| 083  | Add configurable OIDC scopes                                               | 082                | DONE   | Strolch and Intruvia accept ordered, bounded, validated scope lists; `openid` remains mandatory/default and is prepended by Intruvia when omitted. Requested scopes appear in authorization only (Nimbus disallows repeating scope for authorization-code token requests). Strolch OIDC 12/12; Intruvia unit 78/78; PostgreSQL `OidcSessionIT` 5/5 and `ViewerSessionIT` 5/5; offline local-artifact verification and whitespace checks passed. See execution log. |
| 084  | Verify Pocket ID and document OIDC provider limits                          | 083                | DONE   | Real Chromium + Pocket ID 3.1.0 over HTTPS (no `allowHttpLoopback`): browser suite 31/32 in each of two topologies (sole failure a topology-dependent test assertion, explained in the log), consent variant 4/4, restart 5/5, signing-algorithm matrix 6/6, AKP-key coexistence 1/1, and non-loopback HTTP `INTERNAL_APP_URL` rejected before any token request. Deployment guide documents internal endpoints, algorithm limits/ML-DSA status and Pocket ID/Keycloak notes; logs secret-free; `git diff --check` passed. See execution log. |
| 085 | Harden OIDC administration and sign-in | 084 | DONE | Atomic version checks, startup validation, stale callbacks, display fixes and shorter guidance. 124 unit, 13 integration and 110 web tests passed. |
| 086 | Preserve monolithic privilege data and support OIDC with per-element XML | 085 | DONE | Checksum-verified migration backup and rollback, exclusive store locks, collision-safe external identities and revocation; new installations use per-element XML. Strolch PerElement 33/33; clean PostgreSQL reactor 80 integration tests; Compose startup/restart and offline recovery passed. See execution log. |
| 087 | Extract shared XML persistence helpers | 086 | DONE | Shared external-identity validation/role policy, lock acquisition and durable atomic replacement; both handlers retain backend-specific openers/temp naming and lifecycle behavior. Strolch privilege 147 tests (0 failures/errors, 6 skipped), local install and PostgreSQL OIDC/viewer integrations 13/13 passed; Java 25.0.5.1, Maven 3.10.3, both whitespace checks passed. See execution log. |
| 088 | Extract challenge expiration checks into a shared helper | — | DONE | Three challenge-expiry checks share one private helper; ordering, threshold, invalidation and error behavior preserved. Focused `CertificateTokenHashingTest` 7/7; complete privilege suite 149 tests, 0 failures/errors, 6 skipped; Java 25.0.5.1, Maven 3.10.3, both whitespace checks passed. See execution log. |
| 089 | Serialize XML reloads and fail closed on persistence uncertainty | 086, 087 | DONE | Existing per-element stores fail startup/reload on missing or unavailable model directories without publishing partial state; fresh setup and migration remain supported. Monolithic external-identity user-write failures disable subsequent model/session lookups. Strolch privilege 153 tests (0 failures/errors, 6 skipped), per-element focused 38/38, PostgreSQL 18.7 OIDC/viewer integrations 13/13, Java 25.0.5.1, Maven 3.10.3, both whitespace checks passed. See execution log. |
| 090 | Extract duplicated external-identity validation | 087, 089 | DONE | `PerElementXmlPersistenceHandler` now shares external-identity control and role validation between `replaceUser` and `updateUserState`; exact exception behavior and stale-version ordering are preserved. Focused per-element tests 39/39; full privilege install 154 tests (0 failures/errors, 6 skipped); Java 25.0.5.1, Maven 3.10.3, both whitespace checks passed. See execution log. |
| 091 | Document third-party OIDC integration | 082, 083, 084 | DONE | Strolch OIDC README documents Pocket ID setup, browser and server requests, APIs, identity/session integration and security responsibilities. Reviewed against current sources; relative documentation link and `git diff --check` in both repositories pass. No tests run for documentation-only changes. See execution log. |
| 092 | Document local Pocket ID and Intruvia setup | 082, 083, 084 | DONE | Added source-only loopback Pocket ID/host-run Intruvia walkthrough, with setup, manual approval, group mapping, recovery and networking limitations. Reviewed configuration, UI, provider documentation, links and whitespace; no new live run. See execution log. |
| 093 | Add a reusable Strolch OIDC web module | 082, 089, 091 | DONE | Optional Strolch JAX-RS OIDC initiation/callback resource, verified-identity application hook, bounded browser-bound one-time transactions, safe request/audit logging, and Intruvia adapter preserving policy/cookies. Focused Strolch reactor install: 12 targeted tests passed; clean PostgreSQL 18.7 Intruvia reactor selected OIDC/viewer integrations 13/13; Java 25.0.5.1+2-zulu, Maven 3.10.3, both staged/unstaged whitespace checks passed. See execution log. |
| 094 | Keep shared OIDC REST routes under the Strolch prefix | 093 | DONE | Shared OIDC routes now use `/strolch/oidc`; Intruvia uses the prefixed login/callback and cookie path while retaining `/api/v1/oidc/config`. Strolch focused install 22/22; PostgreSQL 18.7 OIDC/viewer integrations 13/13; Java 25.0.5.1, Maven 3.10.3, Node 26.14.0 and both repositories' whitespace checks passed. See execution log. |
| 095 | Share XML session persistence implementation | — | DONE | `addSession` and `updateSession` delegate to a private shared upsert preserving open-store checks, disabled-persistence behavior, synchronized replacement and dirty-state handling. Focused session/XML tests 31/31; full privilege reactor 156 tests (0 failures/errors, 6 skipped); Java 25.0.5.1+2-zulu, Maven 3.10.3, both repositories' staged/unstaged whitespace checks passed. See execution log. |
| 096 | Remove obsolete privilege secret requirements | — | DONE | Keyless privilege XML validates; malformed XML/DOCTYPE and missing monolithic/per-element roles/users remain rejected. First-start preserves legacy parameters and enables session persistence; the packaged template omits obsolete fields. Focused 13/13; clean PostgreSQL verify: 50 unit tests and `FirstStartProvisionerIT` 3/3 on PostgreSQL 18.7; Docker image smoke, shell syntax and whitespace checks passed. Java 25.0.5.1+2-zulu, Maven 3.10.3. See execution log. |
| 097 | Adopt the released Strolch 2.9.0 baseline | 081, 082, 093, 094, 096 | DONE | Root/probe pin official `2.9.0`; stable-release and opt-in local snapshot guidance updated. Isolated-cache PostgreSQL reactor 83 tests, OIDC/viewer integrations 16/16, runtime probe 2/2, official POM/JAR checksums and packaged agent/OIDC JARs verified; Java 25.0.5.1, Maven 3.10.3, `git diff --check` passed. See execution log. |
| 098 | Update the Intruvia Docker registry location | — | DONE | Active release guidance, release/tarball regression expectations, and deployment-bundle image assertions use `images.strolch.li/intruvia`. Shell syntax, three focused regressions, reference audit, and `git diff --check` passed; historical execution records and unrelated Maven repository URLs are preserved. No image was published. See execution log. |

## Execution log

### 2026-12-21 — task 098 completed

- Junie: task 098 IN_PROGRESS → DONE after the focused acceptance checks passed. Counts: DONE 98 / 98, TODO 0,
  IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Active Docker image references in the backlog, release guidance and isolated release/tarball expectations use
  `images.strolch.li/intruvia`. The `scripts/release-config.sh` registry change was already present when work began and
  remains unchanged. Historical status-log references and unrelated Strolch Maven repository URLs were preserved.
- Initial `java -version && mvn -version` exited 127 because `java` was not on the shell PATH. After initializing SDKMAN,
  OpenJDK `25.0.5.1+2-tem` and Maven `3.10.3` were selected and verified in the same shell as the checks.
- Shell syntax: `bash -n` passed for `scripts/build-deployment-tarball.sh`, `scripts/test-deployment-tarball.sh`,
  `scripts/release.sh`, `scripts/test-unified-release.sh`, and `scripts/test-release-workflow.sh`.
- Regressions: `bash scripts/test-release-workflow.sh` and `bash scripts/test-unified-release.sh` both exited 0 with
  their pass messages. `bash scripts/test-deployment-tarball.sh` exited 0; archive generation and SHA-256 checks passed.
- The audit of the former image path found matches only in historical execution-log records; active image references use
  the new host. `git diff --check` exited 0.
- Unrun by design: no Maven build/test, registry login, image push/pull, live release or deployed-installation change was
  performed. The task changes release documentation and isolated shell regression expectations only.

### 2026-12-21 — task 098 started

- Task 098 is IN_PROGRESS after confirming task 097 is DONE and no dependencies are required. Counts: DONE 97 / 98,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 098, next task none. Scope: update the active Intruvia Docker image
  repository to `images.strolch.li/intruvia` without changing deployed installations or publishing an image.

### 2026-12-21 — task 097 completed

- Root and runtime-baseline POMs now pin released Strolch `2.9.0`; development, release and OIDC verification guides
  describe the stable default and the explicit `-Dstrolch.version=2.9.0-SNAPSHOT` override for local framework work.
  The release guide directs builds with untrusted user-local caches to a fresh Maven repository through `MAVEN_OPTS`.
  No Intruvia release was published.
- Verified OpenJDK `25.0.5.1` and Maven `3.10.3`. In the isolated repository
  `target/strolch-2.9.0-release-check`, `scripts/verify-postgresql.sh
  -Dmaven.repo.local="$PWD/target/strolch-2.9.0-release-check"` passed the clean five-module reactor: 83 tests, 0
  failures/errors/skips, on PostgreSQL `18.7`. The same script with
  `-Dit.test=OidcSessionIT,ViewerSessionIT` passed the selected 16 integration tests with 0 failures/errors/skips.
  `mvn -B -f probes/runtime-baseline/pom.xml
  -Dmaven.repo.local="$PWD/target/strolch-2.9.0-release-check" clean verify` passed 2/2 tests, including REST,
  WebSocket and lifecycle checks. The isolated `mvn -B -pl intruvia-app -am dependency:tree -Dincludes=li.strolch:*
  -Dmaven.repo.local="$PWD/target/strolch-2.9.0-release-check"` tree contains only Strolch `2.9.0` artifacts,
  including `strolch-oidc` and `strolch-oidc-web`.
- SHA-256 values for the isolated POM/JAR pairs matched direct downloads from the official release repository:
  `strolch-agent` POM `21f869babd0fabcde1e3426fbe4282e568a82c53bb41f46acf39d51bf451022c`, JAR
  `2479b83b73f0286957ac5fb55f7fadb59914a27d7defbfaae36c6b174660a134`; `strolch-oidc` POM
  `bedd8d835afb0a4bfd0452df05a76c1c928e8aa9cdb56cc1f397ea5ea89c88e5`, JAR
  `ebaaa2798cd9d749e0802c9387164b242c8195086a62712aa91c4395c5500cba`; `strolch-oidc-web` POM
  `ccc4093d15d40cde3507e799ab42ab975b0c0a5c3deef61841ff75093fd62928`, JAR
  `e931eb4d1b3af558e96e99bf0ea3e831cced0e713f4f169d2fc77aa034838d6d`. The three packaged runtime JARs have the
  matching official hashes. The pre-existing `$HOME/.m2` `strolch-agent` JAR was a local install with a different hash;
  it was left untouched, and all acceptance builds used the isolated repository. Use a fresh local repository for the
  next release build if the user cache remains untrusted.
- `git diff --check` passed. No live identity-provider/browser test was run against this release. Counts: DONE 97 / 97;
  TODO 0; IN_PROGRESS 0; BLOCKED 0; current/next task none.

### 2026-12-21 — task 097 started

- Task 097 is IN_PROGRESS after confirming dependencies 081, 082, 093, 094 and 096 are DONE. Counts: DONE 96 / 97,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 097, next task none. Scope: make published Strolch 2.9.0 the default
  dependency baseline without publishing an Intruvia release.

### 2026-12-20 — task 096 completed

- Removed Intruvia's `secretKey`/`secretSalt` startup checks and first-start generation/requirement. Keyless configurations
  validate while secure XML parsing, malformed XML/DOCTYPE rejection, and privilege role/user validation remain intact.
  Provisioning leaves legacy template values unchanged and still enables `persistSessions`; the packaged template and
  deployment smoke check now require no obsolete encryption parameters. Runtime and backup guidance were corrected.
- Regression-first verification reproduced the old failure: the initial focused run had 3 errors with the obsolete
  `configure secretKey and secretSalt` diagnostic. After the change, focused
  `mvn -o -pl intruvia-app -am -Dtest=RuntimeConfigurationTest,FirstStartProvisionerTest
  -Dsurefire.failIfNoSpecifiedTests=false test` passed 13/13 (0 failures/errors).
- Verified Java `25.0.5.1+2-zulu` and Maven `3.10.3`. Clean
  `scripts/verify-postgresql.sh -o -pl intruvia-app -am -Dit.test=FirstStartProvisionerIT` passed all five reactor
  modules, 50 unit tests, and `FirstStartProvisionerIT` 3/3 against PostgreSQL `18.7`. The packaged Docker deployment
  smoke `bash scripts/verify-deployment-image.sh` passed, including the no-obsolete-parameters template assertion;
  `bash -n scripts/verify-deployment-image.sh` and `git diff --check` passed. No required checks remain unrun.
- The pre-fix regression run intentionally failed as expected; GeoIP warnings and deliberately exercised alerting/logging
  error output during passing tests were non-failing. Counts: DONE 96 / 96; TODO 0; IN_PROGRESS 0; BLOCKED 0; no
  current/next task.

### 2026-12-20 — task 096 started

- Task 096 is IN_PROGRESS after confirming tasks 001–095 are DONE. Counts: DONE 95 / 96, TODO 0, IN_PROGRESS 1,
  BLOCKED 0; current task 096, next task none. Scope: remove obsolete privilege secret requirements without rewriting
  existing installations or changing legacy values.

### 2026-12-18 — task 095 completed

- `XmlPersistenceHandler.addSession` and `updateSession` now delegate to private `upsertSession`; it retains validation
  before the persistence-disabled no-op, synchronization on the session map, certificate-stub replacement and dirty
  marking. Regressions cover update-as-insert, add-as-replacement, update of an existing entry, persistence/reload,
  disabled persistence and closed-handler rejection.
- Verified Java `25.0.5.1+2-zulu` and Maven `3.10.3`. Focused
  `mvn -o -pl strolch-privilege -am -Dtest=XmlPersistenceHandlerTest,PersistSessionsTest
  -Dsurefire.failIfNoSpecifiedTests=false test` passed 31/31; full `mvn -o -pl strolch-privilege -am test` passed 156 tests
  with 0 failures/errors and 6 skipped. The first focused run exposed XML's millisecond timestamp precision in the test
  expectation; the assertion now compares the persisted value at that precision, and the rerun passed.
- Staged and unstaged `git diff --check` passed in both repositories. Maven emitted the existing repository-credential
  scope warning for `repo.strolch.li`; it did not affect the builds. Intruvia tests were not run because no Intruvia code
  changed. Counts: DONE 95 / 95; TODO 0; IN_PROGRESS 0; BLOCKED 0; no current/next task.

### 2026-12-18 — task 095 started

- Task 095 is IN_PROGRESS after confirming tasks 001–094 are DONE. Counts: DONE 94 / 95, TODO 0, IN_PROGRESS 1,
  BLOCKED 0; current task 095, next task none. Scope: share the identical XML session insertion/replacement logic without
  changing persistence, locking or lifecycle behavior.

### 2026-12-18 — task 094 completed

- The reusable Strolch resource now mounts at `strolch/oidc`; its fixed callback validator requires
  `/strolch/oidc/callback`, and only the prefixed login/callback are exempted from the Strolch authentication filter.
  Intruvia initiation and callback use `/api/v1/strolch/oidc`, the transaction cookie is scoped to the prefixed
  callback, and `/api/v1/oidc/config` plus other application routes remain unchanged. Updated Strolch integration
  guidance, Intruvia specification, deployment and Pocket ID guides, and the OIDC example; the deployment docs call
  out the exact provider redirect-URI migration.
- Java `25.0.5.1` and Maven `3.10.3` were verified. Offline Strolch install of the 12-module reactor passed all 22
  focused tests: `OidcWebResourceTest` 5/5, `OidcWebTransactionsTest` 6/6, `AuthenticationRequestFilterTest` 9/9 and
  `ServletRequestHelperTest` 2/2. This installed the modified local `2.9.0-SNAPSHOT` used by the Intruvia run.
- `scripts/verify-postgresql.sh -o -Dit.test=OidcSessionIT,ViewerSessionIT` passed on PostgreSQL `18.7`; the selected
  integration cases passed 13/13, including prefixed login/callback, exact redirect and cookie paths, rejection of old
  routes, and the unchanged application OIDC config endpoint. Node `26.14.0` passed `node --check` for the modified
  viewer API module. Both staged and unstaged `git diff --check` passed in Intruvia and Strolch.
- The first focused Strolch run found five failures because the existing resource-test fixtures still used the old
  callback path; those fixtures were updated and the complete focused rerun passed. The system-default Node 10.24.1
  could not parse the ES module, so syntax validation was repeated successfully with installed Node 26.14.0. Existing
  Maven credential/compiler warnings, GeoIP/Jersey warnings and the expected initial schema-creation log did not fail
  checks. No real-browser or live-IdP check was run. Counts: DONE 94 / 94; TODO 0; IN_PROGRESS 0; BLOCKED 0; no
  current/next task.

### 2026-12-18 — task 094 started

- Task 094 started with tasks 001–093 DONE. At start, counts were DONE 93 / 94, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 094 and next task none. Scope: move reusable OIDC browser endpoints under `/strolch` while keeping
  Intruvia's application API and other routes unchanged.

### 2026-12-18 — task 093 completed

- Added the Apache-licensed `strolch-oidc-web` module with JAX-RS `POST /oidc/login` and `GET /oidc/callback`, a required
  application policy hook, fixed same-origin outcomes, a Secure/HttpOnly/SameSite=Lax transaction cookie, bounded
  process-local one-time transactions, and tests for state/browser binding, duplicate/replay, expiry, capacity, outcomes,
  cookie settings, and no session on pending/denied results. Strolch request/audit logging omits query values, cookies,
  session IDs, and credential/OIDC-sensitive headers. Intruvia now registers the shared resource and keeps its CSRF,
  identity mapping, group/manual role policy, local recovery, session issuance and PAT/WebSocket paths.
- With SDKMAN Java `25.0.5.1+2-zulu` and Maven `3.10.3`, offline
  `mvn -o -pl strolch-oidc-web -am -Dtest=OidcWebResourceTest,OidcWebTransactionsTest,ServletRequestHelperTest
  -Dsurefire.failIfNoSpecifiedTests=false install` built/installed the 12-module Strolch reactor; all 12 targeted tests
  passed (0 failures/errors/skips). `scripts/verify-postgresql.sh -o -Dit.test=OidcSessionIT,ViewerSessionIT` then
  passed a clean five-module Intruvia reactor using local Strolch `2.9.0-SNAPSHOT` artifacts and PostgreSQL 18.7;
  selected integration tests passed 13/13. Java and Maven versions were explicitly verified.
- The first clean integration run found a real stale-tab issue: a state mismatch left the transaction intact but cleared
  the newer browser-binding cookie. Cleanup now occurs only after a matching transaction is consumed; the stale-tab
  regression and final rerun pass. Both repositories' staged and unstaged `git diff --check` passed.
- Updated the Strolch protocol/web READMEs and Intruvia deployment/specification documentation with resource registration,
  application hooks, single-process/in-memory limits, and reverse-proxy logging responsibilities. A real browser and live
  identity-provider run against the new shared resource were not performed; existing test-provider HTTP integrations
  passed. The full Strolch reactor test suite was not rerun; verification targeted the web module and logging changes.
- Existing non-failing Maven repository-credential/compiler warnings, GeoIP/Jersey startup warnings, and the expected
  first-database schema-creation log remain. Counts: DONE 93 / 93; TODO 0; IN_PROGRESS 0; BLOCKED 0; no current/next task.

### 2026-12-18 — task 093 started

- Task 093 is IN_PROGRESS; tasks 001–092 remain DONE. Counts: DONE 92 / 93, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 093, next task none. Implement the optional reusable Strolch OIDC web module and adapt Intruvia to use it.

### 2026-12-18 — task 092 completed

- Added `docs/pocket-id/README.md` and links from the development and advanced OIDC guides. It documents the pinned
  Pocket ID container, loopback networking, setup, Intruvia configuration, approval, role mappings and recovery.
- Reviewed current Intruvia OIDC configuration, cookie security, role policy, external-identity UI and referenced
  documentation anchors; checked Pocket ID's official installation, first-admin and client-setup documentation.
  The historical task 084 HTTPS browser run used Pocket ID 3.1.0, but did not exercise this new HTTP walkthrough.
- `git diff --check` and a no-index whitespace check of the new README passed, as did local link-target existence
  checks. The first combined check returned 1 because `git diff --no-index` reports the new file differs from
  `/dev/null`; repeating with that expected status accounted for passed with no whitespace output. Builds, tests and a
  live Docker/browser run were not run for this documentation-only task. Counts: DONE 92 / 92; no current or next task.

### 2026-12-18 — task 092 started

- Task 092 is IN_PROGRESS; tasks 001–091 remain DONE. Counts: DONE 91 / 92, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 092, next task none. Document a host-run Intruvia and loopback Pocket ID setup.

### 2026-12-18 — task 091 completed

- Expanded `strolch-oidc/README.md` in the attached Strolch checkout with Pocket ID configuration, a request sequence,
  example client configuration and JavaScript initiation, callback and browser-bound transaction handling, Strolch
  external identity/session examples, authorization and operational safeguards.
- Reviewed API signatures and behavior against the current Strolch OIDC, privilege and session sources, and compared the
  browser adapter with Intruvia's current implementation. Confirmed the linked local persistence guide exists and the
  official Pocket ID documentation at `https://pocket-id.org/docs` is accessible. An initial guessed Pocket ID page at
  `/docs/client-examples/overview` returned 404; the guide links to the verified documentation root instead.
- `git -C /home/eitch/src/git/dev_temp/strolch diff --check` and `git -C /home/eitch/src/git/intruvia diff --check`
  passed. Builds, automated tests and a new live Pocket ID run were not run because this task changes documentation only;
  the examples are illustrative fragments, not a separately compiled or deployed application.

### 2026-12-18 — task 091 started

- Task 091 is IN_PROGRESS; tasks 001–090 remain DONE. Counts: DONE 90 / 91, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 091, next task none. Document the existing OIDC API and Pocket ID flow; no behavior changes are planned.

### 2026-12-18 — task 090 completed

- Extracted the identical external-identity validation from `replaceUser` and `updateUserState` into
  `validateExternalIdentityUserUpdate`. Both call sites retain their original location; the stale authorization-version
  return in `updateUserState` still precedes validation. Exception types and messages, locking and persistence order are
  unchanged.
- Added an isolated regression covering valid external identity updates through both methods, exact failures for
  changed controls and inconsistent roles, rejection of local groups, and the stale-version early return. Existing
  local-user CRUD and concurrent history-update tests continue to cover valid local updates.
- With SDKMAN Java `25.0.5.1+2-zulu` and Maven `3.10.3`, focused
  `mvn -o -pl strolch-privilege -Dtest=PerElementXmlPersistenceHandlerTest test` passed 39 tests, 0 failures/errors, 0
  skipped. Full `mvn -o -pl strolch-privilege install` passed 154 tests, 0 failures/errors, 6 skipped, and installed
  `2.9.0-SNAPSHOT`. `git diff --check` passed in both Strolch and Intruvia.
- The first focused run exposed a test-fixture setup error: migration was disabled, leaving `AppUser` unavailable; the
  isolated test was corrected to migrate the fixture and the rerun passed. Intruvia integration tests were not run because
  this change is confined to Strolch validation. Maven emitted its existing repository credential-scope warning.

### 2026-12-18 — task 090 started

- Task 090 is IN_PROGRESS; tasks 001–089 remain DONE. Counts: DONE 89 / 90, TODO 0, IN_PROGRESS 1, BLOCKED 0; current
  task 090, next task none.
- Scope: extract the duplicated per-element external-identity control and role validation into a helper without changing
  validation order, errors, persistence or authorization-version behavior. Verification has not yet been run.

### 2026-12-17 — task 089 completed

- `PerElementXmlPersistenceHandler` serializes reload with model getters and mutations using the handler monitor.
  Fresh stores and first monolithic migrations can create directories; an established store (persistent per-element lock,
  migration state, or model/state directories) fails startup rather than recreating a missing required model directory.
  Reload rejects missing, non-directory or unlistable required directories, parses a complete snapshot before publication,
  and preserves prior indexes on failure. Regressions cover fresh initialization, missing-directory restart, registration
  and access-state changes while reload waits, reader exclusion, duplicate binding resolution, and a non-directory path.
- In external-identity mode, a failed durable monolithic users-file write marks `XmlPersistenceHandler` unavailable;
  subsequent model, identity, token, session and user reads reject access, so stable-session validation cannot reuse stale
  authorization. Failure tests cover create/update errors, rejected lookups and live-session validation, then restart and
  verify the persisted state. The Strolch persistence guide documents reconciliation before restart.
- Java `25.0.5.1+2-zulu` and Maven `3.10.3` were verified. Final `mvn -o -pl strolch-privilege install` passed 153
  tests with 0 failures/errors and 6 skipped; the updated `2.9.0-SNAPSHOT` was installed locally. The focused
  `PerElementXmlPersistenceHandlerTest` passed 38/38. `scripts/verify-postgresql.sh -o -Dit.test=OidcSessionIT,ViewerSessionIT`
  passed offline with PostgreSQL `18.7`: all five Intruvia modules built and OIDC/viewer integration tests passed 13/13
  against the local Strolch artifacts. Final `git diff --check` passed in both repositories.
- An intermediate focused run had two errors because assertions expected reads to remain available after an uncertain
  write; those assertions were updated to verify fail-closed behavior. One Maven invocation from the Intruvia root failed
  before running tests because `strolch-privilege` is not in that reactor; the rerun from the Strolch root passed.
  Maven's existing credential-scope warning and compile, GeoIP/Jersey initialization and expected authentication-status
  logs did not fail checks. Physical power loss and OS permission-denied directory listing were not tested; deterministic
  tests used an obstructed durable-write target and non-directory model path.

### 2026-12-17 — task 089 reopened

- Final review found `initialize()` still called `ensureDirectories()` before reload validation, so a deleted model
  directory could be recreated empty during restart. Task 089 is IN_PROGRESS again; counts: DONE 88 / 89, TODO 0,
  IN_PROGRESS 1, BLOCKED 0. Add a startup regression and distinguish a new store or migration from a missing directory
  in an existing per-element model before marking the task complete.

### 2026-12-17 — task 089 verification completed

- `PerElementXmlPersistenceHandler` now serializes reload with model getters and mutations using the handler monitor.
  Fresh stores and first monolithic migrations can create directories; an established store (identified by its persistent
  store lock, migration state, or model/state directories) fails startup rather than recreating any missing required
  model directory. Reload validates required directories, rejects failed listings, parses a complete snapshot before
  publication, and preserves prior indexes on failure. Regressions cover fresh initialization, missing-directory restart,
  reload/registration and access-state races, reader exclusion, duplicate binding resolution, and a non-directory path.
- In external-identity mode, a failed durable monolithic users-file write marks `XmlPersistenceHandler` unavailable;
  subsequent model, identity, token, session and user reads reject access, so stable-session validation cannot reuse stale
  authorization. Failure tests cover create and access-update writes, rejected lookups and live-session validation, then
  restart and verify the persisted state. The Strolch persistence guide documents reconciliation before restart.
- Java `25.0.5.1+2-zulu` and Maven `3.10.3` were verified. Final `mvn -o -pl strolch-privilege install` passed the
  complete privilege suite: 153 tests, 0 failures/errors, 6 skipped; updated `2.9.0-SNAPSHOT` installed locally.
  Focused `PerElementXmlPersistenceHandlerTest` passed 38/38. Earlier focused XML suites passed 63/63 before the
  startup refinement; the final full privilege run covers both handlers after that refinement.
- `scripts/verify-postgresql.sh -o -Dit.test=OidcSessionIT,ViewerSessionIT` passed after final installation with
  PostgreSQL `18.7`: all five
  Intruvia reactor modules built and the selected OIDC/viewer integration tests passed 13/13. The offline run used the
  locally installed Strolch snapshot. Maven emitted its repository credential-scope warning; existing compile warnings,
  GeoIP/Jersey initialization warnings and expected authentication status logs did not fail tests. `git diff --check`
  passed in both repositories before the final startup refinement and documentation update; final whitespace check remains
  pending. One intermediate test run reported two errors because its old assertions expected reads after an uncertain
  write and attempted resolution of a blocked identity; the tests were corrected to assert fail-closed behavior. A
  targeted invocation from the Intruvia root did not run because `strolch-privilege` was not in that reactor, then passed
  from the Strolch root. No physical power-loss or OS permission-denied directory test was run; deterministic failure
  paths used an obstructed durable-write target and a non-directory model path.

### 2026-12-17 — task 089 started

- Task 089 is IN_PROGRESS; task 088 remains DONE. Counts: DONE 88 / 89, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task
  089, next task none.
- Scope: serialize per-element reloads with model operations, fail closed on required directory listing failures while
  preserving the prior snapshot, and prevent subsequent monolithic external-identity authorization after durable user
  write failure. Verification has not yet been run.

### 2026-12-17 — task 088 completed

- Extracted the one-hour `SINGLE` / `SET_PASSWORD` certificate expiration guard into a private helper in
  `DefaultPrivilegeHandler`; all three callers retain their original ordering after stable-session validation and before
  their existing source/session-update checks. Expired challenges still invalidate the session and throw
  `NotAuthenticatedException("Certificate has already expired!")`; ordinary sessions remain unaffected.
- `CertificateTokenHashingTest` passed 7/7. Its regressions cover both challenge usages via cached-token, cold-token and
  certificate validation, expiry invalidation and unexpired challenges; aged `Usage.ANY` sessions also pass all three
  validation paths. Tests backdate the immutable certificate login time and clear the token cache through reflection,
  avoiding a production clock seam or one-hour wait.
- With SDKMAN Java `25.0.5.1+2-zulu` and Maven `3.10.3`, the complete `strolch-privilege` suite passed: 149 tests,
  0 failures, 0 errors, 6 skipped. The focused run also passed. An initial run command used a nonexistent SDKMAN Java
  alias and stopped before Maven; it was rerun with the installed identifier. Maven reported its existing repository
  credential-scope warning; focused compilation also showed existing serialization and possible `this`-escape warnings.
- `git diff --check` passed in `/home/eitch/src/git/dev_temp/strolch/` and `/home/eitch/src/git/intruvia/`. No Intruvia
  tests were run because this change is confined to Strolch validation and its tests.

### 2026-12-17 — task 088 started

- Task 088 is IN_PROGRESS; task 087 remains DONE. Counts: DONE 87 / 88, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task
  088, next task none.
- Scope: extract the shared one-hour expiration check for `SINGLE` and `SET_PASSWORD` certificates, preserving call-site
  ordering, session invalidation, the existing exception message, and ordinary-session behavior.

### 2026-12-16 — task 087 completed

- Extracted shared external-identity candidate validation, exact binding lookup and effective-role calculation into
  `ExternalIdentityPersistenceSupport`; both stores now reject registration with pre-populated mapped roles and
  revalidate deleted roles even when a mapping is unchanged. Role overrides, blocking, authorization-version updates
  and role-existence synchronization remain consistent.
- Extracted common XML lock acquisition and durable atomic replacement into `XmlPersistenceSupport`. Each backend keeps
  its own lock-channel opener, lock path policy and temporary-file naming; failure cleanup, atomic-move requirements,
  release and storage-failure handling remain fail-closed.
- Regression history: the first focused run reproduced the two planned divergences. An intermediate compile reported
  three stale references to the removed role helper; those call sites were updated. Two later install attempts caught
  remaining migration backup/finalization references to the local file-sync helpers (one `forceFile`, then three
  `forceDirectory` calls); they now use the shared sync helpers, and the final install and test run passed.
- Verified with Java `25.0.5.1` and Maven `3.10.3`: focused XML suites, 60 tests passed; the complete
  `strolch-privilege` suite, 147 tests passed, 0 failures/errors, 6 skipped; `mvn -pl strolch-privilege install`
  succeeded. Intruvia `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=OidcSessionIT,ViewerSessionIT`
  passed 13 selected PostgreSQL 18.7 integration tests against the locally installed Strolch snapshot. Both
  repositories passed `git diff --check`.
- Non-fatal build diagnostics: Maven warned that repository credentials for `repo.strolch.li` were used without an
  explicit origin declaration; the privilege compiler also reports pre-existing serialization and possible `this`
  escape warnings. The selected OIDC/viewer integrations and privilege tests had no failures.

### 2026-12-16 — task 087 started

- Task 087 is IN_PROGRESS; task 086 remains DONE. Counts: DONE 86 / 87, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task
  087, next task none.
- Scope: extract shared XML persistence identity-policy, lock and durable-write helpers while preserving each
  backend's store-specific behavior. Regression coverage will include pre-populated mapped roles and validation of
  unchanged mappings, in addition to matching authorization/version behavior.

### 2026-12-16 — task 086 completed

- Strolch `/home/eitch/src/git/dev_temp/strolch/`: migration backs up all existing configured monolithic files to a
  unique, checksum-verified archive before conversion; an on-disk journal detects incomplete conversion and delays
  source removal until the converted model loads. Restoring the archived files and opening them with the monolithic
  handler was tested. Source-filename collisions and incomplete conversions fail closed without deleting originals.
- Per-element persistence supports exact external bindings, pending and mapped roles, overrides and blocks, stable
  authorization versions, durable user/session writes and revocation. Local and OIDC account creation share a
  serialization boundary; normalized-name and sanitized-filename conflicts cannot replace existing users. Stale
  authorization versions and uncertain storage failures fail closed. The XML handlers coordinate store locks;
  same-JVM and separate-process exclusion, release and restart were tested.
- Fresh Intruvia installations select per-element persistence. First start, migration-aware runtime validation, feed
  role provisioning, offline administrator password recovery, Compose verification and upgrade/rollback guidance were
  updated; existing installations are not silently reconfigured.
- Java 25.0.5.1 and Maven 3.10.3: Strolch `mvn -o -pl strolch-agent,strolch-oidc -am install -B` passed;
  `mvn -o -pl strolch-privilege -am -Dtest=PerElementXmlPersistenceHandlerTest
  -Dsurefire.failIfNoSpecifiedTests=false test -B` passed 33/33. During development, collision, stale-version and
  storage-failure regressions reproduced failures before their fixes; earlier first-start and deployment-template
  assumptions were corrected and rerun.
- `scripts/verify-postgresql.sh -o` passed the clean Intruvia reactor against PostgreSQL 18.7 (80 integration tests,
  including OIDC 8/8, viewer 5/5, firewall feeds 4/4 and first-start/recovery 3/3). The built, installed and packaged
  `strolch-privilege-2.9.0-SNAPSHOT.jar` all had SHA-256
  `3e64b5cbc97f8b551ecee17f6cea482b09bfd507fe402741f82bc4505b3d6ecf`.
- `scripts/verify-compose-startup.sh` passed its image and bundle creation, database readiness, startup, restart,
  private ownership/modes and offline password-reset checks. Shell syntax and `git diff --check` passed in both
  repositories. Simulated storage and migration failures were tested; actual power loss, multi-host shared filesystems,
  and a new real-IdP/browser run against this backend were not tested. Advisory locks require cooperating writers.

### 2026-12-16 — task 086 started

- Task 086 is IN_PROGRESS; task 085 remains DONE. Counts: DONE 85 / 86, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task
  086, next task none.
- Scope: preserve monolithic XML before migration, verify a recoverable restore path, and implement collision-safe
  external identity persistence and authorization/session updates for the per-element backend. The default-handler
  decision is gated on successful migration and OIDC compatibility evidence.

### 2026-12-16 — task 085 completed

- Strolch `../dev_temp/strolch` at `d59d86b8aeb9a7733bc02808dff5df2822adb8fe` plus local changes.
  `PrivilegeHandler` and `DefaultPrivilegeHandler` check the authorization version under the user lock.
  SDKMAN Java 25.0.5.1 and Maven 3.10.3. Initial interface-only `mvn -B -o -pl strolch-privilege -am install`
  passed. After correcting the implementation file path, `mvn -B -o -pl strolch-privilege install` passed
  (129 tests, 6 skipped). The first Intruvia build failed on inconsistent snapshot POMs missing JUnit management.
  Full Strolch `mvn -B -o install -DskipTests` restored the matching modules. No stable release was published.
- `bash scripts/verify-strolch-source.sh ../dev_temp/strolch` passed. The same script rejected the older
  `../atx-dev/strolch` checkout as expected. See [verification](verification/README.md#oidc-development-baseline).
- `scripts/verify-postgresql.sh -o -pl intruvia-app -am -Dit.test=OidcSessionIT,ViewerSessionIT` passed
  (124 unit, 12 integration), then passed again with the simultaneous-write test (124 unit, 8 OIDC and
  5 viewer integration, zero skips). One concurrent save succeeded, one returned 409 and only one version advanced.
  Artifacts: `intruvia-app/target/failsafe-reports/TEST-li.intruvia.app.{OidcSessionIT,ViewerSessionIT}.xml`.
- Sandboxed Node run stalled and was interrupted. Node 26.14.0
  `node --test --test-reporter=spec intruvia-web/src/test/*.mjs` passed 110/110 outside the sandbox.
  `git diff HEAD --check` passed in both repositories. Live IdP, browser, packaging and unrelated integration
  suites were not rerun for this review.

### 2026-12-16 — task 085 started

- Review follow-up. Task 084 complete. 84 of 85 done, one in progress.

### 2026-12-16 — task 084 completed: Pocket ID verification and OIDC provider limits

- Environment: disposable scratch setup, not tracked. Pocket ID `ghcr.io/pocket-id/pocket-id:latest` reporting 3.1.0
  (SQLite volume, `STATIC_API_KEY` for provisioning) behind Caddy 2.11.9 with its internal CA, at
  `https://id.localhost:8443`. The packaged Intruvia jar from the task-083 build ran on Java 25.0.5.1 against
  disposable PostgreSQL 18.7, behind Caddy over HTTPS, with a JVM truststore containing only the Caddy root and
  `allowHttpLoopback` unset. Chromium 159.0.8154.58 headless was driven over CDP with Node 26.14.0; Maven 3.10.3 was
  reported but not used. Pocket ID refuses IP-literal `APP_URL` values (WebAuthn RP ID), and its passkey-only login
  was bypassed with admin-minted one-time access tokens exchanged in the browser.
- Configuration: `scopes=openid profile groups`, `viewerGroups=intruvia-viewers`, `adminGroups=intruvia-admins`, empty
  `tokenOperatorGroups`. The confidential client uses PKCE; users are alice (viewers), carol (admins), mallory (a group
  literally named `Admin`) and bob (no groups). Discovery advertised RS256, PS256, ES256, ES384, ML-DSA-65 and ML-DSA-87.
  The authorization request carried `scope=openid profile groups`, `S256` and the fixed HTTPS redirect URI.
- Browser suite, run twice with fresh identity stores: Intruvia at `https://localhost:18443`, then at
  `https://127.0.0.1:18443`. Each run passed 31/32: local admin recovery, copied pre-SSO cookie revocation, a
  Strict/HttpOnly/Secure viewer cookie, groups-claim mapping, carol Admin+Viewer, no TokenOperator for anyone, mallory
  and bob pending without a cookie or session, exact issuer and Pocket ID subjects, CSRF-less update rejected, bob
  approved then blocked with immediate revocation and `#sso-denied`, and alice's removal from the Pocket ID group
  leaving her pending at the next sign-in with her earlier session revoked.
- Sole failure in both runs: the assertion that the callback carries no SameSite=Strict cookie. With an already
  signed-in user and consent skipped, Pocket ID answers `GET /authorize` with 303. The whole navigation is then
  initiated by the Intruvia page, so Chromium, which does not consider the redirect chain, sends Strict cookies on the
  callback. This is harmless: the viewer cookie is revoked and cleared when sign-in starts, and the callback does not
  use it. The consent variant (fresh user, consent page on Pocket ID's `/interaction`) passed 4/4: the callback carried
  only `IntruviaOidcTransaction`, Strict cookies were blocked with `SchemefulSameSiteStrict`, and the mapped admin
  signed in. The first consent attempt failed only on the harness's wrong `/authorize` path expectation and was rerun.
- Restart after the first run: four persisted sessions were loaded. Carol's session (viewer and admin) and the local
  admin session were restored; bob's blocked session and alice's revoked session returned 401.
- Signing algorithms, switching the Pocket ID client and signing in as carol: ES256, PS256 and RS256 were accepted.
  ES384, ML-DSA-65 and ML-DSA-87 were rejected cleanly with `#sso-failed`, no cookie and
  `oidc_callback_rejected reason=OIDC ID token validation failed`, 6/6. RS256 sign-in also succeeded while the JWKS
  contained `AKP/ML-DSA-65` for another client, 1/1, because Nimbus skips unsupported key types. ML-DSA for JOSE is
  RFC 9964 (Standards Track); Nimbus JOSE+JWT 10.11.1, the latest release, has no ML-DSA algorithm. Strolch
  `strolch-oidc` already supports ES384, while Intruvia currently allows only RS256, PS256, ES256 and EdDSA.
- Internal address: with `INTERNAL_APP_URL=http://pocket-id:1411`, discovery advertised HTTP token and JWKS endpoints.
  Intruvia logged `oidc_discovery_failed reason=OIDC token endpoint must use HTTPS`, returned 503 for sign-in
  initiation, and Pocket ID received no token request.
- Log review across all five Intruvia runs and `logs/intruvia.log`: no client secret, static API key, admin password,
  session cookie value, `code=`/`state=` parameter or JWT. Recurring "Event read" `TX ROLLBACK` warnings, two per
  browser page load, also occur for the local admin and in the task-082 Keycloak run, so they are not OIDC-specific.
- Documentation: `docs/ADVANCED_DEPLOYMENT.md` now covers internal or back-channel discovery endpoints, rejected
  algorithms with the ML-DSA status and AKP coexistence, and Pocket ID and Keycloak provider notes. `git diff --check`
  passed. No Maven, unit or integration suites were rerun because no code changed.
- Not run: Pocket ID with a real public CA certificate, a real passkey ceremony, a public client, and Pocket ID HA
  mode. Counts: DONE 84 / 84, TODO 0, IN_PROGRESS 0, BLOCKED 0; no current or next task.

### 2026-12-16 — task 084 started

- Task 084 is IN_PROGRESS; tasks 082 and 083 remain DONE. Counts: DONE 83 / 84, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 084, next task none. The Pocket ID checks recorded under the completion entry were run in a disposable
  scratch environment immediately before the task was allocated; no tracked file changed before this entry.

### 2026-12-16 — task 083 completed: configurable OIDC scopes

- Strolch `strolch-oidc` now accepts an immutable ordered scope list through added constructor overloads; existing
  constructors and `withDefaults` retain `openid` only. Scope validation requires `openid`, rejects duplicates and
  non-RFC-6749 characters, and caps the list at 32 tokens of 256 characters. The configured list is serialized in the
  authorization request. Token requests do not repeat it: Nimbus marks scope `NOT_ALLOWED` for authorization-code
  grants; both confidential- and public-client paths are tested for its omission.
- Intruvia accepts space-separated `scopes`; missing/blank values default to `openid`, and `openid` is prepended when
  omitted. Invalid, duplicate, overlong, oversized, and unknown settings fail during configuration loading. Existing
  convenience and prior canonical constructors remain source-compatible. Example config, deployment guidance,
  specification, and Strolch OIDC README explain defaults, limits, authorization-only use, and that extra scopes do not
  cause UserInfo calls or change identity/role sources.
- Toolchain: SDKMAN Java `25.0.5.1`; Maven `3.10.3`.
- Strolch `/home/eitch/src/git/dev_temp/strolch/`: full offline `mvn -B -o install` reactor (16 modules) passed and
  installed the attached `2.9.0-SNAPSHOT`; focused `mvn -B -o -pl strolch-oidc test` passed 12/12.
- Intruvia: offline `mvn -B -o -pl intruvia-rest -am test` passed all 78 tests (45 core, 33 REST). PostgreSQL 18.7
  `scripts/verify-postgresql.sh -o -pl intruvia-app -am -Dit.test=OidcSessionIT,ViewerSessionIT` passed in the full
  five-module reactor: 10 integration tests (5 OIDC, 5 viewer), no failures/errors/skips. The OIDC mock requests
  `profile groups`; its authorization URI carries `openid profile groups` in order.
- Verification issue and resolution: an intermediate offline compile failed with 14 missing external-identity symbols
  and an invalid cached Strolch OIDC POM after a non-offline build had refreshed snapshot metadata/artifacts. The full
  attached Strolch checkout was reinstalled offline; the privilege JAR then exposed the expected identity API and the
  parent POM supplied Nimbus dependency management. Final Intruvia unit and integration checks were rerun offline
  against those artifacts. No full browser or live IdP run was needed for this configuration-only change.
- `git diff --check` and staged whitespace checks passed in both Intruvia and Strolch repositories.

### 2026-12-16 — task 083 started

- Task 083 is IN_PROGRESS; task 082 remains DONE. Counts: DONE 82 / 83, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task
  083, no next task.
- Scope: add bounded, validated scope configuration to Strolch `strolch-oidc` and Intruvia `oidc.properties`, keep
  `openid` mandatory and the default, and document that extra scopes do not enable UserInfo fetching or role changes.
  Following the operator decision on 2026-12-16, scopes are sent in the authorization request only: Nimbus marks scope
  NOT_ALLOWED for its authorization-code token request, and the granted scope is carried by that code. Verification
  will use the Strolch OIDC tests/install and Intruvia unit/integration checks stated in the task plan.

### 2026-12-16 — task 082 completed: deployment guidance and compatibility evidence

- Documentation: `docs/ADVANCED_DEPLOYMENT.md` gains *Optional OpenID Connect sign-in* (provider prerequisites, enabling
  `externalIdentitiesEnabled` while stopped, role precedence, administration, revocation limits, one-time sign-out after
  the session-format upgrade, disabling/recovery); `docs/DEPLOYMENT.md` links it; `docs/INTRUVIA_SPECIFICATION.md`
  section 6 specifies the OIDC contract. The standalone distribution ships `runtime/config/oidc.properties.example`
  (verified in `intruvia-app/target/intruvia/runtime/config`); the Compose bundle's reviewed template list and hashes
  are unchanged, so the guide contains the same example inline. Strolch `strolch-privilege/docs/ExternalIdentityPersistence.md`
  documents enabling, binding, access-control precedence, administration APIs and session binding/revocation.
- Toolchain: SDKMAN Java `25.0.5.1`, Maven `3.10.2`, Node `v26.14.0`, Docker `29.10.1`, Chromium `/usr/bin/chromium`.
- Strolch `/home/eitch/src/git/dev_temp/strolch/`: `mvn -B -o install` (whole reactor, 16 modules) BUILD SUCCESS;
  1046 tests, 0 failures, 0 errors, 20 skipped (utils 341/7, privilege 129/6, oidc 10, model 143/1, agent 109/1,
  xmlpers 21, soql 30, persistence-postgresql 89/3, persistence-xml 24/2, service 120, web-rest 30).
- Intruvia `scripts/verify-postgresql.sh -o` (clean verify, PostgreSQL 18.7): BUILD SUCCESS; core 45, rest 30, app 45
  unit tests and 77 integration tests (including `OidcSessionIT` 5/5, `ViewerSessionIT` 5/5), 0 failures. The packaged
  `strolch-privilege`, `strolch-agent` and `strolch-oidc` JARs have the same SHA-256 as the attached checkout's builds.
  `node --test intruvia-web/src/test/` 109/109. `scripts/test-deployment-tarball.sh` passed.
- Real provider and browser: packaged distribution on `http://localhost:18080` with a throwaway PostgreSQL database and
  Keycloak `26.4` (`start-dev`, `http://127.0.0.1:8180`, `allowHttpLoopback=true`, a different site), confidential
  client with PKCE S256 and an ID-token `groups` mapper; `viewerGroups=intruvia-viewers`. Headless Chromium driven via
  CDP, final clean run 26/26: local admin recovery; Strict/HttpOnly viewer cookies; every hop of the cross-site
  callback chain withheld a Strict probe cookie and the viewer cookie and sent only the Lax transaction cookie; a copied
  pre-SSO local admin cookie was revoked (401); a mapped viewer got Viewer only (admin API 403); users in a group
  literally named `Admin` and without groups were pending with no cookie or session and saw the approval message;
  unbound callbacks failed closed; the identity update without CSRF returned 403; approval allowed sign-in; blocking
  revoked the live session immediately and later sign-ins went to `#sso-denied`. With `persistSessions=true`, a restart
  restored the viewer's and local admin's sessions (200) but not the blocked user's (401). Application logs contained no
  client secret, passwords, codes, state, verifier, ID token, transaction cookie or session-token secrets (only Strolch's
  existing non-secret session IDs). Earlier runs had script defects (relative vs absolute redirect comparison,
  redirect-chain cookie inspection, reused blocked state, empty admin hash after XML rewrite), which were corrected
  before the clean run.
- Limitations: no production HTTPS IdP was exercised (HTTPS enforcement is covered by `strolch-oidc` tests); Intruvia
  requests only the `openid` scope, so group mappings need IdPs that emit the group claim without an extra scope
  (documented); no power-loss or multi-host filesystem tests; the framework changes remain uncommitted in the attached
  Strolch checkout and a release requires a reviewed stable Strolch version. `git diff --check` passed in both
  repositories.

### 2026-12-16 — task 082: role policy and external-identity administration

- Strolch stores mapped roles separately from the nullable manual override and block flag; privilege-checked
  `getExternalIdentities`, `getExternalIdentity` and `updateExternalIdentity(Certificate, …)` preserve bindings, lock on
  the username and revoke sessions. Intruvia `OidcRolePolicy` adds default-empty exact-match `viewerGroups`,
  `adminGroups` and `tokenOperatorGroups` (Admin implies Viewer; TokenOperator needs viewer access), administrator
  REST endpoints with audit logging and the *External identities* administration UI.
- Verification: Strolch modules 589 tests, 0 failures/errors, 14 skipped; PostgreSQL `OidcSessionIT` 5/5 and
  `ViewerSessionIT` 5/5; Node syntax checks and `git diff --check` passed.

### 2026-12-16 — task 082: Intruvia OIDC login and pending access

- Strolch (`/home/eitch/src/git/dev_temp/strolch/`): `PrivilegeHandler.authenticateExternalIdentity` and the runtime
  session/privilege adapters issue sessions only for registered external identities. `XmlPersistenceHandler`
  atomically applies effective roles (blocked → none; manual override → exactly that set; otherwise mapped roles),
  rejects unknown roles and increments the authorization version when roles change, which revokes live and persisted
  sessions. Identities without effective roles raise `ExternalIdentityPendingException`; no session is issued. The
  runtime privilege component now stops its handler on reconfiguration/destroy, releasing the XML store locks.
- Intruvia: optional `config/oidc.properties` (`issuer`, `clientId`, optional `clientSecret`, `allowHttpLoopback`,
  `displayName`); requires a viewer origin, and startup fails if the privilege store lacks
  `externalIdentitiesEnabled=true`. `OidcResource` adds `GET /api/v1/oidc/config`, Origin/CSRF-protected
  `POST /api/v1/oidc/login` (revokes and clears any existing Strict viewer session, stores a bounded 5-minute
  single-use transaction server-side and sets a Secure/HttpOnly/SameSite=Lax cookie scoped to the callback path) and
  `GET /api/v1/oidc/callback`, which atomically consumes the browser-bound transaction, verifies via `strolch-oidc`,
  registers `oidc-<sha256(issuer, subject)>` users and redirects only to fixed `/`, `/#sso-pending`, `/#sso-denied` or
  `/#sso-failed`. Provider names are display data only. Role mappings are not yet configurable: all identities are
  pending until an administrator sets an override. The login page shows the SSO button only when enabled and the
  outcome messages.
- Toolchain: SDKMAN Java `25.0.5.1`, Maven `3.10.2`. Strolch `mvn -B -q -pl strolch-privilege,strolch-agent,strolch-oidc,strolch-bom -am install`
  exit 0: utils 341 (7 skipped), privilege 127 (6 skipped), agent 109 (1 skipped), oidc 10; no failures/errors.
  Intruvia was built offline (`-o`) against those locally installed artifacts.
- `scripts/verify-postgresql.sh -o -q -pl intruvia-app -am -Dtest=NONE -Dit.test='OidcSessionIT,ViewerSessionIT' ...`:
  first run 8/9 with one wrong test expectation (an unbound forged callback correctly does not consume the legitimate
  transaction); after correcting the assertion, exit 0 with `OidcSessionIT` 4/4 and `ViewerSessionIT` 5/5. Covered:
  initiation CSRF/Origin, pending identity with malicious `admin` names, no local-account linking, replay, missing and
  duplicate binding cookies, wrong state, provider error, invalid audience, override approval to Viewer only (admin API
  403), old-session revocation at initiation, block revocation/denial, disabled mode and local administrator
  recovery. Test output contained no client secret, code, verifier, state, ID token or transaction cookie.
- Node `v26.14.0 --check` passed for `app.js` and `api/viewer.js`; `git diff --check` passed in both repositories.
- Not yet run: real browser cross-site redirects, real test IdP, full PostgreSQL reactor and web suite. Group mappings
  and identity administration remain for the next delivery step.

### 2026-12-15 — task 082 resumed

- Task 082 moved from BLOCKED to IN_PROGRESS to address the XML-store concurrency blocker in the user-designated Strolch checkout. Counts: DONE 81 / 82, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 082, no next task.
- Before implementation, the prior correct-checkout test runs remain the baseline: focused `XmlPersistenceHandlerTest` 11/11, and Strolch privilege reactor 117 tests with 0 failures, 0 errors, 6 skipped. This work still must validate an all-writer serialization boundary; the current evidence does not establish cross-process exclusion or crash durability.
- OIDC verification, Intruvia login/administration, browser/provider checks, PostgreSQL verification, local snapshot installation, and full task-082 acceptance remain incomplete. SDKMAN Java 25.0.5.1 and Maven 3.10.2 were previously verified; rerun/record versions with the next build as required.

### 2026-12-15 — XML store serialization and durability follow-up

- The attached Strolch `XmlPersistenceHandler` now acquires canonical per-data-file OS locks for users, groups, roles,
  tokens and sessions before loading the store. This excludes overlapping ordinary and external-identity handlers in
  either startup order and across processes; locks remain held until the handler closes. `DefaultPrivilegeHandler.stop()`
  cancels deferred session persistence and closes its backend. `ExternalIdentityPersistence.md` documents the supported
  single-local-writer boundary, stopping older/non-cooperating writers, persistent lock files, and filesystem needs.
- External-identity-mode XML writes now sync the sibling temporary file, require atomic replacement, and sync the
  containing directory; failed pre-move writes roll back identity creation/updates. Tests cover same-JVM and second-JVM
  exclusion, both handler startup orders, lock release, post-close write rejection, local-account creation races,
  storage-write rollback and reload after abrupt process termination following a completed commit.
- Verification with SDKMAN Java `25.0.5.1` (Zulu) and Maven `3.10.2`: focused `XmlPersistenceHandlerTest` 19/19;
  focused `PersistSessionsTest,PersonalAccessTokenTest` 25/25; `mvn -B -pl strolch-privilege -am test` 125 tests,
  0 failures, 0 errors, 6 skipped. `git diff --check` passed in Intruvia and the attached Strolch checkout. Maven
  emitted the existing repository credential-origin warning for `repo.strolch.li`.
- An intermediate full run reported one `PersistSessionsTest` error because the fixture cleared its context during a
  simulated restart; the helper now retains the original certificate while stopping the prior handler, and the final
  full suite passes. No machine power-loss/interrupted-write test, multi-host filesystem test, OIDC protocol,
  Intruvia integration, browser/provider verification, PostgreSQL reactor or local snapshot install was performed.

### 2026-12-15 — Strolch OIDC protocol module

- Added the Apache-2.0 `strolch-oidc` module using Nimbus `oauth2-oidc-sdk` `11.39.1`, managed the dependency in the
  root POM, and exposed the module through the Strolch BOM. The protocol API creates server-side authorization-code
  transactions with state, nonce and PKCE S256, then returns an unforgeable-by-callers `VerifiedOidcIdentity`; it does
  not provision users or map application roles.
- Discovery, authorization, token and JWKS endpoints require HTTPS, except explicit development mode restricted to
  loopback HTTP. Redirects are disabled for discovery/JWKS and code exchange. The client enforces a configured
  asymmetric algorithm allowlist, issuer, audience, `azp`, expiry, `iat`, `nbf` and nonce, and rejects absent ID tokens
  and replayed/expired transactions. Server-side adapters must keep transactions bounded and browser-bound; documented
  in `strolch-oidc/README.md`.
- Toolchain: SDKMAN Java `25.0.5.1` (Zulu), Maven `3.10.2`. Initial `mvn -B -pl strolch-oidc -am compile` failed
  because the implementation used a nonexistent Nimbus `IDToken` type; it was corrected to Nimbus `JWT`. Final
  `mvn -B -pl strolch-oidc -am -Dtest=StrolchOidcClientTest -Dsurefire.failIfNoSpecifiedTests=false test` passed
  10/10; `mvn -B -pl strolch-oidc -am test` passed 10/10; `mvn -B -pl strolch-bom -am validate` passed. Maven
  emitted the existing `repo.strolch.li` credential-origin warning on each invocation.
- Tests use a local mock provider; no real test IdP, browser/cross-site flow, Intruvia REST/UI integration, database
  reactor, or production HTTPS provider check has run. OIDC implementation and remaining acceptance checks are still
  incomplete, so task 082 remains IN_PROGRESS.

### 2026-12-15 — task 082 blocked

- The correct framework checkout is `/home/eitch/src/git/dev_temp/strolch/`; accidental changes in
  `/home/eitch/src/git/atx-dev/strolch/` were removed. The partial framework changes are experimental and must not be
  deployed or used for OIDC.
- Blocker: the XML store marker and exclusive lock do not exclude an already-running non-OIDC handler that has passed
  its write check. Establish and test a shared serialization boundary for all supported writers, including startup,
  shutdown, cross-process access and storage failures; prove crash durability and session revocation before proceeding.
  Complete the remaining step 1 tests and review other incomplete authorization and persistence paths.
- SDKMAN Java `25.0.5.1` and Maven `3.10.2` were verified. In the attached checkout,
  `mvn -B -pl strolch-privilege -am -Dtest=XmlPersistenceHandlerTest -Dsurefire.failIfNoSpecifiedTests=false test`
  exited 0 (11 tests, no failures or skips); `mvn -B -pl strolch-privilege -am test` exited 0 (117 tests, 0 failures,
  0 errors, 6 skipped). Both Maven runs warned about repository credential-origin configuration.
- `git diff --check` passed in Intruvia and the attached Strolch checkout before this ledger update. OIDC protocol,
  Intruvia login and administration, browser/provider checks, PostgreSQL verification and local snapshot installation
  were not performed. Counts: DONE 81 / 82, TODO 0, IN_PROGRESS 0, BLOCKED 1.

### 2026-12-15 — task 082 started

- Task 082 is IN_PROGRESS; task 081 is DONE. Counts: DONE 81 / 82, TODO 0, IN_PROGRESS 1, BLOCKED 0.
- The user specified `/home/eitch/src/git/dev_temp/strolch/` as the framework source. Earlier exploratory changes and
  tests were mistakenly made in `/home/eitch/src/git/atx-dev/strolch/`; they are not evidence for the attached checkout.
- OIDC implementation and all acceptance checks remain incomplete; framework changes must be adapted to the attached
  checkout and verified before subsequent delivery steps.

### 2026-12-15 — task 081 completed

- Junie: task 081 IN_PROGRESS → DONE after confirming dependency resolution, clean reactor verification, runtime probe,
  packaged metadata and documentation acceptance. Counts: DONE 81 / 81, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task are None.
- The root and runtime-baseline POMs now pin Strolch `2.9.0-SNAPSHOT` and enable the official snapshot repository with
  `updatePolicy=always`, retaining the separate release repository. Development guidance documents routine published
  snapshot resolution and local Strolch source installation; release guidance requires a reviewed stable dependency.
  OIDC implementation remains out of scope.
- Environment: SDKMAN Java `25.0.5.1` (Zulu), Maven `3.10.2`; Docker PostgreSQL `18.7`.
  The official
  `https://repo.strolch.li/repository/strolch-snapshots/li/strolch/strolch-agent/2.9.0-SNAPSHOT/maven-metadata.xml`
  returned HTTP 200. The application dependency-tree command
  `mvn -B -U -pl intruvia-app -am dependency:tree -Dincludes=li.strolch` completed successfully across all five
  reactor modules and resolved the Strolch dependencies at `2.9.0-SNAPSHOT`.
- `scripts/verify-postgresql.sh` — exit 0; all five reactor modules succeeded and all 72 tests passed (0 failures,
  0 errors, 0 skipped). The packaged `ApplicationIT` Failsafe report passed 2/2 and recorded
  `strolch.framework.version=2.9.0-SNAPSHOT`; the assembled distribution contains
  `intruvia-app/target/intruvia/lib/strolch-agent-2.9.0-SNAPSHOT.jar`.
- `mvn -B -U -f probes/runtime-baseline/pom.xml clean verify` — exit 0; 2/2 tests passed, including Strolch/Jetty
  startup, REST HTTP 200, WebSocket upgrade/text exchange/close, and orderly shutdown. `git diff --check` passed.
- The PostgreSQL run logged the expected missing `db_version` query before initial schema creation, GeoIP unavailable
  test configuration and Jersey resource-registration warnings; no test failed. No checks required by task 081 remain
  unrun.

### 2026-12-15 — task 081 started

- Task 081 moved to IN_PROGRESS after confirming task 080 is DONE and the task has no unmet dependencies. Counts: DONE
  80 / 81, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 081, no next task while active.
- Scope: align the root application POM and standalone runtime probe on Strolch `2.9.0-SNAPSHOT`, configure the
  published Strolch snapshot repository, document routine and local-source snapshot workflows, and leave OIDC
  implementation out of scope.
- Strolch's source POM identifies `https://repo.strolch.li/repository/strolch-snapshots/`; the `strolch-agent`
  `2.9.0-SNAPSHOT` metadata endpoint returned HTTP 200. Java `25.0.5.1` and Maven `3.10.2` were verified through
  SDKMAN. POM edits and acceptance verification are pending.

### 2026-12-14 — task 080 completed

- Junie: task 080 IN_PROGRESS → DONE after confirming dependency 074 is DONE and acceptance criteria passed. Counts:
  DONE 80 / 80, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- `viewer.css` now gives `.about-dialog .about-details` two equal `minmax(0, 1fr)` columns. This overrides both shared
  `.dialog-info` rules only for About; the unrelated dialog retained its unequal grid.
- Chromium 159.0.8154.58 (headless, DevTools Protocol fixture): the expected-red baseline measured 128px/335.203px
  cards at 1440px and 104px/119.203px at 320px. After the fix, cards measured 231.594px/231.609px and
  111.594px/111.609px, respectively; all computed text sizes were 14.08px. With an extended
  `3.1.0-SNAPSHOT-EXTENDED-20261214` value, narrow-screen text wrapped (`dd` scroll width equaled its 84px client width),
  dialog content stayed within 320px, and the document had no horizontal overflow. The unrelated dialog retained tracks
  153.781px/439.422px at desktop and 104px/121.203px at 320px.
- `git diff --check` passed. Maven and automated web suites were not run because this is a CSS-only presentation change;
  the temporary Chromium fixture/profile were removed.

### 2026-12-14 — task 080 started

- Task 080 moved to IN_PROGRESS after confirming dependency 074 is DONE. Counts: DONE 79 / 80, TODO 0, IN_PROGRESS 1,
  BLOCKED 0; current task 080, no next task while active.
- Scope: make both About-dialog version cards equal width at desktop and 320px, retain matching font sizes and safe
  wrapping for a SNAPSHOT application version, and avoid affecting other dialogs.
- Implementation and completion verification are recorded in the entry above.

### 2026-12-14 — task 079 completed

- Junie: task 079 IN_PROGRESS → DONE after confirming dependency 078 is DONE and all acceptance criteria passed. Counts:
  DONE 79 / 79, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- `scripts/release.sh` emits concise `[release]` messages to standard error before remote/history checks, Maven
  verification or packaging, image/bundle creation, release and snapshot Git pushes, registry pushes, GitHub release
  checks/creation/verification, and Mastodon posting. The messages do not contaminate captured outputs or release notes;
  successful next-development pushes are now included in subsequent recovery guidance.
- The isolated unified-release suite verifies progress-before-command ordering across both Maven modes and failure paths,
  while retaining exact changelog, secret-redaction, publication-order, cancellation, and recovery assertions.
  Java 25.0.5.1 (Zulu), Maven 3.10.2, `bash -n scripts/release.sh scripts/test-unified-release.sh`,
  `bash scripts/test-unified-release.sh`, and `git diff --check` passed. Documentation reviewed; no live release or full
  Maven project build was run.

### 2026-12-14 — task 079 started

- Junie: task 079 moved to IN_PROGRESS after confirming dependency 078 is DONE. Counts: DONE 78 / 79, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 079, no next task while active.
- Scope: add operator-visible progress messages before lengthy remote/history checks, Maven verification or packaging,
  image/bundle creation, Git pushes, GitHub release operations, and Mastodon posting. Messages must not disclose secrets,
  contaminate captured output or release notes, or alter action order.
- Implementation and verification are pending.

### 2026-12-14 — task 078 completed

- Junie: `scripts/release.sh` now captures and displays the exact commit-based GitHub release notes before the approval
  prompt. After approval it verifies the branch head and regenerates notes from remote stable-tag history; changed head,
  tag history, or notes stop the release before POM edits.
- Regression coverage confirms first/subsequent release previews are displayed before the prompt and match the exact
  notes supplied to GitHub. Cancellation performs no release actions; changed post-approval branch head and remote stable
  tag history fail before POM edits.
- Verified Java 25.0.5.1 (Zulu), Maven 3.10.2, `bash -n scripts/release.sh scripts/test-unified-release.sh`, and
  `bash scripts/test-unified-release.sh` (passed). Documentation reviewed and `git diff --check` passed. No live release
  was published.
- Counts: DONE 78 / 78, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task: none.

### 2026-12-14 — task 078 started

- Junie: task 078 moved to IN_PROGRESS after confirming dependency 077 is DONE. Counts: DONE 77 / 78, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 078, no next task while active.
- Scope: display the complete commit-based release notes in the approval plan, then verify the approved branch head and
  remote stable-tag history still produce those exact notes before any POM edits. Cancellation and history changes must
  not publish release actions.
- Implementation and verification are pending.

### 2026-12-14 — task 077 completed

- Expected-red regression before implementation: `bash -n scripts/release.sh scripts/test-unified-release.sh` passed;
  `bash scripts/test-unified-release.sh` exited 1 when the GitHub double rejected creation without an explicit notes
  body. The failure occurred in a disposable fixture and did not publish externally.
- Final verification used Java 25.0.5.1 (Zulu) and Maven 3.10.2. `bash -n scripts/release.sh
  scripts/test-unified-release.sh`, `bash scripts/test-unified-release.sh`, and `git diff --check` passed. The regression
  suite verifies first-release full history, latest stable-tag boundaries, ignored prerelease/unreachable tags, exact
  notes bytes sent to GitHub, missing local remote tags, and shallow-history rejection.
- `gh release create --help` confirmed `--notes-file -` reads standard input. The test harness uses controlled local
  doubles and does not change `HOME`; an actual Maven project build and live release were not run.

### 2026-12-14 — task 077 started

- Junie: task 077 moved to IN_PROGRESS after confirming dependency 024 is DONE and task 076 is complete. Counts:
  DONE 76 / 77, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 077, no next task while active.
- Scope: generate commit-based GitHub release notes from the previous reachable stable tag through the synchronized
  pre-release branch head, and publish those notes with the deployment assets. Reject incomplete history before POM
  edits and cover boundary/failure cases without publishing externally.
- Implementation was pending when this entry was opened; completion evidence is recorded in the entry above.

### 2026-12-14 — task 076 started

- Junie: task 076 moved to IN_PROGRESS after confirming dependency 075 is DONE. Counts: DONE 75 / 76, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 076, no next task while active.
- Scope: order the administrator allowlist numerically by canonical address bytes, with IPv4 before IPv6, and preserve
  server order in the web table. Keep allowlist mutations, metadata, firewall feeds, and table actions unchanged.
- Implementation and verification are pending.

### 2026-12-14 — task 076 completed

- Junie: task 076 IN_PROGRESS → DONE after confirming dependency 075 is DONE and all acceptance criteria passed. Counts:
  DONE 76 / 76, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- `IpManagementRepository.allowlistedStates()` now orders canonical literal addresses by address family (IPv4 before
  IPv6), then unsigned address bytes using `InetAddress.ofLiteral()` without DNS lookups. The allowlist renderer keeps the
  API order and associates each IP with its description, timestamp, administrator and actions. The specification and
  backlog describe this numeric ordering.
- Expected-red baseline against the former string comparator failed on mixed-family ordering and `192.0.2.2` versus
  `192.0.2.10`. After the change, `mvn -B -pl intruvia-app -am -Dtest=IpManagementIT
  -Dsurefire.failIfNoSpecifiedTests=false test` passed `IpManagementIT` 4/4 with all five reactor modules successful,
  using PostgreSQL 18 (`postgres:18-bookworm`).
- Full web suite `~/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/*.mjs` passed 109/109;
  `node --check intruvia-web/src/test/allowlisted-ips.test.mjs` and `git diff --check` passed. Toolchain: Temurin
  OpenJDK 25.0.5.1+2-tem and Maven 3.10.2.
- Full Maven test suite and browser E2E were not run; focused PostgreSQL integration and complete Node coverage passed.

### 2026-12-08 — task 073 completed

- Junie: task 073 IN_PROGRESS → DONE after confirming dependencies 070 and 071 are DONE and all acceptance criteria
  passed. Counts: DONE 73 / 73, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- Added `DELETE /api/v1/admin/ip-state/allowlisted?ip=<literal>` with exact single-query validation, canonical IPv4/IPv6
  normalization, administrator session + Origin/CSRF checks, the event stream lock, idempotent 204/no-store response,
  and no state creation for unknown addresses. The repository clears only the allowlist flag and attribution while
  retaining the comment, independent `removed` flag, and existing event history. The accessible allowlist table now
  offers a confirmation-gated remove action, refreshes after success, and explains next-refresh feed behavior.
- README and specification describe the API and behavior. PostgreSQL coverage includes viewer denial, missing CSRF,
  wrong Origin, invalid literals, canonical IPv6, repeated deletion, legacy attribution clearing, missing-state
  non-creation, event-search retention, persistence after restart, and both IPv4/IPv6 feed eligibility.
- Initial expected-red web run: focused allowlist tests had 3 failures exposing the missing action column and handler.
  First PostgreSQL verification attempt stopped before Failsafe because `OperationalLoggingTest.productionPolicyEmitsFrameworkValuesAndActuallyRollsFiles`
  failed its file-rollover assertion (44/45 app unit tests passed). The next integration run exposed two errors because
  the new 204 omitted the required `Cache-Control: no-store`; this was corrected. Final
  `scripts/verify-postgresql.sh -pl intruvia-app -am
  -Dit.test=IpManagementIT,FirewallFeedIT#allowlistedAddressesAreOmittedFromBothFeedFamiliesAndCanBeRestored` passed:
  all five reactor modules succeeded and the selected PostgreSQL 18.7 integration tests passed 3/3 with no failures,
  errors, or skips.
- Focused web allowlist tests passed 4/4; full Node suite `~/.nvm/versions/node/v26.14.0/bin/node --test
  intruvia-web/src/test/*.test.mjs` passed 102/102. `node --check` passed for `AdminPage.js`, `AllowlistedIps.js`,
  `viewer.js`, and `allowlisted-ips.test.mjs`; `git diff --check` passed.
- Java was initially absent from `PATH`; SDKMAN selected Temurin OpenJDK 25.0.5.1+2-tem, and Maven 3.10.2 reported
  using that JDK. Node v26.14.0 was used. Full PostgreSQL Failsafe suite and browser E2E were not run; the selected
  PostgreSQL integration cases and complete web Node suite were run instead.

### 2026-12-08 — task 072 completed

- Junie: task 072 IN_PROGRESS → DONE after confirming dependencies 015 and 064 are DONE and the web acceptance checks
  passed. Counts: DONE 72 / 72, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- `showEvents()` now notifies `ViewerPage` after revealing the map root, so direct navigation, Back/Forward, and denied
  administrator fallback all invalidate the Leaflet layout without reloading event data. `EventMap` defers its initial
  world fit when constructed at zero dimensions, completes it after the first visible layout, and does not refit after
  that, preserving subsequent user pan/zoom.
- Regression baseline before implementation: the focused navigation/map suite failed 4 checks as expected (missing
  layout notification, hidden initialization fitting immediately, and absent layout-refresh method). After the fix,
  `~/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/app-navigation.test.mjs
  intruvia-web/src/test/event-map-layout.test.mjs` passed 12/12. The first attempt used system Node v10.24.1 and failed
  because it does not support `--test`; all Node verification was rerun with Node v26.13.0.
- Full web suite `~/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/*.test.mjs` passed 100/100.
  `node --check` passed for `app.js`, `ViewerPage.js`, `EventMap.js`, `app-navigation.test.mjs`, and
  `event-map-layout.test.mjs`; `git diff --check` and `git diff --cached --check` passed.
- `/usr/bin/chromium` is present, but Playwright and Puppeteer are unavailable; no browser E2E/smoke test was run.
  Changes are JavaScript and backlog/status documentation only; Maven verification was not applicable.

### 2026-12-08 — task 071 started

- Junie: task 071 moved to IN_PROGRESS after confirming task 070 is DONE. Counts: DONE 70 / 71, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 071, no next task while active.
- Scope: expose currently allowlisted IPs with their current comment and allowlist-transition time/administrator, while
  keeping IP and machine search tables mutually exclusive. Missing attribution on legacy records must remain unknown.
- Implementation and verification are pending.

### 2026-12-08 — task 071 completed

- Junie: task 071 IN_PROGRESS → DONE after confirming dependency 070 and passing all feasible acceptance checks. Counts:
  DONE 71 / 71, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- Added persistent UTC allowlist-transition time and authenticated administrator username to IP state. Comment/removal
  edits preserve attribution while allowlisting remains enabled; disabling clears it and re-allowlisting records a new
  transition. Legacy records without audit parameters remain readable with unknown attribution. The administrator-only
  uncached list endpoint returns current comments and attribution in lexicographic canonical-IP order; the admin tab
  renders values safely and supports refresh, loading, empty, and error states.
- IP and machine search navigation now hides the inactive search table; Back/Forward restores the selected search.
  README, specification, numbered backlog, and this ledger document the behavior and compatibility contract.
- Initial expanded PostgreSQL test run failed only because the test expected IPv4 before IPv6; the endpoint's lexical
  canonical-string ordering was confirmed and the expectation corrected. Final
  `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=IpManagementIT` passed: all five Maven modules built and
  `IpManagementIT` passed 1/1 against PostgreSQL 18.7. Coverage includes access control, sorting, comment edits,
  legacy missing audit parameters, clear/re-add, and attribution persistence after application restart.
- Full web suite `node --test intruvia-web/src/test/*.test.mjs` passed 96/96. `node --check` passed for `AdminPage.js`,
  `AllowlistedIps.js`, `app.js`, and `viewer.js`. Toolchain: OpenJDK 25.0.5.1, Maven 3.10.2, and Node v26.14.0.
- `git diff --check` and `git diff --cached --check` passed. Browser E2E was not run.

### 2026-12-08 — task 070 started

- Junie: task 070 moved to IN_PROGRESS after confirming dependencies 054, 057, 059, 064, and 066 are DONE. Counts:
  DONE 69 / 70, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 070, no next task while active.
- The current ledger already records task 069 as DONE, so its status/history and the existing Jetty/release worktree
  changes remain untouched.
- Contract: store independent reversible `removed`/`allowlisted` state and a required comment per normalized IP. Hide
  removed observations only from map/live reads, retain search/metrics/history, omit allowlisted IPs from both feed
  families, serialize changes with the event stream lock, and refresh connected viewers; do not control external bans.
- Implementation and verification were pending at task start; task completion evidence follows.

### 2026-12-08 — task 070 completed

- Junie: task 070 IN_PROGRESS → DONE after all acceptance criteria passed. Dependencies 054, 057, 059, 064, and 066
  remain DONE; task 069 was already DONE and its Jetty/release changes were not modified. Counts: DONE 70 / 70,
  TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- Added the synchronized `IpManagementState` template and persistent canonical-IP records with a required, trimmed,
  control-free comment (maximum 500 Unicode code points), independent reversible `removed` and `allowlisted` flags,
  and transaction/stream-lock serialization. Administrator state lookup/update requires session + administrator access;
  updates require exact Origin and CSRF. Viewer/feed reads use the caller's scoped search privilege and fail closed.
- Removed IPs are filtered from map snapshot/history responses and live/replay events; empty map pages advance through
  the fixed head, without changing stored events, receipts, `minAfter`, exact-IP/machine searches or metrics. Allowlisted
  IPs are omitted from both feed families. A committed state change makes connected viewers resynchronize. The IP-search
  UI provides safe, reversible controls and required comments; README and specification describe visibility and
  external-ban/feed-refresh limits.
- Initial focused PostgreSQL run: `IpManagementIT` and the connected-stream test passed; two assertions failed because
  the expected cursor/feed output was incorrect. The `since` page contains visible events through sequence 1504, so its
  existing cursor remains 1504; an address still allowlisted is correctly omitted from the 30-day feed. Assertions were
  corrected without changing matching-event cursor or allowlist behavior.
- Initial full PostgreSQL run: 68/69 tests passed; `AlertingIT.endpointsCanBeTestedManagedAndDeliveredIndependently`
  failed because trusted `EventReadSearch` has distinct privilege name/value fields. The failure reproduced alone; the
  repository now preserves both fields. The focused feature + alerting rerun passed 4/4.
- Final `scripts/verify-postgresql.sh`: all five Maven modules succeeded; PostgreSQL 18.7 integration suite passed
  69/69 (0 failures, errors, or skips). Full web Node suite passed 93/93 across 21 test files under Node 26.14.0;
  focused `node --check` passed for `viewer.js`, `IpSearchPage.js`, and `app.js`. Toolchain: OpenJDK 25.0.5.1 and
  Maven 3.10.2 using that JDK.
- After adding explicit transaction-rollback coverage and listener teardown, targeted
  `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=IpManagementIT` passed (1/1); after all final code and
  documentation edits, `scripts/verify-postgresql.sh -pl intruvia-app -am
  -Dit.test=IpManagementIT,EventStreamIT#administratorIpRemovalResyncsConnectedViewers` passed (2/2).
- `git diff --check` and `git diff --cached --check` passed after the final code, test, and documentation edits. No
  browser E2E run; acceptance validation used PostgreSQL-backed REST/feed/stream tests and full web behavior tests.

### 2026-12-07 — task 024 Mastodon metadata corrective follow-up

- Junie: corrective follow-up to completed task 024. Task 024 remains DONE; counts remain DONE 69 / 69, TODO 0,
  IN_PROGRESS 0, BLOCKED 0; current and next task are None. Task 069 remains DONE and unchanged.
- Both `scripts/release.sh` and `scripts/create-github-release.sh` append the selected version and canonical
  `https://github.com/OWNER/REPOSITORY/releases/tag/vVERSION` URL to custom text, then validate the complete status
  against the 500-character limit. The source-only script captures the composed status before any release changes and
  posts that captured value; the unified script previews its exact captured status.
- Regression evidence: both new isolated suites failed before the fix at their mocked Mastodon posts because custom
  text lacked the required metadata. After the fix, shell syntax checks passed individually for both release scripts
  and both test scripts; `bash scripts/test-unified-release.sh` and `bash scripts/test-github-release.sh` passed.
  Toolchain: OpenJDK 25.0.5.1 and Maven 3.10.2 using that JDK.
- Not run: Maven application build and external GitHub, registry, or Mastodon publication; no release was published.

### 2026-12-07 — task 069 completed

- Junie: task 069 IN_PROGRESS → DONE after the dependency remediation and all passable acceptance checks completed.
  Counts: DONE 69 / 69, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- Updated `jetty.version` from 12.0.16 to 12.0.42 in the root and runtime-baseline Maven manifests. Both
  `mvn -B -pl intruvia-app -am dependency:tree -Dscope=runtime -Dincludes='org.eclipse.jetty*:*' -Dverbose` and
  `mvn -B -f probes/runtime-baseline/pom.xml dependency:tree -Dscope=runtime -Dincludes='org.eclipse.jetty*:*' -Dverbose`
  passed; every displayed direct and transitive Jetty artifact is 12.0.42, with no mixed or older Jetty modules.
- `scripts/verify-postgresql.sh` passed the clean five-module Maven reactor and all 66 PostgreSQL integration tests
  (0 failures, 0 errors, 0 skipped) using PostgreSQL 18.7. Toolchain: OpenJDK 25.0.5.1 and Maven 3.10.2.
- `mvn -B -f probes/runtime-baseline/pom.xml verify` compiled the probe and ran 2 tests: the Jakarta API/classpath
  test passed; `startsStrolchAndServesRestAndWebSocketThenStops` errored before Jetty startup because
  `target/RuntimeBaselineTest` already existed and was non-empty. Its directory timestamp was 2026-11-16, so it was
  preserved. A retry using a separate session-owned test working directory reached the same setup error before
  startup. No REST/WebSocket/lifecycle behavior was therefore verified by the probe.
- `git diff --check` passed. GitHub's supplied Dependabot page returned 404 when fetched without authenticated access;
  the six alerts and advisory fix levels were taken from the task plan. GitHub must rescan the pushed default branch to
  update alert state. Unrelated existing worktree changes in four release scripts were left untouched.

### 2026-12-07 — task 069 started

- Junie: task 069 moved to IN_PROGRESS after confirming tasks 001–068 are DONE and there are no unfinished dependencies.
  Counts: DONE 68 / 69, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 069, no next task while active.
- Scope: update the application and runtime-baseline probe to patched Jetty 12.0.x, ensure the full resolved Jetty
  module sets are aligned, and run the REST/WebSocket/lifecycle probe plus PostgreSQL-backed reactor verification.
- Implementation and verification are pending.

### 2026-12-07 — task 068 completed

- Junie: task 068 IN_PROGRESS → DONE after the acceptance criteria passed. Dependencies 024 and 051 remain DONE. Counts:
  DONE 68 / 68, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- The stale baseline was the cause of the failed bundle build. Reviewed commit `ffcd7eea905dcf8367bbf14fce95cabb3a94764d`
  adds only the three-line `FirewallFeed` role granting `firewall-feed:read`; the pre-change SHA-256 matched the old
  baseline. Updated only that exact-byte baseline to `aff0c6d825834d5c523c46eeb9b8bc92305728eb76e68680fa9144e393d74c57`
  and added a regression assertion that the packaged role contains only that privilege.
- `bash scripts/test-deployment-tarball.sh` failed before the fix with the expected
  `Unreviewed runtime template: PrivilegeRoles.xml.example`; after the fix it passed, including archive allowlisting,
  checksum, exact-copy, template-mutation rejection, existing-artifact refusal and secret-canary checks.
- `bash scripts/test-unified-release.sh` passed. The Bash syntax loop for `build-deployment-tarball.sh`,
  `test-deployment-tarball.sh`, `release.sh` and `test-unified-release.sh` passed. `git diff --check` passed.
- SDKMAN-selected `java -version`: OpenJDK 25.0.5.1; `mvn -version`: Maven 3.10.2 using that JDK. Maven compilation
  and tests were not run because this task changes release scripts and documentation only.
- Recovery inspection: branch `develop` at `0db8b43`, synchronized with `origin/develop` before these edits; no local or
  remote `v0.2.0` Git tag and GitHub reports no `v0.2.0` release. The five POMs were all `0.1.1-SNAPSHOT`, unchanged.
  Local Docker tags `0.2.0`, `0.2`, `0`, and `latest` point to image ID
  `sha256:a5d8d624a0f835ee06dfb1bcc13bf5f7f340adf41d83ce69d32ccb65da71351f`; registry manifests for `0.2.0` and `0.2`
  are absent, while `0` and `latest` are present. No release retry or publication was attempted and no image/ref was
  changed.
- An initial final-check shell invocation used `set -u`, which stopped in SDKMAN initialization on an unset
  `ZSH_VERSION` before running checks; rerunning without nounset completed successfully.

### 2026-12-07 — task 068 started

- Junie: task 068 moved to IN_PROGRESS after confirming dependencies 024 and 051 are DONE. Counts: DONE 67 / 68,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 068, no next task while active.
- The release failure is the expected fail-closed rejection of `PrivilegeRoles.xml.example`: commit
  `ffcd7eea905dcf8367bbf14fce95cabb3a94764d` adds only the `FirewallFeed` role granting `firewall-feed:read`; the
  previous template hash matches the existing baseline and the current exact-byte hash is
  `aff0c6d825834d5c523c46eeb9b8bc92305728eb76e68680fa9144e393d74c57`. Implementation and checks are pending.

### 2026-12-07 — task 067 completed

- Junie: task 067 IN_PROGRESS → DONE; dependencies 055 and 056 remain DONE. Counts: DONE 67 / 67, TODO 0,
  IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- Both shipped Logback appenders replace whitespace-delimited tokens beginning `jdbc:postgresql:` with
  `[REDACTED JDBC URL]` across the complete formatted event and throwable trace. Exception text/stack traces and the
  existing timing filters remain active; the `RuntimeOperationsIT` sensitive-log assertion was not changed. Added
  regression coverage for plain URLs, credentials/query parameters and nested exception messages in console and file
  output. Developer and advanced deployment docs explain scope, existing log precautions and that old/archived logs are
  not rewritten.
- Red-before-fix check: `mvn -B -pl intruvia-app -am
  -Dtest=OperationalLoggingTest#redactsPostgresJdbcUrlsFromConsoleAndFile
  -Dsurefire.failIfNoSpecifiedTests=false test` failed as expected at `OperationalLoggingTest.java:192`, detecting the
  unredacted URL. With the redacting patterns restored, the same command passed (1 test). Focused
  `mvn -B -pl intruvia-app -am -Dtest=OperationalLoggingTest -Dsurefire.failIfNoSpecifiedTests=false test` passed all
  4 tests.
- `scripts/verify-postgresql.sh -Dit.test=RuntimeOperationsIT` passed all 5 integration tests. Full
  `scripts/verify-postgresql.sh` passed all 66 application integration tests; all five Maven modules succeeded using
  PostgreSQL 18.7. `java -version`: OpenJDK 25.0.5.1; `mvn -version`: Maven 3.10.2 using that JDK.
- Documentation review and `git diff --check` passed. No planned acceptance checks remain unrun.

### 2026-12-07 — task 067 started

- Junie: task 067 moved to IN_PROGRESS after confirming dependencies 055 and 056 are DONE. Counts: DONE 66 / 67,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 067, no next task while active.
- Scope: redact PostgreSQL JDBC URLs from formatted messages and throwable output in console and rolling-file logs;
  retain non-URL diagnostics and the existing Strolch timing filters. Add shipped-configuration tests and document
  limitations, including that existing logs are not rewritten.
- Implementation and verification are pending.

### 2026-12-07 — task 066 completed

- Junie: task 066 was set to IN_PROGRESS before implementation. Dependencies 043, 048 and 049 are DONE. Task 066 is now
  DONE; counts: DONE 66 / 66, TODO 0, IN_PROGRESS 0, BLOCKED 0; no current or next task.
- Added opt-in `order=occurred-desc` search paging, ordered by `occurredAt` descending and sequence descending for ties.
  The opaque cursor binds the exact normalized filter, initial head/floor and last key; writes above the head are
  excluded, floor advancement expires the cursor, and existing sequence-ascending search/history contracts remain.
  Both IP and machine pages request this order and append server-ordered rows. README and specification updated.
- Before implementation, focused `EventReadIT` ran 9 tests with the new case failing as expected (`400 invalid_request`)
  while the 8 existing cases passed.
- After implementation, `scripts/verify-postgresql.sh -Dit.test=EventReadIT` passed all 9 `EventReadIT` tests under
  OpenJDK 25.0.5.1, Maven 3.10.2 and PostgreSQL 18.7. Focused IP/machine Node tests passed 15/15; full
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test` passed 92/92. `node --check` passed
  for `viewer.js`, `IpSearchPage.js` and both changed Node test files; `git diff --check` passed.
- Full `scripts/verify-postgresql.sh` ran 66 application integration tests and failed 1 test:
  `RuntimeOperationsIT.shutdownDrainsRealBlockedCommitRejectsNewWritesAndClosesReader` at `RuntimeOperationsIT.java:142`
  (`Sensitive data in operational log`). Isolated `scripts/verify-postgresql.sh -Dit.test=RuntimeOperationsIT`
  reproduced the same failure (5 tests, 1 failure). This test checks unrelated shutdown/log sanitization; it was not
  changed. The Docker PostgreSQL container was removed after each run.

### 2026-12-07 — task 065 completed

- Junie: task 065 IN_PROGRESS → DONE after all acceptance criteria and checks passed. Dependencies 040, 048 and 064 remain
  DONE. Counts: DONE 65 / 65, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: valid source IPs in machine-search rows are accessible buttons to history-aware IP search and offer fixed
  CrowdSec CTI/Shodan links in a new tab with `noopener noreferrer`. Invalid/missing values remain safe text; both
  producers and later pages use the same path. README and specification disclose that provider links share the selected
  IP only on explicit click.
- Regression checks: focused machine-search/navigation suite — 15/15 passed; full web Node suite — 92/92 passed. Coverage
  includes IPv4/IPv6, Fail2ban/CrowdSec, safe external link targets, invalid/missing values, pagination, no provider
  background requests, and Back/Forward restoration.
- Quality/toolchain: Node 26.14.0 JavaScript syntax checks and `git diff --check` passed. SDKMAN-selected `java -version`
  reported OpenJDK 25.0.5.1; `mvn -version` reported Maven 3.10.2 using that JDK. Maven build/tests and live provider
  requests were not run; changes are browser-only and provider interaction is opt-in.

### 2026-12-07 — task 065 started

- Junie: task 065 moved to IN_PROGRESS after confirming dependencies 040, 048 and 064 are DONE. Counts: DONE 64 / 65,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 065, no next task while active.
- Scope: add accessible navigation from valid machine-result source IPs to retained IP search and show the existing
  validated CrowdSec CTI and Shodan links. Invalid/missing values remain safe text; implementation and verification are
  pending.

### 2026-12-07 — task 064 completed after same-URL review

- Junie: brand-home click now prevents its `#map` link from changing the URL while recording the map view. The specific
  regression passes; task 064 is DONE. Counts: DONE 64 / 64, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task
  are None.
- Final verification: focused app navigation test file, 6/6 passed; full web Node suite via
  `node --test intruvia-web/src/test/*.test.mjs`, 89/89 passed. `node --check` on all changed JavaScript and test files
  and `git diff --check` passed.
- The authenticated browser E2E limitation remains unchanged: Chromium smoke loaded the packaged modules and rendered
  login, but no backend, Playwright, or Puppeteer was available to exercise an authenticated browser session.

### 2026-12-07 — task 064 reopened

- Junie: final review found that the brand-home anchor's default `#map` navigation was not prevented by the new
  history-aware wrapper. Task 064 reopened before fixing it; counts returned to DONE 63 / 64, TODO 0, IN_PROGRESS 1,
  BLOCKED 0. Final same-URL regression and verification are pending.

### 2026-12-07 — task 064 completed

- Junie: task 064 marked DONE after acceptance criteria passed. Counts: DONE 64 / 64, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task are None. Dependencies 039, 044 and 048 remain DONE.
- Implemented same-URL History API state for map, Dashboard, IP search, machine search and admin views. Back/Forward
  restores each view and exact submitted search term, including empty searches; identical states do not add entries.
  Search terms are not put in URLs; the app replaces unknown/external history state instead of copying possible secrets.
  Session validation precedes restoration, admin restoration waits for privilege resolution, denied access falls back to
  map, and logout/session expiry cannot reveal a previous authenticated view.
- Updated README and specification with the Back/Forward behavior and same-URL/session/admin security contract. Added
  browser-like app history tests and actual IP/machine form-submission callback tests; updated two older source-pattern
  assertions for the history-aware navigation callbacks.
- Environment: Node `v26.14.0`; SDKMAN Java `25.0.5.1+2-zulu`; Maven `3.10.2`. The plain shell initially lacked
  Java/Maven on `PATH`; SDKMAN initialization and version verification succeeded.
- Checks: focused browser-history and search tests, 18/18 passed; full web Node suite via
  `node --test intruvia-web/src/test/*.test.mjs`, 88/88 passed; `node --check` on all changed JavaScript and test files
  and `git diff --check` passed. The first full-suite run was 86/88 because two existing source-pattern assertions
  expected direct callbacks; those assertions were updated to verify `navigateTo` wiring and the rerun passed.
- Chromium smoke: `/usr/bin/chromium` loaded the packaged UI modules and rendered login against the local static server;
  the missing backend session endpoint returned 404 as expected. Authenticated browser E2E was not run: no backend,
  Playwright, or Puppeteer is available. No Maven build was run because this change is browser-only.

### 2026-12-07 — task 064 started

- Junie: task 064 set to IN_PROGRESS. Dependencies 039, 044 and 048 remain DONE. Counts: DONE 63 / 64, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 064, no next task while active.
- Scope: record view transitions in same-URL browser history state and restore view/search state on Back and Forward;
  preserve session and admin authorization checks and do not expose search terms in URLs.
- Implementation and verification are pending.

### 2026-12-07 — task 063 completed

- Junie: task 063 IN_PROGRESS → DONE; dependency 061 remains DONE. Counts: DONE 63 / 63, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task none.
- Changes: the administrator UI explains how to append `?days=30` to either family URL, the decimal integer range 1–30,
  the 7-day default, and the difference between feed look-back and token validity. README and specification use the same
  contract and retain the occurrence-time, retention, and not-an-active-ban caveats.
- Reviewed the wording against `FirewallFeedResource` query parsing and defaults.
- `git diff --check` — exit 0.
- Automated tests were not run because this is a text-only UI/documentation change.

### 2026-12-07 — task 063 started

- Junie: task 063 TODO → IN_PROGRESS; dependency 061 remains DONE. Counts: DONE 62 / 63, TODO 0, IN_PROGRESS 1,
  BLOCKED 0; current task 063, next task none.
- Scope: explain the optional `days` query parameter next to both firewall feed URLs and distinguish the event-age
  window from the separate token-validity setting; align the README and specification wording.
- Verification is pending; this is a text-only UI/documentation change, so automated tests are not planned.

### 2026-12-07 — task 062 completed

- Junie: task 062 IN_PROGRESS → DONE; dependency 059 remains DONE. Counts: DONE 62 / 62, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task none.
- Changes: reset the picker label's inherited bottom margin, let its select use intrinsic width, and keep the label on one
  line. Narrow toolbar rows center the picker and Refresh map control independently; the existing semantic label and
  24-hour/7-day/30-day options remain unchanged.
- Toolchain: OpenJDK 25.0.5.0+8-tem, Maven 3.10.2, Node.js 26.14.0, and system Chromium. Java/Maven versions were
  verified; Maven was not run for this web-only change.
- `node --test intruvia-web/src/test/viewer-window.test.mjs` — exit 0; all 8 tests passed, including selector support for
  24-hour, 7-day and 30-day windows. `node --check docs/verification/viewer-ui-browser.cjs` — exit 0.
- Chromium source-page layout check — pass at 1440px and 320px. Desktop label, select and Refresh map centers align within
  1px; at 320px the label remains on one line, the picker/button center independently, and document width is 320px.
  The native selector retains values 1, 7 and 30 and accepts value 7.
- `git diff --check` — exit 0. `NODE=/home/eitch/.nvm/versions/node/v26.14.0/bin/node bash
  docs/verification/run-browser-regressions.sh viewer-ui` — exit 1 during prerequisite checks because `playwright` is
  missing; no fixture browser suite or Maven package ran. Its fixture-backed `selectOption('7')` assertion remains
  unrun; no application/backend code changed.

### 2026-12-07 — task 062 started

- Junie: task 062 IN_PROGRESS; dependency 059 is DONE. Counts: DONE 61 / 62, TODO 0, IN_PROGRESS 1, BLOCKED 0; current
  task 062, next task none.
- Scope: align the map-window label and dropdown with the Refresh map button while preserving the semantic control,
  selection options, and a contained, usable 320px layout.
- Verification at task start: not run; implementation and focused browser checks are pending.

### 2026-12-07 — task 061 completed

- Junie: task 061 IN_PROGRESS → DONE; dependencies 054–060 remain DONE. Counts: DONE 61 / 61, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task none.
- Changes: the admin tab initializes and shows credential-free IPv4/IPv6 URLs independently of token issuance and
  dismissal. Dismissal clears only the one-time secret; token replacement and revocation confirmations now explain
  secret loss and shared URL availability accurately. Preserved the moved controls' grid layout and textarea styling;
  README and specification document the behavior.
- Toolchain: OpenJDK 25.0.5.1 (Azul Zulu), Maven 3.10.2, and Node.js 26.14.0.
- `node --test intruvia-web/src/test/admin-firewall-feeds.test.mjs` — exit 0; 4 tests passed. The first focused run had
  one stale text-regex assertion because the preserved Base64URL warning wraps across a line; the assertion was corrected
  and the rerun passed.
- `node --test intruvia-web/src/test` — exit 0; 81 tests passed, with no failures or skips.
- `node --check intruvia-web/src/main/resources/META-INF/resources/js/pages/AdminPage.js` and
  `node --check intruvia-web/src/main/resources/META-INF/resources/js/pages/admin/FirewallFeed.js` — exit 0.
- `git diff --check` — exit 0. Maven and browser E2E were not run because this is a web UI/documentation change; no
  backend behavior changed.

### 2026-12-07 — event reads moved from service to search

- Scope: replace the service-based event query with `EventReadSearch`, a transaction-scoped `ResourceSearch`; no
  numbered task status or summary count changed. Existing rolling-window and other working-tree changes were preserved.
- Changes: the search checks `event:read` before argument validation or stream-state access, retains the transaction-held
  stream lock and bounded snapshot/history behavior, and preserves trusted `ResourceSearch` privilege semantics for
  alert polling. REST, WebSocket, metrics, and integration-test callers now use read-only transactions; the obsolete
  event-read service and its documentation references were removed.
- Toolchain: OpenJDK 25.0.5.1 LTS, Maven 3.10.2, and PostgreSQL 18.7 (Debian 18.7-1.pgdg12+5).
- `mvn -B -pl intruvia-app -am -Dtest=OperationalLoggingTest -Dsurefire.failIfNoSpecifiedTests=false test` — exit 0;
  all five reactor modules succeeded and `OperationalLoggingTest` passed 3 tests.
- `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=EventReadIT,RetentionIT,EventStreamIT,AlertingIT` — exit 0;
  all five reactor modules succeeded and the selected PostgreSQL-backed integration tests passed (23 tests, no failures,
  errors, or skips).
- Before committing, the same PostgreSQL command passed against an isolated refactor-only snapshot (22 tests). An initial
  attempt stopped before running tests because SDKMAN initialization encountered an unset variable under `set -u`; the
  retry initialized SDKMAN without `set -u` and passed.
- Verification history: an initial test compilation found the isolated `MachineAuthenticationTest` fixture missing the
  new agent supplier; the fixture now supplies a null agent because it does not exercise event reads. The first
  PostgreSQL invocation used `-Dit.it` instead of Failsafe's `-Dit.test`, so it ran the broad integration suite and
  failed (65 tests, 2 failures, 28 errors), including missing packaged-artifact errors. A corrected follow-up run of
  `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirstStartProvisionerIT,RuntimeOperationsIT` also exited
  1 (8 tests, 1 failure, 0 errors): `RuntimeOperationsIT.shutdownDrainsRealBlockedCommitRejectsNewWritesAndClosesReader`
  found the configured JDBC URL in the application log, which Strolch's `DbConnectionBuilder` emits during startup.
  This logging assertion does not exercise the event-search path and was not changed; the other initial broad-suite
  failure did not reproduce. The corrected event-read/retention/stream/alert invocation above passed. `git diff --check`
  passed, and a source/docs scan found no remaining stale service-name references.

### 2026-12-07 — task 059 resumed and completed

- Junie: task 059 DONE after the user resumed the rolling-window plan; task 060 remains IN_PROGRESS. Counts: DONE 59 / 60,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 060, next task none.
- The authenticated event-history API accepts a validated UTC `since` lower bound. The map defaults to 24 hours and
  supports 7- and 30-day windows, loads matching retained events across fixed-head pages, advances live cursors for
  out-of-window events, removes observations as the cutoff advances, and keeps the detailed list to 100 rows while map
  counts include the full retained window. README and specification now describe the window choices and retention limits.
- Environment: OpenJDK 25.0.5.1, Maven 3.10.2, PostgreSQL 18.7 (image digest
  `sha256:194e55feb2597b1465dbee81cc9fd8d204566cd2eb42c8d22fd6c931a38781b1`), Node.js 26.14.0. Node v10.24.1 did not
  support `--test`; Node 26.14.0 was selected through NVM.
- `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=EventReadIT`: final exit 0; the five-module Maven reactor
  passed and all 8 `EventReadIT` tests passed. The initial attempt stopped at test compilation because
  `MachineAuthenticationTest` omitted the current `StrolchAgent` supplier; the fixture was updated to match the existing
  five-argument constructor, and the verification then passed. Non-failing logs included expected GeoIP warnings.
- `node --test` across all 20 files in `intruvia-web/src/test`: exit 0, 79 tests passed, 0 failures. Focused viewer tests
  cover multi-page loading of 1,505 events, selected cutoffs, stale-request protection, live filtering, rolling expiry,
  incremental summary/expiry updates, and the 100-row list cap. The first full run had 3 pre-existing CSS-format assertion failures; equivalent declarations
  were reformatted without changing their values, and the full suite passed on rerun.
- `git diff --check`: exit 0. No browser E2E was run. Existing unrelated working-tree changes were left untouched.

### 2026-12-07 — task 060 started

- Junie: task 060 IN_PROGRESS; dependency 057 is DONE. Counts: DONE 59 / 60, TODO 0, IN_PROGRESS 1, BLOCKED 0; current
  task 060, next task none. Task 059 was already DONE and remains untouched.
- Scope: issue OPNsense-compatible URL-safe firewall-feed Bearer credentials while preserving support for existing raw
  Strolch PATs and the feed-only privilege boundary.
- Verification at task start: not run; implementation and focused checks are pending.

### 2026-12-07 — task 060 completed

- Junie: task 060 DONE; dependency 057 is DONE. Counts: DONE 60 / 60, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none.
- Newly issued firewall tokens are unpadded Base64URL encodings of the complete Strolch PAT, validated to be at most 512
  characters. The feed filter strictly accepts canonical encodings and legacy raw PATs, then applies the same
  feed-only Strolch authorization; query-string credentials remain rejected. The admin UI and operator docs explain
  OPNsense configuration, legacy migration, safe rotation and that Base64URL is not encryption.
- Environment: OpenJDK 25.0.5.1 LTS, Apache Maven 3.10.2 using Java 25.0.5.1, PostgreSQL 18.7 (Debian 18.7-1), and
  Node.js 26.14.0.
- Negative control: before implementation, `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirewallFeedIT`
  failed at the new OPNsense token-character assertion because the issued raw PAT contains a colon.
- `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirewallFeedIT`: exit 0; all five reactor modules built
  successfully and all 3 `FirewallFeedIT` cases passed with no failures or errors against PostgreSQL 18.7.
- `node --test intruvia-web/src/test/admin-firewall-feeds.test.mjs`: exit 0; 2 tests passed. `node --check` passed for
  `AdminPage.js` and `FirewallFeed.js` under Node.js 26.14.0. The UI test was corrected to allow HTML line wrapping in
  the Base64URL warning and then passed on rerun.
- `git diff --check`: exit 0. No live OPNsense instance was available for a device-level test; the real HTTP integration
  exercised issued credentials against the OPNsense-compatible character and length constraint.

### 2026-12-07 — task 059 started

- Junie: task 059 IN_PROGRESS; dependencies 012, 013, 015, 016 and 017 are DONE. Counts: DONE 58 / 59, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 059, next task none.
- Scope: add an optional UTC occurrence-time lower bound for fixed-head history pages; load all retained events in the
  selected 24-hour/7-day/30-day rolling map window (default 24 hours), while keeping the recent-event list bounded and
  preserving live recovery and retention-expiry behavior.
- Verification at task start: not run; implementation and focused checks are pending.

### 2026-12-07 — task 058 started

- Junie: task 058 IN_PROGRESS; dependency 004 is DONE. Counts: DONE 57 / 58, TODO 0, IN_PROGRESS 1, BLOCKED 0; current
  task 058, next task none.
- Scope: validate and synchronize only the three packaged Intruvia event templates into each realm before migrations
  on every startup; obtain model resource templates from active transactions; preserve existing events, receipts, stream
  state, migration version and unrelated realm data.
- Verification at task start: not run; implementation and focused checks are pending.

### 2026-12-07 — task 058 completed

- Junie: task 058 DONE; dependency 004 is DONE. Counts: DONE 58 / 58, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none.
- Startup now validates the packaged `SecurityEvent`, `IngestReceipt` and `EventStreamState` template definitions,
  synchronizes only those owned `Template` resources into each realm before migrations, and repairs stale or missing
  definitions on later startups. `EventModelMapper` no longer reads XML; it creates resources from transaction templates.
  The initial stream-state migration also uses the transaction template API.
- Environment: `java -version` reported OpenJDK 25.0.5.1 LTS; `mvn -version` reported Apache Maven 3.10.2 using Java
  25.0.5.1; PostgreSQL 18.7 (Debian 18.7-1.pgdg12+5) was available.
- `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=PersistenceIT`: final exit 0; all five reactor modules
  succeeded. `EventModelTest` passed (6 tests), `EventModelTemplateSynchronizerTest` passed (2 tests), and
  `PersistenceIT` passed (2 tests, no failures/errors/skips), including fresh startup, stale/missing template repair,
  and retained events, receipt, stream state, unrelated template and migration version across restart.
- Negative control: temporarily omitted the synchronizer call in `IntruviaComponent` and ran the same PostgreSQL
  command; exit 1 as expected because `InitialModelMigration` could not find the `EventStreamState` template. Restored
  the call and reran the command successfully. Intermediate test-fixture attempts exposed a missing transient
  `dataStoreFile`, then path and system-action permission setup issues; these were corrected. An initial integration
  assertion inspected the creation copy's type instead of the stored `Template` and was corrected to query the stored
  resource.
- `git diff --check`: exit 0. Non-failing logs included unavailable optional GeoIP enrichment and Jersey warnings about
  resource classes ignored as providers. Not run: the complete PostgreSQL `*IT` suite or a deployment/live-runtime
  smoke test; the targeted persistence integration was used for this task.

### 2026-12-06 — task 057 started

- Junie: task 057 IN_PROGRESS; dependency 054 is DONE. Counts: DONE 56 / 57, TODO 0, IN_PROGRESS 1, BLOCKED 0; current
  task 057, next task none.
- Scope: require exactly one `Authorization: Bearer <PAT>` header for IPv4/IPv6 feed access, reject all query-string
  token credentials, and keep the one-time token separate from credential-free feed URLs in the admin UI. Preserve
  feed-only authorization and token lifecycle; document that old query-token clients must migrate and exposed tokens
  should be rotated.
- Verification at task start: not run; implementation and focused checks are pending.

### 2026-12-06 — task 057 completed

- Junie: task 057 DONE; dependency 054 is DONE. Counts: DONE 57 / 57, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none.
- Feed authentication now accepts only one well-formed `Authorization: Bearer <PAT>` header. Missing, malformed,
  duplicate, query-only and header-plus-query token requests are rejected; the only supported feed query parameter is
  `days`. The admin page shows the one-time PAT separately from credential-free IPv4/IPv6 URLs and clears it on
  dismissal and page disposal. Updated the specification, README, development/deployment guidance and task 054 contract;
  legacy query-token URLs are documented as unsupported, with rotation recommended for previously exposed tokens.
- Environment: `java -version` reported OpenJDK 25.0.5.1; `mvn -version` reported Apache Maven 3.10.2 using Java
  25.0.5.1; PostgreSQL 18.7 was available. `node --version` under NVM reported v26.14.0.
- `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirewallFeedIT`: exit 0; all five reactor modules built
  successfully, all 3 `FirewallFeedIT` integration tests passed with no failures/errors, and PostgreSQL 18.7 ran the
  integration database. Non-failing logs reported unavailable optional GeoIP enrichment and Jersey providers ignored
  because they do not implement applicable provider interfaces.
- `node --test intruvia-web/src/test/admin-firewall-feeds.test.mjs`: exit 0; 2 tests passed, 0 failures.
- `node --check intruvia-web/src/main/resources/META-INF/resources/js/pages/AdminPage.js` and
  `node --check intruvia-web/src/main/resources/META-INF/resources/js/pages/admin/FirewallFeed.js`: exit 0 under Node
  v26.14.0.
- `git diff --check`: exit 0. No full web suite or browser E2E was run; the focused administration tests and real HTTP
  integration cover the changed behavior.

### 2026-12-06 — task 056 completed

- Junie: task 056 DONE; dependency 055 is DONE. Counts: DONE 56 / 56, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none.
- Added `StrolchTimingSummaryFilter` to the shipped console and rolling-file appenders. It denies only INFO messages from
  `li.strolch.persistence.api.AbstractTransaction` matching the transaction-duration format and from
  `li.strolch.agent.api.StrolchComponent` matching the service-duration format. Root INFO, other messages from both
  loggers, warnings/errors and stack traces, unrelated framework INFO, and `XmlModelSaxReader` SAX INFO remain visible.
  Updated development/deployment guidance; Strolch source was not modified.
- Environment: `java -version` reported OpenJDK 25.0.5.1; `mvn -version` reported Apache Maven 3.10.2 using Java
  25.0.5.1.
- `mvn -pl intruvia-app -am -Dtest=OperationalLoggingTest -Dsurefire.failIfNoSpecifiedTests=false test`: exit 0; all five
  reactor modules passed, 3 tests passed, 0 failures/errors/skips. Coverage includes filtering in both appenders,
  pass-through cases, JUL forwarding, framework stack traces and bounded rollover.
- Negative control: temporarily removed both filter declarations and ran
  `mvn -pl intruvia-app -am -Dtest=OperationalLoggingTest#filtersOnlyStrolchTimingSummariesFromConsoleAndFile -Dsurefire.failIfNoSpecifiedTests=false test`;
  exit 1 with the expected assertion failure because the timing summary appeared. Restored filters and reran the full
  focused command successfully.
- `git diff --check`: exit 0. Intermediate test iterations exposed a fixture-scope compile error and assertion mistakes;
  these were corrected before the final passing run. One intermediate run also reported no rollover archive; the final
  focused run passed the archive assertion.
- Not run: deploying/restarting a live Intruvia instance; operators must deploy this build and restart for the shipped
  Logback configuration to take effect.

### 2026-12-06 — task 055 completed

- Junie: task 055 DONE; dependency 054 is DONE. Counts: DONE 55 / 55, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none.
- Startup now adds only the missing, exact `FirewallFeed` role through an atomic, additive edit to the existing
  `PrivilegeRoles.xml`; other roles and compatible existing content remain untouched. Incompatible feed-role
  definitions fail safely before the framework starts. Feed token issue/list/revoke failures use operation-specific
  responses and log the same request ID with exception type and stack locations, while stripping exception messages.
- SLF4J/Logback is explicitly packaged and configured at root `INFO` for console and a size/time-bounded file appender;
  JUL is forwarded through SLF4J rather than disabled. Admin and framework logs share one appender chain. Deployment
  guidance covers paths, log access, query-string redaction and safe role migration.
- Environment: `java -version` reported OpenJDK 25.0.5.1; `mvn -version` reported Maven 3.10.2 using Java 25.0.5.1;
  PostgreSQL 18.7 was available.
- `mvn -pl intruvia-app -am -Dtest=OperationalLoggingTest,FirewallFeedRoleProvisionerTest,AdministrationLoggingTest -Dsurefire.failIfNoSpecifiedTests=false test`: exit 0; 7 selected tests passed, 0 failures/errors.
- `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirewallFeedIT`: exit 0; all five reactor modules passed and all 3 `FirewallFeedIT` cases passed, including upgrade without the role, overlapping-token auth after restart, and request-ID/error-log redaction.
- `git diff --check`: exit 0. No browser E2E run; no UI behavior changed.
- Verification history: an initial request fixture lacked Origin/CSRF headers (403); after correction the role-locator and XML-format assertions exposed assumptions, which were fixed and rerun successfully. The rollover test's 2 KB segment bound was too small for one stack-trace event; it now allows that single event while still verifying archives and bounded rotation.

### 2026-12-05 — task 054 completed

- Junie: task 054 DONE. Dependencies 005, 013, 031 and 043 are DONE. Counts: DONE 54 / 54, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current task none, next task none.
- Implemented dynamic, retention-bounded IPv4/IPv6 feeds with default 7-day and maximum 30-day filtering, stable
  deduplication, plain-text output and no-store headers. Strolch PATs have only `firewall-feed:read`, use an
  application-managed identity/role, are created/listed/revoked through admin sessions, and are explicitly rejected at
  ingestion and viewer boundaries. Admin UI reveals both family URLs only at issuance and supports overlap/revocation.
- `java -version`: OpenJDK 25.0.5.1 LTS. `mvn -version`: Apache Maven 3.10.2 using Java 25.0.5.1.
- `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirewallFeedIT`: exit 0; all five reactor modules
  passed, `FirewallFeedIT` passed (1 test), and app unit tests passed (38 tests). PostgreSQL 18.7 was available.
- `node --test intruvia-web/src/test/admin-firewall-feeds.test.mjs`: exit 0; 2 passed, 0 failed.
- `node --test intruvia-web/src/test`: exit 1; 68 passed, 3 failed. Failures are existing CSS source-text assertions at
  `dashboard-page.test.mjs:191` and `event-list-source.test.mjs:242,252`; they expect a selector and declaration on the
  same line, while the unchanged `viewer.css` contains those rules across lines. The stylesheet and these tests were not
  changed for task 054.
- `git diff --check`: exit 0. No browser E2E run.

### 2026-12-05 — task 054 started

- Junie: task 054 set to IN_PROGRESS. Dependencies 005, 013, 031 and 043 are DONE. Counts: DONE 53 / 54, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 054, next task none.
- Scope: add token-protected, dynamically generated plain-text IPv4/IPv6 feeds of retained observations with a default
  7-day age and a 30-day maximum; administer multiple Strolch PATs through the existing admin UI. Update the product
  contract and README, enforce feed-only authorization, and verify feed filtering, URL credentials, token lifecycle and
  authorization isolation.
- Verification at task start: not run; implementation and focused checks are pending.

### 2026-12-05 — task 024 unified release Mastodon default follow-up

- Junie: `scripts/release.sh` now generates a default announcement for the selected version with a GitHub release URL
  derived from the configured upstream and tag. `MASTODON_TEXT_FILE` remains an optional custom-text override; the
  source-only workflow still requires reviewed text. The existing approval gate is followed by a check that rejects a
  changed GitHub repository before release actions continue.
- Documentation: `docs/RELEASE.md` and `README.md` describe the generated default and optional override; task 024's
  follow-up requirements and this ledger record the source-only exception.
- Verification: `bash -n scripts/release.sh scripts/test-unified-release.sh` passed.
  `GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=commit.gpgsign GIT_CONFIG_VALUE_0=false bash
  "$JUNIE_TMPDIR/release-test/scripts/test-unified-release.sh"` passed using a temporary adapted copy with fixture
  cleanup guarded and its default config path redirected to `RELEASE_TEST_HOME`; the real `HOME` was not changed.
  Generated version/repository URLs, exact preview and post, custom-file behavior, cancellation, invalid upstream and
  changed repository after approval passed; the pre-fix run stopped because `MASTODON_TEXT_FILE` was required.
- Environment: initial `java -version && mvn -version` stopped with `java: command not found`. After selecting SDKMAN
  Temurin `25.0.5.1+2-tem`, `java -version` reported OpenJDK 25.0.5.1 and `mvn -version` reported Maven 3.10.2 using
  Java 25.0.5.1.
- Not run: Maven application build and external GitHub, registry, or Mastodon publication; no release was published.
- Junie: task 024 follow-up recorded without changing its DONE status or task 054's existing IN_PROGRESS state.

### 2026-12-05 — task 053 completed

- Junie: `scripts/release.sh` now accepts `--github-token`, `--mastodon-instance`, `--mastodon-token`,
  `--mastodon-visibility`, `--mastodon-text-file`, and `--config-file`; it automatically loads the trusted
  `${HOME}/.config/intruvia/release.env` when present. Environment values override file values and flags override the
  environment; configured `GITHUB_TOKEN` is exposed to `gh` through `GH_TOKEN`, while existing `gh` login remains usable.
  Mastodon visibility defaults to `public`, is validated and previewed, and is sent with the final status request.
- Documentation: `docs/RELEASE.md` documents the settings, precedence, trusted-file permissions and token-flag exposure;
  `README.md` links release owners to the configuration guide.
- Verification: `java -version` reported OpenJDK 25.0.5.1; `mvn -version` reported Maven 3.10.2 using Java 25.0.5.1.
  `bash -n scripts/release.sh scripts/test-unified-release.sh` passed; `bash scripts/test-unified-release.sh` passed,
  including file/environment/flag precedence, secret non-disclosure, visibility, malformed/missing config and existing
  release ordering; `git diff --check` passed.
- Verification history: the pre-implementation regression stopped at the expected missing visibility behavior. An
  intermediate run exposed a test fixture that had reset `--with-tests`; the fixture was corrected and the final full
  regression passed.
- Not run: the Java/Maven application build and any real GitHub, registry, or Mastodon release request; this change is
  confined to the shell release workflow and its local regression suite.
- Junie: task 053 marked DONE. Counts: DONE 53 / 53, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.

### 2026-12-05 — task 053 started

- Junie: task 053 set to IN_PROGRESS. Dependencies 024 are DONE. Counts: DONE 52 / 53, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 053, next task none.
- Scope: add unified-release flags and automatic trusted configuration from
  `${HOME}/.config/intruvia/release.env`, preserving environment/flag precedence, existing `gh` authentication fallback,
  release gates and posting order. Validate Mastodon visibility, include it in the approval plan and status request, and
  update release docs and tests.
- Verification at task start: pending; final results are recorded in the completion entry above.

### 2026-12-05 — task 052 completed

- Junie: `docs/DEPLOYMENT.md` now documents CrowdSec setup beside Fail2ban: scoped machine token, private HTTPS setup
  command, protected no-overwrite notification file, safe profile merging, IP-scope filtering, plugin validation,
  service reload and whole-batch rejection for unsupported alert scopes. The source-only integration guide is linked on
  the repository's `develop` branch.
- Verification: documentation assertions matched the integration guide, machine setup UI and generated installer
  behavior; the linked source file exists. Local Markdown links and anchors in `docs/DEPLOYMENT.md` passed, as did
  `git diff --check`.
- Verification correction: the first inline assertion expected token-issuance wording in the setup UI component, which
  only renders setup steps. The assertion was narrowed to the UI's documented profile/test/reload behavior and the full
  check passed.
- Not run: application build/tests or runtime deployment; this was a documentation-only change.
- Junie: task 052 marked DONE. Counts: DONE 52 / 52, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.

### 2026-12-05 — task 052 started

- Junie: task 052 set to IN_PROGRESS. Counts: DONE 51 / 52, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 052, next
  task none.
- Scope: add concise CrowdSec onboarding to `docs/DEPLOYMENT.md` while retaining the existing Fail2ban path. Cover
  machine/token setup, the HTTPS-only host command, safe profile merging, IP-scope filtering, validation and reload;
  link to the source-only integration guide.
- Verification: completed; see completion entry above.

### 2026-12-05 — task 051 completed

- Junie: `docs/DEPLOYMENT.md` now covers the straightforward Compose first start and Fail2ban onboarding; detailed
  operational guidance is preserved in `docs/ADVANCED_DEPLOYMENT.md`. Inbound links were retargeted, source-only
  references in the advanced guide are identified, and the release bundle includes both guides.
- Packaging integrity: the first two `bash scripts/test-deployment-tarball.sh` attempts stopped at existing stale
  template hashes (`StrolchConfiguration.xml`: expected
  `cbe0c4ae846372998b838251699c3f46600c5bc57e12e867a08fa141be06a4e5`, tracked
  `392212b1229866f11e91dc9e637b045382c1aee59da21b6a217e0a840b66e020`; `PrivilegeConfig.xml.example`: expected
  `e7a5e7bed622b06ff8165cc9150b0fd122f45e11b3d8489d3a4cacbcf35b4549`, tracked
  `72cfa0dd65530171272f17bfbfc3c438d06078ad1281e54615b5cb945fadf9c2`). Both tracked templates were unchanged from
  `HEAD`; the reviewed exact-byte baselines were refreshed. The final `bash scripts/test-deployment-tarball.sh` passed,
  including archive allowlist, checksum, permission, content-comparison and secret-exclusion assertions.
- Checks: selected SDKMAN Java 25.0.5.0+8-tem and Maven 3.10.2; `java -version` and `mvn -version` passed. Local
  Markdown link/anchor audit passed for 10 documents; `bash -n scripts/build-deployment-tarball.sh
  scripts/test-deployment-tarball.sh` and `git diff --check` passed.
- No Maven application build or runtime deployment was run; this was a documentation and deployment-bundle change.
- Junie: task 051 marked DONE. Counts: DONE 51 / 51, TODO 0, IN_PROGRESS 0, BLOCKED 0; current task none, next task none.

### 2026-12-05 — task 051 started

- Junie: task 051 set to IN_PROGRESS. Counts: DONE 50 / 51, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 051, next
  task none.
- Scope: keep `docs/DEPLOYMENT.md` focused on a straightforward Compose first start and move detailed operations to
  `docs/ADVANCED_DEPLOYMENT.md`. Preserve procedures and safety guidance, retarget inbound links, include the advanced
  guide in the release bundle, and verify its archive allowlist.
- Verification: pending.

### 2026-12-04 — task 050 started

- Junie: task 050 set to IN_PROGRESS. Counts: DONE 49 / 50, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 050, next
  task none.
- Scope: simplify the README, audit all tracked Markdown documentation, and split or tighten affected prose while
  preserving technical requirements, examples, lists, tables and recorded evidence.
- Verification: completed; see completion entry below.

### 2026-12-04 — task 050 completed

- Junie: task 050 IN_PROGRESS → DONE after documentation acceptance checks. Counts: DONE 50 / 50, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task none.
- Scope: simplified the README's feature overview, search descriptions, alerting and onboarding paragraphs. Audited and
  split dense prose in tracked Markdown guidance while preserving commands, technical requirements, tables, lists and
  historical evidence.
- Verification: Java 25.0.5.1 and Maven 3.10.2 verified. Inline Python paragraph audit scanned all 18 tracked Markdown
  files and 646 prose paragraphs; zero prose paragraphs exceeded three sentences. Inline Python link/anchor check
  resolved 133 local Markdown targets and heading anchors; 12 external links were skipped. `git diff --check` passed.
  IntelliJ IDE build succeeded with no problems.
- Verification corrections: the first anchor-check invocation exited 2 before scanning because of shell quoting; the
  corrected checker completed successfully. The first ledger assertion found task 050 was not last in the backlog; moved
  it to the end and the final assertion passed. The paragraph audit excludes code blocks, headings, tables, list
  items/list continuations and dated execution-log entries as structured content.
- Not run: application tests and browser visual checks; this task changes documentation only.

### 2026-12-04 — task 049 started

- Junie: task 049 set to IN_PROGRESS. Dependencies 046 and 048 are DONE. Counts: DONE 48 / 49, TODO 0, IN_PROGRESS 1,
  BLOCKED 0; current task 049, next task none.
- Scope: add each machine event's location to the table and omit Received from both search tables. Preserve the
  IP-search overview's labeled reference GeoIP, safe text rendering, responsive labels and pagination.
- Verification: implementation and acceptance checks completed; see completion entry below.

### 2026-12-04 — task 049 completed

- Junie: task 049 IN_PROGRESS → DONE after acceptance checks. Dependencies 046 and 048 are DONE. Counts: DONE 49 / 49,
  TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Scope: the machine-search table now shows each event's location, falling back to `Location unavailable`, and retains
  text-only event rendering. Both IP and machine search tables omit Received; the IP overview's labeled reference GeoIP
  remains. README and specification now describe the table columns; search paging and other behavior are unchanged.
- Verification: `java -version` reported OpenJDK 25.0.5.1; `mvn -version` reported Maven 3.10.2 using that JDK. Node
  26.14.0 focused tests
  (`node --test intruvia-web/src/test/ip-search-page.test.mjs intruvia-web/src/test/machine-search-page.test.mjs`)
  passed 11/11; full suite (`node --test intruvia-web/src/test`) passed 69/69. `node --check` passed for
  `IpSearchPage.js` and both modified search test files. `git diff --check`, trailing-whitespace checks and the 49-task
  ledger assertion passed.
- Not run: Maven tests and IDE build (web-only changes); browser end-to-end/visual verification.

### 2026-12-04 — task 048 started

- Junie: task 048 set to IN_PROGRESS. Dependencies 043 and 047 are DONE. Counts: DONE 47 / 48, TODO 0, IN_PROGRESS 1,
  BLOCKED 0; current task 048, next task none.
- Scope: add a separate exact machine-ID search by event `source.instanceId`, retaining locked fixed-head pagination and
  expiry semantics, and connect accessible navigation from the event stream, Dashboard server ranking and machine
  administration. Existing IP search and map/stream behavior remain unchanged.
- Verification: implementation and acceptance checks completed; see completion entry below.

### 2026-12-04 — task 048 completed

- Junie: task 048 IN_PROGRESS → DONE after acceptance checks. Dependencies 043 and 047 are DONE. Counts: DONE 48 / 48,
  TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Scope: authenticated exact machine-instance search matches historical `source.instanceId`, with a machine-specific
  paginated table for source IP, source details, server identity and timestamps. Fixed-head paging preserves
  retention-expiry handling; manual search and accessible stream, Dashboard and administration actions use original
  machine IDs, while missing IDs remain noninteractive. IP search and map/stream contracts are preserved. README and
  specification updated.
- Verification: JDK 25.0.5.1, Maven 3.10.2, Node.js 26.14.0 and PostgreSQL 18.7 verified.
  `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=EventReadIT` passed: all 7 `EventReadIT` tests and app
  unit tests passed; the Maven reactor succeeded. `node --test intruvia-web/src/test` passed (68 tests, 0 failures).
  JavaScript syntax checks, IDE project build (no problems), `git diff --check` and trailing-whitespace checks passed.
- Verification corrections: an initial Maven test compile caught an invalid authentication-handler call in
  `EventReadIT`; fixed to use the nested privilege handler. Two subsequent focused runs exposed test-fixture assumptions
  (IPv4 versus the shared IPv6 assertion, then a Fail2ban-only jail assertion on a CrowdSec row); the fixture and
  machine-specific assertions were corrected, and the final run passed.
- Not run: browser end-to-end/visual verification. GeoIP was unavailable in the test runtime; machine search and event
  reads do not depend on enrichment.

### 2026-12-04 — task 047 completed

- Junie: task 047 IN_PROGRESS → DONE after acceptance checks. Dependencies 036 and 043 are DONE. Counts: DONE 47 / 47,
  TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Scope: Most active IP entries with original nonempty keys now render as safe keyboard-accessible buttons that use the
  existing immediate-search navigation. Missing keys retain noninteractive fallback text; other rankings, counts/details
  and periodic refresh remain unchanged. README and specification updated.
- Verification: JDK 25.0.5.1, Maven 3.10.2 and Node.js 26.14.0 verified. Focused dashboard and event-list tests passed
  (8 tests); `node --test intruvia-web/src/test` passed (61 tests, 0 failures). JavaScript syntax checks, IDE project
  build, `git diff --check` and trailing-whitespace checks passed.
- Not run: browser end-to-end/visual verification.

### 2026-12-04 — task 046 completed

- Junie: task 046 IN_PROGRESS → DONE after acceptance checks. Counts: DONE 46 / 46, TODO 0, IN_PROGRESS 0, BLOCKED 0;
  current and next task none.
- Scope: removed per-event GeoIP table cells while preserving the overview's labeled first-match reference observation,
  safe threat-intelligence links, source-specific details, five matching responsive columns and paginated search
  behavior.
- Verification: JDK 25.0.5.1, Maven 3.10.2 and Node 26.14.0 verified.
  `node --test intruvia-web/src/test/ip-search-page.test.mjs` passed (6 tests); `node --test intruvia-web/src/test`
  passed (58 tests, 0 failures). JavaScript syntax checks, IDE project build, `git diff --check` and trailing-whitespace
  checks passed.
- Not run: browser end-to-end/visual verification.

### 2026-12-04 — task 045 completed

- Junie: task 045 IN_PROGRESS → DONE after acceptance checks. Counts: DONE 45 / 45, TODO 0, IN_PROGRESS 0, BLOCKED 0;
  current and next task none.
- Scope: the IP-search view shows a shared searched-address header, validated CrowdSec CTI/Shodan links and a
  first-match GeoIP reference clearly labeled as historical context. The semantic responsive table shows source, server,
  Fail2ban jail/CrowdSec scenario and alert ID, occurred/received times and each event's own location, map status and
  accuracy; event text remains safe. Empty, replacement, failed and expired searches clear stale results, with the
  original bounded paging, cancellation, timeout, authorization and retention behavior preserved.
- Verification: JDK 25.0.5.1 and Maven 3.10.2 verified. `node --test intruvia-web/src/test/ip-search-page.test.mjs`
  passed (5 tests); `node --test intruvia-web/src/test` passed (57 tests, 0 failures). `node --check` passed for
  `eventDetails.js`, `IpSearchPage.js` and `ip-search-page.test.mjs`; the IDE project build succeeded with no problems.
  `git diff --check` and trailing-whitespace checks passed for all changed files.
- IDE lint reported only two weak type warnings in the existing literal-IP validation helpers and two existing `h1`/HTML
  context warnings; no errors or warnings on the new view styles. Not run: browser end-to-end/visual verification.

### 2026-12-04 — task 045 started

- Junie: task 045 was set to IN_PROGRESS before implementation edits. Dependencies 043 and 044 were DONE; counts at
  start: DONE 44 / 45, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 045, no next task while active.
- Scope: present searched-IP context, validated threat-intelligence links and a labeled reference GeoIP observation in a
  shared header; show event-specific source, server, jail/scenario, times and per-event GeoIP observations in a semantic
  table. Preserve existing pagination, cancellation, timeout, authorization and retention behavior.
- Verification: pending.

### 2026-12-04 — task 044 completed

- Junie: task 044 IN_PROGRESS → DONE after implementation and acceptance checks. Counts: DONE 44 / 44, TODO 0,
  IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Scope: snapshot and live event-list IPs are keyboard-accessible actions that open IP search and immediately search
  retained history. Missing IPs remain text-only, event values remain safely rendered, existing header navigation and
  search cancellation/pagination remain intact, and delayed snapshot completion does not unhide the map over search.
- Verification: Node 26.14.0 `node --test intruvia-web/src/test` passed (57 tests, 0 failures); focused event-list,
  viewer, and IP-search suites passed (14 tests). `node --check` passed for `app.js`, `ViewerPage.js`, `EventList.js`,
  and both changed Node test files. `git diff --check` and trailing-whitespace checks passed.
- IDE build succeeded with no problems. Scoped IDE lint reported non-blocking weak warnings for app
  callback/form/promise patterns, duplicated-code inspections and HTML false positives on hostile-string fixtures; no
  errors were reported.
- Not run: browser end-to-end/visual verification.

### 2026-12-04 — task 043 completed

- Junie: IN_PROGRESS → DONE after acceptance criteria passed. Counts: DONE 43 / 43, TODO 0, IN_PROGRESS 0, BLOCKED 0;
  current and next task none.
- Changes: Added the authenticated `/api/v1/events/search` endpoint with strict canonical IP matching, locked capture of
  the retention floor and fixed head, bounded sequence pages, and `410 resync_required` on expired cursors. Added
  accessible header navigation and a standalone search view with safe shared event details, empty/error/session states,
  timeouts, cancellation and stable-cursor load-more; the map, snapshot and live stream remain unchanged. README and
  specification updated; the task 043 backlog scope and acceptance criteria were already present and preserved.
- Toolchain: OpenJDK 25.0.5.1 (Zulu), Maven 3.10.2 and Node 26.14.0.
- PostgreSQL/API: Docker `postgres:18-trixie` reported PostgreSQL 18.7;
  `mvn -B verify -pl intruvia-app -am -Dit.test=EventReadIT` — exit 0, all five reactor modules SUCCESS, 6 `EventReadIT`
  tests and 38 application unit tests passed with zero failures/errors/skips. Coverage includes matches beyond the map
  snapshot, canonical IPv6 and exact IPv4/IPv6 matching, stable head/pagination, invalid parameters,
  authentication/authorization, pruning expiry and fresh searches at the retained floor. The first run failed because
  the shared assertion helper expected its existing script-like jail fixture; the fixture was aligned and the rerun
  passed.
- Web: `node --test intruvia-web/src/test` — exit 0, 53/53 passed. The first run was 52/53 because the retention-state
  assertion used “Retention” while the UI says “Retained”; the test expectation was corrected. `node --check` passed for
  `app.js`, `api/viewer.js`, `IpSearchPage.js` and `ip-search-page.test.mjs`.
- Quality: IDE build succeeded with no build problems. Scoped warning-level lint found only a weak six-line
  `DuplicatedCode` warning in the new event summary renderer; no errors. `git diff --check` and targeted
  trailing-whitespace checks passed.
- Not run: browser end-to-end/visual smoke and the full PostgreSQL-backed integration suite beyond `EventReadIT`; no
  release or deployment performed.

### 2026-12-04 — task 043 started

- Junie: task 043 set to IN_PROGRESS before implementation edits. Dependencies 012, 013, 015 and 032 are DONE; counts:
  DONE 42 / 43, TODO 0, IN_PROGRESS 1, BLOCKED 0; next task none.
- Scope: authenticated exact IPv4/IPv6 search over retained event history in a dedicated view, with bounded sequence
  pagination and explicit retention-expiry handling. Acceptance checks are listed in task 043 above; implementation and
  verification are pending.

### 2026-12-03 — task 024 unified release Mastodon follow-up completed

- Junie: IN_PROGRESS → DONE after the follow-up acceptance criteria passed. Dependency 022 remains DONE. Counts: DONE
  42 / 42, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: `scripts/release.sh` requires a valid HTTPS Mastodon origin, token and reviewed UTF-8 message before
  approval; previews the captured text and lists Mastodon as action 7. After the next-SNAPSHOT push, it posts once using
  `curl` stdin configuration for the authorization header. A failed request reports completed actions and tells the
  operator to inspect the account before retrying. Release guides and README link the process; fixed two stale local
  references in the source-only guide.
- Unified release checks:
  `bash -n scripts/release.sh scripts/test-unified-release.sh scripts/create-github-release.sh scripts/test-github-release.sh` —
  passed; `bash scripts/test-unified-release.sh` — passed (preview, exact captured text despite post-approval file
  mutation, stdin-only token, action order, invalid inputs, cancellation and ambiguous post failure/no retry).
- Source-only regression: `bash scripts/test-github-release.sh` — passed. `git diff --check` and
  `git diff --cached --check` passed. Python local-reference check across `README.md`, `docs/RELEASE.md` and
  `docs/GITHUB_RELEASE.md` — passed with zero broken local references.
- Not run: Maven build/tests and real registry, GitHub or Mastodon publication; this follow-up is validated with
  isolated shell tests and controlled service doubles.

### 2026-12-03 — task 024 unified release Mastodon follow-up started

- Junie: task 024 follow-up transitioned to IN_PROGRESS. Dependency 022 is DONE; counts are DONE 41 / 42, TODO 0,
  IN_PROGRESS 1, BLOCKED 0. Current task 024; no next task while active.
- Scope: add a reviewed Mastodon announcement to the unified release approval plan and as the final one-time action
  after the next-SNAPSHOT push. Keep token handling off command arguments and preserve duplicate-safe manual recovery;
  add isolated input, cancellation, order and failure tests plus release documentation.
- Verification: recorded in the completion entry above.

### 2026-12-03 — task 042 started

- Junie: TODO → IN_PROGRESS. Dependencies 015 and 034 are DONE; counts are DONE 41 / 42, TODO 0, IN_PROGRESS 1,
  BLOCKED 0. Current task 042; no next task while active.
- Scope: remove the map-wide GeoIP degradation notice based on retained event history, while preserving unmapped counts,
  individual event enrichment reasons, and the administrator GeoIP health panel. Update the browser smoke assertion and
  product/developer guidance.
- Junie: IN_PROGRESS → DONE after the acceptance criteria passed. Counts: DONE 42 / 42, TODO 0, IN_PROGRESS 0, BLOCKED
  0; current and next task none.
- Changes: removed the history-derived GeoIP notice from viewer summary rendering and removed its map markup. Retained
  bounded-window metrics and event-level unmapped reasons; current GeoIP health remains on the administrator panel.
  Updated the implementation specification, developer guidance and browser smoke check; the smoke check still asserts
  all five individual unmapped reasons and now asserts the aggregate notice element is absent.
- Toolchain: SDKMAN-selected `java -version` reported OpenJDK 25.0.5; `mvn -version` reported Maven 3.10.0 using that
  JDK. NVM selected Node 26.14.0.
- Regression: `node --test intruvia-web/src/test/viewer-geoip-notice.test.mjs` — exit 0; 2 tests passed for degraded
  snapshot and live events, per-event reasons, and unchanged rolling metrics. Before the fix, both tests failed at the
  history-banner write to the absent notice element.
- Full web suite: `node --test intruvia-web/src/test` — exit 0; 48 tests passed, 0 failures. `node --check` passed for
  `ViewerPage.js`, `docs/verification/snapshot-viewer-browser-smoke.cjs`, and `viewer-geoip-notice.test.mjs`.
- Build/quality: IntelliJ IDE build succeeded with no reported problems. `git diff --check` and
  `git diff --cached --check` passed. Documentation review and targeted search confirmed no stale references to the
  removed notice remain in web resources or docs.
- Browser smoke: not run. The fixture class and app build outputs are present, but `PLAYWRIGHT_MODULE` and `JUNIT_JAR`
  are unset, so the existing script cannot load Playwright or launch its JUnit-backed fixture without additional
  environment configuration.

### 2026-12-03 — task 041 started

- Junie: TODO → IN_PROGRESS. Dependencies 015 and 036 are DONE; counts are DONE 40 / 41, TODO 0, IN_PROGRESS 1,
  BLOCKED 0. Current task 041; no next task while active.
- Scope: highlight source names in map event-stream rows using the existing Fail2ban teal and CrowdSec orange map-marker
  fill colors, with safe known-source styling and a neutral fallback. Add focused Node coverage for snapshot/live
  rendering and color consistency.
- Verification: pending.

### 2026-12-03 — task 041 completed

- Junie: IN_PROGRESS → DONE after task-specific acceptance passed. Counts: DONE 41 / 41, TODO 0, IN_PROGRESS 0, BLOCKED
  0; current and next task none.
- Changes: event rows render their source label as a separate text-only span. Only the known `fail2ban` and `crowdsec`
  types receive whitelisted classes; unknown/missing types stay neutral. Labels use the existing marker fill colors
  (`#42d4c2` and `#ec8b43`), while border/background styles are scoped to legend swatches. Snapshot and live events
  share the renderer, preserving scenarios, timestamps, locations and live highlighting.
- Focused web test: `node --test intruvia-web/src/test/event-list-source.test.mjs` under Node 26.14.0 — exit 0; 3 tests
  passed. The initial focused attempts exposed only test-fixture issues (fragment flattening, a fake `classList` lookup,
  and an inverted marker color assertion); the fixture and assertion were corrected, with no production behavior or test
  expectations weakened.
- Full web checks: `node --test intruvia-web/src/test` under Node 26.14.0 — exit 0; 46 tests passed (0 failures).
  `node --check` passed for `EventList.js` and `event-list-source.test.mjs`.
- Build/quality: IntelliJ IDE build completed successfully with no reported problems. `git diff --check` and
  `git diff --cached --check` passed.
- Unrun: browser visual inspection and Maven tests; changes are limited to web rendering/CSS and were checked with the
  full web suite plus the IDE project build.

### 2026-12-03 — task 040 started

- Junie: TODO → IN_PROGRESS. Dependencies 015 and 037 are DONE; counts are DONE 39 / 40, TODO 0, IN_PROGRESS 1,
  BLOCKED 0. Current task 040; no next task while active.
- Scope: add fixed-destination CrowdSec CTI and Shodan links for validated IPs in shared event details and event pushes,
  escape dynamic Markdown, and preserve plain summary/test messages. Document third-party disclosure on click and
  generic consumer Markdown compatibility.
- Verification: pending.

### 2026-12-03 — task 040 completed

- Junie: IN_PROGRESS → DONE after all task-specific acceptance criteria passed. Tasks 015 and 037 remain DONE. Counts:
  DONE 40 / 40, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: event pushes validate IPs with `IpLiteral`, encode the lookup path, normalize line breaks/control characters
  before escaping event-derived Markdown, and enable Gotify's Markdown extra only for valid-IP event notifications.
  Shared map/timeline details expose accessible CrowdSec CTI and Shodan anchors built with DOM APIs and
  `noopener noreferrer`. Summaries and test notifications retain plain-message payloads; README and specification
  document the click-time IP disclosure and generic JSON compatibility.
- Toolchain: the initial direct `java -version && mvn -version` command exited 127 because Java was not on PATH. SDKMAN
  selected `25.0.5.0+8-tem`; `java -version` reported OpenJDK 25.0.5.0+8 and `mvn -version` reported Maven 3.10.0. NVM
  selected Node 26.14.0.
- Java:
  `mvn -B -pl intruvia-app -am -Dtest=AlertingWorkerTest,AlertHttpDispatcherTest -Dsurefire.failIfNoSpecifiedTests=false test` —
  exit 0; all five reactor modules built and 9 focused tests passed (0 failures/errors/skips), including
  Fail2ban/CrowdSec, IPv4/IPv6, escaped text, invalid IP, Gotify Markdown extras and plain summaries.
- Regression fixture correction: the first post-hardening Maven attempt exited 1 (8 passed, 1 errored) because the model
  correctly rejects a newline in a CrowdSec scenario. The hostile link payload was moved to the unconstrained event
  action field; the same targeted command then passed 9/9 without weakening assertions.
- Web: `node --test intruvia-web/src/test` under Node 26.14.0 — exit 0; 43 tests passed (0 failures). `node --check`
  passed for `eventDetails.js` and `event-details-links.test.mjs`.
- IDE build completed successfully with no reported problems. `git diff --check` passed. No live third-party lookup or
  Gotify server was contacted; links disclose the IP only when clicked.
- Unrun: PostgreSQL integration and full Maven `verify`; this change does not alter persistence or ingestion, and
  focused app tests plus the project IDE build were used for validation.

### 2026-12-03 — task 039 started

- Junie: TODO → IN_PROGRESS at the user's request to modernize the crowded top-right controls. Task 032 is DONE; counts
  are DONE 38 / 39, TODO 0, IN_PROGRESS 1, BLOCKED 0. Current task 039; no next task while active. Initial workspace was
  clean. Implementation and acceptance checks are pending.
- Scope: keep Map and Dashboard visible; put Manage access and Log out in a native username disclosure with responsive
  styling and safe close/focus behavior. Preserve admin authorization, existing actions and session flows; add Node
  tests and update README guidance.

### 2026-12-03 — task 039 completed

- Junie: IN_PROGRESS → DONE after the header controls were simplified and task-specific acceptance passed. Task 032 is
  DONE; counts are DONE 39 / 39, TODO 0, IN_PROGRESS 0, BLOCKED 0. Current and next task are none.
- Changes: retained Map/Dashboard navigation and all account-control IDs, moved Manage access/Log out into a native
  username disclosure, preserved administrator-only visibility, indicated the active administration page, and
  implemented outside-click/Escape dismissal with Escape focus restoration plus navigation/session cleanup. Updated
  README guidance and expanded the existing Chromium harness to safely write screenshots to its disposable output
  directory.
- Node: `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test` passed 37/37 before unrelated
  concurrent producer-setup edits appeared; the final focused `account-menu.test.mjs` rerun passed 3/3. The latest full
  web rerun after those unrelated edits had 35/37 pass: two existing machine-creation setup tests failed in
  `admin-machine-creation.test.mjs` while `AdminPage.js`, `MachineDialog.js`, `MachineTable.js` and `api/viewer.js` were
  concurrently modified; these files were not changed for task 039.
- Build/browser: `mvn -B -pl intruvia-app -am -Dit.test=ApplicationIT verify` passed in the earlier full runner,
  including 36 unit tests and 2 `ApplicationIT` tests. The 032 Chromium suite passed login/viewer/admin rendering,
  account-menu authorization, outside/Escape/navigation dismissal, focus restoration, active-admin indication,
  long-username/dropdown bounds at 320px, existing mobile layout checks, and zero browser errors. The broader runner
  first exposed a stale 015 bad-login message, so its assertion now checks the current exact `#status` text; the next
  rerun was blocked before tests by a concurrent `MachineIdentities.java:44` type error (`Map.of()` supplied where
  `Snapshot` is required). No unrelated machine-producer source changes were altered; the 016 browser suite was not
  reached on the final run.
- Static/documentation checks: module/test JavaScript syntax checks, 015/032 browser-script checks,
  `bash -n docs/verification/run-viewer-ui-browser.sh`, error-severity IDE lint, targeted `git diff --check`, and README
  guidance review passed. JavaScript warning-level inspections showed only existing unresolved form references and
  callback/promise warnings in `app.js`; existing HTML `h1`-inside-`span` warnings are unchanged.

### 2026-12-03 — task 038 started

- Junie: TODO → IN_PROGRESS. Tasks 032 and 037 are DONE; counts are DONE 37 / 38, TODO 0, IN_PROGRESS 1, BLOCKED 0.
  Current task 038; no next task while active. Initial workspace was clean. Implementation and verification are pending.

### 2026-12-02 — task 037 configurable HTTP alerting started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependencies 002, 004 and 012 are DONE; no other task is active. Counts:
  DONE 36 / 37, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 037, next task none while active.
- Scope: add optional HTTP notifications for each new event, recurring summaries, or both, including Gotify-compatible
  JSON. Preserve existing installs, keep ingestion independent of delivery failures, and persist protected
  cursor/summary state. Acceptance and verification are pending.

### 2026-12-02 — task 037 configurable HTTP alerting completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after acceptance checks passed. Dependencies 002, 004 and 012 are DONE.
  Counts: DONE 37 / 37, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: added disabled-by-default operator configuration for independent event pushes and rolling summaries,
  Gotify-compatible JSON/authentication, strict protected-file validation, bounded redirect-disabled HTTP delivery and
  atomic cursor/summary state. The lifecycle-managed poller uses committed pages through `EventReadSearch` as the
  application agent; the supplied agent role gains `event:read`. Existing operator-owned privilege files are not changed
  and require that additive grant if missing. README, deployment guide, specification and task acceptance criteria
  document modes, backup/state handling, failure semantics and non-replay/resynchronization behavior.
- Unit verification:
  `JAVA_HOME=~/.sdkman/candidates/java/current PATH=~/.sdkman/candidates/maven/current/bin:$PATH mvn -B -pl intruvia-app -am -Dtest=AlertingConfigurationTest,AlertHttpDispatcherTest,AlertingWorkerTest -Dsurefire.failIfNoSpecifiedTests=false test` —
  exit 0; all five reactor modules built and 11 focused alert tests passed.
- PostgreSQL/application verification:
  `JAVA_HOME=~/.sdkman/candidates/java/current PATH=~/.sdkman/candidates/maven/current/bin:$PATH scripts/verify-postgresql.sh -Dit.test=AlertingIT` —
  exit 0 against PostgreSQL 18.7 (image digest
  `sha256:194e55feb2597b1465dbee81cc9fd8d204566cd2eb42c8d22fd6c931a38781b1`); all five Maven modules built, all 32 app
  unit tests passed and `AlertingIT` passed (1 test), verifying committed-event delivery, authentication/payload and
  shutdown.
- Gotify reference and build: the official API docs were inspected and confirm `POST /message`, application-token
  authentication with `X-Gotify-Key`, and JSON message fields. The IDE project build completed successfully with no
  problems; IDE inspection reported no errors for changed Java files.
- Regression fixes: PostgreSQL testing first exposed an over-strict requirement that existing runtime directories be
  exactly mode `0700`; it now rejects group/other writes while retaining owner-only alert/state files. The next run
  exposed the missing agent `event:read` grant; the shipped role and fixture were updated, and the complete rerun
  passed. Assertions were not weakened.
- Final checks: focused alert tests rerun after endpoint/token redaction passed (11/11); IDE project build passed;
  `git diff --check` passed; README, deployment instructions, specification and backlog status were reviewed against the
  configured behavior and official Gotify API.
- Limitations: no live Gotify server or production deployment was used; the HTTP contract and failures were tested
  against local HTTP servers. Existing operator-owned privilege files are intentionally not migrated; add `event:read`
  to the agent role if absent.

### 2026-12-02 — task 036 security metrics dashboard completed

- Agent: Junie. Transition: TODO → IN_PROGRESS → DONE after acceptance checks passed. Dependencies 012, 015 and 034 are
  DONE. Counts: DONE 36 / 36, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: added immutable deterministic metrics aggregation and a viewer-protected `GET /api/v1/events/metrics`
  endpoint with no-store JSON. Added the dashboard view with safe text rendering, deadline/abort handling,
  visible-page-only automatic refresh, ranked metrics and hourly activity; accessible map/dashboard navigation leaves
  administration intact, and the brand navigates to the map. Added core, PostgreSQL integration and dashboard formatting
  tests, plus README/developer/backlog documentation.
- Maven unit reactor: `mvn test` — exit 0 across all five modules; all 21 `intruvia-app` tests passed.
- PostgreSQL integration: `scripts/verify-postgresql.sh -Dit.it=EventReadIT` — exit 0 against PostgreSQL 18.7 (image
  digest `sha256:194e55feb2597b1465dbee81cc9fd8d204566cd2eb42c8d22fd6c931a38781b1`); all 5 `EventReadIT` tests and the
  full Maven verification passed.
- Node: Node `v26.13.0`, `node --test intruvia-web/src/test` — exit 0, 12/12 tests passed. `node --check` passed for
  `DashboardPage.js`, `dashboardFormat.js`, `app.js` and `viewer.js`.
- Quality: `git diff --check` — exit 0. No task acceptance checks remain unrun.

### 2026-12-02 — task 035 completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after acceptance checks passed. Dependencies 011 and 021 are DONE.
  Counts: DONE 35 / 35, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: shipped `PrivilegeConfig.xml.example` with `persistSessions=true`; first-start provisioning enforces exactly
  one true parameter and inserts it if an older template omits it, without touching initialized operator-owned configs.
  Added unit coverage for missing/false values and a fresh-install assertion that the generated config contains exactly
  one enabled parameter. Architecture/deployment docs explain default restoration, disabling, manual updates for
  existing runtimes, and encrypted/access-restricted backups of `sessions.xml` because it contains live session tokens.
- Unit reactor: Java 25.0.5.0+8-tem, Maven 3.10.0;
  `mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-app -am test` — exit 0 across five modules; all 21 app tests
  passed, including 9 `FirstStartProvisionerTest` cases and `RuntimeConfigurationTest`.
- PostgreSQL integration: `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirstStartProvisionerIT` — exit
  0; all five reactor modules succeeded, 3/3 `FirstStartProvisionerIT` tests and all 21 app unit tests passed.
  PostgreSQL 18.7 image digest: `sha256:194e55feb2597b1465dbee81cc9fd8d204566cd2eb42c8d22fd6c931a38781b1`.
- Quality: `git diff --check` — exit 0. No remaining acceptance checks are unrun; existing initialized runtimes require
  the documented manual config edit to gain persistence.

### 2026-12-02 — task 035 started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependencies 011 and 021 are DONE; no other task is active. Counts: DONE
  34 / 35, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 035, next task none while active.
- Scope: enable Strolch viewer-session persistence by default in shipped templates and first-start provisioning.
  Preserve existing operator-owned runtime configurations; document the manual update and protected
  `config/sessions.xml` backup handling. Acceptance and verification are pending.

### 2026-12-02 — task 034 completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after all task acceptance checks passed. Dependencies 008 and 031 are
  DONE. Counts: DONE 34 / 34, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: added an immutable GeoIP status snapshot with configured/available state, database metadata, node/network
  counts, build/load age, freshness threshold, update failure time and per-`GeoStatus` lookup counters. Startup network
  counting is interruptible and generation-guarded on a memory-mapped reader; staged replacement counts during
  validation and publishes with the swap. Added admin-only uncached `GET /api/v1/admin/geoip`, a lazy/independent GeoIP
  administration tab with refresh and safe text rendering, pure format helpers, README/developer docs and task 034
  backlog entries. The operator diagnostics contract is unchanged.
- Core/Node: `mvn -pl intruvia-core -am -Dtest=GeoIpComponentTest -Dsurefire.failIfNoSpecifiedTests=false test` — exit
  0, 14 tests passed. Node `v26.13.0`, `node --test intruvia-web/src/test` — exit 0, 9 tests passed.
- Reactor/integration: `mvn -pl intruvia-core,intruvia-rest,intruvia-app -am test` — exit 0 across five reactor modules.
  `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=ViewerSessionIT` — exit 0 with PostgreSQL 18.7, 5/5
  integration tests passed (401 anonymous, 403 viewer, 200 admin, no-store response and no runtime path exposure).
- Additional full integration attempt:
  `scripts/verify-postgresql.sh -pl intruvia-app -am -Dtest=ViewerSessionIT -Dsurefire.failIfNoSpecifiedTests=false` ran
  57 integration tests: 56 passed and `RuntimeOperationsIT.preflightRejectsMissingDbIdentityAndUnboundedSessions` failed
  because it expects 1441 minutes to be rejected while `RuntimeConfiguration.validateSessions` accepts values
  through 10080. This session-limit mismatch is unrelated to task 034; the task-specific `ViewerSessionIT` rerun passes.
- Quality: `git diff --check` — exit 0. No browser screenshot or packaged-app smoke test was required by task 034.

### 2026-12-02 — task 034 started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependencies 008 and 031 are DONE; no other task is active. Counts: DONE
  33 / 34, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 034, next task none while active.
- Scope: expose GeoIP metadata, counts and lookup/update state through an administrator-only endpoint and an independent
  administration tab. Preserve the existing diagnostics contract; the initial network count runs asynchronously and
  replacement validation counts networks during its existing pass. Acceptance and verification are pending.

### 2026-12-02 — task 033 completed

- Junie: IN_PROGRESS → DONE after all acceptance criteria passed. Dependency 032 is DONE; no other task is active.
  Counts: DONE 33 / 33, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: user and machine administration now uses responsive tables and titled panels with descriptions/counts;
  creation, details and management use native overlay dialogs. Shared in-page confirmations preserve cancellation state
  and focus behavior, while the coordinator retains API calls, action status, security restrictions, one-time secrets
  and existing Fail2ban flows. README, backlog and browser verification coverage were updated; desktop/mobile
  screenshots are saved at `docs/verification/admin-tables-desktop.png` and `docs/verification/admin-tables-mobile.png`.
- Node: `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/admin-format.test.mjs` — exit 0,
  3/3 tests passed.
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0,
  3/3 tests passed.
- Browser/package: `INTRUVIA_BROWSER_NO_REPORT=1 bash docs/verification/run-deployment-admin-browser.sh` — exit 0;
  updated admin create/user/machine/token and installation flows passed.
  `bash docs/verification/run-viewer-ui-browser.sh` — exit 0; UI redesign regression passed.
  `bash docs/verification/run-admin-tables-browser.sh` — exit 0; tables, dialog Escape/focus, confirmation cancellation,
  mobile no-overflow and screenshots passed. All runners verified OpenJDK 25.0.5 and Maven 3.10.0, and their Maven
  reactor package/tests passed.
- Quality: `git diff --check` — exit 0. No required acceptance checks remain unrun. The first 023 browser attempt
  exposed its stale expectation for an inline installer link; the harness was updated to check the command in the
  machine detail dialog and passed on rerun. Initial standalone Node attempts used the old shell-default runtime or the
  wrong working directory; the project Node 26 runtime and repository-root context resolved those setup issues.

### 2026-12-02 — task 033 started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependency 032 is DONE; no other task is active. Counts: DONE 32 / 33,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 033, next task none while active.
- Scope: replace user and machine list items with responsive tables, move create/detail management into overlay dialogs,
  centralize confirmation UI, and preserve existing security, API and Fail2ban behavior. Acceptance and verification are
  pending.

### 2026-12-02 — task 032 completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after acceptance checks passed; dependency 031 remains DONE. Counts: DONE
  32 / 32, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: redesigned the login, viewer, map/recent-event timeline and user/machine administration with a self-contained
  dark visual system, responsive layout, keyboard focus/reduced-motion styling, and distinct
  primary/secondary/destructive actions. Added rolling-window event/mapped/IP/server metrics without changing
  authentication, APIs, labels or existing page selectors. Updated README and design/verification evidence (historical
  output retained in Git history).
- Toolchain/build: `bash docs/verification/run-viewer-ui-browser.sh` — exit 0 with OpenJDK 25.0.5.0+8-tem and Maven
  3.10.0; PostgreSQL-backed Maven `verify` passed across all five reactor modules, including `ApplicationIT`. The
  task-specific Chromium harness passed populated metrics, responsive checks, admin selector hooks and
  no-JavaScript-error checks; screenshots are retained under `docs/verification/032-*.png`.
- Browser regressions: the same runner passed `snapshot-viewer-browser-smoke.cjs` and `live-highlights-browser.cjs`
  using a disposable output directory; 016 measured live-event p95 receipt-to-frame latency at 29.7 ms.
  `INTRUVIA_BROWSER_NO_REPORT=1 bash docs/verification/run-deployment-admin-browser.sh` — exit 0; all seven
  admin-browser checks passed, and the archived 023 output was preserved.
- Installer/quality:
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0, 3/3 tests
  passed; `git diff --check` — exit 0. Non-fatal GeoIP-unavailable/update/lookup warnings were emitted because test
  fixtures have no GeoIP database.
- Harness maintenance and failures corrected: 015/016 now accept a temporary output directory and scope login fields to
  `#login` to avoid hidden administration form inputs; 023's two stale launcher URL expectations now match `/setup.sh`,
  while authenticated `/install.py` endpoint checks remain intact. Initial runs exposed those stale
  selectors/expectations; final full browser reruns passed. No tests remain unrun for task 032; no release or deployment
  was performed.

### 2026-12-02 — task 032 started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependency 031 is DONE; no other task is active. Counts: DONE 31 / 32,
  TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 032, next task none while active.
- Scope: refresh the login, viewer, map/event list and access-administration visuals; add rolling-window summary metrics
  and consistent action/map styling while preserving UI behavior and selectors. Acceptance and verification are pending.

### 2026-12-02 — task 029 Fail2ban onboarding output follow-up completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after acceptance checks passed. Dependencies 018, 023 and 028 remain
  DONE; tasks 030 and 031 remain DONE. Counts: DONE 31 / 31, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task
  none.
- Changes: added a credential-free public `/fail2ban/setup.sh` resource while retaining machine authentication on
  `/fail2ban/install.py`. The UI command is shortened to download the whole launcher to a private temporary file,
  require verified HTTPS and HTTP 200, then execute it; the launcher prompts for the hidden token and safely
  downloads/runs the authenticated setup. Setup output now has readable sections for changes, existing configuration,
  service impact and confirmation, with clear success verification and failure guidance. Updated
  deployment/specification/backlog documentation.
- Fail2ban: `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` — exit 0, all 57
  tests passed, including real controlling-PTY token entry, token secrecy, download/TLS/status failures, cleanup and
  exit propagation. `bash -n integrations/fail2ban/setup.sh` — exit 0.
- UI: `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit
  0, 3/3 tests passed, including a real verified local-TLS launcher download and fail-closed untrusted TLS behavior.
- Java/package/auth: with OpenJDK 25.0.5 and Maven 3.10.0,
  `mvn -pl intruvia-rest,intruvia-app -am -Dtest=Fail2banSetupResourceTest,MachineAuthenticationTest -Dsurefire.failIfNoSpecifiedTests=false test` —
  exit 0; 2 launcher resource/package tests and 3 application authentication tests passed. Maven emitted Jersey
  provider-registration warnings, but the route/auth tests passed. Full `mvn verify` was not run.
- Quality: IDE incremental build succeeded; final IDE error-level lint reported no findings; `git diff --check` —
  exit 0. Warning-level lint surfaced weak/existing inspection warnings; new Java response/resource warnings were
  corrected. A live Fail2ban host smoke was not run and no host configuration was changed.
- No release, image publication or external deployment performed.

### 2026-12-02 — task 029 reopened for readable Fail2ban onboarding

- Agent: Junie. Transition: DONE → IN_PROGRESS at the user's request; dependencies 018, 023 and 028 remain DONE. Tasks
  030 and 031 remain DONE. Counts: DONE 30 / 31, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 029, next task none
  while active.
- Scope: format the Fail2ban setup prompts and diagnostics into readable sections and replace the long embedded shell
  command with a short HTTPS launcher download. Preserve the authenticated installer endpoint, token confidentiality,
  TLS checks, idempotence and rollback; verification pending.

### 2026-12-02 — task 029 Fail2ban action verification follow-up completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after scoped acceptance checks passed. Dependencies 018, 023 and 028
  remain DONE; tasks 030 and 031 remain DONE. Counts: DONE 31 / 31, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next
  task none.
- Changes: the installer now recognizes comma-separated action lists reported by Fail2ban 1.0.x as well as
  one-action-per-line output. It requires an exact `intruvia` or `intruvia.py` entry, preventing substring matches;
  regression fixtures include the real action-list heading, successful reload and targeted-restart paths. README
  documents the supported output format.
- Reproducer: before the fix, `PYTHONDONTWRITEBYTECODE=1 python3 integrations/fail2ban/tests/test_install.py` ran 20
  tests and exited 1: 10 passed, 2 failed and 8 errored because the comma-separated action was rejected. After the fix,
  `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` — exit 0, all 53 tests
  passed.
- Toolchain/quality: `java -version` reported OpenJDK 25.0.5; `mvn -version` reported Maven 3.10.0 using that JDK. IDE
  incremental build succeeded; IDE error-level lint reported no findings; `git diff --check` — exit 0. Maven
  compilation/tests were not run because changes are Python and documentation only.
- Live smoke: `command -v fail2ban-client` — exit 1; a live Fail2ban smoke was unavailable. Tests ran against isolated
  fixtures; no host configuration was changed.

### 2026-12-02 — task 029 reopened for Fail2ban action verification

- Agent: Junie. Transition: DONE → IN_PROGRESS at the user's request; dependencies 018, 023 and 028 remain DONE. Task
  030 and 031 remain DONE. Counts: DONE 30 / 31, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 029, next task none
  while active.
- Scope: fix the action-list parser for Fail2ban 1.0.2's comma-separated output, prove it with regression tests,
  preserve exact-name matching and the existing restart/rollback safeguards. Verification pending.

### 2026-12-02 — task 031 completed

- Agent: Junie. Transition: IN_PROGRESS → DONE; dependencies 023, 029 and 030 remain DONE. Counts: DONE 31 / 31, TODO 0,
  IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: keyboard-accessible user/machine tabs and list-first actions; each machine offers the token-free HTTPS
  installer and additive token rotation with explicit old-token revocation guidance. One-time tokens can be dismissed,
  are cleared on leaving administration, and cannot be replaced without confirmation. README and deployment guide
  explain the workflow.
- Toolchain: the initial uninitialized shell reported `java: command not found`. After SDKMAN selection, `java -version`
  reported Temurin 25.0.5 and `mvn -version` reported Maven 3.10.0 using that JDK.
- Browser/build:
  `source "${SDKMAN_DIR:-$HOME/.sdkman}/bin/sdkman-init.sh" && sdk use java 25.0.5.0+8-tem && sdk use maven 3.10.0 && java -version && mvn -version && INTRUVIA_BROWSER_NO_REPORT=1 bash docs/verification/run-deployment-admin-browser.sh` —
  exit 0; Maven package succeeded for all five modules and Chromium 158.0.8127.88 passed the real-application/PostgreSQL
  admin flow, tab keyboard navigation, later installation access, overlapping tokens and individual revocation,
  dismissal/leave clearing, viewer denial and CSRF checks. HTTPS UI origin was simulated by rewriting the client origin
  against the HTTP fixture; an end-to-end browser session over real HTTPS was not run.
- Installer/quality:
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0,
  3/3 tests passed, including verified real local TLS download; IDE incremental build — success; IDE error-level lint on
  changed HTML/CSS/JS/browser test — no reported problems; `git diff --check` — exit 0. Maven `verify` integration suite
  was not rerun; no release or deployment performed. Existing uncommitted task 029 work was preserved.

### 2026-12-02 — task 031 started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependencies 023, 029 and 030 are DONE; no other task is active. Scope
  and acceptance are recorded in the numbered backlog.
- Verification pending. Counts: DONE 30 / 31, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 031, next task none.

### 2026-12-01 — task 029 Fail2ban installer follow-up completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after follow-up acceptance checks passed. Dependencies 018, 023 and 028
  remain DONE; task 030 is unchanged. No task remains active.
- Changes: the installer resolves the supported effective jail action in Fail2ban file order and gives an explicit jail
  action retaining `%(action_)s` or `%(action_mwl)s` before Intruvia. It leaves unrelated jail and `fail2ban.d` settings
  untouched, refuses unsupported actions or later jail-specific overrides, and gives fixed stage/path/terminal
  diagnostics without printing credentials or subprocess output. README, deployment guide, specification and task
  acceptance were updated.
- Reproducer history: before the fix, the focused suite ran 26 tests and failed 5 as expected: supported jail/default
  actions were rejected, the override/custom-action diagnostics were generic, and missing `/dev/tty` was reported only
  as a catch-all. The first post-fix focused rerun had one failure because an older test asserted the superseded
  custom-action wording; the assertion was updated. The final full suite below passed.
- Toolchain: initialized SDKMAN Java 25.0.5.0+8-tem and Maven 3.10.0; `java -version` reported OpenJDK 25.0.5 and
  `mvn -version` reported Maven 3.10.0 with that JDK.
- Fail2ban: `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` — exit 0, all 37
  tests passed. `command -v fail2ban-client` — exit 1; live Fail2ban validation/action smoke was unavailable because the
  executable is not installed. No host configuration was changed.
- UI/package/quality:
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0,
  3/3 tests passed; `bash scripts/test-deployment-tarball.sh` — exit 0, archive/checksum tests passed;
  `git diff --check` — exit 0; IDE incremental build — success, no problems. Maven compilation/tests were not run
  because implementation changes are Python/documentation only.
- No release, image publication or external deployment performed. Specification and backlog updated to document
  supported action semantics and manual-path limits. Counts: DONE 30 / 30, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none.

### 2026-12-01 — task 029 reopened for Fail2ban installer follow-up

- Agent: Junie. Transition: DONE → IN_PROGRESS at the user's request; dependencies 018, 023 and 028 remain DONE. No
  other task is active.
- Scope: support a common custom default action such as `%(action_mwl)s` without dropping its mail/firewall behavior,
  while adding Intruvia notification; provide clear, secret-safe setup failure diagnostics and preserve rollback
  safeguards.
- Prior task 029 completion evidence is retained below. Follow-up acceptance checks and verification are pending.
- Counts: DONE 29 / 30, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 029, next task none.

### 2026-11-21 — task 023 reopened for arbitrary application UID/GID

- Junie: DONE → IN_PROGRESS at the user's request to let the Compose deployer choose the application container's numeric
  UID/GID. Dependency 022 remains DONE; all prior task 023 evidence is retained. Counts: DONE 29 / 30, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 023, no next task while active.
- Scope: retain default UID:GID `10001:10001`; keep PostgreSQL/proxy identities and standalone deployment unchanged;
  make immutable app files usable by arbitrary non-root users; validate UID/GID configuration and prepare fresh
  bind-mount ownership through the root-only one-shot service; preserve private runtime data and avoid automatic
  ownership changes to existing state. Document deliberate stopped, backed-up ownership migration. Extend bundle, image,
  Compose, offline-operation, and documentation checks.
- Verification was pending at the transition. No existing installation, user data, or published image was changed.

### 2026-11-21 — task 023 arbitrary application UID/GID follow-up completed

- Junie: IN_PROGRESS → DONE after the scoped acceptance criteria passed. Dependency 022 remains DONE. Counts: DONE 30 /
  30, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none. Prior task 023 release, first-install/admin,
  upgrade, bind-storage, authentication and recovery evidence remains in effect.
- Changes: the Compose `.env` now selects a positive numeric application UID/GID, defaulting to `10001:10001`; a
  root-only one-shot initializer validates values without shell evaluation and adjusts only fresh bind-mount roots.
  Application binaries are root-owned/read-only and accessible to arbitrary non-root IDs, while runtime data retains
  owner-only modes. Existing state is never recursively changed at startup; README, deployment guide, recovery procedure
  and specification document deliberate offline migration. PostgreSQL, proxy and standalone identities are unchanged.
- Toolchain/build: SDKMAN-initialized Java 25.0.5.0+8-tem and Maven 3.10.0; `mvn package` — exit 0 for all five reactor
  modules, application unit tests 20 passed with zero failures/errors/skips.
- Release/script checks:
  `bash -n scripts/build-deployment-tarball.sh scripts/test-deployment-tarball.sh scripts/verify-deployment-image.sh scripts/verify-compose-startup.sh` —
  exit 0; `scripts/test-deployment-tarball.sh` — passed with archive/checksum/template/sanitization checks;
  `git diff --check` — exit 0.
- Image/Compose checks: `scripts/verify-deployment-image.sh` — exit 0, default user and `23456:34567` can read immutable
  app files, alternate user cannot read private default runtime; `scripts/verify-compose-startup.sh` and
  `INTRUVIA_UID=23456 INTRUVIA_GID=34567 scripts/verify-compose-startup.sh` — both exit 0. Both startup runs cover
  Compose resolution, injected/nonnumeric/zero-ID rejection, fresh initialization, private owner/modes, restart/data
  preservation, offline password reset and database-auth rejection.
- Failures corrected and retained: the initial image test expected obsolete startup/CLI diagnostics; assertions now
  match the source's earlier required-origin guard and `PrivilegeTool` error. One Compose run attempted Caddy but an
  unrelated existing `intruvia-caddy-1` already owned host ports 80/443; no existing service was stopped or modified,
  and this scoped follow-up then started only app plus declared dependencies. A GID rejection fixture initially retained
  UID zero; the fixture was corrected and default/custom full reruns passed.
- Unrun/unchanged: the full Maven `verify` suite and a Caddy startup were not repeated for this UID/GID follow-up; prior
  task 023 proxy/release evidence remains. No release image was pushed, no production data or existing deployment was
  changed, and host UID namespace/rootless mappings remain operator responsibilities.

### 2026-11-20 — task 024 reopened for unified release workflow repair

- Junie: DONE → IN_PROGRESS at the user's request. Dependency 022 remains DONE; no other task is active. Counts: DONE
  29, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 024, next task none.
- Scope: keep patch releases from `-SNAPSHOT` versions on that patch number, retain plain-version and major/minor
  increments, and replace the two release confirmations with one default-yes approval after displaying the actual plan.
  Update isolated unified-release tests and operator/backlog documentation; do not publish externally.
- Prior task 024 source-release and release-type correction records remain historical and are not replaced.

### 2026-11-20 — task 024 unified release follow-up completed

- Junie: IN_PROGRESS → DONE after the follow-up acceptance criteria passed. Dependency 022 remains DONE; counts: DONE
  30 / 30, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: patch from `MAJOR.MINOR.PATCH-SNAPSHOT` now releases that numeric version; patch from a plain version
  increments; major/minor behavior is retained; every release prepares the next patch `-SNAPSHOT`. The combined release
  script displays the build, version transition, Git branch/tag pushes, Docker image pushes and GitHub assets before one
  `[Y/n]` approval; Enter/yes proceeds, while no, invalid input and EOF stop without changing POMs or Git refs.
  Source-only release workflow remains separate.
- Toolchain: SDKMAN-initialized `java -version` reported OpenJDK 25.0.5.0+8; `mvn -version` reported Maven 3.10.0 using
  that JDK.
- Baseline reproduction: temporarily restored the old two-confirmation prompt and ran
  `bash scripts/test-unified-release.sh`; it failed as expected at the old second prompt
  (`Release approval was not provided`) after only one response. The corrected single-prompt implementation was restored
  before final verification.
- Intermediate failures retained: the first sequential-release test failed because the disposable fixture ignored only
  root `/target/`, leaving nested Maven outputs unignored; changed the fixture to ignore `target/` at every module depth
  and reran successfully. `git diff --check` initially flagged space-before-tab indentation in new test assertions;
  corrected it and the final whitespace check passed.
- Final checks:
  `bash -n scripts/release.sh scripts/test-unified-release.sh scripts/create-github-release.sh scripts/test-github-release.sh scripts/test-release-workflow.sh` —
  exit 0; `bash scripts/test-unified-release.sh` — passed, including sequential snapshot patches, Enter/yes approval,
  no/invalid/EOF cancellation with unchanged POMs and local/remote refs, and existing publication preflights;
  `bash scripts/test-github-release.sh` — passed; `bash scripts/test-release-workflow.sh` — passed; `git diff --check` —
  exit 0.
- Unrun: full `mvn clean verify` (no application Java changes; targeted shell regressions cover this workflow); no live
  GitHub release, Git push, or registry publication was attempted.

### 2026-11-20 — task 030 started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependencies 005, 023 and 029 are DONE; no other task is active. Scope:
  derive the Strolch username, stable instance ID and default token label from a required machine ID while allowing
  optional overrides; support 1–3650-day and practical non-expiring tokens on creation and rotation. Preserve existing
  mappings and API field contracts. The practical non-expiry uses Strolch's required non-null expiry, 9999-12-31 UTC,
  and must be documented as finite and revocable.
- Verification: pending.

### 2026-11-20 — task 030 completed

- Agent: Junie. Transition: IN_PROGRESS → DONE after all acceptance criteria passed. Dependencies 005, 023 and 029
  remain DONE. Counts: DONE 30 / 30, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: the admin UI now requires only a stable human-readable machine ID, defaulting the username and instance ID to
  that value and the token label to its first 64 characters. Optional overrides remain independent and reset after
  success. Both creation and rotation accept 1–3650 days or `0`, using Strolch's required `9999-12-31 23:59:59 UTC`
  expiry sentinel; the UI clearly marks it as practical, finite non-expiry. The existing API request fields and mappings
  remain unchanged. README, deployment guide and specification describe identity stability and the security/revocation
  implications.
- Toolchain: SDKMAN-initialized `java -version` reported OpenJDK 25.0.5; `mvn -version` reported Maven 3.10.0.
- PostgreSQL lifecycle: `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=ViewerSessionIT` exited 0; all five
  reactor modules built, all 4 `ViewerSessionIT` tests and all 20 app unit tests passed. Assertions cover the accepted
  3650-day boundary, rejection of 3651 days, scoped PAT metadata/authentication, the exact practical-expiry timestamp
  surviving restart, and token revocation after restart.
- Browser/package: `bash docs/verification/run-deployment-admin-browser.sh` exited 0; all five modules packaged
  successfully, app unit tests passed (20, no failures/errors), and Chromium 157.0.8103.79 passed all seven checks
  recorded in browser evidence (historical output retained in Git history): machine defaults, all three overrides, form
  reset, 400-day token creation, practical non-expiry rotation, live mapping, token lifecycle and existing
  installer/CSRF checks. An initial run failed only because the test expected zero list items instead of the UI's one
  empty-state row; the assertion was corrected and the rerun passed.
- IDE build completed successfully with no build problems. Inspections showed existing warnings including an unused
  `HexFormat` import and `SameParameterValue`; they did not affect compilation or tests. Full Maven `verify` and the
  broader integration suite were not run; focused PostgreSQL-backed lifecycle tests and the existing full admin
  browser/package flow were run instead.

### 2026-11-20 — task 029 completed

- Agent: Junie. Transition: IN_PROGRESS → DONE. Registered a scoped machine-PAT-authenticated download that embeds the
  exact integration files, and added a secure HTTPS-only command beside newly issued UI tokens. The bootstrap prompts
  for a standard enabled jail, uses the guarded installer, protects the PAT and retains it if rollback is uncertain.
  Updated the operator guides and specification.
- `INTRUVIA_BROWSER_NO_REPORT=1 bash docs/verification/run-deployment-admin-browser.sh` passed with Java 25.0.5 and
  Maven 3.10.0: Maven package/unit tests and the Chromium/PostgreSQL admin flow passed; actual issued PAT accepted by
  bootstrap, actual packaged endpoint returns rendered valid Python and rejects an invalid PAT, and simulated HTTPS UI
  command copy / HTTP refusal passed. The fixture itself uses loopback HTTP; it does not exercise a live HTTPS
  deployment.
- `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` passed 32 tests; the first
  combined run failed 8 and errored 1 because the checkout's group-writable home ancestor was outside the fixture, then
  passed after isolating that external permission while retaining sandbox safety checks.
- `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` passed 3
  tests, including real curl with verified local TLS, untrusted certificate rejection, token stdin and cleanup/failure
  handling; the TLS test substitutes sudo and a harmless downloaded script rather than changing the host.
  `bash scripts/test-deployment-tarball.sh`, IDE build/error lint, six-document local link/anchor/shell validation, and
  staged/unstaged `git diff --check` passed.
- Unrun: live installer/action smoke and live HTTPS Intruvia-to-Fail2ban deployment; `fail2ban-client` is not installed.
  No host configuration was changed and no release/image was published.

### 2026-11-20 — task 029 started

- Agent: Junie. Transition: TODO → IN_PROGRESS. Dependencies 018, 023 and 028 are DONE; no other task is active.
- Scope: authenticated, self-contained Fail2ban installer download and a secure copyable command alongside newly issued
  machine tokens, with documentation and focused verification.
- Existing working tree was clean. Acceptance checks are pending.

2026-09-28 (UTC) — Task 001, Codex: TODO → IN_PROGRESS. Verified the ledger has no active or blocked task; task 001 has
no dependencies. Read project and Strolch guidelines (including Vanilla JavaScript), specification, backlog and status.
Initial `git status --short` was clean. Scope: baseline decision and isolated compatibility probe only.

Append one entry for each task attempt:

```text
Date/time (UTC):
Task number:
Agent/owner:
Status transition:
Change summary:
Files and commit/artifact reference:
Acceptance checks (exact command or manual procedure):
Results (including failures and unrun checks):
Blocker and required next action, if any:
Specification/backlog changes, if any:
Next eligible task:
```

A failed check keeps the task incomplete. If a previously completed task needs repair, reopen it and record why;
reassess affected downstream evidence. Never erase failed-check history or replace evidence with an unsupported success
claim.

### 2026-09-28 (UTC) — task 001 blocked

- Agent: Codex. Transition: IN_PROGRESS → BLOCKED.
- Changes: recorded sibling/framework versions and source references, available Java LTS,
  bootstrap/session/privilege/persistence observations and dependency-access failure.
- Artifacts: baseline investigation (retired task note; see the architecture guide and Git history) and
  exact verification commands/results (historical output retained in Git history). No commit.
- Results: local source and Java 25 available; Jetty WebSocket implementation absent from
  inspected cache; Maven Central request failed with curl exit 6 (DNS resolution).
- Unrun: probe compile/start/stop and API namespace/runtime checks. Acceptance criteria
  remain incomplete; no final version decision or compatibility success claimed.
- Blocker/next action: restore repository access or provide the complete dependencies
  in an accessible cache; explicitly resume task 001. No permission escalation is
  available in this session. No dependent implementation started.
- Specification/backlog requirements unchanged. Counts: DONE 0, TODO 21,
  IN_PROGRESS 0, BLOCKED 1. Next eligible TODO: none; task 002 awaits 001.
- Final documentation check: `git diff --check` passed (exit 0).

### 2026-09-28T06:41:38Z — task 001 authorized retry

- Agent: Codex. Transition: BLOCKED → IN_PROGRESS. No other IN_PROGRESS task; task 001 has no dependencies.
- Read all required project/framework guidelines, including Vanilla JavaScript and the linked Strolch specification, and
  all three project documents.
- Blocker recheck: the recorded `curl -I --connect-timeout 10 --max-time 15` Maven Central URL returned HTTP 200 (exit
  0); `rg --files /home/eitch/.m2/repository/org/eclipse/jetty | rg 'websocket.*jar$'` still found no JARs (exit 1).
  Dependency downloads are now accessible.
- Existing changes to README.md, this ledger, docs/TASK_RUNNER.md, next-task.sh, docs/architecture/ and
  docs/verification/ will be preserved. Scope remains task 001 only.

### 2026-09-28T10:53:01Z — task 001 completed

- Agent: Codex. Resumed the single IN_PROGRESS task; no dependencies. Transition: IN_PROGRESS → DONE.
- Read AGENTS.md, all referenced Strolch guidelines including Vanilla JavaScript and Strolch specification, and all
  three backlog/specification documents.
- Preserved existing probe, checksum inventory, prior evidence and unrelated docs/TASK_RUNNER.md changes. Reviewed and
  verified the existing probe; finalized the baseline decision and README usage instructions. No commit, push or
  deployment.
- Artifacts: decision (retired task note; see the architecture guide and Git
  history), [probe source](../probes/runtime-baseline/src/test/java/li/intruvia/probe/RuntimeBaselineTest.java), exact
  commands/output (historical output retained in Git history).
- Acceptance command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -f probes/runtime-baseline/pom.xml clean verify dependency:tree dependency:build-classpath -Dmdep.outputFile=target/classpath.txt` —
  exit 0; 2 tests, 0 failures/errors/skips. Start/stop, HTTP response, WebSocket exchange/close, namespace and driver
  loading passed. Empty probe JAR warning expected.
- Historical dependency checksum check: exit 0, all 150 entries OK; the generated inventory was removed after production
  deployment.
- Minor failed inspection: relative classpath path used from Maven-cache cwd; corrected from workspace root
  successfully. Web reader metadata request failed; Maven and checksum evidence succeeded. Earlier dependency-access
  failure history preserved.
- Unrun: actual PostgreSQL durability, viewer authentication, browser and application distribution checks; belong to
  subsequent tasks. No remaining task 001 blocker. Specification/backlog scope unchanged.
- Counts: DONE 1, TODO 21, IN_PROGRESS 0, BLOCKED 0. Next eligible task: **002**; not started.
- Final checks: `git diff --check` — exit 0; Python ledger assertion — 22 rows, DONE 1/TODO 21, task 001 DONE and task
  002 TODO, passed.

### 2026-09-28 — task 002 started

- Agent: Codex. Transition: TODO → IN_PROGRESS. No active task; task 002 is the lowest eligible TODO and dependency 001
  is DONE.
- Read project and framework guidelines, including Vanilla JavaScript and the linked Strolch specification, plus
  specification, backlog and ledger.
- Preserving existing changes to this ledger and untracked docs/architecture/, docs/verification/ and probes/. Scope:
  four Maven modules, minimal page/health and assembled lifecycle verification only.
- Counts: DONE 1, TODO 20, IN_PROGRESS 1, BLOCKED 0. Next task 003 awaits 002.

### 2026-09-28 — task 002 initial verification

- Command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B clean verify` —
  exit 1.
- Evidence: initial build output (historical output retained in Git history). Two integration tests ran:
  assembled-process HTTP/shutdown passed; lifecycle test failed on expected closed-port sentinel -1 versus actual -2.
  Corrected test to assert a negative port (not listening). No application lifecycle failure observed. Task remains
  IN_PROGRESS pending a clean rerun.
- Inspection failure: guessed framework `DefaultComponentContainer.java` path did not exist; `rg --files` located
  `ComponentContainerImpl.java`. No required guideline was missing.

### 2026-09-28T11:03:51+00:00 — task 002 completed

- Agent: Codex. Transition: IN_PROGRESS → DONE. All task 002 acceptance criteria passed; no other task started.
- Changes: root dependency/plugin management with baseline pins; core/rest/web/app modules; explicit Jersey liveness
  resource; local static page; loopback Jetty/Strolch lifecycle; executable directory distribution; packaged-process and
  lifecycle integration tests; README build/run instructions.
-
Sources: [root POM](../pom.xml), [bootstrap](../intruvia-app/src/main/java/li/intruvia/app/IntruviaApplication.java), [tests](../intruvia-app/src/test/java/li/intruvia/app/ApplicationIT.java),
architecture (retired task note; see the architecture guide and Git history). Generated artifact:
`intruvia-app/target/intruvia/intruvia-app-0.0.1.jar` plus `lib/` and `runtime/`; artifact hashes (historical output
retained in Git history).
- Acceptance command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B clean verify dependency:tree` —
  exit 0; five reactor projects SUCCESS; 2 integration tests, 0 failures/errors/skips. Full output (historical output
  retained in Git history), test results (historical output retained in Git history), packaged process log (historical
  output retained in Git history).
- Packaged Java process starts Strolch/Jetty, serves local `/` and `/index.html` and JSON `/health/live`, returns 404
  for absent event/readiness/config paths, and shuts down within 15 seconds after termination signal. Verified
  STOPPED/DESTROYED and repeat-close behavior. Initial failed assertion and exact failed command remain recorded above.
- Dependency/source review: `app → rest → core` and `app → web`, no cycles; resource-only frontend with no framework,
  Node or bundler. Static HTML HTTP delivery tested; visual browser checks not run or required for this minimal static
  page.
- Historical dependency checksum check: exit 0, all 150 entries OK; its generated inventory and output were removed
  after production deployment and remain in Git history. Baseline probe/evidence and initial user changes preserved.
- Artifact command:
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-{core,rest,web}-0.0.1.jar` —
  exit 0.
- Final review: `git diff --check` passed; changed source/XML/HTML line lengths under 160 columns. No credentials, realm
  or event storage bundled. Database/authentication/WebSocket/browser-capacity checks unrun and outside task 002.
- No blocker. Specification and backlog requirements unchanged. No commit, push or deployment.
- Counts: DONE 2, TODO 20, IN_PROGRESS 0, BLOCKED 0. Next eligible task: **003**; remains TODO.

### 2026-09-28 — task 003 started

- Agent: Codex. Transition: TODO → IN_PROGRESS. Ledger verified: no active tasks; lowest eligible TODO is 003,
  dependency 002 DONE. Initial `git status --short` clean.
- Read project/framework guidelines, Vanilla JavaScript rules, linked framework specification and all three project
  planning documents. Scope limited to task 003. No commit, push or deployment.
- Counts: DONE 2, TODO 19, IN_PROGRESS 1, BLOCKED 0. Next task 004 awaits 003.

### 2026-09-28 — task 003 completed

- Agent: Codex. Transition: IN_PROGRESS → DONE. Implemented only task 003; no commit, push or deployment.
- Changes: immutable event/GeoIP/receipt/stream records; browser-safe decimal string sequences; typed Strolch XML
  templates and detached bidirectional mapper; Fail2ban request/response and error DTOs; shared Gson codec using the
  existing dependency; v1 JSON Schema and complete synthetic IPv6 event fixture. All section 3 storage types/nullability
  documented. README updated.
- Sources/artifacts: `intruvia-core/src/main/java/li/intruvia/core/model/`,
  `intruvia-core/src/main/resources/model/templates.xml`, `intruvia-rest/src/main/java/li/intruvia/rest/dto/`, mapping
  (retired task note; see the architecture guide and Git
  history), [schema](api/v1.schema.json), [fixture](api/event-v1.json), JAR hashes (historical output retained in Git
  history).
- Acceptance command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B clean verify` —
  exit 0. Initial run: 6 contract tests plus 2 integration tests passed (output (historical output retained in Git
  history)). Final run after partial-location/text coverage and response invariant: 7 contract tests plus 2 integration
  tests, zero failures/errors/skips; all reactor modules SUCCESS (output (historical output retained in Git history)).
- Round trips exercise actual pinned Strolch XML serialization/reload and JSON: IPv6, namespaced attributes and escaped
  text, missing/null optional values, all five GeoIP statuses, partial FOUND records, real zero coordinates, timestamp
  nanoseconds and UTC conversion, receipt/state Long.MAX_VALUE and sequence above JavaScript safe integer range.
  Unsupported schema versions and invalid coordinates/cursors fail.
- Artifact sanity command: `python3 docs/verification/event-contract-check.py` — exit 0 (output (historical output
  retained in Git history)); JSON parses, local schema references resolve, complete envelope keys and decimal sequence
  boundaries pass, Java lines remain under 160 characters. This is not a general JSON Schema validation run. Optional
  Python `jsonschema` module inspection found it unavailable; no dependency was added and no full schema-validator
  result is claimed.
- Artifact command:
  `sha256sum intruvia-core/target/intruvia-core-0.0.1.jar intruvia-rest/target/intruvia-rest-0.0.1.jar` — exit 0.
  `git diff --check` — exit 0.
- Unrun/out of scope: PostgreSQL persistence/restart, strict inbound validation/normalization, HTTP ingestion and
  browser checks; assigned to subsequent tasks. No failed builds or remaining task 003 blockers. Specification/backlog
  requirements unchanged.
- Counts: DONE 3, TODO 19, IN_PROGRESS 0, BLOCKED 0. Next eligible task **004**; remains TODO. Task 005 is also
  dependency-eligible but follows 004 in ascending order.

### 2026-09-28 — task 004 started

- Agent: Codex. Transition: TODO → IN_PROGRESS. No active task; task 004 is the lowest eligible TODO, dependency 003
  DONE. Current/next summary verified against all 22 ledger rows. Initial `git status --short` clean.
- Read project/framework guidelines, including Vanilla JavaScript and linked framework specification, and all three
  project planning documents. Scope limited to task 004; no commit, push or deployment.
- Checking availability of real PostgreSQL before implementation. Counts: DONE 3, TODO 18, IN_PROGRESS 1, BLOCKED 0.
  Next eligible task after this attempt: 005.

### 2026-09-28 — task 004 resume blocked by missing guidelines

- Agent: Codex. Transition: IN_PROGRESS → BLOCKED. Verified all 22 ledger rows: 004 was the sole active task and
  dependency 003 is DONE. No other task started.
- Read project AGENTS.md, `/home/eitch/src/git/atx-dev/strolch/AGENTS.md`, its six referenced guidelines and linked
  STROLCH_SPECIFICATION.md, plus all three Intruvia planning documents.
- Required Vanilla JavaScript guidelines could not be found. The referenced directory is
  `/home/eitch/src/git/atx-dev/strolch/guidelines/`; no exact Vanilla JavaScript filename is supplied by the available
  AGENTS.md. Required next action: provide or restore the guidelines and explicitly resume task 004.
- Checks: `git status --short` — exit 0, clean before this attempt. `rg` discovery failed with exit 127
  (`rg: command not found`); used `find` instead. `find /home/eitch/src/git/atx-dev/strolch/guidelines -type f` listed
  seven Markdown files, none for JavaScript.
  `find /home/eitch/src/git -iname '*vanilla*' -o -iname '*javascript*guid*'` — exit 0, no matches.
  `find . -name AGENTS.md` found only the root AGENTS.md.
- Preliminary environment inspection: `command -v postgres initdb psql pg_isready docker podman` found only
  `/usr/bin/docker`; `/usr/lib/postgresql` was absent. Database availability is not established; no database was started
  or modified.
- Changes/artifact: this status ledger only. No implementation changes, commit, push or deployment.
  Specification/backlog requirements unchanged.
- Unrun: Maven verification and all task 004 real-database restart, rollback, migration, isolation and
  production-configuration acceptance checks. Task remains incomplete.
- Counts: DONE 3, TODO 18, IN_PROGRESS 0, BLOCKED 1. Next eligible TODO: **005**, dependency 002 DONE; not started
  because this invocation is limited to one task.

### 2026-09-28T18:55:39+00:00 — task 004 authorized blocker recheck

- Agent: Codex. Status: BLOCKED → BLOCKED. Explicit retry authorization selects 004, the lowest eligible blocked task;
  dependency 003 is DONE and no task is IN_PROGRESS. Summary and all 22 ledger rows agree.
- Rechecked the missing-guidelines blocker after reading both AGENTS.md files, available framework guidelines and linked
  specification, and all three Intruvia planning documents. Vanilla JavaScript guidelines remain unavailable; no exact
  filename is specified. Missing required document location: `/home/eitch/src/git/atx-dev/strolch/guidelines/` (Vanilla
  JavaScript guidelines).
- Commands/results: `command -v rg` produced no path (unavailable); fallback
  `find /home/eitch/src/git/atx-dev/strolch/guidelines -type f` — exit 0, seven Markdown files, none for JavaScript.
  `find /home/eitch/src/git -iname '*vanilla*' -o -iname '*javascript*guid*'` — exit 0, no matches.
  `git status --short` — exit 0, existing modification only to this ledger; preserved.
  `git diff -- docs/INTRUVIA_BACKLOG_STATUS.md` — exit 0, reviewed existing changes before appending this entry.
- Changes/artifact: this ledger only; existing history preserved. No implementation, commit, push, deployment or other
  task started. Specification/backlog unchanged.
- Unrun: Maven and all task 004 real-database restart, rollback, migration, isolation and production-configuration
  acceptance checks. Database availability was not rechecked because required guidelines remain missing.
- Required next action: restore the Vanilla JavaScript guidelines or supply their actual path, then resume task 004.
  Current task remains 004 BLOCKED; next eligible TODO is 005, not started under this retry-only authorization.
- Counts unchanged: DONE 3, TODO 18, IN_PROGRESS 0, BLOCKED 1. Python ledger assertions passed: 22 rows, no active task,
  only eligible blocked task 004, expected status counts.

### 2026-09-28 — task 004 authorized retry; guidelines located

- Agent: Codex. Transition: BLOCKED → IN_PROGRESS. Only eligible blocked task is 004, dependency 003 DONE; no active
  task. Read both AGENTS.md files, all seven framework guideline documents (including Vanilla JavaScript within
  CODE_STYLE.md), and all three project planning documents. Earlier missing-file reports are superseded by this content
  inspection.
- Existing ledger changes preserved. `rg` unavailable (exit 127); used `find` and direct reads. `find . -name AGENTS.md`
  found only root guidelines. `docker info --format '{{.ServerVersion}}'` — exit 0, server 29.8.1. PostgreSQL
  prerequisite check continues.
- Counts: DONE 3, TODO 18, IN_PROGRESS 1, BLOCKED 0. Next TODO 005; no other task started.

### 2026-09-28T19:00:16.418123+00:00 — task 004 blocked by dependency resolution

- Agent: Codex. Transition: IN_PROGRESS → BLOCKED. Existing persistence implementation, migration, repository,
  configuration guard, database fixtures and verification script were already present; reviewed without modifying them.
  Prior ledger changes and history preserved.
- Resolved prerequisite: Vanilla JavaScript guidelines read in
  `/home/eitch/src/git/atx-dev/strolch/guidelines/CODE_STYLE.md`. Docker PostgreSQL 18 started and passed `pg_isready`
  and `SELECT version()` in both attempts; each script removed its own disposable container. Existing user containers
  were not modified.
- Exact acceptance command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh` —
  exit 1 before compilation; cached missing dependencies. Output (historical output retained in Git history).
- Forced recheck:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -U` —
  exit 1; mirror `https://repo.atexxi.ch/repository/atx-all/` could not find `li.strolch:strolch-agent` and
  `li.strolch:strolch-service`, version `2.8.0-20260927.120822-2`. Output and image digest (historical output retained
  in Git history).
- Unrun: compilation, model migration, real-database restart/rollback, isolation, production configuration rejection and
  packaged application acceptance tests. PostgreSQL startup alone does not satisfy task 004.
- Inspection failures: initially guessed runtime configuration and framework ComponentConfiguration source paths were
  absent; correct runtime file was located and read. No required guidelines remain missing.
- Blocker/next action: make the pinned Strolch artifacts available through the configured Maven repository/cache, then
  retry task 004. No dependency versions or toolchains changed.
- Changes: this ledger and two verification logs only. No implementation edits, commit, push, deployment or other task
  started. Specification/backlog unchanged. Counts: DONE 3, TODO 18, IN_PROGRESS 0, BLOCKED 1. Current task 004 BLOCKED;
  next eligible TODO 005 (not started).
- Final checks: `git diff --check` — exit 0; Python ledger assertions — 22 rows, DONE 3/TODO 18/BLOCKED 1 and no active
  task, passed. `docker ps --filter name=intruvia-verify --format '{{.Names}}'` — exit 0, no test containers remain.
  `git status --short` confirms only the ledger and two new evidence logs changed.

### 2026-09-29 — task 004 local-artifact recovery and completion

- Agent: Codex. Transitions: BLOCKED -> IN_PROGRESS -> DONE. User explicitly requested resolving the Maven blocker using
  available local artifacts/source. Dependency 003 DONE; no other active task. Existing ledger edits and retry logs
  preserved.
- Cause: the requested `2.8.0-20260927.120822-2` agent/service JARs are absent, while locally installed `2.8.0-SNAPSHOT`
  JARs exist. Maven does not substitute these coordinates. The framework source also declares `2.8.0-SNAPSHOT`; no
  rebuild was needed.
- Recovery: used the existing `strolch.version` property override and offline Maven resolution. Default timestamped POM
  pin retained. README and task-runner instructions now document local inspection, explicit override and source-install
  recovery before declaring a dependency blocker.
- Exact acceptance command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` —
  exit 0, all five reactor projects SUCCESS; 7 contract tests and 4 integration tests, zero failures/errors/skips.
- Initial sandbox execution failed before Maven because Docker socket access was denied. Reran with approved elevated
  execution; disposable PostgreSQL container was removed by the script on exit. Full output/image identity: verification
  (historical output retained in Git history).
- Acceptance evidence: PersistenceIT verifies event/receipt/stream state and migration across restart, injected
  PostgreSQL commit failure with no partial state both live and after restart, and rejection of
  transient/destructive/wrong-realm configuration. DatabaseFixture isolates tests in randomly named databases and drops
  them. ApplicationIT verifies packaged HTTP and lifecycle/shutdown against PostgreSQL.
- Actual packaged Strolch JAR identities: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar` — exit 0; checksums
  (historical output retained in Git history). This verifies local snapshot behavior, not equivalence with the original
  timestamped baseline.
- Unrun: framework source rebuild/tests (installed artifacts sufficient), DB crash recovery, backup/restore and later
  ingestion/browser requirements. No application implementation changes needed; no commit, push or deployment.
  Specification/backlog requirements unchanged.
- Counts: DONE 4, TODO 18, IN_PROGRESS 0, BLOCKED 0. Next task: 005; not started.

### 2026-09-29 — task 005 started

- Agent: Codex. TODO → IN_PROGRESS. Verified 22 ledger rows, no active task, dependency 002 DONE; selected lowest
  eligible TODO 005. Initial working tree clean. Read all required guidelines (Vanilla JavaScript in CODE_STYLE.md),
  specification, backlog and ledger. Scope limited to machine authentication; no other task started.
- Counts: DONE 4, TODO 17, IN_PROGRESS 1, BLOCKED 0. Next task 006.

### 2026-09-29 — task 005 completed

- Agent: Codex. IN_PROGRESS → DONE. Implemented exactly task 005; no commit, push, deployment or subsequent task
  started. Specification/backlog unchanged.
- Changes: immutable protected TSV verifier loader, stable machine principals and ingestion privilege, name-bound JAX-RS
  authentication filter, API servlet wiring, rotation/revocation and failure tests. README documents provisioning and
  restart-based rotation. Missing file disables credentials; invalid existing file fails startup. No active token or
  verifier bundled.
- Sources: `intruvia-core/src/main/java/li/intruvia/core/auth/MachineCredentials.java`,
  `intruvia-rest/src/main/java/li/intruvia/rest/auth/`,
  `intruvia-app/src/test/java/li/intruvia/app/MachineAuthenticationTest.java`; design (retired task note; see the
  architecture guide and Git history), application hashes (historical output retained in Git history).
- Command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT clean test` —
  exit 0, 9 tests passed; output (historical output retained in Git history).
- Full acceptance/regression command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` —
  exit 0 twice, before and after import cleanup. 9 unit/HTTP tests plus 4 PostgreSQL/application integration tests; zero
  failures/errors/skips, all five reactor projects SUCCESS. First full output (historical output retained in Git
  history), final output (historical output retained in Git history). Disposable database cleanup performed by script.
- Authentication evidence: missing/invalid/malformed/duplicate credentials return 401 with challenge; valid credential
  without ingestion privilege returns 403; both rotation tokens resolve server-a despite spoofed query identity; removed
  token fails after reload. Principal has no event:read role. Unsafe file permissions, malformed rows, unknown
  privileges and duplicate verifiers fail. Error bodies do not echo credentials. Code review confirms no authentication
  logging and all fixed-size SHA-256 verifiers compared with MessageDigest.isEqual without early match exit; no
  wall-clock constant-time claim.
- Actual framework version: locally installed `2.8.0-SNAPSHOT`, also declared by
  `/home/eitch/src/git/atx-dev/strolch/pom.xml`; local agent JAR inspected. Default timestamped pin unchanged.
  `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar` — exit 0, hashes (historical output retained in Git
  history). These results do not establish timestamped-baseline equivalence. Framework rebuild unnecessary.
- Inspection failure: `rg` unavailable (exit 127); used grep/Python/find. No failed tests. `git diff --check` and new
  Java line-length inspection passed. Unrun/out of scope: real ingestion endpoint (010), viewer sessions (011), browser
  checks, TLS proxy rehearsal and production credential provisioning. No new dependencies/toolchains.
- Counts: DONE 5, TODO 17, IN_PROGRESS 0, BLOCKED 0. Next eligible task **006**, dependency 003 DONE; remains TODO.

### 2026-09-29 — task 005 reopened for Strolch PAT infrastructure

- Agent: Codex. Transition: 005 DONE → TODO, explicitly requested by the user. Documentation/planning change only; no
  implementation task started. Existing staged and unstaged implementation changes and all historical evidence
  preserved.
- Specification/backlog advanced to v1.1: Strolch owns PAT generation, verification, storage and lifecycle; dedicated
  technical users map to stable server identities; scoped certificates authorize ingestion; endpoint enforcement
  separates PATs and viewer sessions. Remove the custom verifier/TSV mechanism during revised task 005, verify actual
  framework APIs/artifacts and record any framework security gap instead of introducing custom cryptography.
- Updated task 005 replacement scope and acceptance criteria, plus downstream contracts in 010, 011, 014, 018 and 021.
  These downstream tasks were already TODO and remain so. Tasks 001–004 remain DONE; their acceptance evidence is
  unaffected. Tasks depending on 005 cannot start until its revised acceptance criteria pass.
- Artifacts: [specification](INTRUVIA_SPECIFICATION.md), [backlog](INTRUVIA_BACKLOG.md), this ledger, superseded notice
  in prior design (retired task note; see the architecture guide and Git history) and README. Prior task 005 logs/hashes
  remain historical evidence for the custom implementation only, not evidence of PAT integration.
- Checks: `python3 /tmp/intruvia-pat-docs.py` — exit 0; guarded documentation replacements succeeded.
  `git diff --check` — exit 0. Inline `python3` ledger/version assertions — exit 0: 22 task rows; DONE 4, TODO 18,
  IN_PROGRESS 0, BLOCKED 0; 005 TODO with dependency 002 DONE; specification and backlog both v1.1. Manual review
  confirmed existing implementation files were not edited by this revision.
- Unrun: Maven, runtime, PAT authentication/lifecycle, PostgreSQL and browser tests; documentation-only revision, all
  revised task 005 implementation checks remain pending. No failed checks or blocker. No commit, push or deployment.
- Next execution: select **005**, set it IN_PROGRESS, inspect Strolch PAT infrastructure and replace the superseded
  implementation according to the revised backlog; do not skip to 006 based on old completion evidence.

### 2026-09-29 — task 005 PAT integration started

- Agent: Codex. TODO → IN_PROGRESS. Verified all 22 rows: no active task; 005 is lowest eligible TODO, dependency 002
  DONE. Summary agrees with ledger.
- Read both AGENTS.md files, all referenced framework guidelines including Vanilla JavaScript in CODE_STYLE.md and
  STROLCH_SPECIFICATION.md, and all three project planning documents. `rg` unavailable (exit 127); using
  find/grep/direct reads.
- Existing staged and unstaged task 005 implementation and documentation changes preserved. Scope limited to revised
  005; no commit, push, deployment or other task.
- Counts: DONE 4, TODO 17, IN_PROGRESS 1, BLOCKED 0. Next task 006 remains TODO.

### 2026-09-29 — task 005 blocked by reproduced framework PAT revocation race

- Agent: Codex. IN_PROGRESS → BLOCKED. Exactly one task attempted; no other task started. Counts: DONE 4, TODO 17,
  IN_PROGRESS 0, BLOCKED 1. Next eligible TODO: **006**, dependency 003 DONE. Tasks 010/011 still await 005.
- Changes: isolated real-framework PAT security probe, source/binary audit, checksums, blocker report and
  documentation/status updates. Existing staged/unstaged implementation and planning changes preserved; no application
  implementation, POM, upstream source, commit, push or deployment changes in this attempt.
-
Artifacts: [probe POM](../probes/pat-security/pom.xml), [test](../probes/pat-security/src/test/java/li/intruvia/probe/PatRevocationTest.java),
blocker and API/source review (retired task note; see the architecture guide and Git history). Framework clean HEAD
`888f0880321ca9bba4274765d55cf85c4e07a96a`.
- Exact probe command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -f probes/pat-security/pom.xml -Dstrolch.version=2.8.0-SNAPSHOT clean test` —
  exit 1; 2 tests, 1 failure, 0 errors/skips. Sequential cached revocation and scoped API certificate passed; concurrent
  authentication restored a revoked token, and a subsequent fresh authentication was wrongly accepted. Output
  (historical output retained in Git history). Initial same-command run had 2 fixture errors for missing user names;
  corrected before the meaningful run, initial failure preserved (historical output retained in Git history).
- Exact resolution command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -f probes/pat-security/pom.xml -Dstrolch.version=2.8.0-SNAPSHOT dependency:tree` —
  exit 0, tree (historical output retained in Git history). Local repository and framework source inspected; installed
  artifacts suffice. Actual version is `2.8.0-SNAPSHOT`, not the historical timestamped baseline. Existing workspace POM
  already has this version; preserved.
- Binary inspection:
  `/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin/javap -c -p -classpath /home/eitch/.m2/repository/li/strolch/strolch-privilege/2.8.0-SNAPSHOT/strolch-privilege-2.8.0-SNAPSHOT.jar li.strolch.privilege.handler.DefaultPrivilegeHandler` —
  exit 0; PAT method bytecode (historical output retained in Git history). Python zipfile/hashlib comparison verified
  four relevant installed classes equal framework target classes and recorded source SHA-256 values in review
  (historical output retained in Git history).
- Historical integrity check: privilege/utils JAR checksums passed; the generated manifest was removed after production
  deployment. No relabeling or source rebuild; rebuilding unchanged source cannot fix the reproduced lifecycle defect.
  This is not an artifact-resolution blocker.
- Blocker/required action: upstream framework lifecycle fix and rebuilt artifact, then explicitly resume 005. Framework
  source `/home/eitch/src/git/atx-dev/strolch/` is outside writable roots; approval unavailable. No supported existing
  PAT configuration lock found; an HTTP-only lock cannot coordinate framework revocation. No replacement verifier or
  private lifecycle added.
- Unrun: revised real-PAT HTTP suite, identity/rotation/expiry/disabled-owner cases, full Maven/PostgreSQL regression,
  production provisioning and browser checks. Existing custom-token code was not replaced and task 005 remains
  incomplete. Specification/backlog requirements unchanged.
- Inspection failures: `rg` unavailable; one guessed CRUD source filename and one guessed test configuration path did
  not exist, then actual paths located. Required guidelines all available.
- Final checks: `git diff --check` — exit 0; Python ledger assertions — 22 rows, DONE 4/TODO 17/BLOCKED 1/IN_PROGRESS 0,
  next eligible 006; new probe Java lines below 160 characters, passed.

### 2026-09-29 — task 005 authorized retry after upstream fix

- Agent: Codex. BLOCKED → IN_PROGRESS. Only eligible blocked task 005, dependency 002 DONE; no active task. Required
  guidelines including Vanilla JavaScript and all planning documents read. Existing staged/unstaged changes preserved.
- Framework clean HEAD now `b5e5ef3fe19f538d73a94a6c39aa9fc1039b39ac` adds PAT locking and atomic last-used updates;
  installed snapshot hashes changed. Historical checksum verification failed as expected for rebuilt artifacts.
- Original probe rerun:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -f probes/pat-security/pom.xml -Dstrolch.version=2.8.0-SNAPSHOT clean test` —
  exit 1, 2 tests, 0 failures, 1 lock-timeout error. Output (historical output retained in Git history). Its scheduling
  assumes revocation completes before releasing authentication; adapting it for serialization before integration.
- Counts: DONE 4, TODO 17, IN_PROGRESS 1, BLOCKED 0. Next task 006 remains TODO.

### 2026-10-01 — task 005 resumed

- Agent: Codex. IN_PROGRESS → IN_PROGRESS. Verified all 22 ledger rows: 005 is the only active task, dependency 002
  DONE; resume without starting 006. Counts remain DONE 4, TODO 17, IN_PROGRESS 1, BLOCKED 0.
- Read project/framework AGENTS.md, all seven referenced guidelines including Vanilla JavaScript in CODE_STYLE.md,
  specification, backlog and ledger. Existing staged/unstaged implementation and evidence preserved. `rg` unavailable;
  used direct reads/find/grep.
- Reviewing the existing partial PAT implementation against current local framework and rerunning acceptance checks. No
  commit, push or deployment authorized or performed.

### 2026-10-01 — task 005 PAT integration completed

- Agent: Codex. IN_PROGRESS → DONE. Resumed exactly the single active task; dependency 002 DONE. Counts: DONE 5, TODO
  17, IN_PROGRESS 0, BLOCKED 0. Next eligible task **006**, dependency 003 DONE; not started.
- Completed existing partial replacement: Strolch PAT verification/certificate wiring, protected non-secret
  technical-user mapping, narrow ingestion authorization and real-PAT HTTP tests. Fixed two existing test fixture
  defects and added wrong-secret rejection after caching. Updated README and architecture/provisioning instructions;
  historical blocker report marked resolved without erasing its evidence. Existing unrelated/staged changes preserved;
  no commit, push, deployment, new dependency/toolchain or upstream modification.
- Sources: `intruvia-core/src/main/java/li/intruvia/core/auth/MachineIdentities.java`,
  `intruvia-rest/src/main/java/li/intruvia/rest/auth/`,
  `intruvia-rest/src/main/java/li/intruvia/rest/IntruviaRestApplication.java`, application wiring and
  `intruvia-app/src/test/java/li/intruvia/app/MachineAuthenticationTest.java`; design (retired task note; see the
  architecture guide and Git history). Custom `MachineCredentials.java` remains deleted; no production custom verifier
  references remain.
- Framework inspection: clean source HEAD `4d2a4b8d8db4fbd2c254910431e8284edc15c7d8`; installed version
  `2.8.0-SNAPSHOT`. Read actual authentication, issuance, subsetting, revocation, persistence and upstream PAT test
  sources. Python zipfile/hashlib comparison passed for four installed handler classes against framework target classes;
  source/class identities (historical output retained in Git history). Installed dependencies suffice offline; no
  rebuild needed, no artifacts relabeled as the timestamped baseline. Existing POM version preserved.
- Exact probe command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -f probes/pat-security/pom.xml -Dstrolch.version=2.8.0-SNAPSHOT clean test` —
  exit 0, 2 tests, zero failures/errors/skips; output (historical output retained in Git history). Adapted scheduling
  accommodates upstream locking; new authentication after completed revocation fails.
- Exact full acceptance command (three attempts):
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - Attempt 1 exit 1: 7 contract tests passed; HTTP suite 2 tests/1 failure because the leak assertion searched for
      malformed input `:` in JSON punctuation. Output (historical output retained in Git history). Corrected by checking
      exact safe error fields/messages and checking realistic secret strings separately.
    - Attempt 2 exit 1: HTTP suite 2 tests/1 error; disabled-owner fixture used DefaultPrivilege for a tuple-valued
      user-state operation. Output (historical output retained in Git history). Corrected to framework
      UserAccessPrivilege.
    - Final exit 0: all five reactor projects SUCCESS; 9 unit/HTTP and 4 PostgreSQL/application integration tests, zero
      failures/errors/skips. Output and PostgreSQL image identity (historical output retained in Git history). Verifies
      persisted model restart/rollback and packaged application lifecycle as regression coverage.
- Acceptance: real issued PATs return API certificates; missing/malformed/invalid/expired/future/revoked tokens and
  disabled owners yield 401; missing scope/mapping and broad certificates yield 403; duplicate headers, session
  Bearer/cookie credentials rejected; two mapped users have distinct identities despite spoofed query; rotation retains
  identity; cached revocation/expiry rejected without reload. Framework certificate privilege set is exactly
  ingestion-only. No application secret logging; fixed HTTP errors do not echo credentials. Viewer route/WebSocket
  isolation remains explicitly in 011/014.
- Historical integrity checks: framework and application JAR checksums passed; generated manifests and hash output were
  removed after production deployment and remain in Git history.
- Final checks: `git diff --check` exit 0; Python changed-Java line-length and custom-verifier-removal assertions pass.
  Script cleanup ran for this invocation's disposable databases/containers. A separately existing container
  `intruvia-verify-3-10496` was left untouched. Initial guessed resource path was absent; actual
  `src/main/runtime/config/PrivilegeConfig.xml.example` located and read. `rg` unavailable; fallback reads used.
- Unrun/out of scope: upstream framework test suite/rebuild, production user/token provisioning, TLS proxy rehearsal,
  browser/viewer routes and actual ingestion endpoint. No constant-time cryptographic audit claimed.
  Specification/backlog requirements unchanged; all revised 005 acceptance criteria pass using local snapshot artifacts.

### 2026-10-04 — task 006 started

- Agent: Codex. TODO → IN_PROGRESS. Verified all 22 ledger rows: no active task; lowest eligible TODO 006, dependency
  003 DONE. Summary agrees.
- Read both AGENTS.md files, all referenced framework guidelines including Vanilla JavaScript in CODE_STYLE.md and
  STROLCH_SPECIFICATION.md, specification, backlog and ledger. `rg` unavailable (exit 127); using find/direct reads.
- Existing staged/deleted `intruvia-core/src/main/java/li/intruvia/core/auth/MachineCredentials.java` preserved. Scope
  is validation, canonical payload digest and envelope mapping only; no endpoint, persistence or GeoIP implementation.
- Counts: DONE 5, TODO 16, IN_PROGRESS 1, BLOCKED 0. Next task 007 remains TODO. No commit, push or deployment.

### 2026-10-04 — task 006 completed

- Agent: Codex. IN_PROGRESS → DONE. Executed exactly task 006; dependency 003 DONE. Counts: DONE 6, TODO 16, IN_PROGRESS
  0, BLOCKED 0. Next eligible task **007**, dependency 003 DONE; remains TODO.
- Changes: strict streaming JSON shape/type validation with bounded UTF-8 input and safe errors; literal-only IPv4/IPv6
  normalization (mapped IPv6 becomes IPv4); UUID/time normalization; stable versioned SHA-256 payload digest; trusted
  generic envelope mapping; separately callable configurable timestamp-age policy. Jail length now counts Unicode code
  points consistently with the schema. No persistence/ingestion endpoint or GeoIP implementation added.
- Sources: `intruvia-core/src/main/java/li/intruvia/core/ingest/`,
  `intruvia-rest/src/main/java/li/intruvia/rest/ingest/`,
  `intruvia-rest/src/test/java/li/intruvia/rest/ingest/Fail2banValidationTest.java`, small model/DTO updates. Validation
  table and design (retired task note; see the architecture guide and Git history), README usage, application hashes
  (historical output retained in Git history). Existing staged/deleted MachineCredentials.java state preserved. No
  commit, push, deployment, dependency or toolchain changes. Specification/backlog requirements unchanged.
- Initial command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-rest -am clean test` —
  exit 1; 13 tests, one failure. Output (historical output retained in Git history). Invalid-surrogate fixture was
  reserialized and UTF-8 encoded as `?`, so it no longer contained the invalid input. Corrected the test to send the raw
  JSON escape directly; production code unchanged by that correction.
- Full acceptance/regression command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` —
  exit 0; all five reactor projects SUCCESS, 15 unit/HTTP tests and 4 PostgreSQL/application integration tests, zero
  failures/errors/skips. Output and database image identity (historical output retained in Git history). Script cleaned
  up its disposable container/databases.
- Acceptance coverage: strict/duplicate/unknown fields and types, exact byte bound/one-byte overflow/endless stream
  bound, malformed UTF-8 and JSON, UUID/jail/failures boundaries, invalid surrogate, IPv4/IPv6 canonical forms and
  invalid names/zones/CIDR, timezone normalization, exact age/skew bounds and one-nanosecond violations. Parsing old
  accepted payloads/digest computation is independent of age rejection. Equivalent ordering/escaping/number/UUID/IP/time
  forms produce equal digests; each changed producer field differs; missing/null failures agree and zero differs.
  Envelope identity comes only from the separate authenticated mapping argument. No name-service API or raw-payload
  logging in validation code.
- Framework/artifact verification: actual installed and packaged version `2.8.0-SNAPSHOT`; offline Maven succeeded.
  Python XML/hashlib inspection verified framework source version and each packaged Strolch JAR equals its local
  Maven-cache JAR; review (historical output retained in Git history). No rebuild needed; no artifact relabeled or claim
  of timestamped-baseline equivalence. Application and framework JAR checksum checks succeeded; the generated manifests
  were removed after production deployment and remain in Git history.
- Minor inspection failure: checksum commands first ran before the in-flight clean build assembled JARs, failing with
  missing files/empty checksum list (exit 1). Reran successfully after build completion; final checksum files contain
  verified artifacts. `rg` unavailable; direct reads/find used.
- Final checks: `git diff --check` exit 0; Python Java length/tab review passed; ledger assertions verify 22 rows, DONE
  6/TODO 16/IN_PROGRESS 0/BLOCKED 0 and next eligible 007. Unrun/out of scope: actual ingestion HTTP status/media/rate
  wiring (010), deduplication persistence (009), GeoIP (007), runtime setting wiring (019), browser checks, framework
  rebuild/tests. No remaining task 006 blocker.

### 2026-10-04 — task 007 started

- Agent: Codex. TODO → IN_PROGRESS. Verified 22 rows, no active task; lowest eligible TODO 007, dependency 003 DONE.
  Summary agrees. Counts: DONE 6, TODO 15, IN_PROGRESS 1, BLOCKED 0. Next 008 awaits 007.
- Read both AGENTS.md files, all seven framework guideline files including Vanilla JavaScript, and
  specification/backlog/status. Required guidelines available; `rg` unavailable (exit 127), using find/grep/direct
  reads.
- Preserve existing staged/deleted MachineCredentials.java. Scope limited to lifecycle-managed local MaxMind enrichment
  and fixtures; no task 008 replacement work, commit, push or deployment.

### 2026-10-04 — task 007 completed

- Agent: Codex. IN_PROGRESS → DONE. Executed exactly task 007; dependency 003 DONE. Counts: DONE 7, TODO 15, IN_PROGRESS
  0, BLOCKED 0. Next eligible **008**, dependency 007 DONE; remains TODO. No commit, push, deployment or another task
  started.
- Changes: Strolch-managed reusable local MaxMind City reader; absolute external path configuration and degraded
  startup; documented conservative IPv4/IPv6 geographic-unicast classification; immutable result/provenance mapping;
  safe read/decode failure statuses and bounded fixed warnings; reader closure under lifecycle lock. Added original
  synthetic MMDB test encoder (generated files only under target), fixture/policy tests and application lifecycle
  assertions; README and architecture/provenance (retired task note; see the architecture guide and Git history).
  Existing staged/deleted MachineCredentials.java state preserved. Specification/backlog requirements unchanged.
- Sources: `intruvia-core/src/main/java/li/intruvia/core/geo/`, `intruvia-core/src/test/java/li/intruvia/core/geo/`,
  root/core POMs, application StrolchConfiguration.xml and ApplicationIT.java. Only specification-required dependency
  added: `com.maxmind.geoip2:geoip2:5.2.0`, with reader `com.maxmind.db:maxmind-db:4.1.0`; no new toolchain or
  MMDB/credentials bundled. Actual APIs checked against versioned MaxMind source, Java docs and `javap`; IANA policy
  references and deliberate exclusions documented.
- Dependency command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-core -am dependency:resolve` —
  exit 0; output (historical output retained in Git history). New MaxMind dependencies downloaded through configured
  Maven repository. Subsequent verification succeeded offline.
- Focused command, two attempts:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-core -am test`.
    - Initial exit 1: 12 tests, 6 fixture errors because JUnit's relative target directory produced relative DB paths.
      Corrected test root to absolute; output (historical output retained in Git history).
    - Second exit 1: 14 tests, 1 error. Wrong-type synthetic record revealed MaxMind's unchecked ClassCastException;
      added narrow boundary handling so it returns ERROR. Output (historical output retained in Git history).
- Full acceptance command, three attempts:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - First exit 1: 14 core tests, 1 error. Invalid radius record exposed unchecked MaxMind DeserializationException;
      confirmed its JAR hierarchy and added handling at load/lookup boundaries. Output (historical output retained in
      Git history).
    - Second exit 1: all 24 unit/HTTP tests passed; 4 integration tests, 1 test error. Newly added shutdown assertion
      attempted container lookup after agent destruction cleared the container. Retained the component reference before
      close; no lifecycle implementation defect observed. Output (historical output retained in Git history).
    - Final exit 0: all five reactor projects SUCCESS; 24 unit/HTTP tests (including 9 new GeoIP/policy tests) and 4
      PostgreSQL/application integration tests, zero failures/errors/skips. Acceptance output and PostgreSQL image
      identity (historical output retained in Git history). Script cleaned up its disposable databases/containers.
- Acceptance coverage: actual reader decodes synthetic IPv4/IPv6/City and GeoLite2 metadata; missing/partial records,
  complete zero coordinates, mapped IPv4, non-public records bypassed, invalid record shape/values,
  corrupt/missing/wrong-edition DB, missing configuration, safe ERROR/UNAVAILABLE results. Tests verify same reader
  survives file removal, actual close rejects further direct reader use, restart opens another reader, registered
  Strolch component starts degraded and is destroyed. Public-range boundary/adjacent tests pass. No external lookup,
  production dataset accuracy or ingestion endpoint claimed.
- Framework review: source `/home/eitch/src/git/atx-dev/strolch/` HEAD `e34b772f9d58f053a0272457708658d0dceadf76`,
  version `2.8.0-SNAPSHOT`. Local Maven repository inspected; installed artifacts suffice.
  `python3 docs/verification/geoip-enrichment-review.py > docs/verification/geoip-enrichment-review.txt` — exit 0:
  packaged/cache Strolch hashes match, all test reports pass, Java lines/tabs pass, source contains no MMDB,
  pre-existing staged/deleted file state preserved. No rebuild or relabeling; no timestamped-baseline equivalence
  claimed.
- Exact tree command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-core -am dependency:tree` —
  exit 0; tree (historical output retained in Git history).
- Integrity commands: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar intruvia-app/target/intruvia/lib/geoip2-*.jar intruvia-app/target/intruvia/lib/maxmind-db-*.jar > docs/verification/artifacts.sha256` —
  exit 0. Both corresponding `sha256sum -c` commands exited 0, all entries OK.
- Inspection issues: `rg` unavailable; guessed framework Configuration.java path absent, actual ComponentConfiguration
  source read. An inspection accidentally printed Maven settings credentials into the tool transcript; no values copied
  into repository files. Owner informed that those credentials should be rotated. No credential changes made.
- Final checks: `git diff --check` exit 0; Python ledger assertions verify 22 rows, DONE 7/TODO 15/IN_PROGRESS 0/BLOCKED
  0 and next eligible 008. Unrun/out of scope: production licensed-dataset accuracy, framework rebuild/tests, live DB
  replacement and concurrent replacement (008), ingestion endpoint/service (009/010), geoipupdate deployment,
  diagnostics/staleness and browser checks. No remaining task 007 blocker.

### 2026-10-05 — task 008 started

- Agent: Codex. TODO → IN_PROGRESS. Verified all 22 rows: no active task; lowest eligible TODO 008, dependency 007 DONE.
  Counts: DONE 7, TODO 14, IN_PROGRESS 1, BLOCKED 0. Next eligible 009; not started.
- Read project/framework guidelines including Vanilla JavaScript and planning documents. Required guidelines available.
  Preserve pre-existing staged/deleted MachineCredentials.java. No commit, push or deployment.

### 2026-10-05 — task 008 completed

- Agent: Codex. IN_PROGRESS → DONE. Executed exactly task 008; dependency 007 DONE. Counts: DONE 8, TODO 14, IN_PROGRESS
  0, BLOCKED 0. Next eligible **009**, dependencies 004/006/007 DONE; not started.
- Changes: serialized staged-file claim, complete City record validation while lookups continue, atomic live-file switch
  and reader swap under the lookup lock, old-reader closure, lifecycle-owned polling and cancellation guard, immutable
  build/load/age/stale/update-failure diagnostics. Added six replacement/failure/concurrency/configuration tests using
  the original synthetic fixture generator. README, external credential-placeholder configuration
  and [operator/design instructions](architecture/geoip-database-updates.md) updated; ignored staging/candidate
  artifacts. No specification/backlog contract changes, dependencies, toolchains, commit, push or deployment.
- Sources: `intruvia-core/src/main/java/li/intruvia/core/geo/GeoIpComponent.java`,
  `intruvia-core/src/test/java/li/intruvia/core/geo/GeoIpComponentTest.java`, and test-isolation correction in
  `intruvia-app/src/test/java/li/intruvia/app/DatabaseFixture.java`. Existing staged/deleted MachineCredentials.java and
  the runtime template's configured GeoIP path preserved.
- Focused command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-core -am test`.
    - First exit 1 at compilation: MaxMind networks() declares checked InvalidNetworkException; added explicit handling.
      Output (historical output retained in Git history). No tests ran in this attempt.
    - Retry exit 0: 18 core tests, zero failures/errors/skips. Output (historical output retained in Git history). Two
      additional failure/locking tests were added before full verification.
- Full command, three runs:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - First exit 1: 30 unit/HTTP tests passed; 4 integration tests, one failure. ApplicationIT expected UNAVAILABLE but
      inherited the runtime template's real local database and got FOUND. Fixed the isolated test fixture to use its own
      missing database path, preventing tests from reading/updating operator data. Failure output (historical output
      retained in Git history).
    - Second exit 0: all five reactor projects SUCCESS; 30 unit/HTTP + 4 integration tests, zero failures/errors/skips.
      Output (historical output retained in Git history).
    - Final exit 0 after adding the interrupted-poller guard/test: all five reactor projects SUCCESS; same 34 tests,
      zero failures/errors/skips. Final acceptance and PostgreSQL image identity (historical output retained in Git
      history). Each invocation's disposable container/databases cleaned up by the script.
- Acceptance coverage: 20,000 parallel lookups across ten replacements return coherent old/new results; deterministic
  held read lock delays swap and old-reader closure. Invalid headers/edition/tree/records/geography retain the working
  reader and live bytes; failed destination rename and symlinks are rejected; successful swap survives restart; missing
  database restarts degraded and recovers by staging. Polling, actual reader close, stop/destroy, interrupted-call
  non-consumption, exact 14-day stale boundary and invalid interval settings pass. Diagnostics preserve successful
  load/build metadata on rejection. No actual database or license key added.
- Framework/API inspection: local source HEAD `e34b772f9d58f053a0272457708658d0dceadf76`, actual version
  `2.8.0-SNAPSHOT`; local Maven repository inspected. Installed artifacts suffice offline; no rebuild/relabeling or
  timestamped-baseline equivalence claimed. Inspected MaxMind 5.2.0/reader 4.1.0 installed APIs with `javap` and
  Networks.java source; checked official external update instructions (linked in design).
- Review command:
  `python3 docs/verification/geoip-enrichment-review.py > docs/verification/geoip-replacement-review.txt` initially
  exited 1 because its indentation assertion rejected a pre-existing Javadoc leading space; partial output retained as
  initial review (historical output retained in Git history). Adapted task-specific review permits Javadoc lines.
  `python3 docs/verification/geoip-replacement-review.py > docs/verification/geoip-replacement-review.txt` — exit 0
  after final build: framework/cache/package hashes match, all test reports pass, Java length/tab review passes, no
  source MMDB, pre-existing user change preserved.
- Integrity commands: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar intruvia-app/target/intruvia/lib/geoip2-*.jar intruvia-app/target/intruvia/lib/maxmind-db-*.jar > docs/verification/artifacts.sha256`;
  both corresponding `sha256sum -c` commands exit 0, all entries OK after final build.
- Inspection issues: `rg` unavailable (127), used find/direct reads; guessed GeoIp.java/GeoIpTest.java paths absent,
  actual component/test filenames located and read. Required guidelines were available.
- Unrun/out of scope: production geoipupdate download/deployment, licensed-dataset accuracy or size/performance
  measurements, unsupported atomic-filesystem simulation, power-loss durability, framework rebuild/tests, protected HTTP
  diagnostics (019) and browser checks. Shutdown may wait for current validation; transient heap needs roughly three
  database sizes. These operational limits are documented; no remaining task 008 blocker.
- Final checks: `git diff --check` exit 0; Python ledger assertions verify 22 rows, DONE 8/TODO 14/IN_PROGRESS 0/BLOCKED
  0, next eligible 009. No other task started.

### 2026-10-05 — task 009 started

- Agent: Codex. TODO → IN_PROGRESS. Verified 22 ledger rows, no active task, lowest eligible TODO 009; dependencies
  004/006/007 DONE. Counts: DONE 8, TODO 13, IN_PROGRESS 1, BLOCKED 0. Next 010 awaits 009.
- Read both AGENTS.md files, all referenced framework guidelines including Vanilla JavaScript and Strolch specification,
  project specification/backlog/status and README. Preserve pre-existing staged/deleted MachineCredentials.java. No
  other task, commit, push or deployment.

### 2026-10-05 — task 009 completed

- Agent: Codex. IN_PROGRESS → DONE. Executed exactly task 009; dependencies 004/006/007 DONE. Counts: DONE 9, TODO 13,
  IN_PROGRESS 0, BLOCKED 0. Next eligible **010**, dependencies 005/009 DONE; remains TODO. No other task, commit, push
  or deployment.
- Changes: `IngestService`, `IngestCommand`, producer-only argument and typed result; certificate-derived protected
  identity, framework `event:ingest` authorization, stream-locator locking before receipt/state reads, unlocked GeoIP,
  locked receipt/age recheck, atomic event/receipt/state writes, checked sequence allocation, 30-day receipt expiry and
  safe failure outcomes. Registered framework ServiceHandler. Added six real-PostgreSQL integration tests and
  receipt-failure fixture; README and design (retired task note; see the architecture guide and Git history). No
  dependencies/toolchains or specification/backlog requirements changed. Pre-existing staged/deleted
  MachineCredentials.java and operator GeoIP path preserved.
- Focused command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-core -am test` —
  exit 0; 20 existing core tests, zero failures/errors/skips. Output (historical output retained in Git history). New
  task acceptance is in the database tests below, not this compilation/regression check alone.
- Full command (four attempts):
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - Initial exit 1 at application test compilation: PAT fixture omitted the roles argument of
      `createPersonalAccessToken`; 28 core/REST tests passed, no app tests ran. Output (historical output retained in
      Git history).
    - Second exit 1: 30 unit/HTTP tests passed; 9 integration tests, 5 errors because the test fixture passed its scope
      in the roles slot. Verified the actual framework signature and corrected argument order. Output (historical output
      retained in Git history).
    - Third exit 1: 30 unit/HTTP tests passed; 9 integration tests, 1 failure. Rollback returned a failed result, but
      the framework attached the database exception because `StrolchTransactionException` is not a `StrolchException`.
      Added explicit transaction/persistence exception handling; no accepted result is exposed. Output (historical
      output retained in Git history).
    - Final exit 0: all five reactor projects SUCCESS; 30 unit/HTTP tests and 10 PostgreSQL/application integration
      tests, zero failures/errors/skips. Added interrupted-admission and final age-recheck coverage before this run.
      Final acceptance and PostgreSQL image identity (historical output retained in Git history). Script removed each
      invocation's disposable container/databases.
- Acceptance evidence: 24 concurrent identical submissions produce one event/receipt and 23 duplicates with the same
  ID/sequence; 12 concurrent changed retries conflict without writes; 12 distinct concurrent submissions allocate
  contiguous sequences 2–13. Injected database receipt constraint failure rolls back all three models, verified
  immediately and after restart; retry then gets sequence 1. Simulated pruning removes the event and advances minAfter;
  retained receipt survives restart, returns original ID/sequence at day 8, and bypasses enrichment/age rejection. New
  old events fail; changed old retries conflict. A paused enrichment lets another request commit, then resolves that
  receipt on final recheck. Real ingestion-only PATs authenticate/authorize and produce distinct mapped instances;
  read-only scope and missing mapping fail. Explicit realm override, pre-interrupted admission and age advancing during
  enrichment produce no writes. GeoIP ERROR/UNAVAILABLE statuses still permit ingestion. No publication or HTTP
  ingestion behavior claimed.
- Framework inspection: actual local source/cache/package version `2.8.0-SNAPSHOT`, source HEAD
  `e34b772f9d58f053a0272457708658d0dceadf76`. Read `DefaultServiceHandler`, `AbstractService`, `Command`,
  `AbstractTransaction`, `PostgreSqlStrolchTransaction`, PAT signature and element-lock sources. The framework lock API
  returns with the interrupt flag set on interrupted acquisition; service guards before/after locking prevent writes in
  that case. Pre-interrupted admission tested; interruption during lock wait was not separately injected. Installed
  artifacts resolved offline; no rebuild/relabeling or timestamped-baseline equivalence claimed.
- Review command:
  `python3 docs/verification/atomic-ingestion-review.py > docs/verification/atomic-ingestion-review.txt` — exit 0: all
  packaged Strolch hashes equal local Maven cache, all test-report counts pass, Java length/tab review passes, no source
  MMDB, unrelated staged/deleted file preserved.
- Integrity commands: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar > docs/verification/artifacts.sha256`;
  both corresponding `sha256sum -c` commands exit 0, all entries OK. Framework hashes (historical output retained in Git
  history).
- Inspection failures: `rg` unavailable (127), used find/grep/Python. Guessed framework service/transaction and REST
  authentication-test paths absent; located actual agent-module sources and app-module test. Required guidelines
  available. Earlier failure logs retained; no failed result claimed as acceptance.
- Unrun/out of scope: framework rebuild/tests, live HTTP ingestion/rate limits (010), automatic receipt
  expiry/capacity/pruning (013), WebSocket publication (014), browser checks, deployment and power-loss tests. Present
  receipts deduplicate until task 013 removes expired receipts under the same lock. Duplicate core results intentionally
  omit geography because a receipt survives event pruning; task 010 must map the specified duplicate ID/sequence
  contract. No remaining task 009 blocker.
- Final checks: `git diff --check` exit 0; ledger assertions verify 22 rows, DONE 9/TODO 13/IN_PROGRESS 0/BLOCKED 0 and
  next eligible 010. No other task started.

### 2026-10-06 — task 010 started

- Agent: Codex. TODO → IN_PROGRESS. Verified all 22 rows: no active task; lowest eligible TODO 010, dependencies 005/009
  DONE. Counts: DONE 9, TODO 12, IN_PROGRESS 1, BLOCKED 0. Next 011; not started.
- Read project/framework guidelines, including Vanilla JavaScript and Strolch specification, all project planning
  documents and README. Required guidelines available. Preserve pre-existing staged/deleted MachineCredentials.java. No
  commit, push or deployment. `rg` unavailable (127); using find/grep/Python.

### 2026-10-06 — task 010 completed

- Agent: Codex. IN_PROGRESS → DONE. Executed exactly task 010; dependencies 005/009 DONE. Counts: DONE 10, TODO 12,
  IN_PROGRESS 0, BLOCKED 0. Next eligible **011**, dependencies 002/005 DONE; remains TODO. No other task, commit, push
  or deployment.
- Changes: production `POST /api/v1/fail2ban/events`, original PAT certificate passed to Strolch
  ServiceHandler/IngestService, bounded UTF-8 parsing and explicit media checks, global pre-authentication and bounded
  per-instance token buckets, Retry-After, Jetty connection/idle limits, external validated settings, fixed JSON errors
  and no-store responses. Duplicate response omits geography, matching retained-receipt semantics. Added 4
  real-PostgreSQL HTTP tests and 3 admission/error tests. Updated README, HTTP design (retired task note; see the
  architecture guide and Git history), v1 response schema and packaged configuration example. No dependency/toolchain or
  specification/backlog requirement changes. Existing staged/deleted MachineCredentials.java and operator GeoIP path
  preserved.
- Sources: `intruvia-rest/src/main/java/li/intruvia/rest/ingest/`, `IntruviaRestApplication.java`,
  `MachineAuthenticationFilter.java`, application bootstrap/config example and `IngestionHttpIT.java`. Reused the task
  009 producer fixture via package-private `IngestionIT.database()`; its implementation is unchanged.
- Focused command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-rest -am test` —
  exit 1. All 20 core tests passed, REST compilation failed because PrivilegeContext was initially imported from handler
  instead of model. Located actual framework source and fixed import; no REST acceptance claimed for this run. Failure
  output (historical output retained in Git history).
- Full command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH INTRUVIA_TEST_POSTGRES_IMAGE=postgres:18-trixie scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - First run exit 0: all five reactor projects SUCCESS; 32 unit/HTTP tests + 14 PostgreSQL/application integration
      tests, zero failures/errors/skips. Output (historical output retained in Git history).
    - Final run after adding safe exception-mapper coverage and packaging the configuration example: exit 0; all five
      reactor projects SUCCESS; 33 unit/HTTP tests + 14 PostgreSQL/application integration tests (47 total), zero
      failures/errors/skips. Final output and PostgreSQL image identity (historical output retained in Git history).
      Disposable container/databases cleaned up by script.
- HTTP acceptance demonstrates all 201/200/400/401/403/409/413/415/429/503 contracts. Tests cover exactly 16 KiB,
  fixed/chunked overflow, malformed/unknown fields, media/charset, old/future input, authentication before malformed
  oversized input, scope/mapping denial, query spoofing, certificate-derived persisted identities for two producers, and
  revocation after successful authentication. Errors have fixed safe fields, UUID requestId and no reflected
  credentials/payload/database details. New/duplicate response fields and decimal-string sequences asserted.
- Durability/concurrency: 16 concurrent HTTP submissions yield one 201, fifteen 200s and one event/receipt; restart
  resolves original ID/sequence. A PostgreSQL constraint failure returns 503, leaves event/receipt counts and sequence
  unchanged, then the same request succeeds after constraint removal. Existing service regression retains old accepted
  retry, pruned receipt, out-of-lock enrichment, rollback/restart and privilege checks.
- Admission: deterministic concurrent burst/refill tests pass; HTTP tests prove Retry-After on global and per-instance
  rejection, refill, PAT rotation sharing the same bucket, and separate instance buckets. Unknown/invalid external
  settings fail. Mapper tests prove unexpected internal diagnostic values are not exposed. Existing PAT lifecycle HTTP
  regression passes. Jersey emits an instance-resource provider-candidate warning; the production route is registered
  and exercised successfully by all HTTP tests.
- Framework inspection: actual local source/cache/package version `2.8.0-SNAPSHOT`, source HEAD
  `e34b772f9d58f053a0272457708658d0dceadf76`. Inspected local repository and DefaultServiceHandler authorization/result
  handling, PrivilegeContext/PAT lifecycle source, and pinned Jetty 12.0.16 ConnectionLimit API via javap. Cached
  dependencies suffice offline; no rebuild/relabeling or timestamped-baseline equivalence claimed.
- Review command: `python3 docs/verification/ingestion-http-review.py > docs/verification/ingestion-http-review.txt` —
  exit 0: all packaged Strolch hashes match Maven cache, test reports pass, Java tab/line-length review passes, no
  source MMDB, configuration example matches distribution, unrelated staged/deleted file preserved.
- Integrity commands: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar > docs/verification/artifacts.sha256`;
  both corresponding `sha256sum -c` commands exit 0, all entries OK.
- Inspection failures: `rg` unavailable (127); guessed TimestampPolicy.java and framework service/exception paths
  absent, actual EventAgePolicy and framework sources located. Required guidelines available. No failed/unrun result
  represented as success.
- Unrun/out of scope: connection-saturation load test, proxy/TLS deployment, capacity benchmark, browser tests,
  framework rebuild/tests, receipt capacity/retention (013), viewer sessions (011), WebSocket delivery (014).
  Transport-level HTTP framing errors originate in Jetty before JAX-RS and do not use the application envelope. Rate
  buckets reset on restart; operational limits documented. No remaining task 010 blocker.
- Final checks: `git diff --check` exit 0; Python ledger assertions verify 22 rows, DONE 10/TODO 12/IN_PROGRESS
  0/BLOCKED 0, next eligible 011. No other task started.

### 2026-10-06 (UTC) — task 011 started

- Agent: Codex. Transition: TODO → IN_PROGRESS. Ledger verified: no prior IN_PROGRESS tasks; 011 is the lowest eligible
  TODO, dependencies 002/005 DONE.
- Read project/framework guidelines, including Vanilla JavaScript, specification, numbered backlog and status ledger.
  Required guidelines available. `rg` unavailable (exit 127); using find/grep.
- Preserve pre-existing `AD intruvia-core/src/main/java/li/intruvia/core/auth/MachineCredentials.java` index/worktree
  state. No commit, push or deployment. Scope limited to viewer sessions.

### 2026-10-06 (UTC) — task 011 completed

- Agent: Codex. IN_PROGRESS → DONE. Exactly task 011 executed; dependencies 002/005 DONE. Counts: DONE 11, TODO 11,
  IN_PROGRESS 0, BLOCKED 0. Next eligible **012**, dependencies 004/009/011 DONE; not started. Specification/backlog
  requirements unchanged. No commit, push, deployment, new dependency/toolchain or upstream edits.
- Changes: registered Strolch SessionHandler; bounded password login, cookie session GET and CSRF-protected logout at
  `/api/v1/session`; explicit external public Origin; secure/strict/path-restricted cookies; shared REST/future socket
  validator and read filter with Strolch policy-aware `event:read` checks; PAT/Bearer separation; synchronous absolute
  expiry and framework invalidation. Added Viewer role and narrow agent session-restoration privilege, packaged config
  example, README and design/provisioning (retired task note; see the architecture guide and Git history).
- Sources: `intruvia-rest/src/main/java/li/intruvia/rest/session/`, REST/application registration, external runtime
  config, `intruvia-app/src/test/java/li/intruvia/app/ViewerSessionIT.java`,
  `intruvia-rest/src/test/java/li/intruvia/rest/session/ViewerConfigurationTest.java`. Existing staged/deleted
  MachineCredentials.java and configured operator GeoIP path preserved. No frontend edits or browser credential storage
  introduced.
- Initial command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-rest -am test` —
  exit 0; 31 core/REST tests, zero failures/errors/skips. Output (historical output retained in Git history).
- Full command (three runs):
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - First exit 0: 33 unit/HTTP + 17 integration tests (50 total); output (historical output retained in Git history).
    - Second exit 0 after config and duplicate-header/unauthorized-session coverage: 34 unit/HTTP + 17 integration tests
      (51 total); output (historical output retained in Git history).
    - Final exit 0 after policy-aware read authorization and explicit-deny regression: all five reactor projects
      SUCCESS; 51 tests, zero failures/errors/skips. Acceptance output and PostgreSQL image identity (historical output
      retained in Git history). Each script cleaned up its disposable PostgreSQL container/databases. No failed
      test/build result in this attempt.
- Acceptance: real production HTTP wiring validates Secure/HttpOnly/SameSite=Strict/Path cookies, explicit loopback
  development mode, exact/missing/duplicate Origin and custom CSRF header rules, denied CORS preflight,
  malformed/oversized/media input, safe errors, incorrect/disabled/unauthorized login and explicit policy denial. Real
  read-scoped PATs, API certificates, Bearer credentials (even with a valid cookie), duplicate/tampered/session-ID-only
  cookies fail. Viewer cookies cannot ingest. Valid read sessions work; login rotates; logout and clock-controlled exact
  30-minute expiry reject subsequent HTTP and shared-validator calls and invalidate the underlying framework
  certificate. No actual event read route implemented (012).
- Review finding resolved before completion: framework `assertHasPrivilege` only checks privilege existence; use
  `hasPrivilege(event:read, event:read)` to honor the policy as well. Framework idle expiry is periodic, so the shared
  validator enforces the documented absolute lifetime synchronously. Jersey logs resource-instance provider-candidate
  warnings, but production session/ingestion routes are registered and pass HTTP tests.
- Framework: inspected local Maven repository and referenced source, actual `2.8.0-SNAPSHOT`, HEAD
  `e34b772f9d58f053a0272457708658d0dceadf76`. Installed session handler, privilege handler, certificate and context
  classes match framework target classes; source hashes recorded. Offline cache suffices; no artifact resolution
  blocker, rebuild or relabeling. These checks do not establish timestamped-baseline equivalence.
- Review command: `python3 docs/verification/viewer-sessions-review.py > docs/verification/viewer-sessions-review.txt` —
  exit 0; package/cache hashes, source/target/JAR identity comparison, Java tabs/line lengths, all test counts, packaged
  viewer config/roles/component, unchanged frontend and pre-existing staged/deleted file checks pass.
- Integrity commands: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar > docs/verification/artifacts.sha256`;
  both `sha256sum -c` commands exit 0, all entries OK.
- Inspection issues: `rg` unavailable (127); guessed MachineAuthenticator.java absent, actual
  MachineAuthenticationFilter located/read. Required guidelines available. No permission/dependency/decision blocker
  remains.
- Unrun/out of scope: browser visual/TLS-cookie behavior (no UI changed), actual TLS proxy deployment, production
  provisioning, idle scheduler timing, session persistence/restart, actual WebSocket upgrades/closure (014), history
  (012), frontend login (015), framework rebuild/tests and load tests. HTTP cookie flag tests use loopback transport,
  not a TLS browser. No unrun check claimed successful.
- Final checks: `git diff --check` exit 0; Python ledger assertions verify 22 rows, DONE 11/TODO 11/IN_PROGRESS
  0/BLOCKED 0 and next eligible 012. No other task started.

### 2026-10-06 — task 012 started

- Agent: Codex. TODO → IN_PROGRESS. Verified 22 ledger rows, no active task, lowest eligible TODO 012; dependencies
  004/009/011 DONE. Counts: DONE 11, TODO 10, IN_PROGRESS 1, BLOCKED 0. Next 013 awaits 012.
- Read project/framework guidelines (including Vanilla JavaScript and Strolch specification), specification,
  backlog/status and README. Required guidelines available. `rg` unavailable (127); using find/grep/Python. Preserve
  pre-existing staged/deleted MachineCredentials.java. No commit, push, deployment or other task.

### 2026-10-07 — task 012 resumed

- Agent: Codex. IN_PROGRESS → IN_PROGRESS. Verified all 22 ledger rows: only 012 active, dependencies 004/009/011 DONE;
  summary agrees. Counts remain DONE 11/TODO 10/IN_PROGRESS 1/BLOCKED 0. Next 013 awaits 012.
- Read both AGENTS.md files, referenced framework guidelines including Vanilla JavaScript in CODE_STYLE.md and Strolch
  specification, project specification/backlog/status and README. Required guidelines available. `rg` unavailable (127);
  using find/grep/Python.
- Preserve pre-existing staged/deleted MachineCredentials.java. Scope: bounded authenticated snapshot/history reads and
  acceptance checks only. No commit, push, deployment or other task.

### 2026-10-07 (UTC) — task 012 completed

- Agent: Codex. IN_PROGRESS → DONE. Resumed the sole active task with dependencies 004/009/011 DONE. Exactly task 012
  executed. Counts: DONE 12/TODO 10/IN_PROGRESS 0/BLOCKED 0. Current task none; next eligible **013**, dependencies
  009/012 DONE; not started. No specification/backlog requirement changes, dependency/toolchain additions, commit, push
  or deployment.
- Changes: viewer-only GET snapshot/history endpoints, canonical event items, consistent head/minAfter under the shared
  stream lock, bounded priority-queue search, fixed-through ascending pagination with lookahead, strict signed-64-bit
  decimal query validation, 400/410 safe errors, browser-safe string cursors and no-store responses. Extracted
  ingestion's existing lock/interruption protocol for shared reads; no ingestion semantics changed. Added five
  PostgreSQL/Jetty acceptance tests, updated the assembled-process route assertion and reused the existing viewer
  fixture. Updated README, v1 response schemas and technical contract (retired task note; see the architecture guide and
  Git history). Preserved unrelated staged/deleted MachineCredentials.java.
- Sources/artifacts: `intruvia-core/src/main/java/li/intruvia/core/read/`,
  `intruvia-core/src/main/java/li/intruvia/core/persistence/EventStreamLock.java`,
  `intruvia-rest/src/main/java/li/intruvia/rest/read/EventsResource.java`, REST registration and
  `intruvia-app/src/test/java/li/intruvia/app/EventReadIT.java`. Assembled artifact:
  `intruvia-app/target/intruvia/intruvia-app-0.0.1.jar` plus `lib/` and `runtime/`; application checksums (historical
  output retained in Git history).
- Initial focused command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-rest -am test` —
  exit 1 at core compilation; no tests ran. Corrected the framework search result accessor from stream() to the actual
  asStream() API. Output (historical output retained in Git history). Final implementation uses SearchResult.forEach
  with bounded candidates.
- Full command for all five attempts:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - Attempt 1 exit 1 at application test compilation, 32 core/REST tests passed; no application tests ran. Corrected
      the fixture call from guessed envelope() to existing Fail2banEvent.toEvent(). Output (historical output retained
      in Git history).
    - Attempt 2 exit 1: 34 unit/HTTP tests passed, 21 integration tests with one failure; all four initial EventReadIT
      tests passed. ApplicationIT expected absent `/api/v1/events` (404), now correctly 503 when viewer configuration is
      absent. Updated this obsolete assertion and covered both read routes. Output (historical output retained in Git
      history).
    - Attempt 3 exit 1 at application test compilation, 32 core/REST tests passed. New exact-expiry fixture accessed
      login time on PrivilegeContext instead of its certificate; corrected to getCertificate().getLoginTime(). Output
      (historical output retained in Git history).
    - Attempt 4 exit 0: all five reactor projects SUCCESS; 34 unit/HTTP + 22 PostgreSQL/application integration tests,
      zero failures/errors/skips. Output (historical output retained in Git history).
    - Final exit 0 after strengthening the ingestion/snapshot race using a per-commit barrier and complete event-field
      assertions: all five reactor projects SUCCESS; same 56 tests, zero failures/errors/skips. Final acceptance, exact
      database image identity and PostgreSQL version (historical output retained in Git history). Each script cleaned up
      its disposable container/databases; final `docker ps --filter name=intruvia-verify --format '{{.Names}}'` returned
      no containers.
- Acceptance: empty/pruned snapshots retain captured head/minimum; newest 1000 of 1005 events, limit 1/default/max and
  truncation checked. Fixed-through 500-item HTTP traversal returns all 1005 sequences once despite five later commits;
  final/empty/new-window and exact minAfter behavior checked. All
  malformed/missing/overflow/ahead/window/limit/duplicate/unknown query cases return 400; below-minAfter returns 410
  resync_required, including a later page after simulated prefix removal. IPv6/null geography and canonical envelope
  fields serialize intact. Values above 2^53 survive HTTP/restart; Long.MAX_VALUE preserves exact string event/cursor
  values.
- Concurrency/security: 80 actual IngestService commits; the last 40 each race an 11-event snapshot via a barrier and
  match the captured head. Seven-event pagination remains fixed at through=40 while later ingestion proceeds. A held
  prefix-removal fixture prevents queued reads from finishing until commit; afterward snapshot state/items agree and
  expired history returns EXPIRED rather than silently skipping. Automatic pruning is not implemented here. Viewer
  cookie/read policy, missing/denied/explicitly denied privilege, real read-scoped PAT/API-cookie and Bearer rejection,
  supplied foreign Origin, logout, exact 30-minute expiry, invalid realm and interrupted-read failure checks pass.
  Packaged-process routes, page/health and shutdown pass.
- Framework recovery/identity: inspected `/home/eitch/.m2/repository/li/strolch/strolch-agent/2.8.0-SNAPSHOT/` and
  referenced framework source `/home/eitch/src/git/atx-dev/strolch/` (clean HEAD
  `e34b772f9d58f053a0272457708658d0dceadf76`, actual version `2.8.0-SNAPSHOT`). Cached dependencies suffice offline; no
  rebuild needed, no artifact relabeling and no timestamped-baseline equivalence claimed. Read actual
  ResourceSearch/StrolchSearch/SearchResult, service authorization and transaction lock APIs. Installed framework
  classes equal framework target classes; source hashes and packaged/cache JAR hashes recorded in review (historical
  output retained in Git history).
- Review command: `python3 docs/verification/event-reads-review.py > docs/verification/event-reads-review.txt 2>&1` —
  exit 0; source/target/installed identity, packaged/cache hashes, exact test counts, Java tabs/line lengths,
  response-schema references/bounds, packaged read service/search/resource/configuration and unchanged
  frontend/pre-existing user change checks pass. This is not a general JSON Schema validation run. No browser UI changed
  or browser tests run.
- Integrity commands: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar > docs/verification/artifacts.sha256`;
  `sha256sum -c docs/verification/strolch.sha256 > docs/verification/integrity.txt`;
  `sha256sum -c docs/verification/artifacts.sha256 >> docs/verification/integrity.txt` — all exit 0, every entry OK.
- Inspection failures: `rg` unavailable (127); guessed framework ResourceSearch/AbstractService module paths absent,
  actual agent-module paths located/read. Required guidelines available; no decision, permission or dependency blocker
  remains. Earlier failure logs preserved. Jersey instance-resource provider-candidate warnings remain; production
  routes are exercised successfully.
- Unrun/out of scope: browser rendering/TLS proxy, automatic retention/capacity cleanup (013), WebSocket stream (014),
  frontend (015), capacity/load benchmarks (020), deployment, framework rebuild/tests, database outage readiness and
  power-loss tests. Read scans hold the shared stream lock and use O(N log limit) work with bounded candidate storage;
  no throughput claim. No unrun check claimed successful.
- Final verification: `git diff --check` exit 0;
  `python3 docs/verification/event-reads-ledger-check.py > docs/verification/event-reads-ledger-check.txt` exit 0
  verifies 22 rows, DONE 12/TODO 10/IN_PROGRESS 0/BLOCKED 0, selected task DONE with dependencies DONE, summary/date
  consistency and next eligible task 013. No other task started.

### 2026-10-07 — task 013 started

- Codex: TODO → IN_PROGRESS. Verified the 22 ledger rows, no active task, lowest eligible TODO 013 with dependencies
  009/012 DONE; summary agrees. Counts DONE 12/TODO 9/IN_PROGRESS 1/BLOCKED 0. Next 014 awaits 013.
- Read both AGENTS.md files, all referenced framework guidelines including Vanilla JavaScript and Strolch specification,
  project specification/backlog/status and README. All required guidelines available. Preserve pre-existing AD
  MachineCredentials.java. No commit, push, deployment or another task. `rg` absent (127); using find/grep/Python.

### 2026-10-07 — task 013 completed

- Codex: IN_PROGRESS → DONE. Exactly task 013 executed, dependencies 009/012 DONE. Counts DONE 13/TODO 9/IN_PROGRESS
  0/BLOCKED 0. Current none; next eligible **014**, dependencies 010/011/012/013 DONE, not started. No
  specification/backlog changes, new dependency/toolchain, commit, push, deployment or upstream edits.
- Changes: Strolch-owned scheduled retention component/service/search/command; admission-time event prefix age/count
  pruning with atomic minAfter; independent receipt expiry, at least 30-day receipt lifetime, expired-key handling,
  retained duplicate/conflict resolution and receipt-capacity 429 with Retry-After. Cleanup and new event
  commit/rollback share the existing stream lock/transaction. Added strict externally configured bounds, agent-only
  maintenance permission, README and [technical contract](architecture/event-retention.md).
- Sources: `intruvia-core/src/main/java/li/intruvia/core/retention/`, ingestion service/command/result, REST
  Fail2banResource, packaged runtime configuration/roles,
  `intruvia-core/src/test/java/li/intruvia/core/retention/RetentionPolicyTest.java` and
  `intruvia-app/src/test/java/li/intruvia/app/RetentionIT.java`. Assembled application
  `intruvia-app/target/intruvia/intruvia-app-0.0.1.jar`, lib and runtime; checksums (historical output retained in Git
  history). Pre-existing staged/deleted MachineCredentials.java and operator GeoIP path preserved; no frontend edits.
- Initial focused command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-rest -am test` —
  exit 1, core compilation failed before tests: framework runAsAgent declares checked Exception. Added scheduler
  boundary handling with fixed safe warning and recurring retry. Output (historical output retained in Git history).
- Full command for all five attempts:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.4-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.4-tem/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`.
    - Attempt 1 exit 1, 32 core/REST tests passed, application test compilation failed: new test used response() instead
      of EventReadResult.body(). Corrected actual API. Output (historical output retained in Git history).
    - Attempt 2 exit 1 at core test compilation, no tests ran: new fixture used the wrong RuntimeConfiguration
      constructor. Corrected actual seven-argument constructor. Output (historical output retained in Git history).
    - Attempt 3 exit 1, 22 core tests with one failure/one error: fixture passed null runtime paths. Provided existing
      writable target directories. Output (historical output retained in Git history).
    - Attempt 4 exit 1, 22 core tests with one failure: strict blank-setting test found framework getString silently
      substitutes defaults for blank values. Read explicit raw values instead, so blank external settings fail. Output
      (historical output retained in Git history).
    - Attempt 5 exit 0: all five reactor projects SUCCESS, 36 unit/HTTP + 28 PostgreSQL/application integration tests
      (64 total), zero failures/errors/skips. Acceptance and PostgreSQL image/version (historical output retained in Git
      history). PostgreSQL 18.6; image ID sha256:8d76d8de17e883d3995f76252e260bc6b7761e9c23edbf3356b0676d37c49ddb, repo
      digest postgres@sha256:3725f4e2499eef5134592b3b4ab79a543ed7f8e533b05b5b637af926630f6650. Script cleaned disposable
      containers/databases after every attempt; `docker ps --filter name=intruvia-verify --format '{{.Names}}'` exit 0
      returned none.
- Acceptance: time-controlled exact event-age/receipt-expiry boundaries, count pruning, clock-reversal contiguous
  prefix, independent unexpired receipts, original duplicate ID/sequence after pruning, conflict/old-input rejection,
  state/receipt restart and continuing sequence all pass. Real production HTTP demonstrates capacity 429 with safe
  receipt_capacity error, no-store and Retry-After, retained retries/conflicts while full, viewer history 410
  resync_required and snapshot minAfter/head. PostgreSQL constraint failure rolls back event/receipt deletion and
  minAfter together with the rejected new commit, then retry succeeds after removing the constraint.
- Concurrency/lifecycle: 20 per-admission barrier races against snapshot/history reads yield a complete ascending
  snapshot consistent with head/minimum; history from zero returns a complete unpruned window or EXPIRED, never a
  partial deleted range. Forty concurrent new submissions with 30 remaining receipt slots admit exactly 30, reject 10
  and retain exactly 50 receipts. One-second scheduled sweep fixture removes aged events, preserves unexpired receipts,
  denies machine maintenance invocation and shuts down its worker. Default/unsafe/blank/malformed/unknown configuration
  tests pass; no unexpired receipt eviction.
- Framework inspection/recovery: inspected local Maven repository
  `/home/eitch/.m2/repository/li/strolch/strolch-agent/2.8.0-SNAPSHOT/` and referenced clean framework source HEAD
  `e34b772f9d58f053a0272457708658d0dceadf76`, actual version **2.8.0-SNAPSHOT**. Read actual transaction command
  registration/removal/locking, search, configuration and service APIs. Offline installed dependencies suffice; no
  rebuild/relabeling and no timestamped-baseline equivalence claimed. Review (historical output retained in Git history)
  records source hashes, installed/target class equality and packaged/cache framework JAR hashes.
- `python3 docs/verification/retention-review.py > docs/verification/retention-review.txt 2>&1` — exit 0: Java tabs/line
  lengths, exact test counts, package/cache/source identities, retention classes/default configuration/lifecycle
  dependencies/agent privilege packaging and unchanged frontend/pre-existing user change checks pass.
- Integrity: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar > docs/verification/artifacts.sha256`;
  `sha256sum -c docs/verification/strolch.sha256 > docs/verification/integrity.txt`;
  `sha256sum -c docs/verification/artifacts.sha256 >> docs/verification/integrity.txt` — each verification exit 0, every
  entry OK.
- Inspection failures: rg unavailable (127); guessed CommitEventCommand.java, runtime/config and framework
  strolch-runtime module paths absent; actual IngestCommand/main runtime/agent module files located and read. Required
  guidelines all available. No decision/permission/dependency blocker remains. Failure evidence preserved. Existing
  Jersey instance-resource registration warnings remain; production routes pass real HTTP tests.
- Unrun/out of scope: browser/TLS proxy/deployment, WebSocket (014), frontend (015), framework rebuild/tests,
  production-sized capacity/load benchmarks (020), power-loss and DB outage diagnostics (019). Retention scans receipts
  and sorts events under the shared lock; O(receipts + events) temporary storage and single atomic deletion transaction.
  No throughput claim. Age may exceed its bound until the next daily sweep while idle; failed sweeps retry next
  interval. Audit/backups are not bounded by event/receipt settings. No unrun check claimed successful.
- Final checks: `git diff --check` exit 0;
  `python3 docs/verification/retention-ledger-check.py > docs/verification/retention-ledger-check.txt` exit 0 verifies
  all 22 rows, DONE 13/TODO 9/IN_PROGRESS 0/BLOCKED 0, selected task DONE with dependencies DONE, summary/date
  consistency and next eligible 014. No other task started.

### 2026-11-06 — task 014 started

- Codex: TODO → IN_PROGRESS. Verified 22 rows, no active task, lowest eligible TODO 014; dependencies 010/011/012/013
  DONE. Summary agrees. Counts DONE 13/TODO 8/IN_PROGRESS 1/BLOCKED 0; next 015.
- Read both AGENTS.md files, referenced framework guidelines including Vanilla JavaScript and linked Strolch
  specification, project specification/backlog/status and README. Guidelines available. Initial `git status --short`
  clean. Exactly task 014; no commit, push, deployment or other task.

### 2026-11-06 — task 014 completed

- Codex: IN_PROGRESS → DONE. Exactly task 014 executed; dependencies 010/011/012/013 DONE. Counts DONE 14/TODO
  8/IN_PROGRESS 0/BLOCKED 0. Current none; next eligible **015**, dependencies 011/012 DONE, not started.
  Specification/backlog requirements unchanged; no commit, push, deployment, upstream edit, frontend change or new
  toolchain.
- Changes: exact authenticated WebSocket servlet mapping, per-request endpoint/configurator, shared viewer validator and
  global REST/upgrade admission bucket; Strolch-owned durable dispatcher with post-commit coalesced notification and
  independent 250 ms polling; one asynchronous send per socket, 1000 total in-flight/queued frames, 64 KiB UTF-8 cap,
  10-second send deadline, transport ping/pong; session revalidation, explicit resync/errors and lifecycle cleanup.
  Existing operator GeoIP path preserved.
- Sources: `intruvia-rest/src/main/java/li/intruvia/rest/stream/`, shared session/admission/REST wiring,
  `intruvia-core/src/main/java/li/intruvia/core/persistence/EventStreamNotifications.java`, IngestService post-commit
  signal, application bootstrap/POM/runtime components, StreamConnectionTest and EventStreamIT. Technical contract
  (retired task note; see the architecture guide and Git history) and README updated. Packaged artifact:
  `intruvia-app/target/intruvia/intruvia-app-0.0.1.jar` with lib/runtime; application/transport hashes (historical
  output retained in Git history), framework hashes (historical output retained in Git history).
- Environment: Java **25.0.5.0+8-tem**, Maven **3.10.0**, Jetty **12.0.16**, Jakarta WebSocket **2.1.1** and Servlet
  **6.0.0**. Transport coordinates were already managed in root POM/baseline probe; module dependencies now activate
  them. Initial `mvn` invocation failed exit 127 because Maven was not on PATH (output (historical output retained in
  Git history)); found installed SDKMAN Maven, without installing a toolchain.
- Command prefix for every subsequent Maven/script command:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/current/bin:$PATH`.
    - `mvn -B -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-app -am dependency:go-offline` — exit 0, dependencies
      downloaded via configured Maven mirror (output (historical output retained in Git history)).
    - `mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-app -am test` — exit 1 before tests: surefire-junit4
      provider not cached (output (historical output retained in Git history)). Retried online rather than declaring a
      blocker.
    - `mvn -B -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-app -am test` — exit 1 at REST compilation, 22 core tests
      passed; missing client half of Jakarta WebSocket API (output (historical output retained in Git history)). Added
      the already pinned client API dependency.
- Full verification command for the first attempt: prefix above plus
  `scripts/verify-postgresql.sh -Dstrolch.version=2.8.0-SNAPSHOT`; all subsequent attempts used
  `scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` with the same prefix.
    - First attempt exit 1: 36 unit/HTTP tests passed; 32 integration tests with one EventStreamIT timeout. The replay
      test referenced an unprovisioned producer; client cleanup waited for its still-open socket. Corrected to the
      provisioned ingestion-authorized fixture user and made application close before HttpClient on failure. Output
      (historical output retained in Git history).
    - Second attempt exit 0: 40 unit/HTTP + 33 integration tests, zero failures/errors/skips (output (historical output
      retained in Git history)). Five stream integration tests and four deterministic transport tests passed.
    - Third attempt exit 1 before tests: duplicate managed dependencies introduced during review; root POM already
      contained the transport pins. Removed those duplicate declarations, preserving original root POM. Output
      (historical output retained in Git history).
    - Fourth attempt exit 0 after adding rollback, full-width/shutdown, shared admission and atomic pruning coverage: 40
      unit/HTTP + 35 integration tests, zero failures/errors/skips (output (historical output retained in Git history)).
    - Final attempt exit 0 after safe handling/testing of ordinary non-upgrade GET: all five reactor projects SUCCESS,
      **75 total tests (40 unit/HTTP + 35 integration), zero failures/errors/skips** (output (historical output retained
      in Git history)). Earlier commentary total of 74 was an arithmetic error; actual Maven reports show 75.
- Acceptance: real HTTP WebSocket upgrades replay snapshot-gap commits ascending, then new service commits; a write
  without notification arrives via polling. Retries emit no second frame, DB constraint rollback emits no event and
  advances no head, and restart replays durable events. Canonical event fields and string sequences above 2^53 are
  preserved. Initial expired/ahead cursors and pruning across an unread range send resync_required rather than skip.
  Malformed/unknown/duplicate query values fail; foreign/missing Origin, missing/duplicate cookie, denied role, real
  read-scoped PAT and PAT certificate/Authorization credentials fail before upgrade. Logout and exact maximum-lifetime
  expiry close established sockets and deny re-upgrade. Client text commands close without changing stored head. Global
  request admission applies before upgrade and shares REST limits. Ordinary non-upgrade GET returns safe 400.
  Active-socket shutdown closes 1001, removes connections and stops the worker.
- Backpressure: a deterministic non-completing transport attached to the production dispatcher overflows the bounded
  queue with 1013 while real IngestService still commits successfully. Unit tests verify one outstanding send, exact
  1000-frame capacity, terminal-frame ordering, late callbacks, UTF-8 byte cap, send deadline, ping/pong and
  missing-pong closure. This is transport fault injection, not a production-size network benchmark.
- Framework identity/recovery: inspected local Maven repository `/home/eitch/.m2/repository/li/strolch/` and referenced
  clean framework source HEAD **d26f020ad14e24d0c62db678b75bc63d0b342e4f**. Requested **2.8.0-SNAPSHOT** resolves
  packaged binaries matching cached **2.8.0-20261105.152255-22** and local snapshot aliases; hashes and matching paths
  recorded in review (historical output retained in Git history). Reviewed actual session validation/invalidation,
  service authorization and Jetty explicit-upgrade implementation; inspected framework checkout source equals published
  source archive for session handler, AbstractService, DefaultServiceHandler and DefaultPrivilegeHandler. Offline cache
  suffices after bootstrap; no framework rebuild needed, no artifact relabeling, no equivalence to historical
  `2.8.0-20260927.120822-2` claimed.
- `python3 docs/verification/event-stream-review.py > docs/verification/event-stream-review.txt 2>&1` — exit 0:
  package/cache/source identity, 75-test report totals, changed Java tabs/line lengths/SPDX, unchanged frontend/operator
  GeoIP path, endpoint/dispatcher and pinned transport/component packaging all pass.
- Integrity commands: `sha256sum intruvia-app/target/intruvia/lib/strolch-*.jar > docs/verification/strolch.sha256`;
  `sha256sum intruvia-app/target/intruvia/intruvia-app-0.0.1.jar intruvia-app/target/intruvia/lib/intruvia-*.jar intruvia-app/target/intruvia/lib/*websocket*.jar > docs/verification/artifacts.sha256`;
  `sha256sum -c docs/verification/strolch.sha256 > docs/verification/integrity.txt`;
  `sha256sum -c docs/verification/artifacts.sha256 >> docs/verification/integrity.txt` — exit 0, every entry OK.
- PostgreSQL **18.6**, image ID/digest **sha256:f1ea2a1a4fb7b68d4836be1fdcb8a6466a89b072158bf9d97663600538c294c5**,
  recorded in full outputs. Disposable containers/databases cleaned after all runs;
  `docker ps --filter name=intruvia-verify --format '{{.Names}}'` exit 0, no containers. Existing expected Jersey
  instance-provider warnings persist; actual routes pass HTTP tests.
- Unrun/out of scope: browser UI/reconnect/animation/TLS proxy tests (015–017/021), production-sized
  load/latency/real-network slow-client benchmarks (020), actual process-kill crash/power-loss tests, framework
  rebuild/tests and deployment. Crash-window acceptance is exercised through a committed write without wakeup plus
  durable restart, not an OS crash. Broader external stream settings/diagnostics remain 019. No unrun check claimed
  successful and no blocker remains.
- Final checks: `git diff --check` exit 0;
  `python3 docs/verification/event-stream-ledger-check.py > docs/verification/event-stream-ledger-check.txt` exit 0
  verifies 22 rows, DONE 14/TODO 8/IN_PROGRESS 0/BLOCKED 0, only task 014 changed status, summary/date consistency and
  next eligible 015. No other task started.

### 2026-11-06 — task 015 started

- Transition: TODO → IN_PROGRESS. No active task; lowest eligible TODO 015, dependencies 011/012 DONE. Read
  project/framework guidelines including Vanilla JavaScript, specification, backlog and ledger. Initial git status
  clean. Scope: snapshot viewer only; no commit/push/deployment. Counts: DONE 14/TODO 7/IN_PROGRESS 1/BLOCKED 0. Next
  task 016 awaits 015.

### 2026-11-06 — task 015 completed

- Agent: Codex. Transition: IN_PROGRESS → DONE. Exactly task 015 implemented; 016 remains TODO. No commit, push or
  deployment.
- Changes: Vanilla JS login/logout and session restore; abortable bounded snapshot model; local world map, recent list,
  safe popup/details, rolling-window and unmapped/degraded labels, responsive keyboard controls. Packaged Leaflet 1.9.4
  (BSD-2-Clause) and Natural Earth v5.1.2 1:110m geometry (public domain), retained notices and visible attribution.
  Restricted public asset servlet/CSP/MIME routes and packaged HTTP checks. README and design/provenance (retired task
  note; see the architecture guide and Git history) updated.
- Exact commands, failed attempts, version details and limitations: acceptance record (historical output retained in Git
  history). Source: `intruvia-web/src/main/resources/META-INF/resources/`, `StaticPageServlet.java`,
  `ApplicationIT.java`, optional `ViewerBrowserFixture.java`
  and [browser harness](verification/snapshot-viewer-browser-smoke.cjs). Distribution/framework hashes (historical
  output retained in Git history), installed local framework hashes (historical output retained in Git history), asset
  hashes (historical output retained in Git history).
- Maven:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`
  exit 0, final output (historical output retained in Git history): 40 unit/HTTP + 35 PostgreSQL/application integration
  tests, no failures/errors/skips; all reactor modules SUCCESS. Six assembled framework JARs equal the installed local
  snapshot. This verifies local 2.8.0-SNAPSHOT, not the historical timestamped baseline; no relabelling or rebuild.
- Browser: existing Playwright + Chromium 156.0.8078.79 against real Jetty/Strolch/PostgreSQL, final result (historical
  output retained in Git history) exit 0. 1005 persisted synthetic events produce 1000 rows/167 markers/833 unmapped;
  all status reasons, zero coordinates, inert HTML-like text, keyboard popup, no initial animation, local-only requests,
  login/reload/logout/denied access/cookie loss, refresh failure, empty rerender and mobile checks pass. Empty/503
  snapshot responses are route fixtures; real authentication and initial snapshot are not mocked. Reviewed login
  (historical output retained in Git history), snapshot (historical output retained in Git history), empty (historical
  output retained in Git history), mobile (historical output retained in Git history) screenshots.
- Failures preserved: first build could not find Maven (historical Java path also absent); corrected to installed Java
  25.0.5/Maven 3.10.0. First browser launch failed because Chromium crashpad configuration was outside writable paths;
  corrected XDG config/cache directories to `/tmp`. Subsequent checks pass. Minor exploratory Playwright import through
  node_repl failed; existing installed Playwright works directly with Node 26. No dependency/toolchain added.
- Cleanup: browser fixture drops its unique databases; PostgreSQL database-count check returned 0. Disposable containers
  removed. Unrun/out of scope: live highlighting/overlap (016), reconnect/idle expiry (017), capacity/latency (020),
  TLS/deployment (021). Snapshot status explicitly says live updates are not connected. No unrun check claimed
  successful.
- No blockers, specification/backlog scope unchanged. Counts: DONE 15/TODO 7/IN_PROGRESS 0/BLOCKED 0. Next eligible task
  **016**, not started. Final ledger/diff/integrity results recorded in `verification/final-checks.txt`.

### 2026-11-11 — task 016 started

- Codex: TODO → IN_PROGRESS. Verified all 22 ledger rows: no active task; lowest eligible TODO 016, dependencies 014/015
  DONE. Summary agrees. Read both AGENTS.md files, framework guidelines including Vanilla JavaScript and linked
  specification, and project specification/backlog/status/README. Required guidelines available; initial git status
  clean. Exactly task 016; no commit/push/deployment or new toolchain. Counts DONE 15/TODO 6/IN_PROGRESS 1/BLOCKED 0;
  next 017 awaits 016.

### 2026-11-11 — task 016 completed

- Codex: IN_PROGRESS → DONE. Exactly task 016; dependencies 014/015 DONE. Counts DONE 16/TODO 6/IN_PROGRESS 0/BLOCKED 0.
  Current none; next eligible **017**, dependency 016 DONE, not started. Specification/backlog requirements unchanged;
  no commit/push/deployment, upstream edit, dependency or toolchain added.
- Changes: one authenticated snapshot-to-stream connection; pure decimal-string/BigInt candidate model with duplicate
  suppression and 1000-event eviction; incremental marker/list updates, independent three-second per-event rings and
  list indication, shared-coordinate count, staggered/concentric overlap and static reduced-motion halo. Off-screen
  events have keyboard Show on map; arrivals preserve viewport/popups. Explicit manual error/offline refresh; cleanup
  owns socket, timers, rows and layers. Automatic recovery remains 017. README and technical contract (retired task
  note; see the architecture guide and Git history) updated.
- Sources:
  `intruvia-web/src/main/resources/META-INF/resources/js/{api/stream.js,utils/live.js,pages/ViewerPage.js,components/EventMap.js,components/EventList.js}`,
  viewer.css; optional ViewerBrowserFixture stdin append
  support; [browser harness](verification/live-highlights-browser.cjs). Existing snapshot harness status expectation
  updated to Live. Distribution: `intruvia-app/target/intruvia/`; application hashes (historical output retained in Git
  history), framework hashes (historical output retained in Git history).
- Exact commands/environment/failures/limitations: acceptance (historical output retained in Git history). Maven prefix:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH`.
  Both `scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` runs exit 0; final output (historical output
  retained in Git history): 40 unit/HTTP + 35 PostgreSQL/application integration tests, all five modules SUCCESS, zero
  failures/errors/skips. Intermediate `mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT package -DskipTests` exit 0, tests
  skipped only for that packaging step.
- Browser: existing Node 26.13/Playwright and Chromium 156.0.8078.79, actual Jetty/Strolch/PostgreSQL
  session/snapshot/WebSocket, synthetic transactionally appended geography without notifications. Final live checks
  (historical output retained in Git history) exit 0: overlap ring identities/count, no duplicate repulse, unmapped
  rows/count, oldest eviction, off-screen non-recenter and keyboard action, static reduced motion, refresh/logout
  cleanup, mobile/full-width sequences, manual invalid-frame/offline recovery. Final foreground p95 **40.1 ms** for 30
  arrivals at 10/s, measured receipt to next requestAnimationFrame with highlighted DOM; first indication **3000.9 ms**.
  Frame-opportunity proxy, not scanout/commit latency. Hardware: Intel Core Ultra X7 358H, 16 logical CPUs; review
  (historical output retained in Git history). Overlap (historical output retained in Git history) and reduced motion
  (historical output retained in Git history) screenshots reviewed.
- Snapshot regression output (historical output retained in Git history) exit 0: login/reload/logout/denied role/cookie
  loss, inert HTML-like values, zero/partial/unmapped data, keyboard popup, repeated/empty/error rendering, mobile. Only
  empty/503 reads are intercepted. Outputs use prefixed names, historical evidence preserved.
- Failures retained: second browser run failed in a new timing observer that missed a class set before row insertion;
  corrected observer. Fourth failed because the measuring listener dereferenced an intentionally invalid frame with no
  event; guarded listener. First/third/final pass. No application failure or failed check claimed successful; details in
  acceptance and `live-highlights-browser-{first,second,third,fourth,final}.txt`.
- Framework: inspected local cache and clean source HEAD **f8353080a3c8b140accbff6ee171c73deabb0f17**; actual
  **2.8.0-SNAPSHOT**. Six packaged framework JARs equal installed cache; hashes and version in review. Offline
  dependencies suffice; no rebuild/relabeling or equivalence to historical timestamped baseline claimed.
- `python3 docs/verification/live-highlights-review.py > docs/verification/live-highlights-review.txt 2>&1` exit 0:
  exact packaged frontend bytes, JS tabs/size/line lengths, 75-test totals and framework/cache identities. Changed Java
  fixture tabs/line lengths also pass. SHA-256 generation and both `sha256sum -c` commands exit 0, every entry OK
  (integrity (historical output retained in Git history)). Browser fixture database count 0, test container removed; no
  Intruvia test container remains (cleanup (historical output retained in Git history)).
- Unrun/out of scope: automatic reconnect/resync, idle session expiry navigation/hidden-tab count (017);
  five-minute/two-browser/100,000-event capacity and commit-to-highlight (020); TLS/deployment, framework tests/rebuild
  and power loss. No background-rendering or release claim. No blocker remains.
- Final checks: `git diff --check` and `git diff HEAD --check` exit 0 after trimming generated output whitespace. An
  initial `git diff --cached --check` exited 2 for raw log trailing whitespace/new EOF blank lines; output (historical
  output retained in Git history) preserved. Index staging left untouched; final working-tree content is authoritative.
  `python3 docs/verification/live-highlights-ledger-check.py > docs/verification/live-highlights-ledger-check.txt` exit
  0 verifies all 22 rows, only 016 changed status, DONE 16/TODO 6/IN_PROGRESS 0/BLOCKED 0, summary/date and next
  eligible 017. No other task started.

### 2026-11-11 — task 017 started

- Codex: TODO → IN_PROGRESS. Verified 22 ledger rows, no active task, lowest eligible TODO 017; dependency 016 DONE.
  Initial git status clean. Read required project/framework guidelines including Vanilla JavaScript,
  specification/backlog/status and README. Required guidelines available. Counts DONE 16/TODO 5/IN_PROGRESS 1/BLOCKED 0;
  next eligible 018. Exactly task 017; no commit/push/deployment or new dependency/toolchain.

### 2026-11-11 — task 017 completed

- Codex: IN_PROGRESS → DONE. Exactly task 017; dependency 016 DONE. Counts DONE 17/TODO 5/IN_PROGRESS 0/BLOCKED 0.
  Current none; next eligible **018**, dependency 010 DONE, not started. Specification/backlog unchanged; no commit,
  push, deployment, upstream edit or dependency/toolchain added. Initial workspace clean.
- Changes: page-memory applied-cursor reconnect with bounded exponential equal jitter (1–2 to 15–30 seconds), session
  checks and request/hello deadlines, duplicate-safe replay, expired/ahead/malformed-stream snapshot recovery with
  persistent gap notice, retry on failed automatic reads while preserving old data, hidden-event count on return,
  logout/removal cleanup. README and technical contract (retired task note; see the architecture guide and Git history)
  updated. Optional browser fixture gains atomic prefix pruning/commit acknowledgements/injected expiry clock; existing
  live harness expectations follow automatic recovery.
- Sources: `intruvia-web/src/main/resources/META-INF/resources/js/pages/viewer/Recovery.js`, `ViewerPage.js`,
  `api/stream.js`, `index.html`; `intruvia-app/src/test/java/li/intruvia/app/ViewerBrowserFixture.java`. Distribution:
  `intruvia-app/target/intruvia/`; application hashes (historical output retained in Git history) and framework hashes
  (historical output retained in Git history).
- Exact commands/environment, failed attempts, results, fault injection boundaries and limitations: acceptance
  (historical output retained in Git history). Java 25.0.5.0+8-tem/Maven 3.10.0 prefix there;
  `scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` passed three times. Final clean output (historical
  output retained in Git history): all five reactor modules SUCCESS, **75 tests (40 unit/HTTP + 35
  PostgreSQL/application integration), zero failures/errors/skips**. Intermediate
  `mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT package -DskipTests` commands exit 0, tests explicitly skipped only in
  those packaging steps.
- Browser final output (historical output retained in Git history) exit 0, existing Playwright/Chromium 156.0.8078.79
  with real Jetty/Strolch/PostgreSQL session/snapshot/WebSocket. Captured snapshot→commit→stream gap and disconnect
  before commit/after commit before application replay all retained events. Duplicate frame after indication expiry does
  not animate twice. Real prefix pruning and an ahead cursor produce visible resnapshot; one 503 snapshot preserves old
  data then retries to an empty unanimated snapshot. Lost hello triggers recovery; healthy idle socket survives probes.
  Eight production-coordinator timer registrations meet jitter bounds and leave one retry; stop clears it. Logout
  cancels pending retry; real cookie removal and actual maximum-lifetime validator expiry return to login with no
  subsequent reconnect. Server expiry uses an injected clock, not a 30-minute wait or mocked HTTP response.
- Hidden-tab contract: simulated document.hidden/visibilitychange in Chromium while real events apply to the bounded
  model; two unique events produce a return count of two. This is not OS background suspension/render timing
  verification. Reviewed recovered screenshot (historical output retained in Git history): persistent gap disclosure
  remains separate from Live status and away count. No browser storage, external requests or script errors.
- Snapshot regression (historical output retained in Git history) exit 0: actual authentication, reload/logout/denied
  role/cookie loss, inert HTML-like text, zero/partial/unmapped data, keyboard popup,
  initial/empty/error/repeated/mobile rendering. Empty/503 reads are route fixtures. Serial live regression (historical
  output retained in Git history) exit 0: overlap identities/rings, unmapped highlights/count, 1000 bound, duplicate
  suppression, off-screen keyboard action, reduced motion, refresh/logout cleanup, full-width sequence and automatic
  error/reconnect recovery. Three-second indication measured 3009.9 ms; receipt-to-next-frame p95 **44.3 ms** over 30
  arrivals at 10/s. Frame-opportunity regression proxy, not scanout/commit latency or capacity evidence.
- Failures preserved: first recovery browser test timed out because its prune removed only already-applied events,
  correctly needing no resync; fixed fixture to prune an unread commit. Initial package-byte review found stale frontend
  bytes after a source refinement; repackaged and reran successfully. Source review caught a misplaced hello timeout
  after a successful session probe; removed and added 26-second healthy-idle coverage. First live regression run during
  concurrent browser suites found expired rings at its timing assertion; serial final run passes. Acceptance (historical
  output retained in Git history) links exact outputs; no failure or unrun check claimed successful.
- Framework: inspected local Maven repository and clean referenced source HEAD
  **f8353080a3c8b140accbff6ee171c73deabb0f17**. Actual version **2.8.0-SNAPSHOT**; all six packaged framework JARs equal
  installed snapshot bytes. Offline cache suffices; no rebuild/relabeling or equivalence to historical timestamped
  baseline claimed.
  `python3 docs/verification/browser-recovery-review.py > docs/verification/browser-recovery-review.txt 2>&1` exit 0
  verifies final JS/CSS/HTML packaged bytes, JS size/tabs/line lengths, changed Java style, 75-test totals and framework
  identity. SHA-256 generation and both `sha256sum -c` commands exit 0, every entry OK (integrity (historical output
  retained in Git history)). PostgreSQL 18.6/image identity recorded in acceptance/full outputs.
- Cleanup (historical output retained in Git history): fixture database count 0, disposable browser container removed,
  no Intruvia test container remains; all commands exit 0. Unrun/out of scope: OS background rendering/suspension,
  actual network blackhole/process kill/power loss, production TLS/proxy, sustained capacity (020), deployment/restore
  (021), framework tests/rebuild. No blocker remains.
- Final checks: `git diff --check` exit 0;
  `python3 docs/verification/browser-recovery-ledger-check.py > docs/verification/browser-recovery-ledger-check.txt`
  exit 0: 22 rows, only 017 changed status, DONE 17/TODO 5/IN_PROGRESS 0/BLOCKED 0, dependencies/summary/date consistent
  and next eligible 018. Final package review and checksum verification exit 0; final checks (historical output retained
  in Git history). Generated text logs trimmed for whitespace only; facts/failure history preserved. No other task
  started.

### 2026-11-11 — task 018 started

- Codex: TODO → IN_PROGRESS. All 22 ledger rows verified: no active task, lowest eligible TODO 018, dependency 010 DONE;
  summary agrees. Initial git status clean. Read project/framework AGENTS.md, all seven framework guidelines including
  Vanilla JavaScript, specification, backlog, status and README. Required guidelines available. Counts DONE 17/TODO
  4/IN_PROGRESS 1/BLOCKED 0; next 019. Exactly task 018; no commit/push/deployment or new application
  dependency/toolchain.

### 2026-11-11 — task 018 completed

- Codex: IN_PROGRESS → DONE. Exactly task 018, dependency 010 DONE. Counts DONE 18/TODO 4/IN_PROGRESS 0/BLOCKED 0;
  current none, next eligible **019**, dependencies 008/010/013/014 DONE, not started. Agent made no
  commit/push/deployment, host firewall/service changes, upstream edit or application dependency/toolchain addition.
  Specification/backlog unchanged.
- Changes: standard-library Python helper with protected PAT-file loading, verified HTTPS/Bearer transmission, one
  UUID/timestamp/JSON byte sequence per invocation, at most three network/429/5xx attempts with jitter/Retry-After and a
  15-second invocation alarm; fixed local diagnostics. Additive Fail2ban Python action uses argv without a shell,
  preserves existing action and absorbs notification failures; start/unban/stop/reban/restored bans do not notify. Maven
  distribution copies four runtime/instruction files, excluding tests/bytecode.
  README, [installation](../integrations/fail2ban/README.md) and technical contract (retired task note; see the
  architecture guide and Git history) document setup, rotation, synchronous 16-second jail-thread limit and explicit
  long-outage loss/no-queue limitation.
- Acceptance record (historical output retained in Git history) lists exact commands, artifacts, environment probes,
  guarded-edit failure and unrun limits. Final helper suite (historical output retained in Git history) exit 0: nine TLS
  mock-server/CLI tests. Added focused setup deadline test (historical output retained in Git history) exit 0: one test;
  ten distinct tests pass across these runs. Covers identical retries, 429/5xx/disconnects, terminal other 4xx/redirect,
  Retry-After, exact three-attempt bound, TLS trust/hostname, private PAT file, safe text/JSON and real 15-second
  trickled-header cutoff; focused test proves outer deadline includes TLS setup and is not reset.
- Final real Fail2ban 1.1.0 smoke (historical output retained in Git history) exit 0: shipped additive template parses
  with actual client, disposable polling daemon loads both existing marker action and Intruvia, IPv6 ban posts JSON,
  unban/stop do not post, 403 failure still leaves second ban and marker effective. Real module loader preserves
  adversarial jail text and no shell marker appears; lifecycle/reban callbacks do not notify. Downloaded upstream
  archive SHA-256/source URL recorded in acceptance/review; target source only in `/tmp`, no host install or third-party
  source bundled.
- Java 25.0.5/Maven 3.10.0: `scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` exit 0, clean
  verification (historical output retained in Git history): all five modules SUCCESS, **75 tests (40 unit/HTTP + 35
  PostgreSQL/application integration), zero failures/errors/skips**. Following helper-only deadline refinement,
  `mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT package -DskipTests` exit 0, output (historical output retained in Git
  history); tests skipped only for repackaging, final Python tests/smoke rerun. No Java source changed.
-
`python3 docs/verification/fail2ban-notifications-review.py > docs/verification/fail2ban-notifications-review.txt 2>&1`
exit 0: final packaged files equal source, tests/bytecode excluded, source tabs/length/SPDX and 75-test totals verified.
Local framework source clean at **f8353080a3c8b140accbff6ee171c73deabb0f17**; actual **2.8.0-SNAPSHOT**, six
distribution JARs equal installed local cache. Offline cache sufficed, no rebuild/relabel or historical
timestamped-baseline equivalence claimed. Application/integration hashes (historical output retained in Git history),
framework hashes (historical output retained in Git history), both `sha256sum -c` exit 0, every entry OK (integrity
(historical output retained in Git history)).
- Temporary TLS/Fail2ban fixtures/processes and Maven PostgreSQL container cleaned; cleanup (historical output retained
  in Git history) empty. Unrun: production PAT/endpoint/firewall deployment, other Fail2ban versions,
  browser/capacity/TLS-proxy/restore and framework tests. Mock receiver does not prove actual helper-to-Intruvia
  delivery; real-PAT ingestion regression passes separately in Maven. No unrun check claimed successful or blocker
  remains.
- Final `git diff --check`, review/checksums and ledger assertions (historical output retained in Git history) pass
  (final checks (historical output retained in Git history)); only 018 changes status, 22 ledger rows, next
  eligible 019. No other task started.

- Concurrent workspace activity: final inspection observed external commits `037f28b` and `eae3736` plus staged
  additions during this execution. Agent invoked no staging/commit/reset/push command; existing index and commits left
  untouched. Final review validates current sources against distribution; ledger selection/status checks still pass.

### 2026-11-12 — task 019 started

- Codex: TODO → IN_PROGRESS. Verified all 22 ledger rows, no active task, lowest eligible TODO 019 and dependencies
  008/010/013/014 DONE; summary agrees. Initial git status clean. Read both AGENTS.md files, all seven framework
  guidelines including Vanilla JavaScript, specification/backlog/status and README. Required guidelines available.
  Counts DONE 18/TODO 3/IN_PROGRESS 1/BLOCKED 0. Exactly task 019; no commit/push/deployment or new
  dependency/toolchain.

### 2026-11-12 — task 019 completed

- Codex: IN_PROGRESS → DONE. Exactly task 019; dependencies 008/010/013/014 DONE. Counts DONE 19/TODO 3/IN_PROGRESS
  0/BLOCKED 0. Current none; next eligible **020**, dependencies 017/018/019 DONE, not started. Specification/backlog
  unchanged. No commit/stage/push/deployment, upstream edit or application dependency/toolchain addition; initial
  workspace clean.
- Changes: required runtime/secret/DB and finite pool/session/GeoIP/stream settings; safe live/DB-ready endpoints;
  cookie operator-only diagnostics with saturating ingestion counters, GeoIP timestamps/age, stream connection and
  queue-disconnect counts; server request-ID correlation; synchronous bounded rolling operational logs with
  framework/JUL suppression; shutdown API admission/drain before socket/reader/storage teardown. Removed personal GeoIP
  path from distributable default. README and [technical contract](architecture/runtime-configuration.md) updated.
- Exact commands, intermediate failures, test boundaries and unrun limitations: acceptance (historical output retained
  in Git history). Java 25.0.5.0+8-tem/Maven 3.10.0: final
  `scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` exit 0, clean output (historical output retained in
  Git history), **85 tests (45 unit/HTTP + 40 PostgreSQL/application integration), zero failures/errors/skips**, all
  five modules SUCCESS. Previous 80/84-test full runs also pass; early package skipped tests explicitly.
- Actual Jetty/Strolch/PostgreSQL checks: GeoIP-degraded ready; real DB connection rejection/termination gives ready
  503/live 200 then recovery; operator session versus viewer/PAT rejection; real ingestion 201/200/409 produces 1/1/1
  counters; API/stream IDs match and ignore incoming ID. Shutdown blocks on a real pending SQL insert while rejecting
  new writes, then drains a successful 201 commit; restart sees head 1. Real authenticated socket closes 1001,
  connection count zero, reader DESTROYED. Existing rollback/no-partial-write and executable SIGTERM checks pass.
  Production logs contain no PAT/body/header/DB/secret canaries; shipped Logback policy rotates with scaled test
  thresholds. Configured one-frame queue/one-second deadline disconnect 1013; bounded settings/unknown keys rejected.
- Failures retained: initial readiness implementation used implementation-class lookup instead of registered persistence
  API; fixed. Second run's new tests assumed instantaneous pool recovery and a container reference after destroy;
  corrected. New log test initially failed compilation (LoggerContext not AutoCloseable), then failed rotation because
  its isolated context lacked MDC adapter; fixed test setup, focused and full final checks pass. No failure hidden or
  claimed successful.
- Review (historical output retained in Git history) verifies packaged classes/resources against final build output,
  runtime/logging against source, Java style and all 85 reports. Actual framework **2.8.0-SNAPSHOT**, clean source HEAD
  **f8353080a3c8b140accbff6ee171c73deabb0f17**; six packaged framework JARs equal installed local cache. Offline cache
  suffices; no rebuild/relabeling or historical timestamped-baseline equivalence claimed. Application/runtime
  (historical output retained in Git history) and framework (historical output retained in Git history) `sha256sum -c`
  both exit 0, every entry OK (application integrity (historical output retained in Git history), framework integrity
  (historical output retained in Git history)). Distribution `intruvia-app/target/intruvia/`.
- Cleanup (historical output retained in Git history): no Intruvia container remains. Unrun/out of scope:
  browser/capacity/release (020), production TLS/proxy/deployment/restore (021), framework tests/rebuild, actual
  five-day retention soak and power loss. Readiness is pool connectivity, counters reset on restart, console retention
  belongs to service manager, and timed-out drain does not guarantee hung-request completion. No blocker remains; no
  other task started.
- Final `git diff --check`, review, both checksum verifications and ledger assertions (historical output retained in Git
  history) exit 0 (final checks (historical output retained in Git history)); only 019 changes status, all 22
  rows/counts agree and next eligible 020 remains TODO. Generated text output whitespace trimmed only; failure history
  preserved.

### 2026-11-12 — task 020 started

- Codex: TODO → IN_PROGRESS. Verified all 22 ledger rows: no active task, lowest eligible TODO 020; dependencies
  017/018/019 DONE. Initial git status clean. Read project/framework AGENTS.md and applicable guidelines including
  Vanilla JavaScript and Strolch specification, project specification/backlog/status and README. Counts DONE 19/TODO
  2/IN_PROGRESS 1/BLOCKED 0. Next eligible 021, not started. Exactly task 020; no commit/push/deployment or
  dependency/toolchain addition.

### 2026-11-12 — task 020 completed

- Codex: IN_PROGRESS → DONE. Exactly task 020; dependencies 017/018/019 DONE. Counts DONE 20/TODO 2/IN_PROGRESS
  0/BLOCKED 0. Current none; next eligible **021**, dependencies 018/019 DONE, remains TODO. No
  commit/stage/push/deployment, new dependency/toolchain, upstream edit or other task started. Initial workspace clean;
  specification/backlog unchanged.
- Changes: optional packaged-runtime capacity fixture, synthetic local MMDB generator, reproducible existing-tool
  browser runners/audit, README and validation method (retired task note; see the architecture guide and Git history).
  Narrow correction to task-013 owning retention code replaces full-history sort with oldest-excess selection and skips
  UTC date parsing away from cutoff day; prefix/receipt/rollback/cursor invariants preserved. Added exact cutoff matrix
  and real capacity-shrink regression. Sources: `intruvia-core/.../retention/RetentionCommand.java`,
  `RetentionSearch.java`, `RetentionCutoffTest.java`; app `CapacityBrowserFixture.java`, `RetentionIT.java`; core
  `SyntheticCityDatabase.java` test utility.
- Exact commands, all failed/interrupted attempts, instrumentation differences, pool-mode investigation and limits:
  acceptance (historical output retained in Git history). Java25.0.5/Maven3.10.0: final
  `scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` exit0, clean output (historical output retained in
  Git history): **87 tests (46 unit/HTTP +41 PostgreSQL/application integration), zero failures/errors/skips**, all five
  modules SUCCESS. Subsequent package commands explicitly skipped tests for optional fixture-only changes; no later
  production source changes.
- Full capacity (historical output retained in Git history) exit0: PostgreSQL18.6, actual asserted environment-mode
  Hikari defaults10 connections/30000ms acquisition/5000ms validation; isolated XML test credentials. **100000 retained
  events, two visible Chromium156 contexts, two real PAT server identities, 3000 actual sends spanning299899.209ms
  plus100 concurrent burst sends spanning4.787ms**. All3100 commits/receipts, all sequences100001..103100 highlighted
  independently in both browsers; 1550/server,1000 browser rows, head103100/minAfter3100. No HTTP failure,
  duplicate/gap, measuring/script error or external traffic. Raw data (historical output retained in Git history),
  independent audit (historical output retained in Git history), screenshot (historical output retained in Git history)
  reviewed.
- **Combined-workload end-to-end p95 951/961ms**, receipt-to-next-rAF29/29ms; server-received-to-frame582/579ms
  (conservative commit-to-frame upper measurement). Sustained-only845/861ms. **Burst-only p95 9171/9163ms**,
  server-received burst8738/6618ms: a separate1s burst-phase target is NOT met. DONE applies to the stated
  combined-workload p95 gate, not every phase/request; slower combined result has only39ms margin. Hardware Intel Core
  Ultra X7 358H/16 logical CPUs/62.28GiB RAM; JVM-Xmx8g; environment (historical output retained in Git history),
  PostgreSQL image/version (historical output retained in Git history).
- Final serial snapshot (historical output retained in Git history), live (historical output retained in Git history),
  recovery (historical output retained in Git history) suites pass on final production build: safe
  text/partial/zero/unmapped, overlap/reduced motion/duplicate/off-screen/eviction, snapshot and commit disconnect gaps,
  resync, retry, logout/session expiry/hidden-count contract. Live small regression p95=25.6ms/30 samples, separate from
  capacity. Helper (historical output retained in Git history)10 tests and real Fail2ban1.1.0 action smoke (historical
  output retained in Git history) pass; upstream source only in `/tmp`, provenance/hash retained. No host
  firewall/service change.
- Failures preserved: fixture compilation declaration/ClassNotFound startup; style-review assertion on existing Javadoc;
  short capacity diagnostics; interrupted incomplete workloads; full100-worker burst with XML3s timeout returned32
  HTTP503 (3068 commits), despite passing aggregate latency. Framework source/task019 contract showed production
  environment-mode ignores XML pool values and defaults to30s/5s. Final fixture asserts actual unwrapped pool settings;
  no default changed/relabelled. The final full run, not failed/short runs, supplies acceptance evidence. All details
  and raw data retained.
- Framework actual **2.8.0-SNAPSHOT**, clean referenced source HEAD **f8353080a3c8b140accbff6ee171c73deabb0f17**; six
  distribution JARs equal installed cache. Offline cache sufficed; no rebuild or historical timestamped-baseline
  equivalence claimed. Review (historical output retained in Git history) checks87 reports, packaged
  production/frontend/runtime bytes and style; application (historical output retained in Git history)/framework
  (historical output retained in Git history) checksums all OK (integrity (historical output retained in Git history)).
  Distribution `intruvia-app/target/intruvia/`.
- Limits/unrun: next-rAF with highlighted DOM is not physical scanout/OS background rendering. Seed has100000 events but
  no historical receipts; live requests add3100, so no100000-receipt or1million-receipt capacity claim. Crash window is
  committed-without-wakeup replay, not OS power loss/kill. Production TLS/proxy/deployment/restore (021), release audit
  (022), framework rebuild/tests remain unrun. XML3s acquisition has demonstrated burst rejection; monitor budgets must
  cover configured pool acquisition/validation. These limits are explicit; no hidden failure or unrun check claimed
  successful.
- Final cleanup: normal fixture/app/database close, no Intruvia test container remains; interrupted-run disposable DB
  configs removed (cleanup (historical output retained in Git history)). Final review, raw audit, checksum verification,
  whitespace and ledger assertions (historical output retained in Git history) pass (final checks (historical output
  retained in Git history)); only020 changes status. No blocker remains against the combined-workload criterion; next021
  not started.

### 2026-11-12 — task 021 started

- Codex: TODO → IN_PROGRESS. Verified 22 ledger rows, no active task, lowest eligible TODO 021 and dependencies 018/019
  DONE; summary agrees. Read project/framework guidelines including Vanilla JavaScript and linked Strolch specification,
  specification/backlog/status and README. Required guidelines available; initial workspace clean. Counts DONE 20/TODO
  1/IN_PROGRESS 1/BLOCKED 0; next 022 awaits 021. Exactly task 021; no commit/push/deployment or new
  dependency/toolchain.

### 2026-11-12 — task 021 completed

- Codex: IN_PROGRESS → DONE. Exactly task 021; dependencies 018/019 DONE. Counts DONE 21/TODO 1/IN_PROGRESS 0/BLOCKED 0;
  current none, next eligible **022**, dependencies 020/021 DONE, not started. Specification/backlog unchanged. No
  commit/push/deployment, upstream edits, host service/firewall changes or application dependency/toolchain addition.
  Existing index staging observed during work was left untouched.
- Changes: [deployment guide](DEPLOYMENT.md), [offline privilege recipe and proxy/service examples](deployment/), design
  (retired task note; see the architecture guide and Git history), README entry and Maven distribution documentation
  packaging; reproducible isolated rehearsal scripts and records. Acceptance/limits (historical output retained in Git
  history), actual framework/JDK identity (historical output retained in Git history), framework hashes (historical
  output retained in Git history), distribution hashes (historical output retained in Git history).
- Verification:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT` —
  initial clean suite exit 0, 87 tests. Later clean verification hit existing logging archive inspection
  NoSuchFileException; failure (historical output retained in Git history) retained. Fresh full retry passed (historical
  output retained in Git history), 87 tests, zero failures/errors/skips. No logging code/test changed. Local
  source/cache inspected; actual local snapshot verified, no timestamped artifact relabeling or resolution blocker.
- Rehearsal: exit 0. Fresh external runtime, limited DB role, schema creation then flags disabled, trusted HTTPS/WSS,
  scoped PAT issuance/rotation/persisted revocation, full dump/runtime restore into NEW DB, all table fingerprints
  equal, original receipt duplicate/ID/sequence preserved and conflict 409. Browser cursor 2 against restored head 1
  resnapshots with visible notice and returns live. Screenshot (historical output retained in Git history) visually
  reviewed; no page errors/external asset requests/localStorage. All temporary secrets, keys, archives and containers
  removed.
- Failures preserved: source recipe initially used unsupported logout method (corrected to invalidate), hidden browser
  subprocess error, Chromium writable-XDG setup and test injection URL-object assumption; all corrected within task 021.
  Earlier rehearsal attempts and corrections are summarized here. Final application behavior unchanged.
- Limits: isolated process/database/proxy rehearsal, no public deployment or host package/systemd installation, real
  DNS/CA issuance, remote DB TLS or licensed MaxMind download. Production OS provisioning remains site-specific; guide
  includes explicit steps/references. Older restore can lose later acknowledged data and resurrect revocations/reuse
  sequences; guide mandates ingress pause, credential reconciliation and viewer reload/login. No zero-loss/RTO claim;
  task 020 burst limitation preserved. No remaining task 021 blocker.

### 2026-11-12 — task 022 started

- Codex: TODO → IN_PROGRESS. All 22 rows checked: no active task, only TODO 022, dependencies 020/021 DONE. Initial
  workspace clean at `d0e4d5a9f00a57b8399859c3bdd4a559892bbc09`. Required project/framework guidelines (including
  Vanilla JavaScript and linked Strolch specification), specification/backlog/status and README read. Exactly task 022;
  no commit/push/deployment or new dependency/toolchain. Counts DONE 21/TODO 0/IN_PROGRESS 1/BLOCKED 0; no subsequent
  task.

### 2026-11-12 — task 022 completed

- Codex: IN_PROGRESS → DONE. Exactly task 022; dependencies 020/021 DONE. Counts DONE 22/TODO 0/IN_PROGRESS 0/BLOCKED 0;
  current/next none. All001–021 DONE with existing evidence links. Initial clean revision
  `d0e4d5a9f00a57b8399859c3bdd4a559892bbc09` plus uncommitted release-review files; no manufactured commit/tag. No
  commit/stage/push/deployment, application dependency/toolchain, production source/POM changes or other task started.
  Specification/backlog unchanged.
- Changes: documented release scope and limitations, corrected stale README viewer/release wording, completed the
  all-section defaults and acceptance audit, and added optional browser/package verification. Source manifest
  (historical output retained in Git history), all resolved dependency JAR identities (historical output retained in Git
  history), framework hashes (historical output retained in Git history), complete distribution hashes (historical
  output retained in Git history), archive identity (historical output retained in Git history).
- Exact fresh clean verification:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT > docs/verification/maven.txt 2>&1`
  exit0, all five modules SUCCESS; 87 tests (46 unit/HTTP +41 PostgreSQL/application integration), zero
  failures/errors/skips. First attempt passes; previous task021 logging-test race failure and successful retry remain
  recorded.
- `bash docs/verification/run-release-review-browser.sh > docs/verification/browser.txt 2>&1` exit0:
  snapshot/live/recovery all PASS on final production code. Chromium156, real Strolch
  sessions/PostgreSQL/Jetty/WebSocket, safe text/partial/zero/unmapped, overlap/reduced-motion/duplicate/eviction,
  snapshot/commit disconnect gaps, resync/retry/logout/expiry/visibility contract. Live receipt-to-frame p95=25.7ms/30
  samples, highlight2999.9ms; no script errors/external asset requests. Overlap/recovered screenshots visually reviewed.
  Disposable databases/container removed.
-
`PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v > docs/verification/helper-tests.txt 2>&1`
exit0,10 tests. `python3 docs/verification/capacity-load-test-review.py > docs/verification/capacity-audit.txt 2>&1`
exit0 re-audits prior raw data, not a new capacity run. Combined p95 951/961ms passes; burst-only9171/9163ms remains an
operating limit; no per-phase1s promise or1million-receipt capacity claim.
- `python3 docs/verification/release-review-check.py > docs/verification/release-review-check.txt 2>&1` exit0:87 report
  totals, packaged class/resource/frontend/runtime byte identity,96 library JAR inventory and158 source inputs. Actual
  Strolch **2.8.0-SNAPSHOT**, clean referenced source HEAD `f8353080a3c8b140accbff6ee171c73deabb0f17`, six packaged JARs
  equal installed cache. Offline artifacts suffice; no rebuild/relabel or historical timestamp-baseline equivalence.
- Documentation-only `mvn -B -o -Dstrolch.version=2.8.0-SNAPSHOT -DskipTests package` refreshes assembled docs after
  clean verification; tests intentionally skipped, no production code change.
  `python3 docs/verification/release-package-check.py` normalizes archive metadata, proves two passes identical and
  byte-compares every entry. Distribution `intruvia-app/target/intruvia/`; archive
  `intruvia-app/target/intruvia-0.0.1-mvp.tar.gz`. This is identical-input archive reproducibility, not cross-machine
  Maven binary reproducibility or an immutable snapshot repository claim. Final packaging (historical output retained in
  Git history), integrity (historical output retained in Git history), ledger (historical output retained in Git
  history), checks (historical output retained in Git history).
- Limits/unrun: full five-minute capacity and full TLS/restore rehearsal not repeated (020/021 retained evidence,
  production unchanged); framework suite/rebuild, public deployment, host service/firewall changes, remote DB TLS, live
  licensed MMDB download, OS power-loss and vulnerability certification unrun. Notification loss after bounded retries,
  restore credential/sequence rollback, narrow latency margin, pool-mode/timeouts, browser rendering and shutdown
  limitations remain recorded in this ledger. No unresolved MVP product defect found. Exploratory missing guessed
  configuration-class path/invalid tail syntax were inspection mistakes only; corrected, no acceptance failure hidden.
  No remaining blocker; no next task.

### 2026-11-12 — task 023 started

- Junie: TODO → IN_PROGRESS. Verified tasks 001–022 are DONE and task 023 depends on completed task 022. Read the
  implementation specification, numbered backlog/status, Intruvia `AGENTS.md`, and the required Strolch framework
  guidelines. Existing repository changes: only the current untracked plan file. Exactly task 023; no commit, staging,
  push or release publication. Summary: DONE 22/TODO 0/IN_PROGRESS 1/BLOCKED 0. Registry repository/image identity has
  not been supplied and will not be guessed.

### 2026-11-12 — task 023 Step 1 completed

- Step 1 complete; task 023 remains IN_PROGRESS, with no later task active. Summary remains DONE 22/TODO 0/IN_PROGRESS
  1/BLOCKED 0. Added numeric-only IPv4/IPv6 `INTRUVIA_BIND_ADDRESS` parsing with loopback default and fixed safe errors;
  Jetty uses the setting and now has a 90-second stop timeout. Its subprocess integration test binds to `127.0.0.2` and
  checks HTTP/health there.
- Added `deployment/Dockerfile` using `maven:3.10.0-eclipse-temurin-25` and `eclipse-temurin:25-jre`; the Maven
  distribution is packaged with precompiled `PrivilegeTool`, runtime directories are owner-only/non-root, and the image
  uses UID/GID 10001 with `0.0.0.0` as its container bind default. `scripts/verify-deployment-image.sh` builds a
  uniquely tagged image, checks Java/JAR/tool/config/UID, and removes only its own image tag.
- Verification:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`
  exit 0; all five modules and PostgreSQL-backed listener/lifecycle coverage passed (PostgreSQL 18.6).
  `mvn -o -B -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-app -am -Dtest=BindAddressTest -Dsurefire.failIfNoSpecifiedTests=false test`
  exit 0; 2 tests passed. `scripts/verify-deployment-image.sh` exit 0; Java 25.0.5 and non-root/artifact checks passed.
  Docker warned that its legacy builder is deprecated; no build failures.
- Image build first failed before building because `maven:3.9.9-eclipse-temurin-25` does not exist. Replaced it with
  Docker Hub's published `maven:3.10.0-eclipse-temurin-25` and reran successfully. Image smoke uses `-DskipTests` for
  packaging; JUnit verification is separately recorded above. No published Intruvia image/reference was supplied, built
  or released.
- Correction to progress narration: a prior message said a pre-implementation parser test had failed, but no such
  command was actually run. All reported test results above are from commands executed after implementation; no
  pre-change test failure is claimed.

### 2026-11-12 — task 023 image-build requirement refined

- User requested that the image copy only prebuilt application and dependency JARs, not the source tree. The prior
  multi-stage Dockerfile copied source into its intermediate builder and the assembled distribution into the final
  image; it will be revised during active provisioning work. The release bundle will supply allowlisted runtime
  templates separately, and the offline privilege tool will be packaged in the application JAR while retaining the
  standalone recipe. Task 023 remains IN_PROGRESS; no release or image publication claimed.

### 2026-11-12 — task 023 registry workflow requested

- User referenced Chronivaro's prebuilt-JAR Dockerfile and `build-and-push-docker.sh` for `repo.strolch.li`. Add a
  comparable build-and-push wrapper, requiring the actual full versioned Intruvia image reference because only the
  registry hostname was supplied; do not infer a repository path or push during verification. Task 023 remains
  IN_PROGRESS.

### 2026-11-12 — task 023 Step 2 completed

- Step 2 complete; task 023 remains IN_PROGRESS. Summary remains DONE 22/TODO 0/IN_PROGRESS 1/BLOCKED 0. Added
  owner-only locked runtime staging, independent generated privilege secrets, Strolch password-file hashing, enabled
  viewer/origin provisioning, durable in-progress/completion markers, verified-empty dedicated PostgreSQL checks and a
  clean loopback-only schema bootstrap. Existing runtimes, credentials and data are not regenerated; offline operations
  share the runtime lock. Recovery and the requirement to exclude other DB writers are documented
  in [initialization recovery](deployment/compose-initialization-recovery.md).
- The image now copies only prebuilt application/dependency JARs, including compiled offline tooling and license
  resources; the build context contains no source tree. `build-and-push-docker.sh` requires a full versioned
  `repo.strolch.li` reference and does not infer a repository or push a mutable `latest` alias. No registry
  push/publication was attempted.
-
`JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH scripts/verify-postgresql.sh -o -Dstrolch.version=2.8.0-SNAPSHOT`
exit 0: all five modules, all unit tests and **54 PostgreSQL integration tests**, zero failures/errors/skips. New checks
cover viewer login, restart and credential/data preservation, offline lock exclusion, nonempty DB/runtime, invalid
origin, unsafe or missing password, interrupted setup, role privileges, replication subscriptions, loopback bootstrap
and no secret canaries in logs.
- `scripts/verify-deployment-image.sh` with Java 25 passed its local image checks; the final independently recorded
  rerun and image identity are summarized in this ledger. The initial image and snapshot identity were not reliably
  retained; see the correction below. IDE project build and `bash -n`/invalid-registry-reference checks exit 0.
- Failures corrected and retained: generated viewer initially lacked the Strolch-required `ValueSet` and login returned
  401; subscription-fixture cleanup initially attempted an unreachable replication slot; a log-rotation test raced
  asynchronous cleanup; added regressions exposed pre-existing-subscription and replication-role guard gaps. Corrections
  were applied and the full suite above passed. The working-tree check found task-created files automatically staged;
  those paths were unstaged without changing their contents. Compose, image upgrade, HTTPS/WSS, actual registry access
  and release acceptance remain unverified.

### 2026-11-12 — task 023 Step 3 completed

- Step 3 complete; task 023 remains IN_PROGRESS. Summary remains DONE 22/TODO 0/IN_PROGRESS 1/BLOCKED 0. Added
  PostgreSQL 18, non-root app and replaceable Caddy services with separate proxy/database networks, persistent volumes,
  readiness gating, no app/database host ports, a 180-second shutdown grace and protected first-password mount.
  PostgreSQL initialization creates a dedicated non-superuser owner and uses `psql`'s SCRAM password command without
  putting the plaintext password in SQL.
- Added `scripts/build-deployment-tarball.sh VERSION IMAGE_REFERENCE OUTPUT_DIRECTORY`, requiring an explicit versioned
  image, staging only allowlisted templates/support files and licenses, publishing an archive and checksum without
  overwriting existing files, and rejecting altered reviewed templates or `.env.example`.
  `scripts/test-deployment-tarball.sh` exit 0: exact archive list, modes, checksums, empty secret fields, invalid
  references, overwrite/symlink refusal and injected secret/data canaries checked. Intended template changes require
  updating reviewed hashes.
- `scripts/verify-compose-postgres.sh` exit 0: real PostgreSQL 18 initialization, non-superuser ownership, SCRAM,
  equal-credential rejection and absence of password canaries in logs.
  `mvn -o -B -Dstrolch.version=2.8.0-SNAPSHOT -pl intruvia-app -am package` exit 0: all reactor modules and unit tests
  passed, including the new Java readiness probe. IDE project build and shell syntax passed. The previously recorded
  checksum-pass claim is withdrawn: the first 023 checksum file incorrectly repeated the older 022 hashes; see the
  correction below.
- `scripts/verify-compose-startup.sh` passed its local startup/restart checks; the final independently recorded rerun
  and image identity are summarized in this ledger. The earlier reported image identity was not independently retained.
  The test did not start Caddy.
- Unrun: default Caddy HTTPS/WSS and public health filtering, viewer login through proxy, image upgrade, offline PAT
  issuance/revocation, coordinated restore, real registry publication/access and public CA/DNS. These are not claimed as
  passed; continue with Step 4. Task-created files automatically staged by editing were unstaged without changing their
  contents.

### 2026-11-12 — task 023 snapshot evidence correction

- The first `strolch.sha256` was mistakenly populated with task 022's older timestamped snapshot hashes. A final
  `sha256sum -c docs/verification/strolch.sha256` failed for all six files; the current distribution matches the generic
  locally installed `2.8.0-SNAPSHOT` JARs in the Maven cache instead. The 023 manifest now records those measured
  current hashes. The 022 historical manifest remains unchanged; no equivalence between the two snapshot sets is
  claimed. Maven cache metadata reports a local snapshot update at 15:06 CET; its cause and exact source provenance
  remain unknown. The database-guard agent's recorded commands used read-only cached dependencies and did not install
  Strolch.

### 2026-11-12 — task 023 blocked after local rehearsal

- Junie: IN_PROGRESS → BLOCKED. Counts DONE 22/TODO 0/IN_PROGRESS 0/BLOCKED 1; current task none, next 023 after
  blockers are resolved. Completed the administrator quick start, standalone-preserving guide, offline
  PAT/credential/origin procedures, coordinated recovery and relevant specification update. Exact local commands,
  hashes, failures and limitations are summarized in this ledger; no commit, registry push or release publication was
  performed.
- Final Java 25/Maven PostgreSQL regression passed all five modules and 54 integration tests; image, archive, PostgreSQL
  initializer and delayed-readiness Compose checks passed. The local Caddy-CA rehearsal passed HTTPS/WSS, viewer login,
  PAT issuance/revocation, ingestion, restart, image replacement and matching DB/runtime restore. The replacement image
  had a new ID but identical application binaries; no cross-version compatibility is claimed.
- Blockers/next action: the release owner must supply the actual full versioned `repo.strolch.li` image reference and
  make the image available, verify registry authentication and `docker compose pull`, establish the provenance of the
  locally installed Strolch snapshot or build from an approved identifiable snapshot, and complete release acceptance
  including a genuine different-binary upgrade. Public DNS/CA issuance, rootless UID mapping and power-loss checks
  remain unrun; they are not claimed as passed. Continue no dependent release work until the blockers are addressed.

### 2026-11-13 — task 023 release workflow resumed

- Junie: BLOCKED → IN_PROGRESS per user request. The image repository is now the changeable project constant
  `repo.strolch.li/intruvia`; scripts will derive the version from the root Maven POM and require no release-variable
  assignments. Prior registry login remains required. Counts: DONE 22/TODO 0/IN_PROGRESS 1/BLOCKED 0.
- This change does not claim publication or resolve provenance. Registry availability/authentication, pull of the
  resulting image, actual Strolch snapshot provenance and remaining release acceptance stay pending; no push is
  authorized as part of implementation verification.

### 2026-11-13 — task 023 release automation implemented; release remains blocked

- Junie: IN_PROGRESS → BLOCKED. The task table had remained BLOCKED during the interim resumption; the summary and table
  are now reconciled. Counts: DONE 22/TODO 0/IN_PROGRESS 0/BLOCKED 1.
- Changes: centralized `repo.strolch.li/intruvia` and validated the root POM version; the no-argument image wrapper
  verifies/builds/pushes that reference and the no-argument archive builder stages the matching bundle under
  `target/deployment-release/`. Explicit archive arguments remain available for isolated rehearsals. Updated the release
  and administrator guides.
- Checks:
  `bash -n build-and-push-docker.sh scripts/release-config.sh scripts/build-deployment-tarball.sh scripts/test-release-workflow.sh scripts/test-deployment-tarball.sh`,
  `scripts/test-release-workflow.sh` and `scripts/test-deployment-tarball.sh` passed. A first oversized-version test
  failed because a 129-character tag was accepted; validation was fixed and both suites passed. Selected-file IDE build
  passed; all 25 Bash documentation examples passed `bash -n`; `git diff --check` passed.
- Unrun: the real no-argument Maven/image/push workflow, published-image pull, public-CA validation and a genuine
  different-binary upgrade. No image was pushed. Prior local Compose rehearsal evidence remains unchanged.
- Blockers/next action: establish the provenance of the Strolch snapshot, authenticate to `repo.strolch.li`, run
  `./build-and-push-docker.sh` and `scripts/build-deployment-tarball.sh`, verify pulling the published image, and
  complete the remaining release acceptance checks before marking task 023 DONE.

### 2026-11-13 — task 023 release test execution option started

- Junie: BLOCKED → IN_PROGRESS per user request. The no-argument image wrapper currently runs PostgreSQL-backed Maven
  verification; the requested default is package-only with tests skipped, retaining full verification behind
  `--with-tests`. Counts: DONE 22/TODO 0/IN_PROGRESS 1/BLOCKED 0.
- Scope: update the wrapper, isolated workflow test, release guidance and task 023 acceptance wording. Existing
  publication, snapshot provenance and upgrade blockers remain; no image push is authorized as part of implementation
  verification.

### 2026-11-13 — task 023 release test execution option implemented; release remains blocked

- Junie: IN_PROGRESS → BLOCKED. Counts: DONE 22/TODO 0/IN_PROGRESS 0/BLOCKED 1; current task none, next task 023 after
  its release blockers are addressed.
- Changes: `build-and-push-docker.sh` now runs `mvn -B -f <root-pom> clean package -DskipTests` by default;
  `--with-tests` runs the existing PostgreSQL-backed `scripts/verify-postgresql.sh`. Invalid options fail before build
  or push. Updated the release guide and task 023 acceptance criteria; skipped tests explicitly do not satisfy release
  acceptance.
- Checks: `bash -n build-and-push-docker.sh scripts/test-release-workflow.sh && scripts/test-release-workflow.sh` — exit
  0; covers default and opt-in sequencing, invalid arguments, and package/verification/image/push failure
  short-circuiting without a real push. Java 25 command `mvn -B -f pom.xml clean package -DskipTests` — exit 0, all five
  Maven modules SUCCESS; test sources compiled and Surefire reported tests skipped. Confirmed the assembled distribution
  has one application JAR and 96 dependency JARs.
- Documentation and tooling: Bash syntax passed for 26 README/deployment examples; `git diff --check` and
  `git diff --cached --check` passed; IDE selected-file build reported no problems.
- Unrun: actual PostgreSQL-backed `--with-tests` publishing workflow (it would push after verification), image
  publication/pull, public-CA validation, and genuine different-binary upgrade. No image was pushed. Local Compose
  rehearsal evidence remains unchanged.
- Blockers/next action: establish Strolch snapshot provenance, authenticate and publish to `repo.strolch.li/intruvia`,
  verify pulling the published image, and complete remaining release acceptance, including a genuine different-binary
  upgrade, before marking task 023 DONE.

### 2026-11-16 — task 024 started

- Junie: TODO → IN_PROGRESS. Verified tasks 001–022 are DONE and task 024 depends only on completed task 022; task 023
  remains independently BLOCKED. Read the specification, backlog/status, Intruvia `AGENTS.md`, and required Strolch
  `AGENTS.md` and linked guidelines. Existing staged and unstaged README/deployment/tarball edits are preserved. No
  commit, tag, push, GitHub release or Mastodon post is authorized during implementation verification. Counts: DONE
  22/TODO 0/IN_PROGRESS 1/BLOCKED 1; current task 024, next task 023 after its blockers are addressed.

### 2026-11-16 — task 024 completed

- Junie: IN_PROGRESS → DONE. Dependency 022 is DONE; task 023 remains independently BLOCKED. Counts: DONE 23/TODO
  0/IN_PROGRESS 0/BLOCKED 1; current task none, next task 023 after its blockers are addressed.
- Changes: added the explicit-approval GitHub release/Mastodon runner, five-POM version helper, isolated
  publication-double test harness, and [operator procedure](GITHUB_RELEASE.md); README links to the guide.
  `ApplicationIT`, `FirstStartProvisionerIT` and `SchemaBootstrapRunnerIT` now find the packaged application JAR from
  the Maven version supplied by Failsafe, so release versions other than 0.0.1 can pass verification. Existing
  staged/unstaged README, deployment and tarball changes were preserved. No commit, remote tag/push, GitHub release, or
  Mastodon post was made.
- `bash -n scripts/create-github-release.sh scripts/test-github-release.sh` — exit 0. The first
  `bash scripts/test-github-release.sh` run failed because the out-of-sync fixture's bare remote had no `HEAD -> main`;
  the fixture was corrected and the complete rerun exited 0. Local bare remotes and fake `gh`/`curl` verified successful
  release/tag/SNAPSHOT/post order, changed and equal-current release versions, dirty/out-of-sync worktrees, local/remote
  existing tags, wrong approval, and verification/branch-push/tag-push/GitHub/SNAPSHOT-push/Mastodon failures with
  recovery messages. `python3 scripts/update-maven-reactor-version.py check .` — exit 0, root version `0.0.1` and all
  four module parents consistent.
- Release-version Maven verification first exposed five failures/errors caused by hard-coded `intruvia-app-0.0.1.jar`
  test paths at POM version 0.0.2; this failure is retained here and was fixed with the Failsafe-provided project
  version, without weakening tests. Targeted retry
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH "$verify_root/scripts/verify-postgresql.sh" -o -Dit.test=ApplicationIT,FirstStartProvisionerIT,SchemaBootstrapRunnerIT`
  on an isolated 0.0.2 copy — exit 0, all 9 tests passed. Full retry with the same Java/PATH prefix and
  `"$verify_root/scripts/verify-postgresql.sh" -o` — exit 0, all five Maven modules SUCCESS; **54 PostgreSQL integration
  tests, zero failures/errors/skips** (PostgreSQL 18.6). The original repository `target/` was not cleaned or
  overwritten.
- `git diff --check` — exit 0. External publication checks intentionally unrun: no real GitHub push/release or Mastodon
  post. Task 023's registry publication/pull, Strolch provenance and different-binary upgrade remain blocked; this task
  does not claim or clear them.

### 2026-11-16 — task 023 resumed for Strolch release validation

- Junie: BLOCKED → IN_PROGRESS per user request to validate Strolch `2.8.0-1` and remove obsolete snapshot-related
  documentation. Task 022 and task 024 are DONE; task 023 dependencies are satisfied. Counts: DONE 23/TODO 0/IN_PROGRESS
  1/BLOCKED 0; current task 023, no next task while validation is active.
- Read the required Strolch and Intruvia guidelines, specification, numbered backlog and status ledger. Initial Intruvia
  worktree was clean. Strolch source root POM declares `2.8.0-1`; Intruvia's root POM still used `2.8.0-SNAPSHOT` and
  the probe pinned a timestamped snapshot, both through the snapshots repository. No implementation or documentation
  edits had been made yet at this point in the attempt.
- Scope: verify official release repository/artifact identity and upstream release/PAT history; switch current
  dependency resolution to the release, run the planned compatibility and PostgreSQL checks, and update current docs
  while preserving historical run records. Registry publication/pull, a real different-binary upgrade, public CA/DNS,
  rootless UID mapping and power-loss checks are not authorized or claimed by this resumption.

### 2026-11-16 — task 023 release validated; deployment remains blocked

- Junie: IN_PROGRESS → BLOCKED. Counts: DONE 23/TODO 0/IN_PROGRESS 0/BLOCKED 1; current task none, next task 023 after
  its external deployment blockers are addressed. Task 023 dependencies remain satisfied; release validation is complete
  but the Compose deployment acceptance is not.
- Changes: pinned the root and probe POMs to Strolch `2.8.0-1`, configured `strolch-releases`, and disabled snapshots.
  Updated README, administrator/developer deployment guides, GitHub release guidance, `next-task.sh`, runtime-baseline
  architecture and this acceptance/ledger record. Preserved historical snapshot logs/checksums; added published release
  JAR manifest (historical output retained in Git history).
- Provenance: Strolch tag `2.8.0-1` has a good signature at commit `f5413cf19025f7ddb39517a4bf203dd1402388ba`. The
  source-reviewed baseline and upstream PAT persistence commits `ffe14854e56bcf6f1a319d10bbada4925ef62088` /
  `65393890d5a1e2b0902a1a9fc0b4d113371e87c6` are ancestors. Fresh Maven resolution fetched all six Strolch artifacts
  from `https://repo.strolch.li/repository/strolch-releases/`; packaged JARs match their hashes.
- Verification: cold-cache dependency resolution succeeded; the Java 25.0.5 probe passed 2/2 tests, and all five modules
  plus 54 PostgreSQL integration tests passed on PostgreSQL 18.6. From the isolated build copy,
  `sha256sum -c /home/eitch/src/git/intruvia/docs/verification/strolch-2.8.0-1.sha256` passed. Full IDE rebuild
  succeeded with no problems; `bash -n next-task.sh` and `git diff --check` passed.
- Failed/qualified checks: an initial default-cache build passed tests but four of six same-coordinate local JARs
  differed from the published release, so that run is not accepted as release evidence; rebuilding with a fresh Maven
  repository matched all six. An attempted `/dev/null` Maven settings file was rejected before resolution; the release
  fetch succeeded with Maven's bundled neutral settings. No failures remained in the cold-cache probe or PostgreSQL
  suite.
- Unrun/blockers: no registry login/publication or `docker compose pull` of an Intruvia image; no genuine
  different-binary upgrade. Public DNS/CA issuance, rootless UID mapping and power-loss checks also remain unrun.
  Required next action: release owner authorizes and publishes the versioned image, verifies its pull, and completes the
  remaining task 023 acceptance checks. No image was pushed or release claimed.

### 2026-11-16 — task 023 resumed for published image validation

- Junie: BLOCKED → IN_PROGRESS per user report that `repo.strolch.li/intruvia:0.0.1` has been pushed. Tasks 022 and 024
  are DONE; task 023 dependencies are satisfied. Counts: DONE 23/TODO 0/IN_PROGRESS 1/BLOCKED 0; current task 023, no
  next task while validation is active.
- Initial working-tree check: `git status --short` and `git diff --check` produced no output. Prior Java 25 probe and
  PostgreSQL results remain evidence for the released Strolch/runtime, not for the published container.
- Scope: pull and inspect the exact image, audit embedded Strolch JAR identities, verify the sanitized archive and run
  the existing isolated Compose rehearsal against the published image where feasible. No image build/push or claim of a
  different-binary upgrade is authorized.

### 2026-11-16 — task 023 published image validated; deployment remains blocked

- Junie: IN_PROGRESS → BLOCKED. Tasks 022 and 024 are DONE and task 023's dependency is satisfied. Counts: DONE 23/TODO
  0/IN_PROGRESS 0/BLOCKED 1; current task none, next task 023 after its remaining acceptance blockers are addressed.
- Changes: updated the Compose rehearsal to accept a pre-pulled image via `INTRUVIA_REHEARSAL_IMAGE`, leave that image
  untouched during cleanup, include the developer guide in the archive allowlist, and label its synthetic same-binary
  replacement accurately. Updated acceptance, developer deployment and GitHub source-release guidance; historical
  snapshot and local-image evidence remains unchanged.
- Registry and image audit: the first Compose pull attempt exited 1 because required values in `.env.example` are blank.
  Retried with disposable command-scoped placeholders using
  `INTRUVIA_IMAGE=repo.strolch.li/intruvia:0.0.1 INTRUVIA_DB_PASSWORD=pull-check-unused POSTGRES_ADMIN_PASSWORD=pull-check-unused INTRUVIA_PUBLIC_ORIGIN=https://localhost:8443 docker compose --env-file deployment/.env.example -f deployment/compose.yaml pull app` —
  exit 0. Image ID/digest: `sha256:3a43db5706491af084c3892b24860db6a4d8c6e7cff4ee16a07ea597e5035406`, Linux/amd64,
  UID/GID 10001. All 96 libraries were compared to the assembled distribution; all six Strolch JARs passed the `2.8.0-1`
  release manifest, and app JAR SHA-256 `12d637cdcee13a6a0927aec2b52a15fecbb18c90169cb3b946e5eccc112ff260` matched the
  current package.
- Acceptance: `scripts/test-deployment-tarball.sh` — exit 0. The isolated published-image Compose rehearsal exited 0;
  sanitized archive hash `f593dc5358e45e00247e9da721b7fe0f78676c8f5406520745d4f622e26db783`; both isolated projects
  passed HTTPS/WSS, viewer/PAT, ingestion, restart, port/security and matching DB/runtime restore checks. The simulated
  upgrade only adds a label to the same binaries. Full output was captured at session scratch path
  `/tmp/junie-session-261116-090008-11qu/.output.txt`; it is not a distributable project artifact.
- Failures/unrun: the initial Compose pull parse failure was corrected; no other rehearsal checks failed. No explicit
  `docker login` or push was run. A different-binary upgrade, public DNS/CA issuance, rootless UID mapping and
  power-loss behavior remain unrun; the successful local rehearsal does not satisfy those checks. Next action: run a
  genuine upgrade with a distinct application binary and complete the remaining release acceptance checks before marking
  task 023 DONE.
- Final verification: `git diff --check` — exit 0;
  `bash -n scripts/build-deployment-tarball.sh scripts/test-deployment-tarball.sh` — exit 0; Python AST parse and
  24-task ledger count/status assertion — passed (DONE 23, TODO 0, IN_PROGRESS 0, BLOCKED 1). Specification/backlog
  scope unchanged. No published application image was built or pushed; only uniquely tagged temporary rehearsal images
  were built and cleaned up.

### 2026-11-16 — task 023 resumed for 0.0.2 upgrade validation

- Junie: BLOCKED → IN_PROGRESS per user authorization to create a new `0.0.2` candidate rather than replace `0.0.1`.
  Counts: DONE 23/TODO 0/IN_PROGRESS 1/BLOCKED 0; current task 023, no next task while validation is active.
- Registry check: `docker manifest inspect repo.strolch.li/intruvia:0.0.2` returned `no such manifest`; the `0.0.1`
  manifest is available. The build environment provides Maven 3.10.0, Java 25.0.5 and Docker 29.9.3 through the SDKMAN
  Java/Maven paths and Docker.
- Scope: use an isolated copy under `target`, change only its five reactor POM versions to `0.0.2`, run
  `build-and-push-docker.sh --with-tests`, then pull/audit the candidate and rehearse upgrade from `0.0.1`. The
  checkout's POM versions and existing working changes remain untouched.

### 2026-11-16 — task 023 completed after 0.0.2 upgrade validation

- Junie: IN_PROGRESS → DONE after the published candidate upgrade and remaining required acceptance checks passed. Tasks
  001–024 are DONE; counts: DONE 24/TODO 0/IN_PROGRESS 0/BLOCKED 0; current task none, next task none.
- Built and pushed `repo.strolch.li/intruvia:0.0.2` from the isolated `target/intruvia-deployment-0.0.2-validation` copy
  after changing only that copy's five reactor POM versions.
  `cd target/intruvia-deployment-0.0.2-validation && JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH ./build-and-push-docker.sh --with-tests` —
  exit 0; five Maven modules and all 54 PostgreSQL integration tests passed. The project checkout remains at POM version
  `0.0.1`.
- Registry evidence: `docker pull repo.strolch.li/intruvia:0.0.2` — exit 0. Candidate OCI index/image ID
  `sha256:ad9e1e72e7384918bcf1af98064043ef7f19fb345e7f287327ccc0b90ae91660`; Linux/amd64 manifest
  `sha256:48db4740f82df8c9bad99a953012a542e4c6e3074fbeb49e042ff798b990a864`; baseline `0.0.1` index
  `sha256:3a43db5706491af084c3892b24860db6a4d8c6e7cff4ee16a07ea597e5035406`, manifest
  `sha256:ef99daa17c5ca3367d9dc38babfedf3251a8b983dd8aeb8001f89ee0592e7d4f`. Both are Linux/amd64, user `10001:10001`;
  all 96 embedded libraries match their assembled distributions and the six candidate Strolch JARs pass the
  published-release manifest.
- Upgrade acceptance: the isolated Compose upgrade rehearsal exited 0. Baseline/candidate app JAR hashes
  `12d637cdcee13a6a0927aec2b52a15fecbb18c90169cb3b946e5eccc112ff260` /
  `b11c6056cb2fe63ff5149b8f49ca87668ea8cb132dbf823a15eb4a15d645f25c`; the 22 `.class` entries are identical, so this
  validates a packaging/version upgrade, not changed code or schema migration. The `0.0.2` archive checksum is
  `980b5eceee4f0a03ece6de21c03c376d944f32c0d3141e160d1f21f1403f2fcb`; persisted event/receipt, PAT validity/revocation,
  login/WSS, database startup fingerprint, runtime secrets, credentials and coordinated restore passed.
  `scripts/test-deployment-tarball.sh` and required shell syntax checks passed.
- Compatibility: the isolated rehearsal with the baseline image exited 0; the label-only fallback and restore path
  passed without being called a real app-binary upgrade.
- Failures and limits: a first rehearsal assertion compared all database rows after request-side duplicate
  ingestion/login and failed; the startup snapshot was moved before those requests and the exact request-side row
  difference was not isolated. A negative same-JAR candidate check exited 1 as expected before Compose startup. Public
  DNS/CA, rootless UID mapping and power-loss behavior remain unrun; the local Docker daemon did not report the
  `name=rootless` security option. No source provenance or future tag immutability is inferred from the image digest.
  Specification and numbered backlog scope unchanged.
- Final checks: full IDE project rebuild — success, no problems; Python AST parse — passed; `git diff --check` — exit 0;
  ledger totals and task statuses — DONE 24, TODO 0, IN_PROGRESS 0, BLOCKED 0.

### 2026-11-16 — task 024 reopened for release-type correction

- Junie: DONE → IN_PROGRESS at the user's request. Dependency 022 remains DONE; no other task is active. Counts: DONE
  23, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 024, next task none.
- Scope: replace the unified release workflow's `updated` type with `patch`, update its regression tests and operator
  guide, and verify without external publication. Existing task 023 deployment evidence is unaffected.
- Initial `git status --short` — exit 0, clean worktree. Prior task 024 source-release evidence remains historical and
  is not replaced.

### 2026-11-16 — task 024 release-type correction completed

- Junie: IN_PROGRESS → DONE. Counts: DONE 24, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none. Dependency
  022 remains DONE; task 023 deployment evidence is unaffected.
- Changes: `scripts/release.sh` now prompts for and accepts `patch` rather than `updated`;
  `scripts/test-unified-release.sh` verifies plain and SNAPSHOT patch increments and rejects the old type before release
  actions; `docs/RELEASE.md` documents the corrected selection.
- Reproduction: `bash scripts/test-unified-release.sh` before the fix — exit 1, because `patch` was rejected. After the
  fix, `bash -n scripts/release.sh scripts/test-unified-release.sh && bash scripts/test-unified-release.sh` — exit 0;
  `bash -n scripts/create-github-release.sh scripts/test-github-release.sh && bash scripts/test-github-release.sh` —
  exit 0.
- Unrun: real PostgreSQL-backed verification and external publication; the modified release selection was exercised with
  isolated Git repositories and publication doubles, without a real release, image push, GitHub release or Mastodon
  post. Prior source-release and deployment acceptance evidence remains historical.

### 2026-11-17 — task 023 reopened for deployment-guide correction

- Junie: DONE → IN_PROGRESS at the user's request to simplify the Compose installation instructions. Tasks 022 and 024
  remain DONE; prior task 023 release and upgrade evidence is retained. Counts: DONE 23, TODO 0, IN_PROGRESS 1, BLOCKED
  0; current task 023, no next task while the follow-up is active.
- Scope: replace the embedded Python database-password generator with the specified `0.0.2` download, checksum,
  extraction and OpenSSL commands; remove vague trust-label wording and reconcile the remaining setup steps and
  password-length documentation. No release, image or application changes are in scope.
- Release asset check:
  `curl -fL --max-time 30 https://github.com/eitch/intruvia/releases/download/v0.0.2/intruvia-deployment-0.0.2.tar.gz.sha256` —
  exit 0; the published checksum names `intruvia-deployment-0.0.2.tar.gz` and reports
  `ec569ac0fa98b3758f64554cc12e6819cc91a58285419cef57f1ae480fdd4292`. The release-page extractor failed to parse GitHub
  metadata; the asset itself was reachable.
- Junie: IN_PROGRESS → DONE after the documentation checks passed. Counts: DONE 24, TODO 0, IN_PROGRESS 0, BLOCKED 0;
  current and next task none. Prior task 023 release and upgrade evidence remains unchanged.
- Changes: updated [the deployment guide](DEPLOYMENT.md) with the requested `0.0.2` download/checksum/extraction and
  OpenSSL commands; removed the Python generator and stale 64-character claim; clarified one-time password generation,
  GNU `tar`/`sed` requirements, setup-step numbering, and concrete Docker network access restrictions.
- Verification:
  `curl -fL --max-time 30 https://github.com/eitch/intruvia/releases/download/v0.0.2/intruvia-deployment-0.0.2.tar.gz.sha256` —
  exit 0, checksum `ec569ac0fa98b3758f64554cc12e6819cc91a58285419cef57f1ae480fdd4292`.
  `curl -fsSL --max-time 60 https://github.com/eitch/intruvia/releases/download/v0.0.2/intruvia-deployment-0.0.2.tar.gz | sha256sum` —
  exit 0, matching digest. `git diff --check` — exit 0; guide review found no old Python generator, 64-character
  password claim, or vague trusted-host/network wording.
- Failed/unrun checks: the unprefixed GitHub tag page returned 404 and the release-page extractor failed to parse
  metadata for the `v0.0.2` page; both direct release asset URLs were reachable and the archive digest matched its
  published checksum. Maven/application tests were not run because this was a documentation-only correction. Public
  DNS/CA, rootless UID mapping and power-loss checks remain unrun as previously recorded.

### 2026-11-17 — task 025 started

- Junie: TODO → IN_PROGRESS. Verified tasks 001–024 are DONE and task 025 depends on completed task 023. Preserved
  existing unstaged deployment-guide and status-ledger changes. Counts: DONE 24, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 025, next task none.
- Scope: replace Compose's first-start password file with in-memory credential generation and one-time
  post-initialization display; add a stopped-app runtime-locked reset; preserve initialized installations, standalone
  deployment and legacy password files. The specification and backlog record the security contract; implementation
  verification remains pending.

### 2026-11-17 — task 025 completed

- Junie: IN_PROGRESS → DONE. Counts: DONE 25, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none. Dependency
  023 is DONE. Preserved existing deployment-guide and status-ledger changes; no commit or publication.
- Changes: generate a 256-bit viewer password in memory and hash through the configured Strolch handler; print it once
  after successful initialization. The packaged offline reset uses the runtime lock and protected atomic replacement,
  preserves other users and legacy files, and prints only on success. Docker app logging uses `none`; the guide
  documents an attached one-off first start and reset, logging limitations, standalone compatibility and the lack of a
  compatible published release.
- Checks:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH mvn -B verify`
  with a disposable PostgreSQL 18 database and `INTRUVIA_TEST_DB_URL`, `INTRUVIA_TEST_DB_USERNAME`,
  `INTRUVIA_TEST_DB_PASSWORD` set — exit 0, all five modules and 54 integration tests passed. `FirstStartProvisionerIT`
  verified initial login, no redisplay on restart, lock contention, replacement login and old-password rejection;
  `FirstStartProvisionerTest` verified generation, safe XML replacement and missing/ambiguous viewer rejection.
-
`bash -n scripts/verify-compose-startup.sh && sh -n deployment/reset-viewer-password.sh && scripts/verify-compose-startup.sh` —
exit 0, built a local image, verified attached first-start one-time output, delayed database readiness, app logging
isolation, state-preserving restart and offline reset. The local image was cleaned up.
`mvn -B -pl intruvia-app -am -Dtest=FirstStartProvisionerTest -Dsurefire.failIfNoSpecifiedTests=false test` with the
Java/Maven paths above — exit 0, six tests. IDE selected-file build succeeded; shell syntax and `git diff --check`
passed.
- Failed checks corrected: an initial targeted Maven command failed because the test filter matched no tests in
  dependency modules; the corrected reactor filter passed. The first attached Compose smoke using
  `docker compose up app` did not show the password with the `none` logging driver; the guide and smoke now use the
  verified attached `docker compose run` path.
- Unrun: publication or pull of an image containing task 025, public DNS/CA, rootless UID mapping and power-loss
  validation. The published `0.0.2` image predates the change; no compatible released version is claimed.

### 2026-11-17 — task 026 started

- Junie: TODO → IN_PROGRESS. Verified tasks 001–025 are DONE and task 026 depends on completed tasks 023 and 025.
  Counts: DONE 25, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 026, next task none.
- Scope: allow valid HTTP viewer origins for local/private testing without certificates, preserve HTTPS and exact
  Origin/CSRF checks, choose Secure cookies by scheme, and write actionable secret-safe startup/provisioning diagnostics
  to the protected persistent application log. Preserve fail-closed state and keep the one-time password out of
  persistent logs.
- Existing deployment contract: Compose mounts `app_logs` at `/var/log/intruvia` and sets Docker's app logging driver to
  `none`; implementation and documentation must use that boundary rather than persisting console output.
- Verification pending; no implementation files have been changed.

### 2026-11-17 — task 026 completed

- Junie: IN_PROGRESS → DONE. Dependencies 023 and 025 are DONE; counts: DONE 26, TODO 0, IN_PROGRESS 0, BLOCKED 0;
  current and next task none. No release, image push or changes to the user's deployment/runtime/database.
- Changes: validated exact HTTP/HTTPS origins, including rejection of empty ports, and retained scheme-dependent
  session-cookie security and Origin/CSRF checks. Added stage-specific bounded protected startup diagnostics with safe
  nested details and stack locations; raw exception messages and one-time passwords are not persisted. Documented HTTP
  risks, TLS responsibility, log inspection and recovery.
- Final PostgreSQL-backed verification: started disposable `postgres:18-bookworm` bound to `127.0.0.1:32832`, then ran
  `docker run --rm --network host --user "$(id -u):$(id -g)" --mount type=bind,source=/home/eitch/src/git/intruvia,target=/workspace --mount type=bind,source=/home/eitch/.m2,target=/tmp/m2 --workdir /workspace --env MAVEN_CONFIG=/tmp/m2 --env INTRUVIA_TEST_DB_URL=jdbc:postgresql://127.0.0.1:32832/intruvia_test --env INTRUVIA_TEST_DB_USERNAME=intruvia_test --env INTRUVIA_TEST_DB_PASSWORD=intruvia_test maven:3.10.0-eclipse-temurin-25 mvn -B -s /tmp/m2/settings.xml -Dmaven.repo.local=/tmp/m2/repository clean verify` —
  exit 0; all five modules, 55 PostgreSQL integration tests, and all unit tests passed. `FirstStartProvisionerIT`
  checked malformed-origin and bad-password process failures and protected log canaries, initialization/restart and
  HTTPS login; `ViewerSessionIT` exercised HTTP login/cookies and existing HTTPS/session/Origin/CSRF coverage. The
  disposable container was removed.
- After a final safe-nested-diagnostic refinement,
  `docker run --rm --user "$(id -u):$(id -g)" --mount type=bind,source=/home/eitch/src/git/intruvia,target=/workspace --mount type=bind,source=/home/eitch/.m2,target=/tmp/m2 --workdir /workspace --env MAVEN_CONFIG=/tmp/m2 maven:3.10.0-eclipse-temurin-25 mvn -B -s /tmp/m2/settings.xml -Dmaven.repo.local=/tmp/m2/repository -pl intruvia-app -am -Dtest=FirstStartProvisionerTest,ViewerConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false test` —
  exit 0; 8 app and 1 origin tests passed. IDE project build passed without problems.
- Compose:
  `INTRUVIA_IMAGE=intruvia:test INTRUVIA_PUBLIC_ORIGIN=http://localhost POSTGRES_ADMIN_USERNAME=admin POSTGRES_ADMIN_PASSWORD=dummy INTRUVIA_DB_NAME=intruvia INTRUVIA_DB_USERNAME=intruvia INTRUVIA_DB_PASSWORD=dummy docker compose -f deployment/compose.yaml config --quiet` —
  exit 0.
  `docker run --rm --network none --env INTRUVIA_PUBLIC_ORIGIN=http://localhost --mount type=bind,source=/home/eitch/src/git/intruvia/deployment/Caddyfile,target=/etc/caddy/Caddyfile,readonly caddy:2 caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile` —
  exit 0; Caddy confirmed HTTP-only. `git diff --check` — exit 0.
- Failed checks fixed: the new empty-port regression initially failed; raw exception causes initially failed existing
  SQL/bootstrap confidentiality assertions, and were isolated from ordinary stack traces. One full run failed
  `OperationalLoggingTest` because no compressed archive was found;
  `mvn -B -s /tmp/m2/settings.xml -Dmaven.repo.local=/tmp/m2/repository -pl intruvia-app -am -Dtest=OperationalLoggingTest -Dsurefire.failIfNoSpecifiedTests=false test`
  in the same Maven image passed, as did both later full verifications. No assertion was weakened.
- Unrun: a rebuilt Compose image/end-to-end browser rehearsal and release/push were not performed; the currently
  published image does not contain this fix. The last full Maven run preceded the final nested-message refinement, which
  was covered by the targeted tests and IDE build.

### 2026-11-19 — task 023 reopened for Compose database authentication

- Junie: DONE → IN_PROGRESS at the user's request to fix `docker compose run --rm --no-deps -T app` failing with
  `Unable to verify PostgreSQL database safety`. Task 022 remains DONE and dependency 023 is satisfied. Historical task
  023 release/upgrade and task 024–026 evidence remains unchanged. Counts: DONE 25, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 023, no next task while active.
- Reproduction supplied with the issue: the Compose database healthcheck authenticates to `127.0.0.1`, which can use
  PostgreSQL's trusted loopback rule, while the app connects to service `db` and must authenticate through network host
  rules. A wrong application password can therefore appear healthy and then fail startup. The existing startup
  diagnostic lacks a safe, actionable authentication-specific message.
- Scope: use the Compose database service address for readiness checks, identify PostgreSQL authentication SQLSTATEs
  with fixed secret-safe diagnostics, test network authentication and wrong-password health behavior in disposable
  resources, and document existing-volume credential persistence and safe operator recovery. No database volume,
  credential, running app, runtime or published image is changed.
- At reopening, verification was pending and no implementation files had yet been edited. The next eligible work was the
  task 023 authentication follow-up.

### Task 023 Compose auth fix completed (2026-11-19)

- Junie: IN_PROGRESS → DONE after the follow-up acceptance passed. Tasks 022 and 024–026 remain DONE, and the historical
  task 023 release/upgrade evidence above and in prior execution entries is retained. Counts: DONE 26 / 26, TODO 0,
  IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: the Compose database healthcheck and disposable network smoke now authenticate to host `db`; database
  authentication SQLSTATEs `28000`/`28P01` produce a fixed diagnostic naming standalone and Compose setting keys without
  retaining SQL exception details. Added direct wrong-password and Compose retained-volume health/app-start rejection
  checks. Documented `.env` persistence and safe interactive role-password repair without deleting the database volume.
- Pre-fix reproduction:
  `JAVA_HOME=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem PATH=/home/eitch/.sdkman/candidates/java/25.0.5.0+8-tem/bin:/home/eitch/.sdkman/candidates/maven/3.10.0/bin:$PATH scripts/verify-postgresql.sh -Dit.test=DeploymentDatabaseIT,FirstStartProvisionerIT` —
  exit 1 as expected; authentication failures still exposed only the generic safety-verification message. After the fix,
  the same command — exit 0 on PostgreSQL 18.7; `DeploymentDatabaseIT` (6 tests) and `FirstStartProvisionerIT` (3 tests)
  passed, all five Maven modules built, and 19 app unit tests passed.
- `scripts/verify-compose-postgres.sh` — exit 0; initialization, dedicated role, SCRAM and intentionally wrong-password
  network authentication checks passed. `scripts/verify-compose-startup.sh` — final run exit 0 against local image
  `sha256:f63cd318bbaf62c282fea862316095b400b66f478bb878ba2897c1011ee85bc0`; normal delayed initialization, app startup,
  restart and offline password reset passed, then the retained test volume became unhealthy with the wrong `.env`
  password and Compose blocked dependent app startup. Temporary image, containers, network and volumes were cleaned up.
- Failed check retained: the first Compose startup smoke exited 1 because its test-only healthcheck override set
  `start_period: 0s`, marking the intentionally delayed 10-second database initialization unhealthy. Restored a
  30-second start grace and extended the deliberate wrong-password wait to 60 seconds; subsequent Compose smoke runs
  passed.
- Final checks: `bash -n scripts/verify-compose-postgres.sh scripts/verify-compose-startup.sh` — exit 0;
  `INTRUVIA_IMAGE=intruvia:test INTRUVIA_PUBLIC_ORIGIN=http://localhost POSTGRES_ADMIN_USERNAME=admin POSTGRES_ADMIN_PASSWORD=dummy INTRUVIA_DB_NAME=intruvia INTRUVIA_DB_USERNAME=intruvia INTRUVIA_DB_PASSWORD=dummy docker compose -f deployment/compose.yaml config --quiet` —
  exit 0; `git diff --check` — exit 0.
- Unrun/not changed: no unfiltered full PostgreSQL integration suite, published image build/push or release was
  performed. No user database, credential, running app, runtime or published image was accessed or changed; only
  isolated disposable test resources were used.

### 2026-11-19 — task 027 started

- Junie: TODO → IN_PROGRESS. Verified tasks 023 and 024 are DONE and task 027 depends on both. Counts: DONE 26, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 027, next task none.
- Scope: publish one built image as major, minor and full-version tags from both Docker publication workflows; preserve
  version qualifiers on every tag and never use `latest`. Keep unified-release full-version immutability preflight and
  report already completed tag pushes after a partial failure.
- Initial `git status --short` — exit 0, clean worktree. Implementation and acceptance checks pending; no image was
  built or pushed.

### 2026-11-19 — task 027 completed

- Junie: IN_PROGRESS → DONE after the version-tagging acceptance checks passed. Tasks 001–027 are complete; counts: DONE
  27 / 27, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none. Dependencies 023 and 024 are DONE.
- Changes: `scripts/release-config.sh` strictly derives the major, major.minor and full-version Docker tags, preserving
  qualifiers on all three. `build-and-push-docker.sh` and `scripts/release.sh` build once, tag aliases and push every
  reference; no path creates or pushes `latest`. The unified workflow keeps its full-version registry preflight and
  reports successful earlier pushes on a later failure. Updated `README.md` and `docs/RELEASE.md` with the tag policy
  and partial-recovery guidance.
- Verification:
  `bash -n build-and-push-docker.sh scripts/release-config.sh scripts/release.sh scripts/test-release-workflow.sh scripts/test-unified-release.sh` —
  exit 0. `scripts/test-release-workflow.sh` — exit 0; stable and `-SNAPSHOT` three-tag publication, no `latest`,
  invalid versions, and tag/push failures verified with Docker doubles. `bash scripts/test-unified-release.sh` — exit 0;
  major/minor/full release tags, full-version preflight, tag failure and partial-push reporting verified with isolated
  Git repositories and publication doubles.
- Additional checks: `source scripts/release-config.sh && printf '%s\n' "${INTRUVIA_IMAGE_REFERENCES[@]}"` — exit 0;
  current `0.0.7-SNAPSHOT` POM derived `repo.strolch.li/intruvia:0-SNAPSHOT`, `repo.strolch.li/intruvia:0.0-SNAPSHOT`,
  and `repo.strolch.li/intruvia:0.0.7-SNAPSHOT`. `git diff --check` — exit 0.
- Test corrections: the first standalone run exposed a stale invalid-version fixture still substituting the prior
  `2.3.4-test` version; the first unified run exposed expected logs that omitted the new local alias tags. Both fixtures
  were corrected, and both complete suites passed afterward. The final status-ledger edit caused `git diff --check` to
  exit 2 with `docs/INTRUVIA_BACKLOG_STATUS.md:865: new blank line at EOF`; the extra blank line was removed before
  final whitespace verification.
- Unrun/not changed: no actual Docker image build, registry push, unified release, PostgreSQL/Maven suite, or GitHub
  publication was performed. All workflow tests used isolated fixtures and command doubles; no user runtime or published
  image was accessed or changed.

### 2026-11-19 — task 027 reopened for stable `latest` tag

- Junie: DONE → IN_PROGRESS at the user's request to publish `latest` for fixed versions while ensuring SNAPSHOT
  versions never receive it. Tasks 023 and 024 remain DONE and satisfy task 027 dependencies. Counts: DONE 26 / 27, TODO
  0, IN_PROGRESS 1, BLOCKED 0; current task 027, next task none.
- Prior task 027 implementation, tests and completion evidence above are retained. Updated scope: add and push `latest`
  for non-SNAPSHOT versions in both standalone and unified release workflows; keep all three version-derived tags; omit
  `latest` for case-insensitive `-SNAPSHOT` suffixes. Verification pending; no actual image build or publication is
  authorized.

### 2026-11-19 — task 027 stable `latest` tag follow-up completed

- Junie: IN_PROGRESS → DONE after the follow-up acceptance checks passed. Counts: DONE 27 / 27, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task none. Dependencies 023 and 024 remain DONE; earlier task 027 completion evidence
  above is retained.
- Changes: shared tag derivation now appends `latest` to the three version-derived tags unless the version ends in
  `-SNAPSHOT` (case-insensitive). Both workflows tag and push `latest` last for eligible versions; unified full-version
  preflight and completed-push reporting remain intact. README and release guidance document `latest` mutability and
  recovery.
- Verification:
  `bash -n build-and-push-docker.sh scripts/release-config.sh scripts/release.sh scripts/test-release-workflow.sh scripts/test-unified-release.sh` —
  exit 0. `scripts/test-release-workflow.sh` — exit 0; stable, qualified non-SNAPSHOT, standard and mixed-case SNAPSHOT
  tag sets, order, and latest tag/push failures passed with command doubles. `bash scripts/test-unified-release.sh` —
  exit 0; four-tag stable publication, full-version preflight, tag failure and latest partial-push reporting passed in
  isolated repositories.
- Additional checks: `source scripts/release-config.sh && ... intruvia_image_tags_for_version 0.0.8 ...` — exit 0,
  stable tags `0`, `0.0`, `0.0.8`, `latest`; current `0.0.7-SNAPSHOT` POM tags are `0-SNAPSHOT`, `0.0-SNAPSHOT`,
  `0.0.7-SNAPSHOT`, without `latest`. `git diff --check` — exit 0.
- Test correction retained: the first unified suite rerun failed because bundle/branch/tag failure expectations omitted
  the new local `latest` tag step. Updated those expected logs; the complete suite passed on rerun. No assertion was
  weakened.
- Unrun/not changed: no actual Docker image build, registry push, unified release, Maven/PostgreSQL suite, or GitHub
  publication was performed. All workflow tests used isolated fixtures and command doubles; no user runtime or published
  image was accessed or changed.

### 2026-11-19 — task 023 reopened for local bind storage

- Junie: DONE → IN_PROGRESS at the user's request to avoid Compose named volumes and include ready-to-use local storage
  directories in the extracted bundle. Dependency 022 remains DONE; prior task 023 release, upgrade,
  database-authentication and guide evidence is retained. Counts: DONE 26 / 27, TODO 0, IN_PROGRESS 1, BLOCKED 0;
  current task 023, no next task while active.
- Scope: replace Compose named volumes with protected bundle-relative bind directories, prepare application directory
  ownership before service startup, extend archive and Compose first-start/restart/persistence checks, document previous
  named-volume migration, and update the specification/backlog contract. Preserve standalone deployment and do not alter
  existing installations or published artifacts.
- Initial `git status` was clean; this follow-up changes only the source bundle and documentation, not any existing
  Compose service, volume, database, runtime or published image.

### 2026-11-19 — task 023 local bind-storage follow-up completed

- Junie: IN_PROGRESS → DONE after the follow-up acceptance checks. Dependency 022 remains DONE; prior task 023 evidence
  is retained. Counts: DONE 27 / 27, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: Compose persistent state now uses protected local bind directories included empty in the extracted archive; a
  one-shot initializer prepares application runtime/log/secret directory ownership. Archive and extracted Compose checks
  cover the mount type, directory modes, first start, restart and persistence. Deployment and recovery guidance
  documents safe offline copying of previous named volumes, and project specification/backlog requirements are aligned.
- Verification:
  `for script in scripts/build-deployment-tarball.sh scripts/test-deployment-tarball.sh scripts/verify-compose-startup.sh; do bash -n "$script" || exit; done` —
  exit 0; `bash scripts/test-deployment-tarball.sh` — exit 0, including checksums, allowlisted archive contents,
  packaged empty directories and protected modes; `bash scripts/verify-compose-startup.sh` — exit 0, including fresh
  extracted bind mounts, first start, restart and persistent app/database data; IDE project build — successful with no
  problems; `git diff --check` — exit 0.
- Failed/unrun checks: `mvn -B -o verify` could not start (exit 127, `mvn: command not found`); the IDE build passed. No
  live legacy-volume migration or release/image publication was performed, and no existing installation was changed.

### 2026-11-19 — task 024 reopened for optional release verification

- Junie: DONE → IN_PROGRESS at the user's request to make release verification/tests opt-in by default. Dependency 022
  remains DONE; previous task 024 acceptance evidence is retained. Counts: DONE 26 / 27, TODO 0, IN_PROGRESS 1, BLOCKED
  0; current task 024, no next task while active.
- Scope: default the unified release to a fresh `mvn clean package -DskipTests` build, keep PostgreSQL-backed
  verification available through `--with-tests`, and preserve release preflights, explicit approval, publication
  ordering and recovery behavior. No actual release or publication is authorized.

### 2026-11-19 — task 024 optional release verification completed

- Junie: IN_PROGRESS → DONE after the follow-up checks passed. Dependencies 022 and 023 remain DONE; prior task 024
  evidence is retained. Counts: DONE 27 / 27, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: `scripts/release.sh` defaults to rebuilding with `mvn clean package -DskipTests` and accepts `--with-tests`
  for PostgreSQL-backed verification. The isolated release regression covers both modes, invalid options and
  packaging/verification failure short-circuiting. `docs/RELEASE.md` and task 024 acceptance criteria now explain the
  default, opt-in and requirement that test skipping does not replace release acceptance.
- Verification:
  `bash -n build-and-push-docker.sh scripts/release-config.sh scripts/release.sh scripts/test-release-workflow.sh scripts/test-unified-release.sh` —
  exit 0; `bash scripts/test-unified-release.sh` — exit 0, covering default packaging, opt-in PostgreSQL verification,
  invalid options and failure short-circuiting in isolated repositories; `bash scripts/test-release-workflow.sh` — exit
  0; IDE project build — successful with no problems; `git diff --check` — exit 0.
- Test correction: the first `bash scripts/test-unified-release.sh` run failed because the existing success fixture
  still expected unconditional verification. Updated it to assert the selected build mode; the complete rerun exited 0,
  and no assertion was weakened.
- Unrun/not changed: no actual Docker image build, registry push, unified release, Maven/PostgreSQL verification run,
  GitHub publication or image publication was performed.

### 2026-11-19 — task 023 reopened for first-install administration

- Junie: DONE → IN_PROGRESS at the user's request to make a fresh Compose installation administrable from the UI without
  runtime file edits. Dependency 022 remains DONE; tasks 024–027 remain DONE and prior task 023 deployment, storage,
  authentication and release evidence is retained. The stale task 023 ledger row was reconciled with its prior
  completion before this reopening. Counts: DONE 26 / 27, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 023, no next
  task while active.
- Scope: provision the initial account with administrator and viewer access; provide authenticated, privilege-checked,
  CSRF-protected browser management of viewer users, machine identities and scoped Strolch PATs; persist identity
  mappings safely and reflect updates immediately in ingestion; preserve existing initialized installations without
  automatic privilege elevation. No live deployment, database, runtime or published image is changed.
- Implementation and Maven-backed acceptance checks pending at reopening.

### 2026-11-19 — task 023 first-install administration follow-up blocked

- Junie: IN_PROGRESS → BLOCKED because the required Maven-backed tests cannot run in this environment. Counts: DONE 26 /
  27, TODO 0, IN_PROGRESS 0, BLOCKED 1; task 023 remains the current blocked task, with no next task.
- Changes: fresh Compose provisioning now creates `admin` with `Viewer`, `Admin` and `TokenOperator` roles; the existing
  reset path targets the initial account while retaining the legacy command alias and viewer fallback. Added
  administrator-only REST operations and UI flows for viewer accounts, Producer machines, persistent live identity
  mappings, and one-time ingest-scoped PAT issue/rotation/revocation. Existing initialized installations are not
  promoted or overwritten. Updated deployment guidance, README, specification and backlog; prior task 023/025 evidence
  is retained.
- Verification: IDE project build — successful with no reported problems; Java IDE inspections — no errors; UI IDE
  inspections — no errors in `AdminPage.js`, with weak existing form-field/promise warnings in `app.js`;
  `git diff --check` — exit 0 after correcting one whitespace issue.
- Failed/unrun: `mvn -B -o -pl intruvia-app -Dtest=FirstStartProvisionerTest test` — exit 127, `mvn: command not found`.
  The new PostgreSQL-backed `FirstStartProvisionerIT` and `ViewerSessionIT` administration scenarios, Compose startup
  smoke, and browser interaction smoke remain unrun; no release, image build/push or live deployment was performed.
- Blocker and next action: provide Maven 3.10+ and the required PostgreSQL test service, then run the targeted
  first-start and viewer/admin integration tests (including restart, CSRF, user operations, token scope/revocation and
  live mapping persistence). Resolve any failures before changing task 023 from BLOCKED to DONE.

### 2026-11-20 — task 023 reopened for acceptance retry

- Junie: BLOCKED → IN_PROGRESS at the user's request after the JDK/Maven instructions in `AGENTS.md` were updated. Task
  022 remains DONE and dependencies are satisfied; prior implementation and failed/unrun evidence above is retained.
  Counts: DONE 26 / 27, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 023, no next task while active.
- Scope: retry task 023's pending first-start/admin Maven and PostgreSQL acceptance, plus Compose smoke and browser
  interaction checks where feasible. Preserve the existing implementation and all other working-tree changes; do not
  touch an existing installation or publish an image/release.
- Toolchain verification: OpenJDK 25.0.5 (Temurin), Maven 3.10.0; selected through SDKMAN as required by `AGENTS.md`.

### 2026-11-20 — task 023 first-install administration acceptance completed

- Junie: IN_PROGRESS → DONE after all remaining acceptance checks passed. Counts: DONE 27 / 27, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task none. Earlier task 023 and the previous blocked administration attempt are retained
  above.
- Fixes validated: Strolch account creation generates the user ID, so viewer and machine `UserRep` instances leave it
  unset; Admin account CRUD uses `UserAccessPrivilege`, while PAT target checks retain tuple-aware
  `UserAccessPrivilege`. Browser verification exposed and fixed non-submitting password, machine-identity and
  token-rotation buttons.
- PostgreSQL acceptance: `scripts/verify-postgresql.sh` — exit 0 on PostgreSQL 18.7 with OpenJDK 25.0.5 and Maven
  3.10.0; all five modules and 56 tests passed with no failures, errors or skips. This covers first-start provisioning,
  admin login, user and machine operations, scoped tokens, CSRF/origin boundaries, live mappings and persistence/restart
  checks.
- Browser acceptance: `bash docs/verification/run-deployment-admin-browser.sh` — exit 0; real Jetty/Strolch/PostgreSQL
  fixture and Chromium 157.0.8103.79 passed admin/viewer access, viewer account lifecycle and password login, machine
  creation/mapping, one-time scoped token display, rotation/revocation, machine removal, CSRF headers, and no JavaScript
  errors or external requests. See browser report (historical output retained in Git history).
- Deployment checks:
  `for script in scripts/build-deployment-tarball.sh scripts/test-deployment-tarball.sh scripts/verify-compose-startup.sh docs/verification/run-deployment-admin-browser.sh; do bash -n "$script" || exit; done && bash scripts/test-deployment-tarball.sh && bash scripts/verify-compose-startup.sh` —
  exit 0; archive checksums/allowlist/protected bind directories, Compose fresh start, restart and persistent state
  passed. Full IDE rebuild succeeded with no problems; `git diff --check` passed after this ledger update.
- Corrected failed attempts: initial PostgreSQL admin operations exposed incorrect Strolch privilege policy and
  preassigned user IDs; fixed without weakening assertions. Browser runner initially hit SDKMAN `ZSH_VERSION` under
  nounset and a stale repeated-status wait; both harness issues were fixed, then the complete browser scenario passed.
  No assertions were weakened.
- Unrun/not changed: no browser walkthrough against a published Compose image, live legacy-volume migration, registry
  image build/push, release or production deployment was performed. Only isolated disposable test databases/containers
  were used; no existing installation or user runtime was touched.

### 2026-11-20 — task 028 started

- Junie: TODO → IN_PROGRESS after confirming dependencies 018 and 021 are DONE. Counts: DONE 27 / 28, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 028, no next task while active.
- Scope: clarify development/release availability, reorder deployment documentation around a fresh start and
  easy-to-find troubleshooting, document and package a guarded Fail2ban setup command, and verify secret/action/file
  preservation. No supported release, existing installation, or production deployment is claimed.
- Baseline: `git status --short` was clean before task changes. Implementation and acceptance checks are pending.

### 2026-11-20 — task 028 completed

- Junie: IN_PROGRESS → DONE after the documentation, installer, test and packaging checks passed. Dependencies 018 and
  021 remain DONE. Counts: DONE 28 / 28, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: README and deployment/developer guidance now state that Intruvia is in development with no supported
  installation, compatible published Compose image or installed deployment to upgrade. The Compose happy path
  builds/verifies a local-only bundle, links to troubleshooting before operational/recovery material, and proceeds to
  scoped-token Fail2ban onboarding. Added a guarded default-action jail installer, preserved the manual/custom-action
  path, and included the installer in deployment archives.
- Verification: SDKMAN-initialized `java -version`/`mvn -version` — OpenJDK 25.0.5 and Maven 3.10.0.
  `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` — exit 0, 19 tests passed.
  `bash scripts/test-deployment-tarball.sh` — exit 0, allowlist/checksum/content comparisons including `install.py`
  passed. `PYTHONDONTWRITEBYTECODE=1 python3 integrations/fail2ban/install.py --help` — exit 0.
  `bash -n scripts/build-deployment-tarball.sh scripts/test-deployment-tarball.sh`, interactive token-command syntax
  check, `git diff --check`, and local Markdown link/anchor check over README and three guides — all exit 0. The first
  shell check without SDKMAN initialization reported `java: command not found` (exit 127); sourcing SDKMAN exposed the
  required installed toolchain.
- Regression found and fixed: the first installer `--help` run failed because `argparse` interpreted the literal
  `%(action_)s` as a format placeholder. Escaped the percent in the help text and added
  `test_cli_help_formats_default_action`; the complete 19-test suite and CLI help then passed. No assertion was
  weakened.
- Unrun/not changed: no `mvn clean package`, Docker image build/push, release, live Fail2ban host setup or production
  deployment was performed. The real Fail2ban action smoke requires an unpacked Fail2ban 1.1.0 tree; neither
  `fail2ban-client` nor its Python module is installed here. Existing helper/HTTP/TLS tests passed; no user host, jail,
  token, database or runtime was changed.

### 2026-11-20 — task 028 reopened for deployment-guide revision

- Junie: DONE → IN_PROGRESS at the user's request to remove development-status/version discussion and focus deployment
  instructions on the successful setup path, with edge cases and failures at the end. Dependencies 018 and 021 remain
  DONE; the previous task 028 implementation and verification evidence are retained above. Counts: DONE 27 / 28, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 028, no next task while active.
- Revised scope: make the deployment instructions direct and actionable, correctly generate distinct database
  credentials for a fresh bundle, keep secure setup cautions beside relevant steps, and put recovery/troubleshooting
  after normal deployment and producer onboarding. Preserve the existing guarded Fail2ban setup and manual alternative.
- Review finding: the archive builder leaves `POSTGRES_ADMIN_PASSWORD` and `INTRUVIA_DB_PASSWORD` empty and only inserts
  the image reference; the prior guide text incorrectly said passwords were already generated. No implementation or
  production environment changes were made for this follow-up.

### 2026-11-20 — task 028 deployment-guide follow-up completed

- Junie: IN_PROGRESS → DONE after the revised documentation acceptance passed. Dependencies 018 and 021 remain DONE; the
  initial task 028 evidence and implementation remain recorded above. Counts: DONE 28 / 28, TODO 0, IN_PROGRESS 0,
  BLOCKED 0; current and next task none.
- Changes: deployment instructions now lead with the actionable Compose build, configuration, startup and Fail2ban
  onboarding path; the standalone procedure is clearly an alternative. Fresh blank database passwords are generated as
  distinct private values without terminal output, and reset/recovery/troubleshooting procedures follow the successful
  setup path. Removed development/compatibility availability commentary and corrected the changed standalone anchor.
- Verification: inline Python documentation validation — exit 0; checked local Markdown paths/anchors in seven
  documents, parsed all Bash/shell fenced examples, and executed the documented password setup in a temporary
  fresh-bundle fixture. It produced two distinct 64-character hexadecimal passwords in a mode-`0600` `.env`, then
  refused a second run without changing the file. The Compose → Fail2ban → troubleshooting order and absence of obsolete
  development/version availability language were checked. `git diff --check` — exit 0.
- Unrun/not changed: no Maven build, Docker image/bundle build, live Fail2ban setup or real host deployment was
  performed for this documentation-only follow-up. The initial task's Fail2ban unit tests, archive checks and installer
  CLI verification remain recorded above; no live host configuration was changed.

### 2026-11-20 — task 028 reopened for simplified release deployment

- Junie: DONE → IN_PROGRESS at the user's request to restore the short release-bundle installation flow and remove
  build/Python setup from the user path. Dependencies 018 and 021 remain DONE; all earlier task 028 implementation and
  verification records are retained. Counts: DONE 27 / 28, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 028, no next
  task while active.
- Revised scope: versioned GitHub bundle download and checksum verification; extract, generate the two database
  passwords with OpenSSL, set the public origin, pull the image, start PostgreSQL, run an attached first-start
  provisioning command, then start all services. The first-start command must exit after printing the one-time admin
  password; initialized runs must still serve normally.
- Review finding: `DeploymentEntrypoint` proceeded into the server immediately after first-time provisioning, and the
  Compose smoke test truncated that server with a timeout. Implementation and acceptance checks were pending.

### 2026-11-20 — task 028 simplified release deployment completed

- Junie: IN_PROGRESS → DONE after the release-bundle happy path and first-start lifecycle acceptance passed.
  Dependencies 018 and 021 remain DONE. Counts: DONE 28 / 28, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task
  none. All earlier task 028 evidence remains recorded above.
- Changes: `docs/DEPLOYMENT.md` now leads with the versioned GitHub archive/checksum download, extraction, two
  OpenSSL-generated PostgreSQL passwords, public origin, image pull, database readiness, attached one-time administrator
  provisioning, and the final `docker compose up -d`. No build or Python password-generation step is in the Compose
  happy path. `DeploymentEntrypoint` exits successfully after initial provisioning/password output and lock release;
  initialized starts still run the server. Updated the integration test, packaged Compose smoke, README, initialization
  recovery guide and specification.
- Toolchain: SDKMAN-initialized `java -version` — OpenJDK 25.0.5; `mvn -version` — Maven 3.10.0.
- Regression evidence: before the entrypoint fix,
  `scripts/verify-postgresql.sh -pl intruvia-app -am -Dit.test=FirstStartProvisionerIT` exited 1 as expected;
  `freshInitializationLoginOfflineLockAndRestartPreserveState` failed with `first-start provisioning did not exit` after
  30 seconds. After the fix, the same command exited 0; all five reactor modules built, `FirstStartProvisionerIT` passed
  3 tests, and `intruvia-app` unit tests passed 19 tests with no failures/errors/skips.
- Deployment/package checks: `bash scripts/verify-compose-startup.sh` — exit 0; fresh extracted bundle checksum,
  attached one-time first start, normal `docker compose up -d`, health, restart and offline password reset passed.
  `bash scripts/test-deployment-tarball.sh` — exit 0; bundle contents/checksums passed. Documentation validation — exit
  0; checked local links/anchors and shell syntax in eight documents, release-command ordering, no build/Python setup in
  the Compose happy path, and two distinct 128-bit passwords in a mode-0600 `.env` using the documented OpenSSL/sed
  commands. `bash -n scripts/verify-compose-startup.sh` and `git diff --check` — exit 0.
- Corrected verification harness attempts: an intermediate test edit tried to use `Process` as `AutoCloseable` and
  failed compilation; it was reverted because Java `Process` is not `AutoCloseable`, then the test passed. The first
  documentation-order assertion matched `docker compose up -d` as a prefix of the database command; it was corrected to
  compare exact command lines, and the full documentation validation passed. No assertions were weakened.
- Release limitation: GitHub's public releases API confirms the versioned archive and checksum asset naming pattern, but
  no image or release was built or published in this task. A future release must include this entrypoint change before
  the attached first-start behavior is available from its downloadable bundle; no live deployment was run.

### 2026-12-02 — task 029 interactive terminal follow-up completed

- Junie: DONE → IN_PROGRESS → DONE at the user's request to resolve the reported `/dev/tty` refusal. Dependencies 018,
  023 and 028 remain DONE; task 030 is unchanged. Counts: DONE 30 / 30, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none. Previous completion evidence is retained above.
- Changes: the bootstrap opens `/dev/tty` as separate read-only and write-only streams, avoiding unsupported
  random-access behavior while preserving the PAT-on-standard-input flow. The README now requires an interactive
  shell/SSH session with a controlling terminal. Existing confirmation, installation safeguards, rollback and
  secret-safe diagnostics are unchanged.
- Regression evidence: a new `pty.fork()` test runs the real bootstrap with the PAT on a separate pipe, enters the jail
  and confirmation through its controlling terminal, confirms setup success and verifies the PAT is not echoed. Its
  first post-change run exposed only that the test child used `os._exit()` without flushing captured stdout; explicit
  test-harness flushes fixed that, and the focused regression passed.
- Toolchain: initialized SDKMAN Java 25.0.5.0+8-tem and Maven 3.10.0; `java -version` reported OpenJDK 25.0.5 and
  `mvn -version` reported Maven 3.10.0 with that JDK.
- Final checks: `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` — exit 0, 38
  tests passed;
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0,
  3/3 tests passed; `bash scripts/test-deployment-tarball.sh` — exit 0; `git diff --check` — exit 0; IDE incremental
  build — success, no problems.
- Unrun: live Fail2ban smoke was unavailable because `fail2ban-client` is not installed; no host configuration was
  changed. Maven compilation/tests were not run because the implementation changes are Python/documentation only.

### 2026-12-02 — task 029 guided setup completed

- Junie: DONE → IN_PROGRESS → DONE at the user's request to make every installer step understandable after the jail
  prompt appeared blank. Dependencies 018, 023 and 028 remain DONE; task 030 is unchanged. Counts: DONE 30 / 30, TODO 0,
  IN_PROGRESS 0, BLOCKED 0; current and next task none. Previous completion evidence is retained above.
- Revised scope: discover active jails, explain choosing one and preserving its action, guide confirmation and
  post-install verification, and clarify safe recovery from download errors without exposing the PAT or subprocess
  output.
- Changes: the bootstrap now lists validated active jail names from `fail2ban-client status`, supports numbered or named
  selection, single-jail Enter, invalid-choice retry and cancellation, then explains the preserved action, root-only PAT
  file, validation/reload, and confirmation. Success prints concrete commands to inspect jail actions/status and directs
  operators to service logs if either action is absent. The UI command labels its hidden-token, HTTPS download and root
  setup stages, gives safe actionable recovery guidance, propagates failures and removes its private downloaded file.
  README and deployment instructions document the flow.
- Regression evidence: before correction, the new missing-terminal test failed because the test host had no real
  `fail2ban-client`; an intermediate attempt to mock the status output had a syntax error. The fixture now supplies a
  successful status response so the assertion reaches the intended missing-terminal path. Focused guided-flow tests
  passed 7/7; final `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` passed
  all 43 tests.
- Final checks:
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0,
  3/3 tests passed; `bash scripts/test-deployment-tarball.sh` — exit 0, tarball and SHA-256 checks passed; IDE
  incremental build — success, no problems; `git diff --check` — exit 0; backlog count/current-task consistency
  assertions passed.
- Toolchain: initialized SDKMAN Java 25.0.5.0+8-tem and Maven 3.10.0; `java -version` reported OpenJDK 25.0.5 and
  `mvn -version` reported Maven 3.10.0 with that JDK. Maven compilation/tests were not run because implementation
  changes are Python, JavaScript and documentation.
- Unrun: live Fail2ban smoke was unavailable because `fail2ban-client` is not installed; no host configuration was
  changed.

### 2026-12-02 — task 029 reload-action recovery in progress

- Junie: DONE → IN_PROGRESS at the user's request after setup rolled back because Fail2ban did not report the new
  Intruvia action after reload. Dependencies 018, 023 and 028 remain DONE; later tasks remain completed. Counts: DONE
  30 / 31, TODO 0, IN_PROGRESS 1, BLOCKED 0; current task 029, no next task while active.
- Scope: confirm action-list command errors fail safely; if a successful reload leaves Intruvia absent, restart only the
  selected jail and verify again. If restart is attempted, remove owned files and restart that jail for rollback; delete
  the newly written PAT only after confirmed rollback and absence of the configuration. Warn operators before
  confirmation that restarting a jail can temporarily remove and restore bans.
- Implementation and verification are pending.

### 2026-12-02 — task 029 reload-action recovery completed

- Junie: IN_PROGRESS → DONE after implementation and verification. Dependencies 018, 023 and 028 remain DONE; tasks 030
  and 031 remain completed. Counts: DONE 31 / 31, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: after a successful reload the installer checks that the selected jail reports Intruvia. If not, it restarts
  only that jail and verifies again; it never restarts the full Fail2ban service. If recovery fails after a jail
  restart, it removes only its owned files and targets that jail for rollback, retaining the PAT unless rollback is
  confirmed and the installed jail configuration is absent. The prompt and operator guides warn that restarting the
  selected jail may temporarily remove and restore bans, without Intruvia notifications for restored bans; backlog
  acceptance criteria record these safeguards.
- Python regression: `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` — exit
  0, all 50 tests passed, including missing action after reload, action-query failure, targeted restart success/failure,
  restart rollback and PAT-retention cases.
- UI/package/quality:
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0,
  3/3 tests passed; `bash scripts/test-deployment-tarball.sh` — exit 0, archive and SHA-256 checks passed;
  `git diff --check` — exit 0.
- Build/toolchain: SDKMAN-selected OpenJDK 25.0.5 and Maven 3.10.0 verified; IDE incremental build succeeded with no
  problems; IDE lint at error severity found no errors. Warning-level Python inspections reported warnings, chiefly
  exception-constructor argument and naming/protected-member inspections.
- Unrun: live/isolated Fail2ban smoke was unavailable because both `fail2ban-client` and the Fail2ban Python package are
  absent. Maven compilation/tests were not run because implementation changes are Python and documentation. No host
  configuration, release or image was changed.

### 2026-12-02 — task 029 default SSH setup follow-up completed

- Junie: IN_PROGRESS → DONE after the user requested Enter-to-accept defaults, a simple SSH jail configuration and
  idempotent installation. Dependencies 018, 023 and 028 remain DONE; tasks 030 and 031 remain DONE. Counts: DONE 31 /
  31, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task none.
- Changes: the bootstrap no longer queries for active jails or requires a jail selection. It creates a separate
  `/etc/fail2ban/jail.d/intruvia-sshd.local` configuration with `[sshd] enabled = true`, preserves a supported existing
  action and adds Intruvia; existing files in `jail.d` are listed with a warning that their load order may override the
  generated settings. Enter accepts the defaults, while `n` cancels. Identical managed files are reused,
  conflicting/modified files are not overwritten, and a previous PAT is restored on failure when rollback is safe.
  Updated the UI command, Fail2ban README, deployment guide, specification, backlog acceptance criteria and this ledger.
- Python regression: `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v` — exit
  0, all 52 tests passed, including Enter/default and cancellation, existing-file warning, no active-jail query,
  repeated setup, PAT rotation/restoration, rollback and secret-handling cases.
- UI and quality:
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/fail2ban-install.test.mjs` — exit 0,
  3/3 tests passed, including exact command/documentation matching and verified-TLS token flow. `git diff --check` —
  exit 0. IDE error-level lint on the changed Python installer and tests — no errors.
- Toolchain: SDKMAN-selected `java -version` reported OpenJDK 25.0.5; `mvn -version` reported Maven 3.10.0 using that
  JDK. Maven compilation/tests were not run because changes are Python, JavaScript and documentation.
- Unrun/not changed: neither `fail2ban-client` nor the Fail2ban Python package is installed, so a live or isolated
  Fail2ban service smoke was unavailable. No host configuration, release or image was changed.

### 2026-12-03 — machine producer setup guidance

- Scope: machine creation, one-time token issuance and machine details now offer selectable Fail2ban/CrowdSec setup
  guidance. CrowdSec guidance shows the HTTP plugin and IP-scope profile settings plus a one-line HTTPS-only command
  that prompts privately for the PAT, creates the plugin file exclusively with mode `0600`, and refuses overwrite; it
  does not edit profiles or reload CrowdSec. Producer choice is UI-only, and task 038's alerting status and ledger
  counts remain unchanged.
- Verification: all 18 web tests passed, including command syntax, private-prompt refusal, token validation, restrictive
  file creation, overwrite refusal and producer selection/rendering. JavaScript syntax checks and `git diff --check`
  passed.
- IDE build: attempted but blocked by compilation errors in the separately modified, pre-existing
  `intruvia-app/src/test/java/li/intruvia/app/AlertingIT.java` (private `ViewerSessionIT` helper access, missing
  `assertFalse` import and a `long`/`Integer` assertion mismatch). That alerting work was not modified for this issue.
- Not run: no live CrowdSec or Fail2ban service setup or delivery smoke was performed; no machine credentials or host
  configuration were changed.

### 2026-12-03 — alerting request errors and visible feedback

- Junie: task 038 IN_PROGRESS → DONE after browser-shaped alert saves, actionable validation and visible error handling
  were implemented and the web/build checks passed. Counts: DONE 38 / 38, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and
  next task none.
- Scope: the alert settings API now accepts native JSON booleans for its checkbox fields while preserving string
  compatibility elsewhere; malformed requests and common HTTP failures return actionable messages. Save, delete, test,
  sign-in, dashboard, event-load and administration failures use a shared accessible error dialog with safe text
  rendering, focus restoration and queued distinct errors; automatic viewer recovery remains non-interruptive.
- Verification: Node 26.14.0 ran all 34 web tests successfully, including browser-shaped alert saves, failed test sends,
  dialog queueing, safe rendering and focus restoration. The full IDE project build succeeded with no problems;
  JavaScript syntax checks and `git diff --check` passed.
- Not run: Maven is not installed, so `AdminRequestTest` and the PostgreSQL-backed `AlertingIT` changes were not
  executed. No live Gotify destination was used.

### 2026-12-08 — task 074 completed

- Junie: tasks 001–073 DONE → 074 IN_PROGRESS → DONE after dependencies 011, 039 and 064 were confirmed complete and
  acceptance checks passed. Counts: DONE 74 / 74, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- Changes: added an About action for every authenticated viewer and administrator, with packaged Intruvia and Strolch
  versions, product details, `AGPL-3.0-only`, and source link. Only `index.html` is filtered; the source-only fallback
  displays “Development build”, and logout/session expiry closes the dialog without adding history state. README and
  specification describe the feature.
- Web verification: focused app navigation `node --test intruvia-web/src/test/app-navigation.test.mjs` passed 13/13;
  `/home/eitch/.nvm/versions/node/v26.13.0/bin/node --test intruvia-web/src/test/*.mjs` passed 105/105. Coverage
  includes viewer/admin access, source fallback, Escape/button/backdrop dismissal, focus restoration, logout/session
  expiry, and unchanged navigation history.
- Build/package: with SDKMAN OpenJDK 25.0.5.1 and Maven 3.10.2,
  `mvn -pl intruvia-app -am package` passed all five modules and all 45 application tests. The packaged
  `intruvia-web-0.3.1-SNAPSHOT.jar` page matches `mvn help:evaluate` values `0.3.1-SNAPSHOT` and `2.8.0-1`; no
  unresolved placeholders remain. Source/target `app.js` and Leaflet vendor bytes compare equal.
- Quality: Node `--check` for `app.js` and `app-navigation.test.mjs`, plus `git diff --check`, all exited 0.
- Initial attempts: system `node --test` failed because the default Node does not support `--test`; Node 26.13.0 was
  used instead. The first full Maven package had one `OperationalLoggingTest` size-rollover assertion failure; the
  focused `mvn -pl intruvia-app -am -Dtest=OperationalLoggingTest -Dsurefire.failIfNoSpecifiedTests=false test`
  passed 4/4, and both complete package retries passed. A first targeted Maven invocation without `-am` could not
  resolve reactor dependencies and was rerun with `-am`.
- Unrun: `ApplicationIT` static HTTP delivery could not be exercised because `INTRUVIA_TEST_DB_URL`,
  `INTRUVIA_TEST_DB_USERNAME`, and `INTRUVIA_TEST_DB_PASSWORD` are not configured. Its exact-version and static-page
  assertions compiled during the successful package; no PostgreSQL runtime was available.

### 2026-12-14 — task 075 in progress

- Junie: task 075 IN_PROGRESS after confirming dependencies 070, 071, and 073 are DONE. Counts: DONE 74 / 75, TODO 0,
  IN_PROGRESS 1, BLOCKED 0; current task 075, no next task.
- Scope: allow administrators to add a canonical IPv4/IPv6 address and description from the allowlist page and edit an
  existing entry's IP or description. Preserve independent map-removal state and allowlist attribution semantics.
- Implementation and verification were pending at task start; task completion evidence follows.

### 2026-12-14 — task 075 completed

- Junie: task 075 IN_PROGRESS → DONE after dependencies 070, 071, and 073 were confirmed DONE and acceptance checks
  passed. Counts: DONE 75 / 75, TODO 0, IN_PROGRESS 0, BLOCKED 0; current and next task are None.
- Added `PUT /api/v1/admin/ip-state/allowlisted` for administrator-only creation, same-canonical-IP description edits,
  and atomic address replacement. Validation, exact Origin/CSRF checks, and the event stream lock guard mutations;
  duplicate destinations and missing/stale sources return 409 without overwriting existing state. Replacements retain the
  old address's comment and `removed` flag, keep the destination's independent `removed` flag, and update attribution
  only for a new allowlist transition. The UI provides accessible add/edit/cancel controls, safe value prefill, request
  feedback and refresh; README and specification describe the workflow and API.
- PostgreSQL integration: with SDKMAN Temurin OpenJDK `25.0.5.1+2-tem`, Maven `3.10.2`, and disposable PostgreSQL
  `18.7` in Docker, `mvn -B -pl intruvia-app -am -Dtest=IpManagementIT
  -Dsurefire.failIfNoSpecifiedTests=false test` passed; all five reactor modules succeeded and `IpManagementIT` passed
  3/3 with 0 failures, errors, or skips. Coverage includes authorization, Origin/CSRF, invalid literals/comments,
  IPv4-mapped and expanded IPv6 canonicalization, add/edit/same-IP, replacement, stale/missing sources, duplicate
  destinations, independent flags, comments, and attribution. The temporary container was removed.
- Web verification: Node `v26.13.0` focused allowlist tests passed 7/7 and the full web suite passed 108/108.
  `node --check` passed for `AdminPage.js`, `AllowlistedIps.js`, `viewer.js`, and `allowlisted-ips.test.mjs`;
  `mvn -pl intruvia-app -am test-compile` and `git diff --check` passed.
- Initial validation: after adding the same-address preservation assertion, test compilation caught a duplicate local
  variable name; it was renamed and the PostgreSQL integration rerun passed. The full Maven test suite and browser E2E
  were not run; all task-specific PostgreSQL integration, Node logic, syntax, toolchain, documentation, and whitespace
  checks were completed.
