# Fail2ban notification integration

**Best effort only: events can be lost during an outage after at most three
attempts within 15 seconds. There is no persistent offline queue.** Notification
failure leaves the existing ban action effective. Notifications may delay the
jail's next action by up to 16 seconds; this integration is synchronous.

Requires Unix/Linux, Python 3 standard library and Fail2ban's Python-action API
(verified with Fail2ban 1.1.0). No pip packages are required. `intruvia.py` is the
additive action template; its `ban()` callback is the Python equivalent of
`actionban`. It does not use a shell or substitute `<matches>` or other values
into a shell command. Start, stop, unban, reban and restored bans do not notify.

## Quick setup for the SSH jail

1. In Intruvia **Administration**, create a machine with a stable instance ID. Copy the
   displayed command and one-time `event:ingest` token via a protected channel; use a
   separate machine/token for each reporting host.
2. On the Fail2ban host, run the displayed command in Bash. It is intentionally short: it
   downloads the complete, credential-free launcher to a private temporary file, accepts
   only HTTP 200 over verified HTTPS, then runs the launcher. The launcher asks for the
   token through a hidden `/dev/tty` prompt, downloads the authenticated installer, and
   starts setup with `sudo`. The token is not added to shell history or passed in a command
   argument or URL. Use an interactive shell or SSH session with a controlling terminal.
   The host needs Bash, curl, Python 3, sudo and a trusted HTTPS connection to Intruvia.

The UI fills in your Intruvia origin. For example, replace `https://intruvia.example.org`
in both places below with your exact HTTPS origin:

```bash
(set +x; umask 077; t=$(mktemp) || exit 1; trap 'rm -f -- "$t"' EXIT; s=$(curl -qfsS --proto '=https' --max-time 60 -o "$t" -w '%{http_code}' 'https://intruvia.example.org/api/v1/fail2ban/setup.sh') && [ "$s" = 200 ] || { echo 'Launcher download failed; setup not run.' >&2; exit 1; }; bash "$t" 'https://intruvia.example.org')
```

The launcher reports token, HTTPS, and installer-download failures before setup. The
installer then presents separate **WHAT WILL CHANGE**, **EXISTING CONFIGURATION**,
**POSSIBLE SERVICE IMPACT**, and **CONFIRMATION** sections. Review the listed `jail.d`
files because their load order may override the generated SSH settings; no unrelated file
is replaced. Press Enter to accept the defaults or type `n` to cancel. If reload omits
Intruvia, only `sshd` may be restarted; this can temporarily remove and restore bans, and
restored bans do not send Intruvia notifications. After setup, use the printed commands to
verify the `sshd` action list and jail status.

The installer reads jail configuration in Fail2ban's precedence order and supports the
standard `%(action_)s` and `%(action_mwl)s` actions, whether inherited from `[DEFAULT]` or
set on the SSH jail. It creates `/etc/fail2ban/jail.d/intruvia-sshd.local`, enables
`sshd`, preserves its effective supported action exactly and appends Intruvia last, so
the existing firewall and any mail behavior remain enabled. Existing settings
such as `bantime`, `findtime`, `ignoreip`, `mta`, `destemail`, `logtarget` and `dbpurgeage`
are left untouched. Other custom action lists require the manual procedure below. A later
jail-specific `*.local` file can still override the generated action, so review the listed
files and use the manual procedure if another file defines an SSH action after Intruvia.

The installer validates and reloads Fail2ban, then verifies that `sshd` reports the
Intruvia action. It recognizes both one-action-per-line output and comma-separated lists
such as Fail2ban 1.0.x returns, matching complete action names only. If reload succeeds
but the action is absent, it restarts only `sshd` and verifies again; it does not restart
the whole Fail2ban service. A jail restart may
temporarily remove and restore existing bans, and restored bans do not send Intruvia
notifications. Identical managed files are reused on rerun; modified or conflicting
Intruvia target files are never overwritten. The protected PAT can be safely reused or
rotated, and is restored after a failed setup when rollback is confirmed; it is retained
if the live configuration or rollback state is uncertain. Errors identify the failed setup
stage without printing tokens or untrusted command output. The token is stored in a
root-only file, not in the command, arguments, URL or jail configuration. A dedicated
Fail2ban service account or private CA also requires the manual procedure below.

