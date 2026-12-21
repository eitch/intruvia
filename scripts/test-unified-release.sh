#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only
set -euo pipefail
export LC_ALL=C

root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
mkdir -p "$root/target"
work=$(mktemp -d "$root/target/unified-release-test.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
real_git=$(command -v git)
release_options=()
release_confirmation=
release_confirmation_eof=false
mastodon_instance=https://mastodon.example
mastodon_token=test-token-value
mastodon_visibility=
expected_mastodon_visibility=public
github_token=
expected_gh_token=
github_cli_token=
test_extra_secrets=()
release_test_unset_config_env=false
expected_mastodon_text='Intruvia release review — ready: quote "ok" & track it.'
mastodon_text_file="$work/mastodon.txt"
expected_mastodon_text_file=
use_generated_mastodon_text=false
github_repository=owner/intruvia
expected_previous_release_tag=
change_remote_after_approval=false
changed_remote_url=https://github.com/changed/repository.git
change_head_after_approval=false
add_remote_tag_after_approval=false
bin="$work/bin"
mkdir -p "$bin"

cat > "$bin/git" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
real_git=$RELEASE_TEST_REAL_GIT
args=("$@")
while [[ ${args[0]:-} == -C ]]; do
	args=("${args[@]:2}")
done
if [[ ${args[0]:-} == remote && ${args[1]:-} == get-url ]]; then
	if [[ ${args[2]:-} == --push ]]; then
		printf '%s\n' "${RELEASE_TEST_PUSH_URL:-$RELEASE_TEST_REMOTE_URL}"
	elif [[ ${RELEASE_TEST_CHANGE_REMOTE_AFTER_APPROVAL:-} == true ]]; then
		read_count_file="$RELEASE_TEST_LOG.remote-read-count"
		read_count=0
		[[ ! -f $read_count_file ]] || read_count=$(<"$read_count_file")
		read_count=$((read_count + 1))
		printf '%s\n' "$read_count" > "$read_count_file"
		if ((read_count > 1)); then
			printf '%s\n' "$RELEASE_TEST_CHANGED_REMOTE_URL"
		else
			printf '%s\n' "$RELEASE_TEST_REMOTE_URL"
		fi
	else
		printf '%s\n' "$RELEASE_TEST_REMOTE_URL"
	fi
	exit 0
fi
if [[ ${args[0]:-} == ls-remote && ${args[1]:-} == --exit-code &&
	${args[-1]:-} == "refs/tags/v$RELEASE_TEST_VERSION" ]]; then
	read_count_file="$RELEASE_TEST_LOG.release-tag-check-count"
	read_count=0
	[[ ! -f $read_count_file ]] || read_count=$(<"$read_count_file")
	read_count=$((read_count + 1))
	printf '%s\n' "$read_count" > "$read_count_file"
	if ((read_count == 1)); then
		expected_progress='Checking the configured remote for the proposed release tag'
	else
		expected_progress='Revalidating repository synchronization and remote release state'
	fi
	if [[ $(<"$RELEASE_TEST_OUTPUT") != *"$expected_progress"* ]]; then
		: > "$RELEASE_TEST_LOG.remote-tag-progress-failed"
	fi
	printf 'test-command-start: git ls-remote release tag\n' >&2
	set +e
	"$real_git" "$@"
	status=$?
	set -e
	exit "$status"
elif [[ ${args[0]:-} == ls-remote ]]; then
	case ${args[1]:-} in
		--heads) printf 'test-command-start: git ls-remote release branch\n' >&2 ;;
		*) printf 'test-command-start: git ls-remote stable tags\n' >&2 ;;
	esac
fi
if [[ ${args[0]:-} == push ]]; then
	ref=${args[2]:-}
	case $ref in
		HEAD:refs/heads/*)
			if [[ -e $RELEASE_TEST_LOG.branch-pushed ]]; then
				printf 'test-command-start: git push next development branch\n' >&2
			else
				printf 'test-command-start: git push release branch\n' >&2
			fi
			printf 'git-push branch\n' >> "$RELEASE_TEST_LOG"
			if [[ ${RELEASE_TEST_FAIL:-} == push-branch && ! -e $RELEASE_TEST_LOG.branch-pushed ]]; then
				exit 41
			fi
			if [[ ${RELEASE_TEST_FAIL:-} == push-snapshot && -e $RELEASE_TEST_LOG.branch-pushed ]]; then
				exit 43
			fi
			: > "$RELEASE_TEST_LOG.branch-pushed"
			;;
		refs/tags/*)
			printf 'test-command-start: git push release tag\n' >&2
			printf 'git-push tag\n' >> "$RELEASE_TEST_LOG"
			if [[ ${RELEASE_TEST_FAIL:-} == push-tag ]]; then
				exit 42
			fi
			;;
	esac
fi
if [[ ${args[0]:-} == status ]]; then
	if [[ ${RELEASE_TEST_CHANGE_HEAD_AFTER_APPROVAL:-} == true && ! -e $RELEASE_TEST_LOG.head-changed ]]; then
		: > "$RELEASE_TEST_LOG.head-changed"
		printf '%s\n' 'post-approval head change' > "$RELEASE_TEST_PROJECT/post-approval-change.txt"
		"$real_git" -C "$RELEASE_TEST_PROJECT" add -- post-approval-change.txt
		"$real_git" -C "$RELEASE_TEST_PROJECT" commit --quiet -m 'Post-approval history change'
		"$real_git" -C "$RELEASE_TEST_PROJECT" push --quiet origin main
	fi
	if [[ ${RELEASE_TEST_ADD_REMOTE_TAG_AFTER_APPROVAL:-} == true && ! -e $RELEASE_TEST_LOG.tag-added ]]; then
		: > "$RELEASE_TEST_LOG.tag-added"
		"$real_git" --git-dir="$RELEASE_TEST_BARE" update-ref refs/tags/v1.2.2 "$RELEASE_TEST_INITIAL_COMMIT"
	fi
fi
exec "$real_git" "$@"
EOF

cat > "$bin/gh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
case "${1:-} ${2:-}" in
	'auth status')
		[[ $(<"$RELEASE_TEST_OUTPUT") == *'Checking Docker availability and GitHub access'* ]] || {
			printf '%s\n' 'GitHub-access progress was not visible before authentication check' >&2
			exit 92
		}
		printf 'test-command-start: GitHub authentication check\n' >&2
		[[ ${GH_TOKEN:-} == "${RELEASE_TEST_EXPECTED_GH_TOKEN:-}" ]] || exit 56
		if [[ -n ${GH_TOKEN:-} ]]; then
			[[ " $* " != *"$GH_TOKEN"* ]] || exit 57
		fi
		exit 0
		;;
	'repo view')
		printf 'test-command-start: GitHub repository check\n' >&2
		printf '%s\n' "$RELEASE_TEST_GITHUB_REPOSITORY"
		;;
	'api --paginate')
		printf 'test-command-start: GitHub release listing\n' >&2
		printf '%s\n' "${RELEASE_TEST_EXISTING_RELEASES:-}"
		;;
	'release create')
		printf 'test-command-start: GitHub release create\n' >&2
		printf 'gh-create %s\n' "$3" >> "$RELEASE_TEST_LOG"
		[[ " $* " == *' --notes-file - '* ]] || exit 59
		cat > "$RELEASE_TEST_LOG.notes"
		for argument in "${@:4}"; do
			case $argument in
				*.tar.gz|*.tar.gz.sha256) printf 'gh-asset %s\n' "${argument##*/}" >> "$RELEASE_TEST_LOG" ;;
			esac
		done
		[[ ${RELEASE_TEST_FAIL:-} != github ]]
		;;
	'release view')
		printf 'test-command-start: GitHub release view\n' >&2
		printf 'gh-view %s\n' "$3" >> "$RELEASE_TEST_LOG"
		[[ ${RELEASE_TEST_FAIL:-} != github-view ]] || exit 44
		printf '{"url":"https://github.com/%s/releases/tag/%s","assets":[{"name":"intruvia-deployment-%s.tar.gz"},{"name":"intruvia-deployment-%s.tar.gz.sha256"}]}\n' \
			"$RELEASE_TEST_GITHUB_REPOSITORY" "$3" "$RELEASE_TEST_VERSION" "$RELEASE_TEST_VERSION"
		;;
	*) exit 45 ;;
