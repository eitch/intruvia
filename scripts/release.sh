#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only
set -euo pipefail
export LC_ALL=C

root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
completed_steps=()
with_tests=false
config_file_set=false
config_file_option=
cli_github_token_set=false
cli_github_token=
cli_mastodon_instance_set=false
cli_mastodon_instance=
cli_mastodon_token_set=false
cli_mastodon_token=
cli_mastodon_visibility_set=false
cli_mastodon_visibility=
cli_mastodon_text_file_set=false
cli_mastodon_text_file=

fail() {
	printf 'ERROR: %s\n' "$1" >&2
	if ((${#completed_steps[@]})); then
		printf 'Completed steps:\n' >&2
		printf '  - %s\n' "${completed_steps[@]}" >&2
	fi
	if (($# > 1)); then
		printf 'Manual recovery: %s\n' "$2" >&2
	else
		printf '%s\n' 'Manual recovery: inspect POM versions, Git refs, registry tags, and GitHub release assets before retrying. Never overwrite or force-push a published version.' >&2
	fi
	exit 1
}

log_progress() {
	printf '[release] %s\n' "$1" >&2
}

post_mastodon() {
	python3 - <<'PY' | curl --config - --fail --silent --show-error --output /dev/null \
		--data-urlencode "status=$mastodon_text" --data-urlencode "visibility=$mastodon_visibility" \
		"$mastodon_endpoint"
import os
import sys

token = os.environ.get("MASTODON_ACCESS_TOKEN", "")
if not token or len(token) > 8192 or any(ord(character) < 32 or ord(character) == 127 for character in token):
	sys.exit(2)
escaped = token.replace("\\", "\\\\").replace('"', '\\"')
sys.stdout.write('header = "Authorization: Bearer ' + escaped + '"\n')
PY
}

generate_release_notes() {
	python3 - "$root" "$1" "$2" "$3" <<'PY'
import re
import subprocess
import sys

root, remote_name, release_head, github_repository = sys.argv[1:]
stable_tag = re.compile(r"v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\Z")


def git(*arguments):
    result = subprocess.run(
        ["git", "-C", root, *arguments],
        check=True,
        capture_output=True,
        text=True,
    )
    return result.stdout.rstrip("\n")


def stable_version(tag):
    match = stable_tag.fullmatch(tag)
    return None if match is None else tuple(int(component) for component in match.groups())


try:
    if git("rev-parse", "--is-shallow-repository") != "false":
        raise ValueError("shallow Git history cannot produce a complete release changelog")

    remote_tags = {}
    for line in git("ls-remote", "--tags", "--refs", remote_name).splitlines():
        object_id, reference = line.split("\t", 1)
        tag = reference[len("refs/tags/"):]
        if stable_version(tag) is not None:
            remote_tags[reference] = object_id

    local_tags = {}
    for line in git(
        "for-each-ref",
        "--format=%(objectname)%09%(refname)",
        "refs/tags",
    ).splitlines():
        object_id, reference = line.split("\t", 1)
        local_tags[reference] = object_id

    for reference, remote_object in remote_tags.items():
        tag = reference[len("refs/tags/"):]
        local_object = local_tags.get(reference)
        if local_object is None:
            raise ValueError(f"Remote stable release tag {tag} is not available locally")
        if local_object != remote_object:
            raise ValueError(f"Local stable release tag {tag} does not match the remote tag")

    reachable_tags = git("tag", "--merged", release_head).splitlines()
    candidates = [
        (stable_version(tag), tag)
        for tag in reachable_tags
        if stable_version(tag) is not None
    ]
    previous_tag = None
    if candidates:
        previous_tag = max(candidates, key=lambda candidate: (candidate[0], candidate[1]))[1]
        reference = f"refs/tags/{previous_tag}"
        if remote_tags.get(reference) != local_tags.get(reference):
            raise ValueError(f"Reachable stable release tag {previous_tag} is not synchronized with the remote")

    revision = f"{previous_tag}..{release_head}" if previous_tag else release_head
    commit_log = git("log", "--reverse", "--format=%H%x09%s", revision)
    lines = ["## Changes", ""]
    entries = commit_log.splitlines()
    if entries:
        for entry in entries:
            commit, subject = entry.split("\t", 1)
            escaped_subject = re.sub(r"([\\`*_{}\[\]<>()#+.!|])", r"\\\1", subject)
            lines.append(
                f"- [{escaped_subject}](https://github.com/{github_repository}/commit/{commit}) (`{commit[:7]}`)"
            )
            lines.append("")
    else:
        lines.append("- No commits since the previous stable release.")
        lines.append("")

    if previous_tag:
        lines.append(
            f"[Full changelog](https://github.com/{github_repository}/compare/{previous_tag}...{release_head})"
        )
    else:
        lines.append(f"[Full commit history](https://github.com/{github_repository}/commits/{release_head})")
    print("\n".join(lines))
except (OSError, subprocess.CalledProcessError, ValueError) as error:
    print(f"Unable to generate release changelog: {error}", file=sys.stderr)
    raise SystemExit(1)
PY
}

usage() {
	printf 'Usage: %s [--with-tests] [--config-file FILE] [--github-token TOKEN] [--mastodon-instance HTTPS_URL]\n' "$0" >&2
	printf '\t[--mastodon-token TOKEN] [--mastodon-visibility public|unlisted|private|direct] [--mastodon-text-file FILE]\n' >&2
}

while (($#)); do
	case $1 in
		--with-tests)
			with_tests=true
			shift
			;;
		--config-file|--github-token|--mastodon-instance|--mastodon-token|--mastodon-visibility|--mastodon-text-file)
			if (($# < 2)) || [[ -z $2 ]]; then
				usage
				exit 2
			fi
			option=$1
			value=$2
			case $option in
				--config-file)
					config_file_set=true
					config_file_option=$value
					;;
				--github-token)
					cli_github_token_set=true
					cli_github_token=$value
					;;
				--mastodon-instance)
					cli_mastodon_instance_set=true
					cli_mastodon_instance=$value
					;;
				--mastodon-token)
					cli_mastodon_token_set=true
					cli_mastodon_token=$value
					;;
				--mastodon-visibility)
					cli_mastodon_visibility_set=true
					cli_mastodon_visibility=$value
					;;
				--mastodon-text-file)
					cli_mastodon_text_file_set=true
					cli_mastodon_text_file=$value
					;;
			esac
			shift 2
			;;
		*)
			usage
			exit 2
			;;
	esac
