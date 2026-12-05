# Intruvia architecture

Intruvia is a self-hosted, read-only viewer for security events reported by Fail2ban
and CrowdSec. One Java process accepts producer events, stores an ordered history, and
serves an authenticated web interface. PostgreSQL is the durable store; an optional
local MaxMind City database enriches public IP addresses without per-event network
lookups.

## Runtime and modules

The application runs Strolch and embedded Jetty in one process. Jetty serves the Jersey HTTP API, the event WebSocket,
and the static browser application.

The process binds to loopback by default; a same-origin reverse proxy provides external HTTPS/WSS. Strolch owns the
domain model, component lifecycle, privilege checks, transactions, and the PostgreSQL-backed cached realm.

The Maven modules separate these responsibilities:

| Module          | Responsibility                                                                                 |
|-----------------|------------------------------------------------------------------------------------------------|
| `intruvia-core` | Event model and mapping, ingestion and retention services, GeoIP enrichment, and stream state. |
| `intruvia-rest` | HTTP resources, authentication, browser sessions, and WebSocket streaming.                     |
| `intruvia-web`  | Static Vanilla JavaScript, styles, map assets, and browser behavior.                           |
| `intruvia-app`  | Strolch/Jetty bootstrap, PostgreSQL runtime, and the packaged executable distribution.         |

## Event flow

1. A reporting server sends a Fail2ban or CrowdSec event with its Strolch Personal
   Access Token (PAT). Intruvia authenticates the producer and checks its configured
   identity and ingestion privileges.
2. The API validates and normalizes the event. A local GeoIP lookup may add an
   approximate location; missing or unavailable GeoIP data does not prevent ingestion.
3. Strolch commits the event, retry receipt, and monotonically ordered sequence in one
   database transaction. A repeated event is deduplicated; a conflicting retry is
   rejected.
4. Authenticated browsers load a bounded snapshot and receive live events over the
   WebSocket. Reconnecting clients resume from their last applied sequence when it is
   retained, or load a fresh snapshot when the cursor has expired.

The browser uses same-origin HTTP APIs with a viewer session; its WebSocket uses the
same session and configured origin policy. Producer ingestion separately uses scoped
machine PATs. The bundled Fail2ban action is an optional producer-side HTTPS helper
with best-effort delivery, independent of persisted event history.

## Boundaries and operations

The deployment is a single process and database realm; it does not provide clustered ordering or high availability.
Event history is bounded by age and count (30 days and 100,000 events by default). Event delivery is recoverable from
persisted history, but the application does not promise exactly-once network delivery or zero-loss recovery from an
older backup.

Backups must coordinate the complete database with the matching runtime and privilege configuration.

For a first deployment, see the [deployment guide](DEPLOYMENT.md); for backups and recovery, see the
[advanced deployment guide](ADVANCED_DEPLOYMENT.md).
Operator references cover [GeoIP database updates](architecture/geoip-database-updates.md),
[event retention](architecture/event-retention.md), and
[runtime configuration and operations](architecture/runtime-configuration.md).