esac
EOF

cat > "$bin/curl" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
printf 'test-command-start: Mastodon post\n' >&2
arguments=$*
[[ $arguments == *'--config -'* ]] || exit 50
[[ $arguments == *"${RELEASE_TEST_EXPECTED_MASTODON_INSTANCE%/}/api/v1/statuses"* ]] || exit 51
[[ $arguments != *"$MASTODON_ACCESS_TOKEN"* ]] || exit 52
if [[ -n ${GH_TOKEN:-} ]]; then
	[[ $arguments != *"$GH_TOKEN"* ]] || exit 60
fi
status_found=false
for argument in "$@"; do
	case $argument in
		status=*)
			if [[ ${argument#status=} != "$RELEASE_TEST_EXPECTED_MASTODON_TEXT" ]]; then
				printf 'Expected Mastodon status: %s\nReceived Mastodon status: %s\n' \
					"$RELEASE_TEST_EXPECTED_MASTODON_TEXT" "${argument#status=}" >&2
				exit 53
			fi
			status_found=true
			;;
	esac
done
[[ $status_found == true ]] || exit 54
visibility_found=false
for argument in "$@"; do
	case $argument in
		visibility=*)
			[[ ${argument#visibility=} == "$RELEASE_TEST_EXPECTED_MASTODON_VISIBILITY" ]] || exit 58
			visibility_found=true
			;;
	esac
done
[[ $visibility_found == true ]] || exit 59
configuration=
while IFS= read -r line; do
	configuration+="$line"$'\n'
done
[[ $configuration == *"Authorization: Bearer $MASTODON_ACCESS_TOKEN"* ]] || exit 55
printf 'mastodon\n' >> "$RELEASE_TEST_LOG"
[[ ${RELEASE_TEST_FAIL:-} != mastodon ]]
EOF
chmod 0755 "$bin/curl"

cat > "$bin/docker" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
case "${1:-} ${2:-}" in
	'info ')
		[[ $(<"$RELEASE_TEST_OUTPUT") == *'Checking Docker availability and GitHub access'* ]] || {
			printf '%s\n' 'Docker progress was not visible before availability check' >&2
			exit 93
		}
		printf 'test-command-start: Docker availability check\n' >&2
		exit 0
		;;
	'manifest inspect')
		read_count_file="$RELEASE_TEST_LOG.registry-check-count"
		read_count=0
		[[ ! -f $read_count_file ]] || read_count=$(<"$read_count_file")
		read_count=$((read_count + 1))
		printf '%s\n' "$read_count" > "$read_count_file"
		if ((read_count == 1)); then
			expected_progress="Checking registry availability for Docker image images.strolch.li/intruvia:$RELEASE_TEST_VERSION"
		else
			expected_progress="Rechecking registry availability for Docker image images.strolch.li/intruvia:$RELEASE_TEST_VERSION"
		fi
		[[ $(<"$RELEASE_TEST_OUTPUT") == *"$expected_progress"* ]] || {
			printf '%s\n' "$expected_progress" > "$RELEASE_TEST_LOG.registry-progress-failed"
		}
		printf 'test-command-start: Docker registry manifest check\n' >&2
		if [[ ${RELEASE_TEST_IMAGE_EXISTS:-} == true ]]; then
			printf '{"schemaVersion":2}\n'
			exit 0
		fi
		printf 'manifest unknown: manifest unknown\n' >&2
		exit 1
		;;
	'tag '* )
		printf 'test-command-start: Docker image tag\n' >&2
		printf 'docker-tag %s %s\n' "$2" "$3" >> "$RELEASE_TEST_LOG"
		[[ ${RELEASE_TEST_FAIL:-} != docker-tag-minor || $3 != *:1.2 ]] || exit 47
		[[ ${RELEASE_TEST_FAIL:-} != docker-tag-latest || $3 != *:latest ]] || exit 49
		;;
	'push '*)
		printf 'test-command-start: Docker image push %s\n' "$2" >&2
		printf 'docker-push %s\n' "$2" >> "$RELEASE_TEST_LOG"
		[[ ${RELEASE_TEST_FAIL:-} != docker-push ]] || exit 48
		[[ ${RELEASE_TEST_FAIL:-} != docker-push-minor || $2 != *:1.2 ]]
		[[ ${RELEASE_TEST_FAIL:-} != docker-push-latest || $2 != *:latest ]]
		;;
	*) exit 46 ;;
esac
EOF

cat > "$bin/mvn" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
printf 'test-command-start: Maven package\n' >&2
version=$(python3 "$PWD/scripts/update-maven-reactor-version.py" check "$PWD")
printf 'package %s\n' "$version" >> "$RELEASE_TEST_LOG"
[[ ${RELEASE_TEST_FAIL:-} != package ]] || exit 1
if [[ ${RELEASE_TEST_MUTATE_MASTODON_TEXT:-} == true ]]; then
	printf '%s\n' 'changed after approval' > "$RELEASE_TEST_MASTODON_TEXT_FILE"
fi
mkdir -p "$PWD/intruvia-app/target/intruvia"
printf 'fixture distribution\n' > "$PWD/intruvia-app/target/intruvia/intruvia-app-$version.jar"
EOF
cat > "$bin/java" <<'EOF'
#!/usr/bin/env bash
exit 0
EOF
chmod 0755 "$bin/git" "$bin/gh" "$bin/docker" "$bin/mvn" "$bin/java"

fail() {
	printf 'FAIL: %s\n' "$*" >&2
	exit 1
}

expected_mastodon_post() {
	local release_version=$1 repository=$2 text_file=${expected_mastodon_text_file:-$mastodon_text_file}
	if [[ $use_generated_mastodon_text == true ]]; then
		printf '%s' "$expected_mastodon_text"
	else
		printf '%s\n\nIntruvia %s release: https://github.com/%s/releases/tag/v%s' \
			"$(<"$text_file")" "$release_version" "$repository" "$release_version"
	fi
}

expected_release_notes() {
	local previous_tag=$1 repository=$2 head_commit=$3
	python3 - "$project" "$repository" "$previous_tag" "$head_commit" <<'PY'
import re
import subprocess
import sys

project, repository, previous_tag, head_commit = sys.argv[1:]
revision = f"{previous_tag}..{head_commit}" if previous_tag else head_commit
output = subprocess.run(
    ["git", "-C", project, "log", "--reverse", "--format=%H%x09%s", revision],
    check=True,
    capture_output=True,
    text=True,
).stdout
lines = ["## Changes", ""]
for entry in output.splitlines():
    commit, subject = entry.split("\t", 1)
    subject = re.sub(r"([\\`*_{}\[\]<>()#+.!|])", r"\\\1", subject)
    lines.append(f"- [{subject}](https://github.com/{repository}/commit/{commit}) (`{commit[:7]}`)")
    lines.append("")
if previous_tag:
    lines.append(
        f"[Full changelog](https://github.com/{repository}/compare/{previous_tag}...{head_commit})"
    )
else:
    lines.append(f"[Full commit history](https://github.com/{repository}/commits/{head_commit})")
print("\n".join(lines))
PY
}

assert_preview_before_confirmation() {
	local release_head=$1 expected_notes
	expected_notes=$(expected_release_notes "$expected_previous_release_tag" "$github_repository" "$release_head")
	printf '%s\n' "$expected_notes" > "$work/expected-preview"
	python3 - "$output" "$work/expected-preview" <<'PY'
import sys
from pathlib import Path

output = Path(sys.argv[1]).read_text()
notes = Path(sys.argv[2]).read_text().rstrip("\n")
prompt = "Confirm the release gates passed and proceed? [Y/n] "
if notes not in output:
    raise SystemExit("release plan omitted the complete expected GitHub changelog")
if prompt not in output:
    raise SystemExit("release confirmation prompt was not displayed for piped input")
if output.index(notes) >= output.index(prompt):
    raise SystemExit("release notes were not displayed before the confirmation prompt")
PY
}

