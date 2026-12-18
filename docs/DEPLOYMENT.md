# Intruvia deployment

This guide covers a new Compose deployment and first login. For upgrades, optional features, standalone deployment,
backups or recovery, see the [advanced deployment guide](ADVANCED_DEPLOYMENT.md).

## Compose deployment

Set `INTRUVIA_VERSION` to the release version. Run these commands in the directory where you want a new `intruvia/`
folder:

```bash
export INTRUVIA_VERSION=XXX
wget https://github.com/eitch/intruvia/releases/download/v$INTRUVIA_VERSION/intruvia-deployment-$INTRUVIA_VERSION.tar.gz
wget https://github.com/eitch/intruvia/releases/download/v$INTRUVIA_VERSION/intruvia-deployment-$INTRUVIA_VERSION.tar.gz.sha256
sha256sum -c "intruvia-deployment-$INTRUVIA_VERSION.tar.gz.sha256"

tar -xpzf intruvia-deployment-$INTRUVIA_VERSION.tar.gz --one-top-level=intruvia
chmod 0700 intruvia
cd intruvia
```

Do not extract over an existing deployment. Generate passwords only for this fresh bundle, then set the exact public
origin in `.env` and protect the file. The examples below use OpenSSL, included with Git for Windows and standard on
macOS/Linux:

```bash
sed -i "s/POSTGRES_ADMIN_PASSWORD=/POSTGRES_ADMIN_PASSWORD=$(openssl rand -hex 16)/" .env
sed -i "s/INTRUVIA_DB_PASSWORD=/INTRUVIA_DB_PASSWORD=$(openssl rand -hex 16)/" .env
chmod 0600 .env
vi .env
```

Run the password commands once only on a fresh bundle; never use them on an initialized deployment. Set
`INTRUVIA_PUBLIC_ORIGIN` to the full origin, for example `https://intruvia.example.org` or `http://localhost`, without
credentials, path, trailing slash, query or fragment. The application UID/GID default to `10001`; see the advanced guide
before changing identity, especially after initialization.

For public HTTPS, point DNS at this host and allow inbound ports 80 and 443 for the bundled proxy. Never expose plain
HTTP to an untrusted network. Keep `.env` and the terminal private; do not print resolved Compose configuration or grant
Docker access to unauthorized users.

Pull the release-matched image, start PostgreSQL, and run the first app start attached to the terminal:

```bash
docker compose pull
docker compose up -d --wait db
docker compose run --rm --no-deps -T app
```

The first start initializes the empty runtime and database, prints the initial `admin` password once, then exits
successfully. Save the password in a protected password manager before continuing. Docker does not retain app
stdout/stderr, so `docker compose logs` cannot recover a missed password. Use the advanced [password recovery
instructions](ADVANCED_DEPLOYMENT.md#recover-a-missed-initial-administrator-password); do not delete runtime or database
state.

Start the deployment and sign in at the configured origin:

```bash
docker compose up -d
```

Only the proxy publishes ports 80 and 443; the app and PostgreSQL stay on private Docker networks. In **Administration**,
create viewer accounts, add machines with stable instance IDs, and issue scoped ingestion tokens. Each new token is
displayed once. See the advanced guide before changing credentials on an initialized database.

### Connect a Fail2ban host

After the first administrator login, create a machine for each reporting server in **Administration** and copy its
displayed installation command. Run that command from an interactive Bash terminal or SSH session on the host. The
credential-free launcher uses verified HTTPS, prompts for the token without echoing it, and starts the guided installer
with `sudo`.

The host needs Bash, curl, Python 3, sudo and trusted HTTPS access to Intruvia. Review the installer's proposed changes:
it preserves the existing firewall action, but may reload Fail2ban or restart `sshd`, temporarily removing and restoring
bans without notifications for restored bans. For custom actions or manual setup, see the
[Fail2ban integration guide](../integrations/fail2ban/README.md). Notifications are best-effort and have no offline
queue.

### Connect a CrowdSec host

After the first administrator login, create a machine for the CrowdSec host in **Administration** → **Machines**, select
**CrowdSec** as its producer, and issue a machine token with only the `event:ingest` scope. Copy the displayed setup
command and run it in a private interactive terminal on the CrowdSec host. It requires `sudo` and Python 3, prompts for
the token without echoing it, and connects to Intruvia over HTTPS; never paste the token into a URL or an untrusted
terminal.

The command creates `/etc/crowdsec/notifications/intruvia.yaml` with mode `0600`, refuses to overwrite an existing file,
and leaves CrowdSec profiles and service state unchanged. To enable delivery, merge `intruvia` into the `notifications`
list and `Alert.GetScope() == "Ip"` into the `filter` of each existing profile that should send alerts. Combine the IP
condition with any existing filter; do not replace the profile's decisions, filters or other notification plugins. A
batch containing any non-IP alert is rejected in full.

Validate the plugin with `cscli notifications test intruvia`, then reload or restart CrowdSec using your distribution's
service procedure and check its notification logs. For manual setup and troubleshooting, see the
[CrowdSec integration guide](https://github.com/eitch/intruvia/blob/develop/integrations/crowdsec/README.md).

For [optional GeoIP](ADVANCED_DEPLOYMENT.md#configure-the-maxmind-geoip-database), [backups](ADVANCED_DEPLOYMENT.md#backup-and-restore),
[updates](ADVANCED_DEPLOYMENT.md#operate-the-compose-deployment),
[OpenID Connect sign-in](ADVANCED_DEPLOYMENT.md#optional-openid-connect-sign-in), standalone deployment, alerting and
other operational procedures, see the [advanced deployment guide](ADVANCED_DEPLOYMENT.md).