done

initial_github_token_set=${GITHUB_TOKEN+x}
initial_github_token=${GITHUB_TOKEN-}
initial_gh_token_set=${GH_TOKEN+x}
initial_gh_token=${GH_TOKEN-}
initial_mastodon_instance_set=${MASTODON_INSTANCE+x}
initial_mastodon_instance=${MASTODON_INSTANCE-}
initial_mastodon_token_set=${MASTODON_ACCESS_TOKEN+x}
initial_mastodon_token=${MASTODON_ACCESS_TOKEN-}
initial_mastodon_visibility_set=${MASTODON_VISIBILITY+x}
initial_mastodon_visibility=${MASTODON_VISIBILITY-}
initial_mastodon_text_file_set=${MASTODON_TEXT_FILE+x}
initial_mastodon_text_file=${MASTODON_TEXT_FILE-}

default_config_file=
config_directory=${XDG_CONFIG_HOME:-}
if [[ -z $config_directory && -n ${HOME:-} ]]; then
	config_directory="$HOME/.config"
fi
if [[ -n $config_directory ]]; then
	default_config_file="$config_directory/intruvia/release.env"
fi
if [[ $config_file_set == true ]]; then
	release_env_file=$config_file_option
else
	release_env_file=$default_config_file
fi

load_release_env=false
if [[ $config_file_set == true ]]; then
	[[ -e $release_env_file || -L $release_env_file ]] || fail "Release environment file does not exist: $release_env_file"
	[[ -f $release_env_file && -r $release_env_file ]] ||
		fail "Release environment file is not a readable regular file: $release_env_file"
	load_release_env=true
elif [[ -n $release_env_file && ( -e $release_env_file || -L $release_env_file ) ]]; then
	[[ -f $release_env_file && -r $release_env_file ]] ||
		fail "Release environment file is not a readable regular file: $release_env_file"
	load_release_env=true
fi

if [[ $load_release_env == true ]]; then
	set -a
	if ! source "$release_env_file"; then
		set +a
		fail "Unable to load release environment file: $release_env_file"
	fi
	set +a
fi