Confirm that both actions are active with `sudo fail2ban-client get sshd actions`. Test
only in a disposable jail; do not ban a real administrator. See the [deployment guide](../../docs/DEPLOYMENT.md#connect-a-fail2ban-host)
for the surrounding deployment setup.

## Manual/custom configuration

Use the manual path when the effective action is not exactly `%(action_)s` or
`%(action_mwl)s`, when a later jail-specific `.local` file would override the installer,
or when a dedicated service account or private CA is required. First provision a scoped
PAT and stable server mapping through Intruvia **Administration**.

From this directory (also shipped under `intruvia/integrations/fail2ban/`), install:

```sh
sudo install -d -o root -g root -m 0755 /usr/local/lib/intruvia
sudo install -o root -g root -m 0644 intruvia_notify.py /usr/local/lib/intruvia/intruvia_notify.py
sudo install -o root -g root -m 0644 intruvia.py /etc/fail2ban/action.d/intruvia.py
```

Use a protected provisioning channel to create `/etc/fail2ban/intruvia.pat`, owned
by root with mode `0600` (or `0400`). Its only line must be the issued
`tokenId:tokenValue`, without the `Bearer ` prefix. An optional final newline is
accepted. Never paste the token into a command argument, URL, jail configuration,
log or source control. File size is capped at 4096 bytes. Symlinks, nonregular
files, group/other access and a different owner are rejected. Root is the default
Fail2ban service user; if running under another dedicated service account, that
account must own the file. Keep the file's parent directories, action, helper and
Python interpreter protected from untrusted writes. No secret file is shipped.

Inspect the jail's current effective `action` list. Merge the example into that
jail in `/etc/fail2ban/jail.local` or `jail.d/intruvia.local`, retaining every
existing action and appending `intruvia.py`. For a jail currently using
`%(action_)s`, the result is:

```ini
[sshd]
action = %(action_)s
         intruvia.py[endpoint="https://intruvia.example.org/api/v1/fail2ban/events"]
```

If the current jail uses `%(action_mwl)s` or custom actions, preserve that exact
list instead of replacing it with `%(action_)s`. Put the notification last so the
existing firewall action runs first. Do not replace `banaction`. The example does
not enable a jail or change a filter, firewall rule, ban time or unban behavior.

Set the real HTTPS ingestion endpoint. System trust roots verify certificates
and hostnames. For a private CA add `ca_file="/etc/fail2ban/intruvia-ca.pem"` to
the bracketed action options. Keep that PEM trust file protected. HTTP, redirects,
URL credentials, queries and fragments are rejected; there is no insecure-TLS
switch. The helper connects directly, ignoring proxy environment variables.
The endpoint must have exactly `/api/v1/fail2ban/events` as its path.

Optional action parameters: `token_file`, `ca_file`, `helper`, `python`. Defaults
are `/etc/fail2ban/intruvia.pat`, system trust, `/usr/local/lib/intruvia/intruvia_notify.py`
and `/usr/bin/python3`. These are trusted administrator settings, never event data.

Validate before reloading the existing service:

```sh
sudo fail2ban-client -t
sudo fail2ban-client reload
sudo fail2ban-client get sshd actions
```

Confirm the existing action and `intruvia` are both listed. Review Fail2ban's
local log for the fixed warning `Intruvia notification failed; event may be lost`.
No payload, IP, PAT, endpoint or remote response body is included in this warning.
Use a controlled test ban only in a disposable jail; do not ban a real administrator.
Rotate by atomically replacing the private PAT file with the new scoped token
for the same technical user, then revoke the old token. The next invocation reads
the new file without a Fail2ban restart.

## Delivery behavior

Each invocation generates one UUID and UTC timestamp and JSON-encodes the IP,
jail and optional nonnegative failure count. The action passes values in an argv
list using `--option=value`, so leading dashes, quotes, Unicode and shell-looking
text remain data. No log-match content is transmitted. The helper reuses the
identical UTF-8 body and Authorization header across retries. `200` and `201`
mean success; `429`, `5xx` and network failures retry at most three total attempts.
Other responses, including other `4xx` and redirects, stop immediately. TLS
certificate verification failure is terminal.

Backoff is jittered (0.25–0.75 seconds then 0.5–1.5 seconds). A valid Retry-After
integer or HTTP date is a minimum wait; if it exceeds the remaining budget, the
helper stops instead of retrying early. Connections/reads time out after at most
four seconds each; a Unix real-time alarm caps the whole invocation after argument parsing at
15 seconds, including PAT loading, TLS setup, DNS and trickled headers. The action kills/reaps a helper
still running after 16 seconds. Failures do not raise from the action. A fresh
ban invocation has a fresh ID; resubmitting it manually is a distinct event.

## Verification

From the repository root:

```sh
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s integrations/fail2ban/tests -v
PYTHONDONTWRITEBYTECODE=1 python3 integrations/fail2ban/tests/action_smoke.py /path/to/fail2ban-1.1.0
```

Tests use only the standard library, an installed OpenSSL executable for temporary
TLS certificates, and the real unpacked Fail2ban source for the smoke check. The
smoke runs a temporary unprivileged polling jail/socket and a harmless marker
action; it does not change the host firewall or running Fail2ban service. See the
[developer reference](../../docs/DEVELOPMENT.md#fail2ban-notification-action) for the
notification behavior and delivery limits.
