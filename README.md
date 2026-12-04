<h1 align="center">Intruvia</h1>
<p align="center"><strong>A clear, live view of security alerts across your servers.</strong></p>
<p align="center">
  Intruvia brings Fail2ban and CrowdSec alerts together in an authenticated map and recent-events timeline.<br>
  Deploy Intruvia on your own infrastructure and keep event history and optional GeoIP data under your control.
</p>
<p align="center">
  <a href="docs/DEPLOYMENT.md"><img src="https://img.shields.io/badge/Self--hosted-Deployment%20guide-0f766e?style=flat-square" alt="Self-hosted deployment guide"></a>
  <a href="#scope-and-limits"><img src="https://img.shields.io/badge/Mode-Read--only-2563eb?style=flat-square" alt="Read-only viewer"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-AGPL--3.0--only-7c3aed?style=flat-square" alt="AGPL-3.0-only license"></a>
</p>
<p align="center">
  <a href="docs/DEPLOYMENT.md"><strong>Deploy Intruvia →</strong></a>
  &nbsp;·&nbsp;
  <a href="integrations/fail2ban/README.md">Connect Fail2ban</a>
  &nbsp;·&nbsp;
  <a href="integrations/crowdsec/README.md">Connect CrowdSec</a>
</p>

## Explore Intruvia

<table>
  <tr>
    <td width="50%" valign="top">
      <strong>Map · recent-event snapshot</strong><br><br>
      <a href="docs/screenshots/overview.png"><img src="docs/screenshots/overview.png" alt="Map view with recent event counts, geolocated events, and the latest activity list" width="100%"></a><br><br>
      <sub>Follow newly received, geolocated events alongside the bounded recent-event list.</sub>
    </td>
    <td width="50%" valign="top">
      <strong>Dashboard · retained history</strong><br><br>
      <a href="docs/screenshots/dashboard.png"><img src="docs/screenshots/dashboard.png" alt="Dashboard with retained-event totals, hourly activity, and source and geography breakdowns" width="100%"></a><br><br>
      <sub>Review metrics across retained events, including source, geography, and hourly activity.</sub>
    </td>
  </tr>
</table>

## A shared view of security events

| Live at a glance | Multiple servers | Local by design |
| --- | --- | --- |
| See new ban notifications on a world map and in a recent-events list. | Bring reporting servers together in one authenticated viewer. | Store history in PostgreSQL and optionally enrich IPs with a locally supplied MaxMind City database. |

Map assets are bundled, so the viewer does not require an external tile service, browser API key, or frontend CDN.
The responsive interface pairs a live event map and timeline with a compact snapshot summary; access administration keeps
viewer accounts and reporting machines in searchable-at-a-glance tables, with focused overlay dialogs for account details,
machine identity, token activity and edits. Clear counts and descriptions distinguish people who can view Intruvia from
servers that can report events, and the tables adapt into cards on small screens.
The authenticated Dashboard adds retained-event totals by source, busiest IPs, countries, cities, Fail2ban jails, CrowdSec scenarios and servers, GeoIP outcomes,
and recent hourly activity; use the header navigation to switch between the Dashboard and map. Choose **IP search** in the header to find all retained events for an exact IPv4 or IPv6 address, including events older than the map's recent-event snapshot; click an IP in the Dashboard's **Most active IPs** ranking or the map's recent-event list to open the same search prefilled and running for that address. The search shows the IP, CrowdSec and Shodan links, and the first matching event's clearly labeled reference GeoIP observation in a header; a paginated table below shows each event's source details and occurred time without repeating GeoIP observations. Choose **Machine search** to search retained events by exact reporting machine instance ID; machine IDs in event rows, Dashboard server rankings, and machine administration open that search directly. Machine results show source IP, per-event location, event source details, server identity, and occurred time in a paginated table. Both search tables omit the received time. If retention removes events while paging, start a new search. IP searches accept only literal IPs (not hostnames, CIDR ranges or general text queries), and machine searches match the reporting instance ID, not an account username.

### Administration

Manage viewer accounts, reporting machines and ingestion tokens, outbound alert endpoints, and local GeoIP database status from the Administration area.

