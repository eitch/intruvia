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
      <strong>Map · rolling time window</strong><br><br>
      <a href="docs/screenshots/overview.png"><img src="docs/screenshots/overview.png" alt="Map view with recent event counts, geolocated events, and the latest activity list" width="100%"></a><br><br>
      <sub>Explore the selected event window alongside the bounded recent-event list.</sub>
    </td>
    <td width="50%" valign="top">
      <strong>Dashboard · retained history</strong><br><br>
      <a href="docs/screenshots/dashboard.png"><img src="docs/screenshots/dashboard.png" alt="Dashboard with retained-event totals, hourly activity, and source and geography breakdowns" width="100%"></a><br><br>
      <sub>Review metrics across retained events, including source, geography, and hourly activity.</sub>
    </td>
  </tr>
</table>

## A shared view of security events

| Live at a glance                                                      | Multiple servers                                              | Local by design                                                                                      |
|-----------------------------------------------------------------------|---------------------------------------------------------------|------------------------------------------------------------------------------------------------------|
| See new ban notifications on a world map and in a recent-events list. | Bring reporting servers together in one authenticated viewer. | Store history in PostgreSQL and optionally enrich IPs with a locally supplied MaxMind City database. |

Map assets are bundled, so the viewer needs no external tile service, browser API key, or frontend CDN. The responsive
map defaults to the previous 24 hours and can show 7 or 30 days, using event occurrence time. Map counts include all
matching retained observations; the recent list shows the latest 100 events by sequence, and retention is limited to 30
days and 100,000 records, whichever comes first.

Administration provides searchable tables and focused dialogs for viewer accounts, reporting machines, tokens, firewall
feeds, the current allowlist, and alert settings. The allowlist view shows each active address's current comment and
when and by whom that allowlist entry was created; older entries without attribution show it as unknown. It distinguishes
people who can view Intruvia from servers that report events; tables adapt into cards on small screens.

Every signed-in viewer and administrator can choose **About** from the account menu to view the packaged Intruvia and
Strolch versions, a brief product description, the `AGPL-3.0-only` license, and the project source. It does not disclose
host configuration or private operational data.

The authenticated Dashboard summarizes retained events by source, IP, country, city, jail, scenario, server, GeoIP
outcome, and hour. Use the header navigation to switch between the Dashboard and map.

**IP search** finds retained events for an exact IPv4 or IPv6 address, including events outside the selected map window.
Choose it in the header, or click an IP in the Dashboard's **Most active IPs** ranking or the map's recent-event list to
open a prefilled search.

Results show the IP, CrowdSec and Shodan links, and the first matching event's GeoIP observation, labeled as a
reference. A paginated table shows each event's source details and occurred time without repeating GeoIP observations;
results are ordered by occurrence time, newest first, with sequence breaking timestamp ties.

**Machine search** finds retained events for an exact reporting machine instance ID. Choose it in the header, or click a
machine ID in an event row, Dashboard server ranking, or machine administration to open a prefilled search.

Machine results show source IP, per-event location, event details, server identity, and occurred time, also newest first
by occurrence time with sequence breaking timestamp ties. Both search tables omit received time; start a new search if
retention removes events while paging. Only one search table is shown at a time; switching between IP and machine search
replaces the visible search view.

IP search accepts literal addresses only, not hostnames, CIDR ranges, or general text queries. Machine search matches
the reporting instance ID, not an account username.

Machine-search results make valid source IPs directly searchable and provide optional CrowdSec CTI and Shodan links.
Those links open only when selected and disclose the IP address to the chosen provider; malformed or missing addresses
remain plain text.

Use the browser's Back and Forward controls to revisit the map, Dashboard, previous IP and machine searches, and
authorized administration while signed in. Intruvia keeps view and search state in same-URL browser history entries,
not in URLs; signing out or losing the session returns to sign-in instead of restoring a protected view.

### Administration

Manage viewer accounts, reporting machines and ingestion tokens, firewall-feed clients, outbound alert endpoints, and
local GeoIP database status from Administration. The GeoIP tab reports database availability, freshness, and lookup
outcomes.

