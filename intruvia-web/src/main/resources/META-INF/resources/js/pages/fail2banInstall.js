// SPDX-License-Identifier: AGPL-3.0-only

export function fail2banInstallCommand(origin) {
	const url = new URL(origin);
	if (url.protocol !== 'https:' || url.origin !== origin) return null;
	const quote = (value) => `'${value.replaceAll("'", "'\\''")}'`;
	const download = quote(`${origin}/api/v1/fail2ban/install.py`);
	return `(set +x; umask 077; unset TOKEN; ` +
		`printf '%s\\n' 'Step 1/3: Enter the one-time token (input is hidden; it will not enter shell history).' >&2; ` +
		`if ! read -r -s -p 'Bearer token: ' TOKEN; then ` +
		`printf '%s\\n' 'Token input ended; no request was sent.' >&2; unset TOKEN; exit 1; fi; printf '\\n'; ` +
		`tmp=$(mktemp) || { printf '%s\\n' 'Could not create a private download file; check /tmp permissions and free space.' >&2; unset TOKEN; exit 1; }; ` +
		`trap 'rm -f -- "$tmp"' EXIT; ` +
		`printf '%s\\n' 'Step 2/3: Downloading the installer over verified HTTPS...' >&2; ` +
		`status=$(printf 'Authorization: Bearer %s\\n' "$TOKEN" | curl -q --proto '=https' --fail --silent --show-error ` +
		`--max-time 60 --header @- --output "$tmp" --write-out '%{http_code}' ${download}) || { ` +
		`printf '%s\\n' 'Download failed. Check the HTTPS origin, network/TLS trust, and token validity/scope; no installer was run.' >&2; ` +
		`unset TOKEN; exit 1; }; ` +
		`if [ "$status" != 200 ]; then ` +
		`printf '%s\\n' 'Download failed. Check the HTTPS origin, network/TLS trust, and token validity/scope; no installer was run.' >&2; ` +
		`unset TOKEN; exit 1; fi; ` +
		`printf '%s\\n' 'Step 3/3: Running setup as root; follow the jail-selection prompts...' >&2; ` +
		`printf '%s\\n' "$TOKEN" | sudo python3 "$tmp" ${quote(origin)}; result=$?; unset TOKEN; ` +
		`if [ "$result" -ne 0 ]; then printf '%s\\n' 'Setup did not complete. Follow the diagnostic above and inspect Fail2ban state before retrying.' >&2; fi; ` +
		`exit "$result")`;
}