if [[ $initial_github_token_set == x ]]; then export GITHUB_TOKEN=$initial_github_token; fi
if [[ $initial_gh_token_set == x ]]; then export GH_TOKEN=$initial_gh_token; fi
if [[ $initial_mastodon_instance_set == x ]]; then export MASTODON_INSTANCE=$initial_mastodon_instance; fi
if [[ $initial_mastodon_token_set == x ]]; then export MASTODON_ACCESS_TOKEN=$initial_mastodon_token; fi
if [[ $initial_mastodon_visibility_set == x ]]; then export MASTODON_VISIBILITY=$initial_mastodon_visibility; fi
if [[ $initial_mastodon_text_file_set == x ]]; then export MASTODON_TEXT_FILE=$initial_mastodon_text_file; fi

if [[ $cli_github_token_set == true ]]; then export GITHUB_TOKEN=$cli_github_token; fi
if [[ $cli_mastodon_instance_set == true ]]; then export MASTODON_INSTANCE=$cli_mastodon_instance; fi
if [[ $cli_mastodon_token_set == true ]]; then export MASTODON_ACCESS_TOKEN=$cli_mastodon_token; fi
if [[ $cli_mastodon_visibility_set == true ]]; then export MASTODON_VISIBILITY=$cli_mastodon_visibility; fi
if [[ $cli_mastodon_text_file_set == true ]]; then export MASTODON_TEXT_FILE=$cli_mastodon_text_file; fi

if [[ -n ${GITHUB_TOKEN:-} ]]; then
	export GH_TOKEN=$GITHUB_TOKEN
fi
if [[ -z ${MASTODON_VISIBILITY+x} ]]; then
	export MASTODON_VISIBILITY=public
fi

for tool in git python3 gh docker mvn java sha256sum curl; do
	command -v "$tool" >/dev/null 2>&1 || fail "Required command is missing: $tool"
done

current_version=$(python3 "$root/scripts/update-maven-reactor-version.py" check "$root") ||
	fail 'Unable to read a consistent Maven reactor version'

printf 'Current Maven version: %s\n' "$current_version"
printf '%s\n' 'Choose the release type: major, minor, or patch.'
read -r -p 'Release type: ' release_type || fail 'No release type was entered'
case $release_type in
	major|minor|patch) ;;
	*) fail 'Release type must be major, minor, or patch' ;;
esac

if ! versions=$(python3 - "$current_version" "$release_type" <<'PY'
import re
import sys

match = re.fullmatch(r"([0-9]+)\.([0-9]+)\.([0-9]+)(?:-SNAPSHOT)?", sys.argv[1])
if match is None:
    raise SystemExit("Maven version must be MAJOR.MINOR.PATCH with an optional -SNAPSHOT suffix")
major, minor, patch = (int(value) for value in match.groups())
is_snapshot = sys.argv[1].endswith("-SNAPSHOT")
kind = sys.argv[2]
if kind == "major":
    major, minor, patch = major + 1, 0, 0
elif kind == "minor":
    minor, patch = minor + 1, 0
elif kind == "patch":
    if not is_snapshot:
        patch += 1
else:
    raise SystemExit("Unsupported release type")
release = f"{major}.{minor}.{patch}"
print(release)
print(f"{major}.{minor}.{patch + 1}-SNAPSHOT")
PY
); then
	fail 'Unable to derive release and next SNAPSHOT versions'
