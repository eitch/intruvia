#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only
# Runs focused application/browser checks against a disposable PostgreSQL container.
set -euo pipefail
cd "$(dirname "$0")/../.."

set +u
source "${SDKMAN_DIR:-$HOME/.sdkman}/bin/sdkman-init.sh"
sdk use java "${INTRUVIA_TEST_JAVA_VERSION:-25.0.5.0+8-tem}"
sdk use maven "${INTRUVIA_TEST_MAVEN_VERSION:-3.10.0}"
set -u
java -version
mvn -version

export JUNIT_JAR="${JUNIT_JAR:-$HOME/.m2/repository/junit/junit/4.13.2/junit-4.13.2.jar}"
export PLAYWRIGHT_MODULE="${PLAYWRIGHT_MODULE:-/usr/lib/chatgpt/resources/cua_node/lib/node_modules/playwright}"
node="${NODE:-$HOME/.nvm/versions/node/v26.13.0/bin/node}"
"$node" --version

image="${INTRUVIA_TEST_POSTGRES_IMAGE:-postgres:18-bookworm}"
container="intruvia-032-ui-$$"
browser_output="$(mktemp -d "${TMPDIR:-/tmp}/intruvia-032-browser.XXXXXX")"
cleanup() {
	docker rm -f "$container" >/dev/null 2>&1 || true
	rm -rf -- "$browser_output"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
docker run --detach --rm --name "$container" --publish 127.0.0.1::5432 \
	--env POSTGRES_USER=intruvia_test --env POSTGRES_PASSWORD=intruvia_test \
	--env POSTGRES_DB=intruvia_test "$image" >/dev/null
for ((attempt = 0; attempt < 30; attempt++)); do
	if docker exec "$container" pg_isready -h 127.0.0.1 -U intruvia_test -d intruvia_test >/dev/null; then
		break
	fi
	sleep 1
done
docker exec "$container" pg_isready -h 127.0.0.1 -U intruvia_test -d intruvia_test
port="$(docker port "$container" 5432/tcp)"
export INTRUVIA_TEST_DB_URL="jdbc:postgresql://127.0.0.1:${port##*:}/intruvia_test"
export INTRUVIA_TEST_DB_USERNAME=intruvia_test
export INTRUVIA_TEST_DB_PASSWORD=intruvia_test

mvn -B -pl intruvia-app -am -Dit.test=ApplicationIT verify
INTRUVIA_BROWSER_OUTPUT_DIR="$browser_output" "$node" docs/verification/032-ui-redesign-browser.cjs
INTRUVIA_BROWSER_OUTPUT_DIR="$browser_output" "$node" docs/verification/015-browser-smoke.cjs
INTRUVIA_BROWSER_OUTPUT_DIR="$browser_output" "$node" docs/verification/016-browser.cjs