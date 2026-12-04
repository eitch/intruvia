// SPDX-License-Identifier: AGPL-3.0-only

export function fail2banInstallCommand(origin) {
    const url = new URL(origin);
    if (url.protocol !== 'https:' || url.origin !== origin) return null;
    const quote = (value) => `'${value.replaceAll("'", "'\\''")}'`;
    const launcher = quote(`${origin}/api/v1/fail2ban/setup.sh`);
    return `(set +x; umask 077; t=$(mktemp) || exit 1; trap 'rm -f -- "$t"' EXIT; ` +
        `s=$(curl -qfsS --proto '=https' --max-time 60 -o "$t" -w '%{http_code}' ${launcher}) && ` +
        `[ "$s" = 200 ] || { echo 'Launcher download failed; setup not run.' >&2; exit 1; }; ` +
        `bash "$t" ${quote(origin)})`;
}