fi
release_version=${versions%%$'\n'*}
next_snapshot_version=${versions#*$'\n'}
tag="v$release_version"

parse_github_repository() {
	python3 - "$1" <<'PY'
import re
import sys
from urllib.parse import urlsplit

remote = sys.argv[1]
if "://" in remote:
    parsed = urlsplit(remote)
    if parsed.hostname != "github.com" or parsed.query or parsed.fragment:
        raise SystemExit("Release remote must be a GitHub.com repository")
    path = parsed.path.lstrip("/")
else:
    match = re.fullmatch(r"(?:[^@/]+@)?github\.com:(.*)", remote)
    if match is None:
        raise SystemExit("Release remote must be a GitHub.com repository")
    path = match.group(1).lstrip("/")
if path.endswith(".git"):
    path = path[:-4]
parts = path.split("/")
if len(parts) != 2 or not all(re.fullmatch(r"[A-Za-z0-9_.-]+", part) for part in parts):
    raise SystemExit("Release remote must identify exactly OWNER/REPOSITORY")
print("/".join(parts))
PY
}

approval_upstream_ref=$(git -C "$root" rev-parse --symbolic-full-name '@{upstream}' 2>/dev/null) ||
	fail 'The current branch has no configured upstream'
if [[ ! $approval_upstream_ref =~ ^refs/remotes/([^/]+)/(.+)$ ]]; then
	fail 'The current branch upstream is not a remote branch'
fi
approval_remote_name=${BASH_REMATCH[1]}
approval_remote_url=$(git -C "$root" remote get-url "$approval_remote_name") ||
	fail "Unable to read remote URL for $approval_remote_name"
if ! approval_github_repository=$(parse_github_repository "$approval_remote_url"); then
	fail 'Unable to identify a GitHub repository from the configured upstream'
fi
approval_tag_ref="refs/tags/$tag"
if git -C "$root" show-ref --verify --quiet "$approval_tag_ref"; then
	fail "Local Git tag $tag already exists"
fi
log_progress "Checking the configured remote for the proposed release tag $tag..."
set +e
approval_remote_tag_state=$(git -C "$root" ls-remote --exit-code --tags --refs "$approval_remote_name" "$approval_tag_ref" 2>&1)
approval_remote_tag_status=$?
set -e
if ((approval_remote_tag_status == 0)); then
	fail "Remote Git tag $tag already exists"
elif ((approval_remote_tag_status != 2)); then
	fail 'Unable to establish that the remote Git tag is absent'
fi
approval_head=$(git -C "$root" rev-parse HEAD) || fail 'Unable to read the current commit for the release preview'
log_progress 'Validating remote stable-tag history and preparing the changelog preview...'
if ! approval_release_notes=$(generate_release_notes "$approval_remote_name" "$approval_head" "$approval_github_repository"); then
	fail 'Unable to generate the GitHub release changelog preview'
fi
release_url="https://github.com/$approval_github_repository/releases/tag/$tag"

if ! source "$root/scripts/release-config.sh"; then
	fail 'Unable to load the configured image repository'
fi
image_repository=$INTRUVIA_IMAGE_REPOSITORY
if ! image_tag_output=$(intruvia_image_tags_for_version "$release_version"); then
	fail "Unable to derive Docker tags from release version $release_version"
fi
mapfile -t image_tags <<< "$image_tag_output"
if [[ ${release_version,,} == *-snapshot ]]; then
	expected_image_tag_count=3
else
	expected_image_tag_count=4
fi
if ((${#image_tags[@]} != expected_image_tag_count)); then
	fail "Unable to derive the expected Docker tags from release version $release_version"
fi
image_references=()
for image_tag in "${image_tags[@]}"; do
	image_references+=("$image_repository:$image_tag")
done
image_reference=${image_references[2]}
image_tag_list=$(printf '%s, ' "${image_references[@]}")
image_tag_list=${image_tag_list%, }
archive_name="intruvia-deployment-$release_version.tar.gz"
checksum_name="$archive_name.sha256"
output_directory="$root/target/deployment-release"
archive_path="$output_directory/$archive_name"
checksum_path="$output_directory/$checksum_name"

mastodon_instance=${MASTODON_INSTANCE:-}
mastodon_text_file=${MASTODON_TEXT_FILE:-}
mastodon_visibility=${MASTODON_VISIBILITY-}
[[ -n $mastodon_instance ]] || fail 'MASTODON_INSTANCE is not set'
[[ -n ${MASTODON_ACCESS_TOKEN:-} ]] || fail 'MASTODON_ACCESS_TOKEN is not set'
case $mastodon_visibility in
	public|unlisted|private|direct) ;;
	*) fail 'MASTODON_VISIBILITY must be one of public, unlisted, private, or direct' ;;
esac
if [[ -n $mastodon_text_file ]]; then
	[[ -f $mastodon_text_file && -r $mastodon_text_file && -s $mastodon_text_file ]] ||
		fail 'Mastodon announcement file is missing, unreadable, or empty'
fi
if ! mastodon_text=$(python3 - "$mastodon_text_file" "$release_version" "$release_url" "$mastodon_instance" <<'PY'
import os
import sys
from urllib.parse import urlsplit

text_file = sys.argv[1]
if text_file:
	try:
		with open(text_file, "rb") as file:
			encoded = file.read(2001)
	except (OSError, UnicodeError) as error:
		print(f"Invalid Mastodon announcement file: {error}", file=sys.stderr)
		sys.exit(1)

	if len(encoded) > 2000:
		print("Mastodon announcement must contain 1–500 UTF-8 characters", file=sys.stderr)
		sys.exit(1)
	try:
		text = encoded.decode("utf-8")
	except UnicodeError as error:
		print(f"Invalid Mastodon announcement file: {error}", file=sys.stderr)
		sys.exit(1)
	message = text.strip()
	if not message:
		print("Mastodon announcement must contain custom text", file=sys.stderr)
		sys.exit(1)
	message = f"{message}\n\nIntruvia {sys.argv[2]} release: {sys.argv[3]}"
else:
	message = (
		f"Intruvia {sys.argv[2]} has been released!\n\n"
		"Intruvia is a self-hosted, read-only security-event viewer for Fail2ban and CrowdSec alerts.\n\n"
		"📦 Release notes & downloads:\n"
		f"{sys.argv[3]}\n\n"
		"#Infrastructure #InfoSec #Java #Strolch #SelfHosting #HomeLab"
	)
encoded = message.encode("utf-8")
if not message or len(message) > 500 or "\x00" in message:
	print("Final Mastodon announcement must contain 1–500 UTF-8 characters", file=sys.stderr)
	sys.exit(1)

token = os.environ.get("MASTODON_ACCESS_TOKEN", "")
if not token or len(token) > 8192 or any(ord(character) < 32 or ord(character) == 127 for character in token):
	print("Mastodon access token is missing or unsafe", file=sys.stderr)
	sys.exit(1)

instance = sys.argv[4]
if any(character.isspace() or ord(character) == 127 for character in instance) or "\\" in instance:
	print("Mastodon instance must be an HTTPS origin without a path, query or fragment", file=sys.stderr)
	sys.exit(1)
url = urlsplit(instance)
invalid_origin = (
	url.scheme != "https"
	or not url.hostname
	or url.username is not None
	or url.password is not None
	or url.path not in ("", "/")
	or url.query
	or url.fragment
)
if invalid_origin:
	print("Mastodon instance must be an HTTPS origin without a path, query or fragment", file=sys.stderr)
	sys.exit(1)
try:
	port = url.port
except ValueError:
	print("Mastodon instance has an invalid port", file=sys.stderr)
	sys.exit(1)
if url.netloc.endswith(":") or (port is not None and not 1 <= port <= 65535):
	print("Mastodon instance has an invalid port", file=sys.stderr)
	sys.exit(1)

sys.stdout.write(message)
PY
); then
	fail 'Mastodon announcement settings are invalid'
fi
mastodon_endpoint="${mastodon_instance%/}/api/v1/statuses"

if [[ $with_tests == true ]]; then
	release_build_mode='PostgreSQL-backed verification (--with-tests)'
else
	release_build_mode='clean package -DskipTests (tests skipped)'
fi
printf '\nRelease plan:\n  Version: %s -> %s\n  Git tag: %s\n  Docker tags: %s\n  GitHub assets: %s and %s\n  Maven build: %s\n  Next Maven version: %s\n  Mastodon instance: %s\n  Mastodon visibility: %s\n  Mastodon announcement (trimmed UTF-8 text):\n%s\n  Actions:\n    1. Set all five reactor POMs to %s and run the selected Maven build.\n    2. Build the versioned Docker image and administrator bundle.\n    3. Commit release versions, create annotated tag %s, and push the release branch and tag.\n    4. Push Docker image tags: %s.\n    5. Create GitHub release %s with %s and its checksum.\n    6. Commit and push the next development version %s.\n    7. Post the reviewed Mastodon announcement once to %s (visibility: %s).\n' \
	"$current_version" "$release_version" "$tag" "$image_tag_list" "$archive_name" "$checksum_name" \
	"$release_build_mode" "$next_snapshot_version" "$mastodon_instance" "$mastodon_visibility" "$mastodon_text" \
	"$release_version" "$tag" "$image_tag_list" "$tag" "$archive_name" "$next_snapshot_version" \
	"$mastodon_instance" "$mastodon_visibility"
printf 'GitHub release notes (reviewed; published verbatim):\n%s\n\n' "$approval_release_notes"
printf 'Confirm the release gates passed and proceed? [Y/n] '
if ! read -r release_confirmation; then
	fail 'Release confirmation was not provided'
fi
case ${release_confirmation,,} in
	''|y|yes) ;;
	n|no) fail 'Release cancelled by user' ;;
	*) fail 'Invalid release confirmation; enter yes or no' ;;