Optionally, viewers and administrators sign in through an OpenID Connect provider instead of a local password; provider
groups decide who is a viewer or an administrator. See
[single sign-on](docs/ADVANCED_DEPLOYMENT.md#single-sign-on-with-openid-connect).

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

### Firewall IP feeds

Administrators can issue multiple named, independently revocable client tokens in **Administration → Firewall feeds**.
The credential-free IPv4 and IPv6 feed URLs remain visible and copyable on every visit to that tab, including after a
token is dismissed; use them with any active feed token. Each new token is shown only once and separately from those
URLs. Use the feeds in compatible firewalls that support a custom Bearer header, for example:

```text
GET https://intruvia.example.org/api/v1/firewall/ips/ipv4
GET https://intruvia.example.org/api/v1/firewall/ips/ipv6?days=30
Authorization: Bearer URL_SAFE_TOKEN
```

The endpoint returns uncached plain text, one unique address per line. To change the window, append `?days=30` to either
feed URL; `days` accepts a decimal whole number from 1 to 30 and defaults to 7 when omitted. This controls the age of
observations included in the feed, not the token's separate validity period. The feed selects by event occurrence time
and includes Fail2ban and CrowdSec observations. It is not a current-ban list, and retention or record limits can remove
events before the requested window. Issue a replacement token, update the firewall, then revoke the old token to rotate
safely.

Newly issued firewall tokens are unpadded Base64URL encodings of the complete Strolch PAT, so their characters are
accepted by OPNsense's Bearer-token field. In OPNsense, select Bearer authorization and paste the token exactly as
shown; do not add a `Bearer ` prefix when the UI has a separate token field. Existing raw `id:secret` PATs remain
accepted for clients such as `curl`, but OPNsense rejects their colon. To migrate, issue a replacement token, configure
and verify it in OPNsense, then revoke the old token. Base64URL is an encoding, not encryption: protect the token like a
password, use HTTPS, and never log Authorization headers. Feed URLs contain no credentials, and the previous query-token
format is no longer accepted; rotate any token previously used in a URL if it may have appeared in access logs. Feed
credentials are restricted to feed reads and cannot be used to sign in or ingest events. On existing installations, add
the `FirewallFeed` role to the runtime `PrivilegeRoles.xml` while Intruvia is stopped, then restart before issuing tokens;
see the [advanced deployment guide](docs/ADVANCED_DEPLOYMENT.md#firewall-feed-role-for-existing-installations).

### Removed addresses and allowlisting

Search for an IPv4 or IPv6 address to open its retained-event view. Administrators can add a required comment and
independently toggle **Hide from map and live view** and **Exclude from firewall feeds**. Both settings are reversible
and persist across restarts. Removal affects map snapshots/history and live delivery only: events, receipts, and stored
stream history are retained, and exact-IP or machine searches and dashboard metrics continue to include them.
Administrators can add any literal IPv4/IPv6 address, even one without retained events, to the allowlist in the
**Administration → Allowlisted IPs** tab, then edit its address or description there. When changing an address, the
previous address keeps its own comment and map-removal setting. Allowlisting omits the active address from both IPv4 and
IPv6 firewall feeds regardless of the requested feed window; clients see changes when they next refresh. Removing an
entry makes it eligible for both feeds without changing its comment, map-removal setting, or retained events. These
controls do not unban an address or modify Fail2ban, CrowdSec, or any external firewall.

## Optional outbound alerts

Intruvia can send Gotify-compatible JSON notifications to an HTTP(S) endpoint. Configure per-event notifications,
recurring summaries (hourly through every 30 days), or both in the **Alerts** tab; no file edit or restart is required.

Alerting is disabled by default, and event ingestion continues if a destination is unavailable. See the
[advanced deployment guide](docs/ADVANCED_DEPLOYMENT.md#optional-http-alerting) for credentials, retry semantics, and
delivery limits.

Event notifications and map details include CrowdSec Threat Intelligence and Shodan links for valid IP addresses. Links
make no background requests, but clicking one discloses the IP to that provider. Gotify event notifications use
Markdown; other JSON consumers may display it literally.

## Scope and limits

- **Read-only by design.** Intruvia displays events; it does not issue ban or unban commands, manage firewall rules, or
  report current firewall state.
- **Best-effort notifications.** Producer delivery can be interrupted by outages; CrowdSec delivery follows its
  notification plugin behavior, and the Fail2ban integration makes bounded retries without a persistent offline queue.
- **Approximate locations.** GeoIP estimates a network location, not a person or precise address. Some IPs have no
  location, and the viewer works when GeoIP data is unavailable.
- **Bounded history.** Events are retained for up to 30 days and 100,000 records, whichever limit is reached first;
  older history is removed as limits are reached.

## Get started

Follow the [deployment guide](docs/DEPLOYMENT.md) to download and start the release bundle with Compose. The
[advanced deployment guide](docs/ADVANCED_DEPLOYMENT.md) covers non-root application UID/GID settings and the backed-up
ownership migration required to change identity after initialization.

After the first administrator login, open the account menu and choose **Administration**. In the **Machines** tab,
create a machine with a stable ID and issue its one-time `event:ingest` token; the ID defaults the username and instance
ID, with optional overrides.

Tokens may last up to 3650 days; `0` uses the revocable practical expiry `9999-12-31 23:59:59 UTC`. Choose **Fail2ban**
or **CrowdSec** in the producer setup and follow its instructions.

The one-line setup commands require HTTPS and prompt privately for the token. CrowdSec's command creates a root-only
plugin file but does not edit profiles or reload CrowdSec.

Machine details let you revisit setup instructions. Tokens cannot be retrieved after creation; use **Rotate token** to
install a replacement, then revoke the old token. Manage viewer and administrator accounts separately on the **Users**
tab.

See the [Fail2ban integration guide](integrations/fail2ban/README.md)
and [CrowdSec integration guide](integrations/crowdsec/README.md) for manual procedures. The **GeoIP** tab shows
database availability, network count, build and load times, freshness, update failures, and lookup outcomes.

Administrators can also read the uncached `GET /api/v1/admin/geoip` status endpoint with their viewer session. Never
replace the jail's existing firewall action or put an ingestion token in a command argument or URL. Configure firewall
feed credentials only through the `Authorization: Bearer` header and protect them as described above.

## Project links

[Release workflow](docs/RELEASE.md) ·
[Architecture](docs/ARCHITECTURE.md) · [Developer reference](docs/DEVELOPMENT.md) ·
[License](LICENSE) — GNU Affero General Public License v3.0 only (`AGPL-3.0-only`)

Release owners can configure the unified workflow with flags or environment variables; it automatically loads the trusted
`$XDG_CONFIG_HOME/intruvia/release.env` file when `XDG_CONFIG_HOME` is set, or `${HOME}/.config/intruvia/release.env`
otherwise. Before confirmation, the unified workflow previews the complete commit-linked GitHub changelog from the
previous reachable stable tag; the first release lists all reachable commits. It verifies the approved branch head and
tag history still match that preview before editing POMs. The workflow generates a versioned Mastodon announcement by
default, with `MASTODON_TEXT_FILE` available for custom text. Both workflows append the selected release version and
tag-specific GitHub release URL to custom text; the final announcement must fit the 500-character limit. See the
[release guide](docs/RELEASE.md) and [source-release guide](docs/GITHUB_RELEASE.md) for details.