assert_progress_before() {
	local progress=$1 marker=$2
	python3 - "$output" "$progress" "$marker" <<'PY'
import sys
from pathlib import Path

output = Path(sys.argv[1]).read_text()
progress, marker = sys.argv[2:]
if progress not in output:
    raise SystemExit(f"release output omitted progress message: {progress}")
if marker not in output:
    raise SystemExit(f"release output omitted command-start marker: {marker}")
if output.index(progress) >= output.index(marker):
    raise SystemExit(f"progress message did not precede command start: {progress}")
PY
}

add_commit() {
	local subject=$1 path=$2
	printf '%s\n' "$subject" > "$project/$path"
	"$real_git" -C "$project" add -- "$path"
	"$real_git" -C "$project" commit --quiet -m "$subject"
	"$real_git" -C "$project" push --quiet origin main
}

add_release_tag() {
	local tag=$1
	"$real_git" -C "$project" tag -a "$tag" -m "$tag"
	"$real_git" -C "$project" push --quiet origin "refs/tags/$tag"
}

setup_project() {
	local name=$1 version=$2 configured_remote=${3:-git@github.com:owner/intruvia.git}
	local configured_repository=${4:-owner/intruvia}
	case_root="$work/$name"
	project="$case_root/project"
	expected_previous_release_tag=
	bare="$case_root/remote.git"
	log="$case_root/commands.log"
	output="$case_root/output.log"
	remote_url=$configured_remote
	github_repository=$configured_repository
	push_url=
	mkdir -p "$project/scripts"
	"$real_git" init --quiet --bare "$bare"
	"$real_git" init --quiet -b main "$project"
	"$real_git" -C "$project" config user.name 'Release Test'
	"$real_git" -C "$project" config user.email 'release-test@example.invalid'
	cp -p "$root/scripts/release.sh" "$project/scripts/"
	cp -p "$root/scripts/release-config.sh" "$project/scripts/"
	cp -p "$root/scripts/update-maven-reactor-version.py" "$project/scripts/"
	cat > "$project/pom.xml" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
	<modelVersion>4.0.0</modelVersion>
	<groupId>li.intruvia</groupId>
	<artifactId>intruvia</artifactId>
	<packaging>pom</packaging>
	<modules>
		<module>intruvia-core</module>
		<module>intruvia-rest</module>
		<module>intruvia-web</module>
		<module>intruvia-app</module>
	</modules>
	<version>$version</version>
</project>
EOF
	printf 'target/\n' > "$project/.gitignore"
	for module in intruvia-core intruvia-rest intruvia-web intruvia-app; do
		mkdir -p "$project/$module"
		cat > "$project/$module/pom.xml" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
	<modelVersion>4.0.0</modelVersion>
	<parent>
		<groupId>li.intruvia</groupId>
		<artifactId>intruvia</artifactId>
		<version>$version</version>
	</parent>
	<artifactId>$module</artifactId>
</project>
EOF
	done
 cat > "$project/scripts/verify-postgresql.sh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
printf 'test-command-start: PostgreSQL-backed verification\n' >&2
root=$(cd "$(dirname "$0")/.." && pwd)
version=$(python3 "$root/scripts/update-maven-reactor-version.py" check "$root")
printf 'verify %s\n' "$version" >> "$RELEASE_TEST_LOG"
[[ ${RELEASE_TEST_FAIL:-} != verify ]]
mkdir -p "$root/intruvia-app/target/intruvia"
printf 'fixture distribution\n' > "$root/intruvia-app/target/intruvia/intruvia-app-$version.jar"
EOF
 cat > "$project/scripts/build-deployment-image.sh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
printf 'test-command-start: Docker image build\n' >&2
printf 'image-build %s\n' "$1" >> "$RELEASE_TEST_LOG"
[[ ${RELEASE_TEST_FAIL:-} != image-build ]]
EOF
 cat > "$project/scripts/build-deployment-tarball.sh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
printf 'test-command-start: deployment bundle build\n' >&2
version=$1
image=$2
output=$3
archive="intruvia-deployment-$version.tar.gz"
mkdir -p "$output"
printf 'bundle %s %s\n' "$version" "$image" >> "$RELEASE_TEST_LOG"
[[ ${RELEASE_TEST_FAIL:-} != bundle ]] || exit 1
printf 'fixture archive for %s\n' "$version" > "$output/$archive"
(cd "$output" && sha256sum "$archive" > "$archive.sha256")
EOF
	chmod 0755 "$project/scripts/verify-postgresql.sh" "$project/scripts/build-deployment-image.sh" \
		"$project/scripts/build-deployment-tarball.sh"
	printf '%s\n' "$expected_mastodon_text" > "$work/mastodon.txt"
	"$real_git" -C "$project" add -- .
	"$real_git" -C "$project" commit --quiet -m 'Initial fixture'
	"$real_git" -C "$project" remote add origin "$bare"
	"$real_git" -C "$project" push --quiet --set-upstream origin main
	"$real_git" --git-dir="$bare" symbolic-ref HEAD refs/heads/main
	initial_commit=$("$real_git" -C "$project" rev-parse HEAD)
	: > "$log"
}

invoke_release() (
	cd "$project"
	: > "$log.release-tag-check-count"
	: > "$log.registry-check-count"
	rm -f -- "$log.remote-tag-progress-failed" "$log.registry-progress-failed" "$log.branch-pushed"
	export PATH="$bin:$PATH"
	export XDG_CONFIG_HOME="$case_root/config"
	export RELEASE_TEST_LOG="$log"
	export RELEASE_TEST_OUTPUT="$output"
	export RELEASE_TEST_REAL_GIT="$real_git"
	export RELEASE_TEST_PROJECT="$project"
	export RELEASE_TEST_BARE="$bare"
	export RELEASE_TEST_INITIAL_COMMIT="$initial_commit"
	export RELEASE_TEST_REMOTE_URL="$remote_url"
	export RELEASE_TEST_PUSH_URL="${push_url:-$remote_url}"
	export RELEASE_TEST_GITHUB_REPOSITORY="$github_repository"
	export RELEASE_TEST_VERSION="$expected_release"
	export RELEASE_TEST_FAIL="${test_fail:-}"
	export RELEASE_TEST_IMAGE_EXISTS="${image_exists:-}"
	export RELEASE_TEST_EXISTING_RELEASES="${existing_releases:-}"
	export RELEASE_TEST_EXPECTED_MASTODON_TEXT="$(expected_mastodon_post "$expected_release" "$github_repository")"
	export RELEASE_TEST_EXPECTED_MASTODON_VISIBILITY="$expected_mastodon_visibility"
	export RELEASE_TEST_EXPECTED_MASTODON_INSTANCE="$mastodon_instance"
	export RELEASE_TEST_EXPECTED_GH_TOKEN="${expected_gh_token:-}"
	export RELEASE_TEST_MASTODON_TEXT_FILE="$work/mastodon.txt"
	export RELEASE_TEST_MUTATE_MASTODON_TEXT="${mutate_mastodon_text:-}"
	export RELEASE_TEST_GITHUB_REPOSITORY="$github_repository"
	export RELEASE_TEST_CHANGE_REMOTE_AFTER_APPROVAL="$change_remote_after_approval"
	export RELEASE_TEST_CHANGED_REMOTE_URL="$changed_remote_url"
	export RELEASE_TEST_CHANGE_HEAD_AFTER_APPROVAL="$change_head_after_approval"
	export RELEASE_TEST_ADD_REMOTE_TAG_AFTER_APPROVAL="$add_remote_tag_after_approval"
	if [[ $release_test_unset_config_env == true ]]; then
		unset GITHUB_TOKEN GH_TOKEN MASTODON_INSTANCE MASTODON_ACCESS_TOKEN MASTODON_VISIBILITY MASTODON_TEXT_FILE
	else
		export MASTODON_INSTANCE="$mastodon_instance"
		export MASTODON_ACCESS_TOKEN="$mastodon_token"
		export MASTODON_TEXT_FILE="$mastodon_text_file"
		if [[ -n $github_token ]]; then
			export GITHUB_TOKEN="$github_token"
		else
			unset GITHUB_TOKEN
		fi
		if [[ -n $mastodon_visibility ]]; then
			export MASTODON_VISIBILITY="$mastodon_visibility"
		else
			unset MASTODON_VISIBILITY
		fi
		if [[ -n $github_cli_token ]]; then
			export GH_TOKEN="$github_cli_token"
		else
			unset GH_TOKEN
		fi
	fi
	if [[ $use_generated_mastodon_text == true ]]; then
		unset MASTODON_TEXT_FILE
	else
		export MASTODON_TEXT_FILE="$mastodon_text_file"
	fi
 if [[ $release_confirmation_eof == true ]]; then
		printf '%s\n' "$release_type" | "$project/scripts/release.sh" "${release_options[@]}"
	else
		printf '%s\n' "$release_type" "$release_confirmation" | \
			"$project/scripts/release.sh" "${release_options[@]}"
	fi
)