esac

log_progress 'Revalidating repository synchronization and remote release state...'
worktree_status=$(git -C "$root" status --porcelain=v1 --untracked-files=all) || fail 'Unable to inspect Git worktree'
[[ -z $worktree_status ]] || fail 'Working tree is not clean; commit or remove all changes before releasing'
branch=$(git -C "$root" branch --show-current) || fail 'Unable to determine the current branch'
[[ -n $branch ]] || fail 'A release cannot be created from a detached HEAD'
upstream_ref=$(git -C "$root" rev-parse --symbolic-full-name '@{upstream}' 2>/dev/null) ||
	fail 'The current branch has no configured upstream'
if [[ ! $upstream_ref =~ ^refs/remotes/([^/]+)/(.+)$ ]]; then
	fail 'The current branch upstream is not a remote branch'
fi
remote_name=${BASH_REMATCH[1]}
upstream_branch=${BASH_REMATCH[2]}
[[ $branch == "$upstream_branch" ]] || fail 'The current branch name does not match its upstream branch'
remote_url=$(git -C "$root" remote get-url "$remote_name") || fail "Unable to read remote URL for $remote_name"
if ! github_repository=$(parse_github_repository "$remote_url"); then
	fail 'Unable to identify a GitHub repository from the configured upstream'
fi
[[ ${github_repository,,} == ${approval_github_repository,,} ]] ||
	fail 'GitHub repository changed after release approval'
