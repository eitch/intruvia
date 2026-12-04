# CrowdSec HTTP notification integration

Intruvia accepts CrowdSec HTTP notification-plugin batches at `/api/v1/crowdsec/events`. Each accepted alert becomes a
normal Intruvia security event, is enriched through the existing GeoIP path, and appears in the live map, event timeline
and dashboard. CrowdSec markers and scenario metrics are distinct from Fail2ban.

## Configure the machine credential

1. In Intruvia **Administration** → **Machines**, create a machine with a stable instance ID for this CrowdSec
   installation and choose **CrowdSec** in the producer setup.
2. Issue a machine PAT with only the `event:ingest` scope. The token must belong to the mapped machine user; do not use
   a viewer session or a broad user token.
3. Copy the token from the one-time panel. The displayed one-line command prompts for it privately and creates a new
   `/etc/crowdsec/notifications/intruvia.yaml` with mode `0600`; it refuses to overwrite an existing file and leaves
   CrowdSec's default `http.yaml` untouched. It does not edit profiles or reload CrowdSec. The selected producer type is
   stored with the machine mapping as administrative metadata; it does not verify or change the producer host
   configuration.
4. Keep the token ID and value private. Manual configuration places the token in CrowdSec's root-managed notification
   configuration, so restrict the file and its parent directory (for example, owner `root`, mode `0600`). Do not commit
   the secret or put it in a URL.

## Configure CrowdSec's HTTP plugin

If configuring manually, create a separate notification plugin configuration at
`/etc/crowdsec/notifications/intruvia.yaml`; this leaves CrowdSec's default `/etc/crowdsec/notifications/http.yaml`
untouched. Replace the origin and token placeholders with your deployment values:

```yaml
type: http
name: intruvia
log_level: info
format: |
  {{ . | toJson }}
url: https://intruvia.example.org/api/v1/crowdsec/events
method: POST
headers:
  Authorization: "Bearer <tokenId>:<tokenValue>"
  Content-Type: application/json
```

Keep TLS verification enabled (the HTTP plugin default); use a certificate trusted by the CrowdSec host. Do not set
`skip_tls_verification` to `true`.

Enable the named plugin in the profile(s) that should notify Intruvia. Add the notification to an existing profile
rather than replacing its current filters, decisions or other notification plugins:

```yaml
notifications:
  - intruvia
```

This endpoint accepts only alerts whose `source.scope` is `Ip` and whose `source.value` is a literal IPv4 or IPv6
address. Configure the profile to select IP-scoped alerts (for example, add `Alert.GetScope() == "Ip"` to the existing
filter expression); do not send range, country or other non-IP scopes. The notification plugin serializes the whole
alert list as JSON, so a batch containing an unsupported scope is rejected before any item from that batch is written.

Validate the plugin configuration with:

```sh
cscli notifications test intruvia
```

Then reload or restart CrowdSec using the service procedure for your distribution and check its notification-plugin
logs. The plugin name in the profile must match `name` in `intruvia.yaml`.

## Ingestion behavior and limits

- Intruvia derives the reporting server identity from the authenticated machine PAT; fields inside the CrowdSec alert
  cannot choose the server or GeoIP location.
- The receiver uses `id`, `scenario`, `start_at`, and `source.scope`/`source.value`. Other alert metadata, including
  events, decisions and message text, is discarded.
- Alert IDs make retries idempotent. If the ID is absent, Intruvia derives a stable identity from the normalized
  timestamp, IP and scenario; identical ID-less alerts cannot be distinguished from retries.
- Batch items are persisted independently. If a later item fails after earlier items committed, retry the same batch;
  already committed items are acknowledged as duplicates.
- Defaults are 256 KiB per request and 100 alerts per batch. Deployments can tune `crowdsecBodyBytes` (up to 1 MiB) and
  `crowdsecBatchEvents` (up to 1000) in the ingestion-limits properties. The standard event time policy accepts alerts
  up to 7 days old and up to 5 minutes in the future.
- Existing per-machine and global ingestion rate limits apply across both Fail2ban and CrowdSec routes. A `429` response
  includes `Retry-After`; persistence or availability errors return a retryable `5xx` response.
- CrowdSec's HTTP plugin delivery and retry behavior applies. Intruvia cannot recover an alert that CrowdSec never
  delivered; monitor CrowdSec's notification-plugin logs and Intruvia's ingestion availability.

See the [deployment guide](../../docs/DEPLOYMENT.md) for running Intruvia and
the [Fail2ban guide](../fail2ban/README.md) for the other supported producer.