expect_failure() {
	local expected=$1 result
	if invoke_release > "$output" 2>&1; then
		fail "expected failure containing: $expected"
	fi
	result=$(<"$output")
	[[ $result == *"$expected"* ]] || {
		printf '%s\n' "$result" >&2
		fail "failure did not report: $expected"
	}
	[[ $result == *'Manual recovery:'* ]] || fail 'failure omitted manual recovery guidance'
}

assert_mastodon_preflight_failure() {
	local expected=$1
	expect_failure "$expected"
	assert_release_unchanged 1.2.3 v1.2.4
	[[ ! -s $log ]] || fail 'invalid Mastodon settings performed release or publication actions'
}

assert_release_unchanged() {
	local original_version=$1 tag=$2
	[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == "$original_version" ]] ||
		fail 'unapproved release modified the Maven POM versions'
	if "$real_git" -C "$project" show-ref --verify --quiet "refs/tags/$tag"; then
		fail "unapproved release created local tag $tag"
	fi
	[[ -z $("$real_git" -C "$project" ls-remote --tags --refs origin "refs/tags/$tag") ]] ||
		fail "unapproved release published remote tag $tag"
	[[ -z $("$real_git" -C "$project" status --porcelain=v1 --untracked-files=all) ]] ||
		fail 'unapproved release modified the Git worktree'
	[[ $("$real_git" -C "$project" rev-parse HEAD) == "$initial_commit" ]] ||
		fail 'unapproved release modified the local branch ref'
	[[ $("$real_git" --git-dir="$bare" rev-parse refs/heads/main) == "$initial_commit" ]] ||
		fail 'unapproved release modified the remote branch ref'
	[[ ! -s $log ]] || fail 'unapproved release performed release actions'
}

assert_success() {
	local release_version=$1 next_version=$2 tag=$3
	local build_step expected_post expected_notes release_head remote_tag_check_count registry_check_count
	expected_post=$(expected_mastodon_post "$release_version" "$github_repository")
	release_head=$("$real_git" -C "$project" rev-parse HEAD)
	invoke_release > "$output" 2>&1 || {
		printf '%s\n' "$(<"$output")" >&2
		fail "release $tag did not complete"
	}
	assert_preview_before_confirmation "$release_head" || fail "release $tag did not preview its exact changelog before confirmation"
	remote_tag_check_count=missing
	registry_check_count=missing
	[[ ! -f $log.release-tag-check-count ]] || remote_tag_check_count=$(<"$log.release-tag-check-count")
	[[ ! -f $log.registry-check-count ]] || registry_check_count=$(<"$log.registry-check-count")
	[[ ! -e $log.remote-tag-progress-failed && $remote_tag_check_count == 2 ]] || {
		printf 'Remote tag checks: %s; ordering miss: %s\n' "$remote_tag_check_count" \
			"$(test -e "$log.remote-tag-progress-failed" && printf yes || printf no)" >&2
		fail 'remote tag progress was not visible before both checks'
	}
	[[ ! -e $log.registry-progress-failed && $registry_check_count == 2 ]] || {
		printf 'Registry checks: %s; ordering miss: %s\n' "$registry_check_count" \
			"$(test -e "$log.registry-progress-failed" && printf yes || printf no)" >&2
		fail 'registry progress was not visible before both checks'
	}
	[[ $(<"$output") == *"Checking the configured remote for the proposed release tag $tag..."* ]] ||
		fail 'remote tag check progress was not shown'
	assert_progress_before 'Revalidating repository synchronization and remote release state...' \
		'test-command-start: git ls-remote release branch' || fail 'remote synchronization progress was not shown before the check'
	[[ $(<"$output") == *'Checking Docker availability and GitHub access...'* ]] ||
		fail 'Docker/GitHub access progress was not shown'
	assert_progress_before "Checking whether GitHub release $tag already exists..." \
		'test-command-start: GitHub release listing' || fail 'GitHub release-check progress was not shown before the check'
	[[ $(<"$output") == *"Checking registry availability for Docker image images.strolch.li/intruvia:$release_version..."* ]] ||
		fail 'registry-check progress was not shown'
	expected_notes=$(expected_release_notes "$expected_previous_release_tag" "$github_repository" "$release_head")
	printf '%s\n' "$expected_notes" > "$work/expected-release-notes"
	cmp "$work/expected-release-notes" "$log.notes" || fail "GitHub release $tag did not receive the exact expected changelog"
	[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == "$next_version" ]] ||
		fail "POM reactor did not advance to $next_version"
	local release_commit remote_branch remote_tag
	release_commit=$("$real_git" -C "$project" rev-parse "$tag^{commit}")
	"$real_git" -C "$project" show "$tag:pom.xml" | grep -Fq "<version>$release_version</version>" ||
		fail "tag $tag does not contain release version $release_version"
	remote_branch=$("$real_git" --git-dir="$bare" rev-parse refs/heads/main)
	[[ $remote_branch == $("$real_git" -C "$project" rev-parse HEAD) ]] || fail 'next-SNAPSHOT branch was not pushed'
	remote_tag=$("$real_git" --git-dir="$bare" rev-parse "refs/tags/$tag")
	[[ $remote_tag == $("$real_git" -C "$project" rev-parse "refs/tags/$tag") ]] || fail 'release tag was not pushed'
	[[ $("$real_git" -C "$project" rev-parse "$tag^{commit}") == "$release_commit" ]] || fail 'release tag commit changed'
	if [[ ${release_options[0]:-} == --with-tests ]]; then
		build_step="verify $release_version"
		assert_progress_before "Running PostgreSQL-backed verification for release version $release_version..." \
			'test-command-start: PostgreSQL-backed verification' || fail 'verification progress was not shown before the check'
		[[ $(<"$output") == *'Maven build: PostgreSQL-backed verification (--with-tests)'* ]] ||
			fail 'release plan did not identify opt-in PostgreSQL verification'
	else
		build_step="package $release_version"
		assert_progress_before "Building Maven release package at $release_version (tests skipped)..." \
			'test-command-start: Maven package' || fail 'Maven progress was not shown before packaging'
		[[ $(<"$output") == *'Maven build: clean package -DskipTests (tests skipped)'* ]] ||
			fail 'release plan did not identify the default package-only build'
	fi
	assert_progress_before "Building Docker image images.strolch.li/intruvia:$release_version..." \
		'test-command-start: Docker image build' || fail 'image-build progress was not shown before the build'
	assert_progress_before "Creating deployment bundle intruvia-deployment-$release_version.tar.gz and checksum..." \
		'test-command-start: deployment bundle build' || fail 'bundle progress was not shown before the build'
	assert_progress_before "Pushing release branch main..." \
		'test-command-start: git push release branch' || fail 'release branch progress was not shown before the push'
	assert_progress_before "Pushing release tag $tag..." \
		'test-command-start: git push release tag' || fail 'release tag progress was not shown before the push'
	for pushed_tag in "${release_version%%.*}" "${release_version%.*}" "$release_version" latest; do
		assert_progress_before "Pushing Docker image images.strolch.li/intruvia:$pushed_tag..." \
			"test-command-start: Docker image push images.strolch.li/intruvia:$pushed_tag" ||
			fail "Docker push progress was not shown before pushing tag $pushed_tag"
	done
	assert_progress_before "Creating GitHub release $tag with the reviewed notes and assets..." \
		'test-command-start: GitHub release create' || fail 'GitHub release progress was not shown before creation'
	assert_progress_before "Verifying GitHub release assets for $tag..." \
		'test-command-start: GitHub release view' || fail 'GitHub asset-verification progress was not shown before the check'
	assert_progress_before 'Pushing next development version ' \
		'test-command-start: git push next development branch' || fail 'next development push progress was not shown before the push'
	assert_progress_before 'Posting the reviewed Mastodon announcement...' \
		'test-command-start: Mastodon post' || fail 'Mastodon progress was not shown before the request'
	[[ $(<"$output") == *"Commit release versions, create annotated tag $tag, and push the release branch and tag"* ]] ||
		fail 'release plan did not describe the Git branch and tag publication'
	[[ $(<"$output") == *"Push Docker image tags: images.strolch.li/intruvia:${release_version%%.*}, images.strolch.li/intruvia:${release_version%.*}, images.strolch.li/intruvia:$release_version, images.strolch.li/intruvia:latest"* ]] ||
		fail 'release plan did not describe all Docker image pushes'
	[[ $(<"$output") == *"Create GitHub release $tag with intruvia-deployment-$release_version.tar.gz and its checksum"* ]] ||
		fail 'release plan did not describe the GitHub release assets'
	[[ $(<"$output") == *"Commit and push the next development version $next_version"* ]] ||
		fail 'release plan did not describe the next SNAPSHOT transition'
	[[ $(<"$output") == *"Post the reviewed Mastodon announcement once to $mastodon_instance"* ]] ||
		fail 'release plan did not describe the Mastodon announcement destination'
	[[ $(<"$output") == *"$expected_post"* ]] ||
		fail 'release plan did not display the exact reviewed Mastodon text'
	[[ $(<"$output") == *"Mastodon visibility: $expected_mastodon_visibility"* ]] ||
		fail 'release plan did not display the Mastodon visibility'
	for secret in "$mastodon_token" "$expected_gh_token" "$github_token" "${test_extra_secrets[@]}"; do
		[[ -z $secret || $(<"$output") != *"$secret"* ]] || fail 'release output disclosed a configured token'
	done
	printf '%s\n' \
		"$build_step" \
		"image-build images.strolch.li/intruvia:$release_version" \
		"docker-tag images.strolch.li/intruvia:$release_version images.strolch.li/intruvia:${release_version%%.*}" \
		"docker-tag images.strolch.li/intruvia:$release_version images.strolch.li/intruvia:${release_version%.*}" \
		"docker-tag images.strolch.li/intruvia:$release_version images.strolch.li/intruvia:latest" \
		"bundle $release_version images.strolch.li/intruvia:$release_version" \
		'git-push branch' \
		'git-push tag' \
		"docker-push images.strolch.li/intruvia:${release_version%%.*}" \
		"docker-push images.strolch.li/intruvia:${release_version%.*}" \
		"docker-push images.strolch.li/intruvia:$release_version" \
		'docker-push images.strolch.li/intruvia:latest' \
		"gh-create $tag" \
		"gh-asset intruvia-deployment-$release_version.tar.gz" \
		"gh-asset intruvia-deployment-$release_version.tar.gz.sha256" \
		"gh-view $tag" \
		'git-push branch' \
		'mastodon' > "$work/expected.log"
	cmp "$work/expected.log" "$log" || fail "publication order or GitHub assets were incorrect for $tag"
	expected_previous_release_tag=$tag
}