push_urls=$(git -C "$root" remote get-url --push --all "$remote_name") ||
	fail "Unable to read push URL for $remote_name"
[[ -n $push_urls ]] || fail "No push URL is configured for $remote_name"
while IFS= read -r push_url; do
	[[ -n $push_url ]] || fail "An empty push URL is configured for $remote_name"
	if ! push_repository=$(parse_github_repository "$push_url"); then
		fail "Git push URL for $remote_name does not identify a GitHub repository"
	fi
	[[ ${push_repository,,} == ${github_repository,,} ]] ||
		fail 'Git push URL targets a different repository than the GitHub fetch remote'
done <<< "$push_urls"

head_commit=$(git -C "$root" rev-parse HEAD) || fail 'Unable to read the current commit'
[[ $head_commit == "$approval_head" ]] || fail 'Release branch head changed after release approval'
log_progress "Checking remote synchronization for release branch $branch..."
if ! remote_branch_state=$(git -C "$root" ls-remote --heads "$remote_name" "refs/heads/$branch"); then
	fail 'Unable to read the release branch from its Git remote'
fi
read -r remote_commit remote_ref <<< "$remote_branch_state"
[[ $remote_ref == "refs/heads/$branch" && $remote_commit == "$head_commit" ]] ||
	fail 'Release branch is not synchronized exactly with its remote'

git -C "$root" var GIT_COMMITTER_IDENT >/dev/null 2>&1 || fail 'Git committer name and email must be configured'
log_progress 'Checking Docker availability and GitHub access...'
docker info >/dev/null 2>&1 || fail 'Docker engine is not available'
gh auth status --hostname github.com >/dev/null 2>&1 || fail 'GitHub CLI is not authenticated to github.com'
resolved_repository=$(gh repo view "$github_repository" --json nameWithOwner --jq '.nameWithOwner') ||
	fail 'GitHub CLI cannot access the repository identified by the Git remote'
[[ ${resolved_repository,,} == ${github_repository,,} ]] || fail 'GitHub CLI resolved a different repository than the Git remote'
github_repository=$resolved_repository

local_tag_ref="refs/tags/$tag"
if git -C "$root" show-ref --verify --quiet "$local_tag_ref"; then
	fail "Local Git tag $tag already exists"
fi
set +e
remote_tag_state=$(git -C "$root" ls-remote --exit-code --tags --refs "$remote_name" "$local_tag_ref" 2>&1)
remote_tag_status=$?
set -e
if ((remote_tag_status == 0)); then
	fail "Remote Git tag $tag already exists"
elif ((remote_tag_status != 2)); then
	fail 'Unable to establish that the remote Git tag is absent'
fi

log_progress 'Rechecking remote stable-tag history and release notes...'
if ! release_notes=$(generate_release_notes "$remote_name" "$head_commit" "$approval_github_repository"); then
	fail 'Unable to regenerate the GitHub release changelog after approval'
fi
[[ $release_notes == "$approval_release_notes" ]] || fail 'GitHub release notes changed after release approval'

log_progress "Checking whether GitHub release $tag already exists..."
if ! release_tags=$(gh api --paginate "repos/$github_repository/releases?per_page=100" --jq '.[].tag_name'); then
	fail 'Unable to inspect existing GitHub releases'
fi
while IFS= read -r existing_tag; do
	[[ $existing_tag != "$tag" ]] || fail "GitHub release $tag already exists"