<table>
  <tr>
    <td width="50%" valign="top">
      <strong>Viewer access</strong><br><br>
      <a href="docs/screenshots/administration_users.png"><img src="docs/screenshots/administration_users.png" alt="Users administration table showing account names, roles, and status" width="100%"></a><br><br>
      <sub>Create and manage viewer and administrator accounts.</sub>
    </td>
    <td width="50%" valign="top">
      <strong>Reporting machines</strong><br><br>
      <a href="docs/screenshots/administration_machines.png"><img src="docs/screenshots/administration_machines.png" alt="Machines administration table with producer types, status, and token counts" width="100%"></a><br><br>
      <sub>Manage reporting identities and their Fail2ban or CrowdSec producer tokens.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <strong>Outbound alerts</strong><br><br>
      <a href="docs/screenshots/administration_alerts.png"><img src="docs/screenshots/administration_alerts.png" alt="Alerts administration showing a configured HTTP endpoint and summary delivery schedule" width="100%"></a><br><br>
      <sub>Configure HTTP notification endpoints and delivery schedules.</sub>
    </td>
    <td width="50%" valign="top">
      <strong>GeoIP status</strong><br><br>
      <a href="docs/screenshots/administration_geoip_db.png"><img src="docs/screenshots/administration_geoip_db.png" alt="GeoIP status with database freshness, known networks, and lookup outcomes" width="100%"></a><br><br>
      <sub>Check local database availability, freshness, and lookup outcomes.</sub>
    </td>
  </tr>
</table>

## How it works

1. Fail2ban sends notifications on new bans, and CrowdSec's HTTP notification plugin can send IP-scoped alerts.
2. Intruvia authenticates the reporting server, records the event, and attempts local IP geolocation.
3. Signed-in viewers see the event and any available location details.

## Optional outbound alerts

Intruvia can also send Gotify-compatible JSON notifications to an HTTP(S) endpoint. Administrators configure per-event
push notifications, recurring summaries (hourly through every 30 days), or both in the **Alerts** tab; no backend file
editing or restart is required. Alerting is disabled by default and does not affect event ingestion when a destination is
unavailable. See the [deployment guide](docs/DEPLOYMENT.md#optional-http-alerting) for credentials, retry semantics and
delivery limitations. Event notifications and the map/timeline details include links to CrowdSec Threat Intelligence and
Shodan for valid IP addresses. These links do not make background requests; clicking one discloses that IP to the selected
provider. Gotify event notifications use Markdown for these links; other JSON consumers may display the Markdown literally.

## Scope and limits

- **Read-only by design.** Intruvia displays events; it does not issue ban or unban commands, manage firewall rules, or report current firewall state.
- **Best-effort notifications.** Producer delivery can be interrupted by outages; CrowdSec delivery follows its notification plugin behavior, and the Fail2ban integration makes bounded retries without a persistent offline queue.
- **Approximate locations.** GeoIP estimates a network location, not a person or precise address. Some IPs have no location, and the viewer works when GeoIP data is unavailable.
- **Bounded history.** Events are retained for up to 30 days and 100,000 records, whichever limit is reached first; older history is removed as limits are reached.

## Get started

Follow the [deployment guide](docs/DEPLOYMENT.md) to download and start the release bundle with Compose.
Compose administrators can select a non-root application UID/GID in `.env`; both default to `10001`. Changing the
identity for an initialized bundle requires a stopped, backed-up ownership migration described in the deployment guide.
After the first administrator login, open the account menu under your username and choose
**Administration**. Use the **Machines** tab to create a machine and issue its one-time, `event:ingest` token.
Enter a stable machine ID; it defaults the username and
instance ID, with optional advanced overrides. Tokens may last up to 3650 days; `0` uses
the practical finite expiry `9999-12-31 23:59:59 UTC` and remains revocable. Choose
**Fail2ban** or **CrowdSec** in the producer setup and follow the displayed command and
configuration. The one-line setup commands require HTTPS and prompt for the token privately;
CrowdSec's command creates a new root-only plugin file but does not edit profiles or reload
CrowdSec. Open the machine details later to view either producer's setup again. Tokens cannot
be retrieved again; if needed, use **Rotate token** to create and install a replacement, then
revoke the old token. Manage viewer and administrator accounts separately on the **Users** tab.
For full manual procedures, see the [Fail2ban integration guide](integrations/fail2ban/README.md)
and [CrowdSec integration guide](integrations/crowdsec/README.md). The **GeoIP** tab shows database availability,
known network count, build/load times, freshness, update failures and lookup outcomes.
Administrators can also read the uncached `GET /api/v1/admin/geoip` status endpoint with
their viewer session. Never replace the jail's existing firewall action or put a token in a
command argument or URL.

## Project links

[Release workflow](docs/RELEASE.md) ·
[Architecture](docs/ARCHITECTURE.md) · [Developer reference](docs/DEVELOPMENT.md) ·
[License](LICENSE) — GNU Affero General Public License v3.0 only (`AGPL-3.0-only`)