release_type=major
expected_release=2.0.0
expected_tag=v2.0.0
release_options=()
release_confirmation=yes
setup_project major 1.2.3
assert_success 2.0.0 2.0.1-SNAPSHOT v2.0.0
release_confirmation=

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
setup_project first-release-changelog 1.2.3
add_commit 'First unpublished change' first-change.txt
add_commit 'Escape [commit] _subject_' second-change.txt
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4

expected_release=1.2.4
expected_tag=v1.2.4
setup_project changelog-boundaries 1.2.3
add_release_tag v1.0.0
add_commit 'First post-release change' first-post-release.txt
add_release_tag v1.1.0
add_release_tag v9.0.0-rc.1
add_commit 'Second post-release change' second-post-release.txt
"$real_git" -C "$project" switch --quiet --create unrelated "$initial_commit"
printf '%s\n' 'unreachable stable release history' > "$project/unrelated.txt"
"$real_git" -C "$project" add -- unrelated.txt
"$real_git" -C "$project" commit --quiet -m 'Unrelated stable history'
"$real_git" -C "$project" tag -a v9.0.0 -m 'Unrelated stable release'
"$real_git" -C "$project" push --quiet origin refs/tags/v9.0.0
"$real_git" -C "$project" switch --quiet main
expected_previous_release_tag=v1.1.0
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
expected_mastodon_text=$(printf 'Intruvia 1.2.4 has been released!\n\nIntruvia is a self-hosted, read-only security-event viewer for Fail2ban and CrowdSec alerts.\n\n📦 Release notes & downloads:\nhttps://github.com/acme/intruvia-fork/releases/tag/v1.2.4\n\n#Infrastructure #InfoSec #Java #Strolch #SelfHosting #HomeLab')
use_generated_mastodon_text=true
setup_project generated-default 1.2.3 https://github.com/acme/intruvia-fork.git acme/intruvia-fork
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4

expected_release=2.3.4
expected_tag=v2.3.4
expected_mastodon_text=$(printf 'Intruvia 2.3.4 has been released!\n\nIntruvia is a self-hosted, read-only security-event viewer for Fail2ban and CrowdSec alerts.\n\n📦 Release notes & downloads:\nhttps://github.com/owner/other/releases/tag/v2.3.4\n\n#Infrastructure #InfoSec #Java #Strolch #SelfHosting #HomeLab')
setup_project generated-snapshot 2.3.4-SNAPSHOT git@github.com:owner/other.git owner/other
assert_success 2.3.4 2.3.5-SNAPSHOT v2.3.4
use_generated_mastodon_text=false
expected_mastodon_text='Intruvia release review — ready: quote "ok" & track it.'

expected_release=1.2.4
expected_tag=v1.2.4
setup_project custom-other-repository 1.2.3 https://github.com/owner/other.git owner/other
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4

setup_project mastodon-final-length-boundary 1.2.3
python3 - "$mastodon_text_file" "$expected_release" "$github_repository" <<'PY'
import sys
from pathlib import Path

path, version, repository = sys.argv[1:]
suffix = f"Intruvia {version} release: https://github.com/{repository}/releases/tag/v{version}"
body_length = 500 - len(suffix) - 2
Path(path).write_text("x" * body_length, encoding="utf-8")
PY
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4

setup_project mastodon-final-length-overflow 1.2.3
python3 - "$mastodon_text_file" <<'PY'
import sys
from pathlib import Path