done <<< "$release_tags"

check_image_absent() {
	local result status
	set +e
	result=$(docker manifest inspect "$image_reference" 2>&1)
	status=$?
	set -e
	if ((status == 0)); then
		fail "Docker image $image_reference already exists"
	fi
	case ${result,,} in
		*'manifest unknown'*|*'no such manifest'*|*'manifest not found'*) ;;
		*) fail "Unable to establish that Docker image $image_reference is absent" ;;
	esac
}
log_progress "Checking registry availability for Docker image $image_reference..."
check_image_absent

[[ ! -L $root/target && ! -L $output_directory ]] || fail 'Deployment release output path must not contain symlinks'
[[ ! -e $output_directory || -d $output_directory ]] || fail 'Deployment release output path is not a directory'
[[ ! -e $archive_path && ! -L $archive_path && ! -e $checksum_path && ! -L $checksum_path ]] ||
	fail 'A local deployment release artifact already exists; move it aside only after review'

[[ $INTRUVIA_IMAGE_REPOSITORY == "$image_repository" ]] || fail 'Release image repository differs from the project release configuration'

if ! python3 "$root/scripts/update-maven-reactor-version.py" set "$root" "$current_version" "$release_version"; then
	fail 'Unable to set the release version in all five Maven POMs'
fi
completed_steps+=("Set all five Maven POMs to $release_version")
if [[ $(python3 "$root/scripts/update-maven-reactor-version.py" check "$root") != "$release_version" ]]; then
	fail 'Release-version reactor check failed'
fi
expected_paths=$(printf '%s\n' intruvia-app/pom.xml intruvia-core/pom.xml intruvia-rest/pom.xml intruvia-web/pom.xml pom.xml)
changed_paths=$(git -C "$root" diff --name-only)
[[ $changed_paths == "$expected_paths" ]] || fail 'Only the five Maven POM versions may change during release preparation'
git -C "$root" diff --check || fail 'Release-version POM diff contains whitespace errors'

if [[ $with_tests == true ]]; then
	log_progress "Running PostgreSQL-backed verification for release version $release_version..."
	if ! "$root/scripts/verify-postgresql.sh"; then
		fail "PostgreSQL-backed Maven verification at $release_version failed"
	fi
	completed_steps+=("Passed PostgreSQL-backed Maven verification at $release_version")
else
	log_progress "Building Maven release package at $release_version (tests skipped)..."
	if ! mvn -B -f "$root/pom.xml" clean package -DskipTests; then
		fail "Maven clean package at $release_version failed"
	fi
	completed_steps+=("Packaged release version $release_version with Maven clean package -DskipTests; tests were skipped")
fi

distribution="$root/intruvia-app/target/intruvia"
[[ -d $distribution ]] || fail 'Maven build did not produce the assembled application distribution'
log_progress "Building Docker image $image_reference..."
if ! "$root/scripts/build-deployment-image.sh" "$image_reference" "$distribution"; then
	fail "Failed to build Docker image $image_reference"
fi
completed_steps+=("Built Docker image $image_reference")
for tagged_reference in "${image_references[@]}"; do
	if [[ $tagged_reference != "$image_reference" ]]; then
		if ! docker tag "$image_reference" "$tagged_reference"; then
			fail "Unable to tag Docker image $tagged_reference"
		fi
		completed_steps+=("Tagged Docker image $tagged_reference")
	fi
done

mkdir -p -- "$output_directory" || fail 'Unable to create the deployment release output directory'
log_progress "Creating deployment bundle $archive_name and checksum..."
if ! "$root/scripts/build-deployment-tarball.sh" "$release_version" "$image_reference" "$output_directory"; then
	fail 'Failed to build the administrator deployment tarball and checksum'
fi
[[ -f $archive_path && -f $checksum_path ]] || fail 'Deployment tarball or checksum is missing after the build'
if ! (cd "$output_directory" && sha256sum -c "$checksum_name"); then
	fail 'Deployment tarball checksum verification failed'
fi
completed_steps+=("Built and verified $archive_name and $checksum_name")

git -C "$root" add -- pom.xml intruvia-core/pom.xml intruvia-rest/pom.xml intruvia-web/pom.xml intruvia-app/pom.xml ||
	fail 'Unable to stage release POM versions'
git -C "$root" diff --cached --check || fail 'Staged release POM diff contains whitespace errors'
if ! git -C "$root" commit -m "Release $tag"; then
	fail 'Unable to commit the release POM versions'
