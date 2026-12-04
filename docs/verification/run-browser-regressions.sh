#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only
set -euo pipefail
cd "$(dirname "$0")/../.."

usage() {
	cat <<'USAGE'
Usage: bash docs/verification/run-browser-regressions.sh [all|viewer|admin|capacity|suite]

Groups: all (default), viewer, admin, capacity
Suites: viewer-ui, snapshot, live, recovery, admin-tables, admin-workflow
USAGE
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
	usage
	exit 0
fi
if (( $# > 1 )); then
	usage >&2
	exit 2
fi

suite="${1:-all}"
case "$suite" in
	all) suites=(viewer-ui snapshot live recovery admin-tables admin-workflow) ;;
	viewer) suites=(viewer-ui snapshot live recovery) ;;
	admin) suites=(admin-tables admin-workflow) ;;
	capacity) suites=(capacity) ;;
	viewer-ui|snapshot|live|recovery|admin-tables|admin-workflow) suites=("$suite") ;;
	*) printf 'Unknown suite or group: %s\n' "$suite" >&2; usage >&2; exit 2 ;;
esac

require_command() {
	command -v "$1" >/dev/null 2>&1 || { printf 'Required command not found: %s\n' "$1" >&2; exit 1; }
}

node_command="${NODE:-node}"
for command in docker mvn readlink; do require_command "$command"; done
require_command "$node_command"
java_command="$(command -v java || true)"
if [[ -z "$java_command" ]]; then
	printf 'Java is not on PATH. Select JDK 25+ (for example with SDKMAN), then retry.\n' >&2
	exit 1
fi
if [[ -z "${JAVA_HOME:-}" ]]; then
	JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$java_command")")")"
fi
export JAVA_HOME
[[ -x "$JAVA_HOME/bin/java" ]] || { printf 'JAVA_HOME does not contain bin/java: %s\n' "$JAVA_HOME" >&2; exit 1; }

export JUNIT_JAR="${JUNIT_JAR:-$HOME/.m2/repository/junit/junit/4.13.2/junit-4.13.2.jar}"
export PLAYWRIGHT_MODULE="${PLAYWRIGHT_MODULE:-playwright}"
if [[ ! -r "$JUNIT_JAR" ]]; then
	printf 'JUnit 4.13.2 jar not found at %s; set JUNIT_JAR to its location.\n' "$JUNIT_JAR" >&2
	exit 1
fi
"$node_command" --version
"$node_command" -e 'if (Number(process.versions.node.split(".")[0]) < 18) { console.error("Node.js 18 or newer is required."); process.exit(1); }'
"$node_command" -e 'require(process.env.PLAYWRIGHT_MODULE)' >/dev/null
if [[ -n "${CHROMIUM_EXECUTABLE_PATH:-}" && ! -x "$CHROMIUM_EXECUTABLE_PATH" ]]; then
	printf 'CHROMIUM_EXECUTABLE_PATH is not executable: %s\n' "$CHROMIUM_EXECUTABLE_PATH" >&2
	exit 1
fi
docker info >/dev/null
java -version
mvn -version

output_root="${INTRUVIA_BROWSER_OUTPUT_DIR:-target/verification/browser/$(date -u +%Y%m%dT%H%M%SZ)-$$}"
mkdir -p "$output_root"
output_root="$(cd "$output_root" && pwd)"
printf 'Browser verification artifacts: %s\n' "$output_root"

mvn -B -pl intruvia-app -am package

image="${INTRUVIA_TEST_POSTGRES_IMAGE:-postgres:18-bookworm}"
container_name="intruvia-verification-$$-$(date +%s)"
container_id=''
cleanup() {
	if [[ -n "$container_id" ]]; then docker rm -f "$container_id" >/dev/null 2>&1 || true; fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
container_id="$(docker run --detach --rm --name "$container_name" --publish 127.0.0.1::5432 \
	--env POSTGRES_USER=intruvia_test --env POSTGRES_PASSWORD=intruvia_test \
	--env POSTGRES_DB=intruvia_test "$image")"

ready=0
for ((attempt = 0; attempt < 30; attempt++)); do
	if docker exec "$container_id" pg_isready -h 127.0.0.1 -U intruvia_test -d intruvia_test >/dev/null; then
		ready=1
		break
	fi
	sleep 1
done
if (( ! ready )); then
	docker logs "$container_id" >&2
	printf 'Disposable PostgreSQL did not become ready.\n' >&2
	exit 1
fi
port="$(docker port "$container_id" 5432/tcp)"
export INTRUVIA_TEST_DB_URL="jdbc:postgresql://127.0.0.1:${port##*:}/intruvia_test"
export INTRUVIA_TEST_DB_USERNAME=intruvia_test
export INTRUVIA_TEST_DB_PASSWORD=intruvia_test

for current_suite in "${suites[@]}"; do
	suite_output="$output_root/$current_suite"
	mkdir -p "$suite_output"
	printf '\n=== Browser suite: %s ===\n' "$current_suite"
	if [[ "$current_suite" == capacity ]]; then
		capacity_mmdb="$suite_output/city.mmdb"
		"$JAVA_HOME/bin/java" -cp 'intruvia-core/target/test-classes:intruvia-app/target/intruvia/lib/*' \
			li.intruvia.core.geo.SyntheticCityDatabase "$capacity_mmdb"
			CAPACITY_MMDB="$capacity_mmdb" INTRUVIA_BROWSER_OUTPUT_DIR="$suite_output" \
			"$node_command" docs/verification/capacity-load-test.cjs | tee "$suite_output/runner.log"
	else
		case "$current_suite" in
			viewer-ui) browser_script=viewer-ui-browser.cjs ;;
			snapshot) browser_script=snapshot-viewer-browser-smoke.cjs ;;
			live) browser_script=live-highlights-browser.cjs ;;
			recovery) browser_script=browser-recovery-browser.cjs ;;
			admin-tables) browser_script=admin-tables-browser.cjs ;;
			admin-workflow) browser_script=deployment-admin-browser.cjs ;;
		esac
		INTRUVIA_BROWSER_OUTPUT_DIR="$suite_output" \
			"$node_command" "docs/verification/$browser_script" 2>&1 | tee "$suite_output/runner.log"
	fi
done

remaining_databases="$(docker exec "$container_id" psql -U intruvia_test -d intruvia_test -Atc \
	"SELECT count(*) FROM pg_database WHERE datname LIKE 'intruvia_test_%';")"
if [[ "$remaining_databases" != 0 ]]; then
	printf 'Fixture database cleanup failed: %s test databases remain.\n' "$remaining_databases" >&2
	exit 1
fi
printf '\nPASS: fixture databases cleaned up; the disposable PostgreSQL container will be removed.\n'