Path(sys.argv[1]).write_text("x" * 500, encoding="utf-8")
PY
assert_mastodon_preflight_failure 'Mastodon announcement'

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
release_test_unset_config_env=true
expected_gh_token=file-github-secret
mastodon_instance=https://file-only.example
mastodon_token=file-mastodon-secret
expected_mastodon_visibility=unlisted
setup_project file-only-config 1.2.3
mkdir -p "$case_root/config/intruvia"
printf 'GITHUB_TOKEN=%q\nMASTODON_INSTANCE=%q\nMASTODON_ACCESS_TOKEN=%q\nMASTODON_VISIBILITY=%q\nMASTODON_TEXT_FILE=%q\n' \
	"$expected_gh_token" "$mastodon_instance" "$mastodon_token" "$expected_mastodon_visibility" "$mastodon_text_file" \
	> "$case_root/config/intruvia/release.env"
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4
release_test_unset_config_env=false
expected_gh_token=
mastodon_instance=https://mastodon.example
mastodon_token=test-token-value
expected_mastodon_visibility=public

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
release_test_unset_config_env=true
expected_gh_token=explicit-file-github-secret
mastodon_instance=https://explicit-file.example
mastodon_token=explicit-file-mastodon-secret
expected_mastodon_visibility=private
setup_project explicit-file-only-config 1.2.3
printf 'GITHUB_TOKEN=%q\nMASTODON_INSTANCE=%q\nMASTODON_ACCESS_TOKEN=%q\nMASTODON_VISIBILITY=%q\nMASTODON_TEXT_FILE=%q\n' \
	"$expected_gh_token" "$mastodon_instance" "$mastodon_token" "$expected_mastodon_visibility" "$mastodon_text_file" \
	> "$case_root/explicit-release.env"
release_options=(--config-file "$case_root/explicit-release.env")
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4
release_options=()
release_test_unset_config_env=false
expected_gh_token=
mastodon_instance=https://mastodon.example
mastodon_token=test-token-value
expected_mastodon_visibility=public

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
setup_project environment-config-precedence 1.2.3
mkdir -p "$case_root/config/intruvia"
printf 'GITHUB_TOKEN=%q\nMASTODON_INSTANCE=%q\nMASTODON_ACCESS_TOKEN=%q\nMASTODON_VISIBILITY=%q\n' \
	'file-github-secret' 'https://file.example' 'file-mastodon-secret' 'private' \
	> "$case_root/config/intruvia/release.env"
printf '%s\n' 'config file announcement must lose to the environment' > "$case_root/config-mastodon.txt"
printf 'MASTODON_TEXT_FILE=%q\n' "$case_root/config-mastodon.txt" \
	>> "$case_root/config/intruvia/release.env"
github_token=environment-github-secret
expected_gh_token=$github_token
mastodon_instance=https://environment.example
mastodon_token=environment-mastodon-secret
mastodon_visibility=private
expected_mastodon_visibility=private
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4
github_token=
expected_gh_token=
mastodon_instance=https://mastodon.example
mastodon_token=test-token-value
mastodon_visibility=
expected_mastodon_visibility=public

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
setup_project flag-config-precedence 1.2.3
printf '%s\n' 'default file announcement must lose to the flag' > "$case_root/default-config-mastodon.txt"
printf '%s\n' 'explicit file announcement must lose to the flag' > "$case_root/explicit-config-mastodon.txt"
printf '%s\n' 'environment announcement must lose to the flag' > "$case_root/environment-mastodon.txt"
mastodon_text_file="$case_root/environment-mastodon.txt"
mkdir -p "$case_root/config/intruvia"
printf 'GITHUB_TOKEN=%q\nMASTODON_INSTANCE=%q\nMASTODON_ACCESS_TOKEN=%q\nMASTODON_VISIBILITY=%q\n' \
	'file-github-secret' 'https://file.example' 'file-mastodon-secret' 'public' \
	> "$case_root/config/intruvia/release.env"
printf 'MASTODON_TEXT_FILE=%q\n' "$case_root/default-config-mastodon.txt" \
	>> "$case_root/config/intruvia/release.env"
printf 'GITHUB_TOKEN=%q\nMASTODON_INSTANCE=%q\nMASTODON_ACCESS_TOKEN=%q\nMASTODON_VISIBILITY=%q\n' \
	'explicit-file-github-secret' 'https://explicit-file.example' 'explicit-file-mastodon-secret' 'private' \
	> "$case_root/explicit-release.env"
printf 'MASTODON_TEXT_FILE=%q\n' "$case_root/explicit-config-mastodon.txt" >> "$case_root/explicit-release.env"
github_token=environment-github-secret
mastodon_instance=https://environment.example
mastodon_token=environment-mastodon-secret
mastodon_visibility=unlisted
release_options=(--config-file "$case_root/explicit-release.env" --github-token flag-github-secret \
	--mastodon-instance https://flag.example --mastodon-token flag-mastodon-secret --mastodon-visibility direct \
	--mastodon-text-file "$work/mastodon.txt")
expected_gh_token=flag-github-secret
mastodon_instance=https://flag.example
mastodon_token=flag-mastodon-secret
expected_mastodon_visibility=direct
test_extra_secrets=(file-github-secret file-mastodon-secret explicit-file-github-secret explicit-file-mastodon-secret)
expected_mastodon_text_file="$work/mastodon.txt"
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4
expected_mastodon_text_file=
release_options=()
github_token=
expected_gh_token=
test_extra_secrets=()
mastodon_text_file="$work/mastodon.txt"
mastodon_instance=https://mastodon.example
mastodon_token=test-token-value
mastodon_visibility=
expected_mastodon_visibility=public

setup_project existing-gh-token 1.2.3
github_cli_token=existing-gh-token-secret
expected_gh_token=$github_cli_token
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4
github_cli_token=
expected_gh_token=

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
mutate_mastodon_text=true
setup_project captured-mastodon-text 1.2.3
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4
mutate_mastodon_text=

release_options=(--invalid)
setup_project invalid-option 1.2.3
if invoke_release > "$output" 2>&1; then
	fail 'unknown release option was accepted'
fi
[[ $(<"$output") == *'Usage: '* ]] || fail 'unknown option did not show release usage'
[[ ! -s $log ]] || fail 'unknown option performed release actions'
release_options=(--with-tests unexpected)
if invoke_release > "$output" 2>&1; then
	fail 'extra release option was accepted with --with-tests'
fi
[[ $(<"$output") == *'Usage: '* ]] || fail 'extra option did not show release usage'
[[ ! -s $log ]] || fail 'extra option performed release actions'

release_options=(--with-tests)
release_type=minor
expected_release=1.3.0
expected_tag=v1.3.0
setup_project minor 1.2.3
assert_success 1.3.0 1.3.1-SNAPSHOT v1.3.0

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
setup_project patch 1.2.3
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4

release_type=patch
expected_release=1.2.3
expected_tag=v1.2.3
setup_project snapshot 1.2.3-SNAPSHOT
assert_success 1.2.3 1.2.4-SNAPSHOT v1.2.3

release_type=patch
expected_release=1.2.3
expected_tag=v1.2.3
setup_project consecutive-patches 1.2.3-SNAPSHOT
assert_success 1.2.3 1.2.4-SNAPSHOT v1.2.3
expected_release=1.2.4
expected_tag=v1.2.4
: > "$log"
assert_success 1.2.4 1.2.5-SNAPSHOT v1.2.4

release_type=patch
expected_release=1.2.4
expected_tag=v1.2.4
setup_project dirty 1.2.3
printf '%s\n' 'uncommitted fixture change' > "$project/dirty.txt"
expect_failure 'Working tree is not clean'
[[ ! -s $log ]] || fail 'dirty worktree performed release actions'

setup_project missing-local-stable-tag 1.2.3
"$real_git" --git-dir="$bare" update-ref refs/tags/v1.2.2 "$initial_commit"
expect_failure 'not available locally'
assert_release_unchanged 1.2.3 v1.2.4

setup_project shallow-release-history 1.2.3
printf '%s\n' "$initial_commit" > "$project/.git/shallow"
expect_failure 'shallow Git history'
assert_release_unchanged 1.2.3 v1.2.4