fi
completed_steps+=("Committed release version $release_version")
if ! git -C "$root" tag -a "$tag" -m "Intruvia $tag"; then
	fail "Unable to create annotated Git tag $tag"
fi
completed_steps+=("Created annotated Git tag $tag")
log_progress "Pushing release branch $branch..."
if ! git -C "$root" push "$remote_name" "HEAD:refs/heads/$branch"; then
	fail "Unable to push release branch $branch"
fi
completed_steps+=("Pushed release branch $branch")
log_progress "Pushing release tag $tag..."
if ! git -C "$root" push "$remote_name" "refs/tags/$tag"; then
	fail "Unable to push release tag $tag"
fi
completed_steps+=("Pushed release tag $tag")

log_progress "Rechecking registry availability for Docker image $image_reference..."
check_image_absent
for tagged_reference in "${image_references[@]}"; do
	log_progress "Pushing Docker image $tagged_reference..."
	if ! docker push "$tagged_reference"; then
		fail "Unable to push Docker image $tagged_reference"
	fi
	completed_steps+=("Pushed Docker image $tagged_reference")
done

log_progress "Creating GitHub release $tag with the reviewed notes and assets..."
if ! printf '%s\n' "$release_notes" | gh release create "$tag" --repo "$github_repository" --verify-tag \
	--notes-file - "$archive_path" "$checksum_path"; then
	fail "Unable to create GitHub release $tag with the deployment assets"
fi
completed_steps+=("Created GitHub release $tag with its deployment assets")
log_progress "Verifying GitHub release assets for $tag..."
if ! release_details=$(gh release view "$tag" --repo "$github_repository" --json url,assets); then
	fail "Unable to verify GitHub release assets for $tag"
fi
if ! python3 - "$archive_name" "$checksum_name" "$release_details" <<'PY'
import json
import sys

release = json.loads(sys.argv[3])
assets = {asset.get("name") for asset in release.get("assets", [])}
required_assets = set(sys.argv[1:3])
missing = required_assets - assets
if missing:
    raise SystemExit("GitHub release is missing assets: " + ", ".join(sorted(missing)))
print("Verified GitHub release assets: " + ", ".join(sys.argv[1:3]))
PY
then
	fail "GitHub release $tag is missing the deployment tarball or checksum"
fi

if ! python3 "$root/scripts/update-maven-reactor-version.py" set "$root" "$release_version" "$next_snapshot_version"; then
	fail "Unable to set the next development version $next_snapshot_version"
fi
completed_steps+=("Set all five Maven POMs to $next_snapshot_version")
if [[ $(python3 "$root/scripts/update-maven-reactor-version.py" check "$root") != "$next_snapshot_version" ]]; then
	fail 'Next-SNAPSHOT reactor check failed'
fi
git -C "$root" diff --check || fail 'Next-SNAPSHOT POM diff contains whitespace errors'
git -C "$root" add -- pom.xml intruvia-core/pom.xml intruvia-rest/pom.xml intruvia-web/pom.xml intruvia-app/pom.xml ||
	fail 'Unable to stage next-SNAPSHOT POM versions'
git -C "$root" diff --cached --check || fail 'Staged next-SNAPSHOT POM diff contains whitespace errors'
if ! git -C "$root" commit -m "Prepare next development version $next_snapshot_version"; then
	fail 'Unable to commit the next development version'
fi
completed_steps+=("Committed next development version $next_snapshot_version")
log_progress "Pushing next development version $next_snapshot_version..."
if ! git -C "$root" push "$remote_name" "HEAD:refs/heads/$branch"; then
	fail "Unable to push next development version $next_snapshot_version"
fi
completed_steps+=("Pushed next development version $next_snapshot_version")

log_progress 'Posting the reviewed Mastodon announcement...'
if ! post_mastodon; then
	fail 'Unable to post the Mastodon announcement' \
		'The release branch/tag, image, GitHub release and next-SNAPSHOT may already be public. Inspect those release artifacts and the Mastodon account; the server may have accepted this post, so do not retry until confirmed.'
fi
completed_steps+=("Posted Mastodon announcement to $mastodon_instance")

printf '\nRelease %s completed.\nGitHub: %s\nDocker: %s\nBundle: %s\nChecksum: %s\nNext Maven version: %s\nMastodon: %s\n' \
	"$tag" "$github_repository" "$image_reference" "$archive_path" "$checksum_path" "$next_snapshot_version" \
	"$mastodon_instance"
