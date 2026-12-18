#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only
# Fingerprint development POMs and production sources, including local OIDC changes.
set -euo pipefail
cd "${1:?Pass the Strolch checkout directory}"
expected=200044dc69e445ad001d97ee48b9a0f15ed84979086305b7f3c9c2e1cdf9b94b
actual=$(git ls-files --cached --others --exclude-standard -z -- 'pom.xml' '*/pom.xml' '*/src/main/*' |
    LC_ALL=C sort -zu | xargs -0 sha256sum | sha256sum)
if [[ ${actual%% *} != "$expected" ]]; then
    echo "Strolch production sources differ from the verified OIDC baseline (got ${actual%% *})." >&2
    exit 1
fi
echo "Strolch OIDC source fingerprint verified."