setup_project rejected-release 1.2.3
use_generated_mastodon_text=true
expected_mastodon_text=$(printf 'Intruvia 1.2.4 has been released!\n\nIntruvia is a self-hosted, read-only security-event viewer for Fail2ban and CrowdSec alerts.\n\n📦 Release notes & downloads:\nhttps://github.com/owner/intruvia/releases/tag/v1.2.4\n\n#Infrastructure #InfoSec #Java #Strolch #SelfHosting #HomeLab')
release_confirmation=no
expect_failure 'Release cancelled by user'
[[ $(<"$output") == *"$expected_mastodon_text"* ]] || fail 'cancellation did not show the generated Mastodon text'
assert_preview_before_confirmation "$initial_commit" || fail 'cancellation did not preview release notes before confirmation'
assert_release_unchanged 1.2.3 v1.2.4
use_generated_mastodon_text=false
expected_mastodon_text='Intruvia release review — ready: quote "ok" & track it.'
release_confirmation=invalid
setup_project invalid-confirmation 1.2.3
expect_failure 'Invalid release confirmation'
assert_release_unchanged 1.2.3 v1.2.4
release_confirmation_eof=true
setup_project missing-confirmation 1.2.3
expect_failure 'Release confirmation was not provided'
assert_release_unchanged 1.2.3 v1.2.4
release_confirmation_eof=false
release_confirmation=

setup_project invalid-version 1.2.3-SNAPSHOT
release_type=unknown
if invoke_release > "$output" 2>&1; then
	fail 'invalid release type was accepted'
fi
[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == 1.2.3-SNAPSHOT ]] ||
	fail 'invalid release type modified POMs'

release_type=updated
setup_project old-release-type 1.2.3
expect_failure 'Release type must be major, minor, or patch'
[[ ! -s $log ]] || fail 'old release type performed release actions'
[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == 1.2.3 ]] ||
	fail 'old release type modified POMs'

release_type=patch
setup_project missing-mastodon-instance 1.2.3
mastodon_instance=
assert_mastodon_preflight_failure 'MASTODON_INSTANCE is not set'
mastodon_instance=https://mastodon.example

setup_project missing-mastodon-token 1.2.3
mastodon_token=
assert_mastodon_preflight_failure 'MASTODON_ACCESS_TOKEN is not set'
mastodon_token=test-token-value

setup_project invalid-mastodon-visibility 1.2.3
mastodon_visibility=followers
assert_mastodon_preflight_failure 'MASTODON_VISIBILITY must be one of'
mastodon_visibility=

setup_project missing-explicit-config 1.2.3
release_options=(--config-file "$case_root/missing-release.env")
expect_failure 'Release environment file does not exist'
assert_release_unchanged 1.2.3 v1.2.4
release_options=(--with-tests)

setup_project malformed-explicit-config 1.2.3
printf 'this is not valid shell syntax !!!\n' > "$case_root/malformed-release.env"
release_options=(--config-file "$case_root/malformed-release.env")
expect_failure 'Unable to load release environment file'
assert_release_unchanged 1.2.3 v1.2.4
release_options=(--with-tests)

setup_project unsafe-mastodon-token 1.2.3
mastodon_token=$'test-token\nvalue'
assert_mastodon_preflight_failure 'Mastodon announcement settings are invalid'
mastodon_token=test-token-value

setup_project invalid-mastodon-instance 1.2.3
mastodon_instance=https://mastodon.example/statuses
assert_mastodon_preflight_failure 'Mastodon announcement settings are invalid'
mastodon_instance=https://mastodon.example:0
setup_project invalid-mastodon-port 1.2.3
assert_mastodon_preflight_failure 'Mastodon announcement settings are invalid'
mastodon_instance=https://mastodon.example

setup_project empty-mastodon-text 1.2.3
: > "$work/mastodon.txt"
assert_mastodon_preflight_failure 'Mastodon announcement file is missing, unreadable, or empty'

setup_project oversized-mastodon-text 1.2.3
python3 -c 'print("x" * 501)' > "$work/mastodon.txt"
assert_mastodon_preflight_failure 'Mastodon announcement settings are invalid'

setup_project invalid-utf8-mastodon-text 1.2.3
printf '\377' > "$work/mastodon.txt"
assert_mastodon_preflight_failure 'Mastodon announcement settings are invalid'

setup_project missing-mastodon-text 1.2.3
mastodon_text_file="$work/does-not-exist.txt"
expect_failure 'Mastodon announcement file is missing, unreadable, or empty'
assert_release_unchanged 1.2.3 v1.2.4
[[ ! -s $log ]] || fail 'missing Mastodon text file performed release or publication actions'
mastodon_text_file="$work/mastodon.txt"

setup_project existing-local-tag 1.2.3
"$real_git" -C "$project" tag v1.2.4
expect_failure 'Local Git tag v1.2.4 already exists'
[[ ! -s $log ]] || fail 'existing local tag proceeded to build or publication'

setup_project existing-remote-tag 1.2.3
"$real_git" -C "$project" tag v1.2.4
"$real_git" -C "$project" push --quiet origin refs/tags/v1.2.4
"$real_git" -C "$project" tag -d v1.2.4 >/dev/null
expect_failure 'Remote Git tag v1.2.4 already exists'
[[ ! -s $log ]] || fail 'existing remote tag proceeded to build or publication'

setup_project existing-image 1.2.3
image_exists=true
expect_failure 'Docker image images.strolch.li/intruvia:1.2.4 already exists'
image_exists=
[[ ! -s $log ]] || fail 'existing image proceeded to build or publication'

setup_project existing-release 1.2.3
existing_releases=v1.2.4
expect_failure 'GitHub release v1.2.4 already exists'
existing_releases=
[[ ! -s $log ]] || fail 'existing GitHub release proceeded to build or publication'

setup_project out-of-sync 1.2.3
peer="$case_root/peer"
"$real_git" clone --quiet "$bare" "$peer"
"$real_git" -C "$peer" config user.name 'Release Test'
"$real_git" -C "$peer" config user.email 'release-test@example.invalid'
printf '%s\n' 'remote-only update' > "$peer/remote-update.txt"
"$real_git" -C "$peer" add -- remote-update.txt
"$real_git" -C "$peer" commit --quiet -m 'Remote update'
"$real_git" -C "$peer" push --quiet origin main
expect_failure 'Release branch is not synchronized exactly with its remote'
[[ ! -s $log ]] || fail 'unsynchronized branch proceeded to build or publication'

setup_project wrong-push-url 1.2.3
push_url='git@github.com:someone/other.git'
expect_failure 'Git push URL targets a different repository'
[[ ! -s $log ]] || fail 'mismatched push URL proceeded to build or publication'
push_url=

setup_project invalid-github-upstream 1.2.3 https://gitlab.com/owner/intruvia.git owner/intruvia
expect_failure 'Unable to identify a GitHub repository from the configured upstream'
[[ $(<"$output") != *'Release plan:'* ]] || fail 'invalid GitHub upstream passed into the approval preview'
assert_release_unchanged 1.2.3 v1.2.4

setup_project changed-github-upstream 1.2.3
change_remote_after_approval=true
expect_failure 'GitHub repository changed after release approval'
assert_release_unchanged 1.2.3 v1.2.4
change_remote_after_approval=false

setup_project changed-head-after-approval 1.2.3
change_head_after_approval=true
expect_failure 'Release branch head changed after release approval'
[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == 1.2.3 ]] ||
	fail 'changed post-approval branch head proceeded to edit POMs'
if "$real_git" -C "$project" show-ref --verify --quiet refs/tags/v1.2.4; then
	fail 'changed post-approval branch head created the release tag'
fi
[[ ! -s $log ]] || fail 'changed post-approval branch head performed release actions'
change_head_after_approval=false

setup_project changed-tag-history-after-approval 1.2.3
add_remote_tag_after_approval=true
expect_failure 'Remote stable release tag v1.2.2 is not available locally'
[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == 1.2.3 ]] ||
	fail 'changed post-approval remote tag history proceeded to edit POMs'
if "$real_git" -C "$project" show-ref --verify --quiet refs/tags/v1.2.4; then
	fail 'changed post-approval remote tag history created the release tag'
fi
[[ ! -s $log ]] || fail 'changed post-approval remote tag history performed release actions'
add_remote_tag_after_approval=false

setup_project symlink-output 1.2.3
mkdir -p "$project/target" "$case_root/outside"
ln -s "$case_root/outside" "$project/target/deployment-release"
expect_failure 'Deployment release output path must not contain symlinks'
[[ ! -s $log ]] || fail 'symlinked output path proceeded to build or publication'

