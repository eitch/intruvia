#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only

set +x
set -u
set -o pipefail
umask 077

fail() {
	printf '\nIntruvia Fail2ban setup: %s\n' "$1" >&2
	exit 1
}

if [ "$#" -ne 1 ]; then
	fail 'expected the HTTPS origin shown in the Intruvia installation command'
fi
origin=$1
if ! python3 - "$origin" <<'PY' >/dev/null 2>&1
import sys
from urllib.parse import urlsplit

try:
	origin = sys.argv[1]
	url = urlsplit(origin)
	valid = (url.scheme == 'https' and url.hostname and not url.username and not url.password and
			not url.path and not url.query and not url.fragment and
			(url.port is None or 1 <= url.port <= 65535) and origin == 'https://' + url.netloc)
except ValueError:
	valid = False
sys.exit(0 if valid else 1)
PY
then
	fail 'the origin must be an HTTPS origin without a path, credentials or query'
fi

printf '\nIntruvia Fail2ban setup\n=======================\n\n'
printf 'The one-time machine token is read from this terminal and is never shown.\n'
if ! IFS= read -r -s -p 'Machine token (hidden): ' token </dev/tty; then
	fail 'cannot read the token; run this command from an interactive terminal'
fi
printf '\n'
[ -n "$token" ] || fail 'the token was empty; no request was sent'

installer=$(mktemp) || fail 'cannot create a private temporary file; check /tmp permissions and free space'
trap 'unset token; rm -f -- "$installer"' EXIT
trap 'exit 1' HUP INT TERM

printf '\n[1/2] Downloading the authenticated setup over verified HTTPS...\n'
status=$(printf 'Authorization: Bearer %s\n' "$token" | curl -q --proto '=https' --fail --silent --show-error \
		--max-time 60 --header @- --output "$installer" --write-out '%{http_code}' \
		"$origin/api/v1/fail2ban/install.py") ||
	fail 'installer download failed; check the origin, TLS trust and token validity/scope'
[ "$status" = 200 ] || fail 'installer download did not return HTTP 200; no setup was run'

printf '\n[2/2] Starting setup with sudo. Follow the prompts below.\n'
printf '%s\n' "$token" | sudo python3 "$installer" "$origin"
result=$?
unset token
exit "$result"