setup_project verify-failure 1.2.3
test_fail=verify
expect_failure 'PostgreSQL-backed Maven verification at 1.2.4 failed'
assert_progress_before 'Running PostgreSQL-backed verification for release version 1.2.4...' \
	'test-command-start: PostgreSQL-backed verification' || fail 'verification failure was not preceded by progress'
[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == 1.2.4 ]] ||
	fail 'failed verification unexpectedly changed the release version back'
[[ ! -s $log || $(<"$log") == 'verify 1.2.4' ]] || fail 'verification failure continued into image/bundle steps'

release_options=()
test_fail=package
setup_project package-failure 1.2.3
expect_failure 'Maven clean package at 1.2.4 failed'
assert_progress_before 'Building Maven release package at 1.2.4 (tests skipped)...' \
	'test-command-start: Maven package' || fail 'package failure was not preceded by progress'
[[ $(<"$log") == 'package 1.2.4' ]] || fail 'package failure continued into image/bundle steps'

release_options=(--with-tests)
test_fail=image-build
setup_project image-build-failure 1.2.3
expect_failure 'Failed to build Docker image images.strolch.li/intruvia:1.2.4'
[[ $(<"$log") == $'verify 1.2.4\nimage-build images.strolch.li/intruvia:1.2.4' ]] ||
	fail 'image build failure continued to bundle or Git publication'

test_fail=docker-tag-minor
setup_project image-tag-failure 1.2.3
expect_failure 'Unable to tag Docker image images.strolch.li/intruvia:1.2'
[[ $(<"$log") == $'verify 1.2.4\nimage-build images.strolch.li/intruvia:1.2.4\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1.2' ]] ||
	fail 'Docker tag failure continued to bundle or Git publication'

test_fail=docker-tag-latest
setup_project image-latest-tag-failure 1.2.3
expect_failure 'Unable to tag Docker image images.strolch.li/intruvia:latest'
[[ $(<"$log") == $'verify 1.2.4\nimage-build images.strolch.li/intruvia:1.2.4\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1.2\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:latest' ]] ||
	fail 'latest-tag failure continued to bundle or Git publication'

test_fail=bundle
setup_project bundle-failure 1.2.3
expect_failure 'Failed to build the administrator deployment tarball and checksum'
[[ $(<"$log") == $'verify 1.2.4\nimage-build images.strolch.li/intruvia:1.2.4\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1.2\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:latest\nbundle 1.2.4 images.strolch.li/intruvia:1.2.4' ]] ||
	fail 'bundle failure continued to Git publication'

test_fail=push-branch
setup_project branch-push-failure 1.2.3
expect_failure 'Unable to push release branch main'
[[ $(<"$log") == $'verify 1.2.4\nimage-build images.strolch.li/intruvia:1.2.4\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1.2\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:latest\nbundle 1.2.4 images.strolch.li/intruvia:1.2.4\ngit-push branch' ]] || {
	printf 'Observed release-boundary log:\n%s\n' "$(<"$log")" >&2
	fail 'release branch push failure proceeded to tag or image publication'
}

test_fail=push-tag
setup_project tag-push-failure 1.2.3
expect_failure 'Unable to push release tag v1.2.4'
[[ $(<"$log") == $'verify 1.2.4\nimage-build images.strolch.li/intruvia:1.2.4\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:1.2\ndocker-tag images.strolch.li/intruvia:1.2.4 images.strolch.li/intruvia:latest\nbundle 1.2.4 images.strolch.li/intruvia:1.2.4\ngit-push branch\ngit-push tag' ]] ||
	fail 'tag push failure proceeded to image or GitHub publication'

test_fail=mastodon
setup_project mastodon-post-failure 1.2.3
expect_failure 'Unable to post the Mastodon announcement'
if python3 - "$output" <<'PY'
import sys
from pathlib import Path

output = Path(sys.argv[1]).read_text()
sys.exit(not ("Inspect those release artifacts and the Mastodon account" in output and "do not retry until confirmed" in output))
PY
then
	:
else
	printf '%s\n' "$(<"$output")" >&2
	fail 'Mastodon failure omitted duplicate-safe recovery guidance'
fi
[[ $(tail -n 1 "$log") == mastodon ]] || fail 'Mastodon failure was not the final release action'
[[ $(awk '$0 == "mastodon" { count++ } END { print count+0 }' "$log") == 1 ]] ||
	fail 'Mastodon request was retried after an ambiguous failure'
[[ $(<"$output") == *'Pushed next development version 1.2.5-SNAPSHOT'* ]] ||
	fail 'Mastodon failure did not report completed release actions'

test_fail=docker-push
setup_project docker-push-failure 1.2.3
expect_failure 'Unable to push Docker image images.strolch.li/intruvia:1'
[[ -n $("$real_git" -C "$project" ls-remote --tags --refs origin refs/tags/v1.2.4) ]] ||
	fail 'expected the source tag to have been published before the image failure'
[[ $(<"$log") != *'gh-create'* ]] || fail 'GitHub release was created after image push failed'

test_fail=docker-push-minor
setup_project docker-push-minor-failure 1.2.3
expect_failure 'Unable to push Docker image images.strolch.li/intruvia:1.2'
[[ $(<"$output") == *'Pushed Docker image images.strolch.li/intruvia:1'* ]] ||
	fail 'partial image-push failure did not report the completed major tag'
[[ $(<"$output") != *'Pushed Docker image images.strolch.li/intruvia:1.2.4'* ]] ||
	fail 'partial image-push failure incorrectly reported the patch tag as pushed'
[[ $(<"$log") == *'docker-push images.strolch.li/intruvia:1'* && $(<"$log") == *'docker-push images.strolch.li/intruvia:1.2'* ]] ||
	fail 'partial image-push failure did not stop at the minor tag'
[[ $(<"$log") != *'docker-push images.strolch.li/intruvia:1.2.4'* ]] ||
	fail 'partial image-push failure continued to the patch tag'

test_fail=docker-push-latest
setup_project docker-push-latest-failure 1.2.3
expect_failure 'Unable to push Docker image images.strolch.li/intruvia:latest'
for pushed_tag in 1 1.2 1.2.4; do
	[[ $(<"$output") == *"Pushed Docker image images.strolch.li/intruvia:$pushed_tag"* ]] ||
		fail "latest-push failure did not report completed tag $pushed_tag"
done
[[ $(<"$output") != *'Pushed Docker image images.strolch.li/intruvia:latest'* ]] ||
	fail 'latest-push failure incorrectly reported latest as pushed'
[[ $(<"$log") == *'docker-push images.strolch.li/intruvia:latest'* ]] ||
	fail 'latest-push failure was not reached after version pushes'
[[ $(<"$log") != *'gh-create'* ]] || fail 'GitHub release was created after latest push failed'

test_fail=github
setup_project github-failure 1.2.3
expect_failure 'Unable to create GitHub release v1.2.4 with the deployment assets'
[[ -n $("$real_git" -C "$project" ls-remote --tags --refs origin refs/tags/v1.2.4) ]] ||
	fail 'expected the source tag to have been published before GitHub failure'
[[ $(<"$log") == *'docker-push images.strolch.li/intruvia:1.2.4'* ]] || fail 'full-version image push did not precede GitHub release failure'
[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == 1.2.4 ]] ||
	fail 'GitHub failure unexpectedly advanced the Maven version'

test_fail=push-snapshot
setup_project snapshot-push-failure 1.2.3
expect_failure 'Unable to push next development version 1.2.5-SNAPSHOT'
[[ $(python3 "$project/scripts/update-maven-reactor-version.py" check "$project") == 1.2.5-SNAPSHOT ]] ||
	fail 'next-SNAPSHOT push failure lost the local development version'
[[ -n $("$real_git" -C "$project" ls-remote --tags --refs origin refs/tags/v1.2.4) ]] ||
	fail 'release tag was lost after next-SNAPSHOT push failure'

printf 'Unified release workflow tests passed\n'
