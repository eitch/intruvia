# Intruvia release procedure

This guide is for release owners. Administrators should use the [deployment guide](DEPLOYMENT.md) for a new Compose
installation and the [advanced deployment guide](ADVANCED_DEPLOYMENT.md) for operations and recovery.

Run `scripts/release.sh` for the recommended release. By default, it assembles the application with Maven tests skipped;
`--with-tests` opts into PostgreSQL-backed verification.

Both modes build the versioned Docker image and administrator tarball, commit the release POM versions, and push an
annotated Git tag. They also publish the image, create a GitHub release with the tarball and checksum, advance the Maven
reactor to the next `-SNAPSHOT`, and post one reviewed Mastodon announcement as the final action.

The older [GitHub source-release procedure](GITHUB_RELEASE.md) remains available for a source-only GitHub release and
Mastodon announcement. It is separate and does not publish the image or administrator bundle.

## Release gates and prerequisites

Before starting a release, the release owner must review the proposed release commit, dependency pins, generated release
notes, product behavior and deployment requirements, and resolve any release blockers. The script's Maven packaging or
verification does not grant approval to release or replace environment-specific checks.

Before approving or starting a release, run these checks. All must pass before image tagging or publication:

```bash
for script in scripts/build-deployment-tarball.sh scripts/test-deployment-tarball.sh \
	scripts/release.sh scripts/test-unified-release.sh; do bash -n "$script"; done
bash scripts/test-deployment-tarball.sh
bash scripts/test-unified-release.sh
```

The root and runtime-baseline POMs pin the published Strolch `2.9.0` release, including
the OIDC modules used by Intruvia. Keep this stable dependency baseline for development
and release candidates; do not override it with a snapshot during release verification.
Before approval, confirm the resolved and packaged dependency tree contains only the
reviewed stable Strolch version, verify release artifact provenance, and run the
applicable tests. The release script updates Intruvia project versions but does not
select or approve framework dependencies. An upgrade or successful build does not by
itself approve or publish an Intruvia release. For local framework development, use the
explicit snapshot override documented in the [development guide](DEVELOPMENT.md).

Maven can reuse a locally installed JAR even when it has a published release version. If the user-local Maven cache may
contain such artifacts, run the release with a fresh, empty Maven repository under the ignored project `target/` directory
so the build does not reuse `~/.m2`:

```bash
MAVEN_OPTS="-Dmaven.repo.local=$PWD/target/strolch-release-m2" scripts/release.sh --with-tests
```

Use a new empty directory for each release verification; omit `--with-tests` only when intentionally using the package-only
release path. Confirm the resolved and packaged Strolch checksums against the official release repository before approval.

The bundle builder pins the exact bytes of each packaged runtime template, including comments. If it rejects a template,
review the complete diff, confirm the role grants and configuration contain no unintended permissions or secrets, and
update only that template's baseline after review; never automatically accept a newly computed hash.

Use a release checkout on the intended branch with its configured upstream. The working tree must be clean, and the
local
branch must exactly match the remote branch.

Confirm the Git remote identifies the intended GitHub.com repository. The command needs permission to push the branch
and tag, push to `images.strolch.li/intruvia`, and create GitHub releases. Authenticate `gh` to the intended account or
provide `GITHUB_TOKEN`; the script passes a configured GitHub token to `gh` through `GH_TOKEN`.

Required tools are Bash, Git, Python 3, Java 25, Maven 3.10, Docker, `curl`, `sha256sum`, and GitHub CLI (`gh`). Docker
must be running and logged in to `images.strolch.li`; with `--with-tests`, it must also run the project's PostgreSQL 18
verification container.

Configure the Git author and committer identity before starting. Serialize releases and keep full-version registry tags
immutable; major, minor, and `latest` aliases are mutable.

Publishing an older version can move `latest` backward. The script checks the full-version image before publication, but
cannot make external tag creation atomic with its preflight.

## Release configuration

The release script accepts settings from command-line flags, environment variables, or a trusted shell environment file.
Unless `--config-file FILE` selects a different file, it loads `$XDG_CONFIG_HOME/intruvia/release.env` when
`XDG_CONFIG_HOME` is set, or `${HOME}/.config/intruvia/release.env` otherwise. A missing default file is allowed; a
missing explicitly selected file stops the release. Values are resolved in this order: command-line flags override
environment variables, which override values from the loaded file.

The file is sourced as Bash code, not parsed as inert dotenv data. Only use a file you trust, keep it out of version
control, and protect it with owner-only permissions (for example, `chmod 600`). The supported settings are:

| Environment variable          | Meaning / default                                                          |
|-------------------------------|----------------------------------------------------------------------------|
| `GITHUB_TOKEN`                | Optional GitHub CLI token; mapped to `GH_TOKEN`. Without it, existing `gh` login/authentication is used. |
| `MASTODON_INSTANCE`           | Required HTTPS origin, without path, query, or fragment.                   |
| `MASTODON_ACCESS_TOKEN`       | Required token used only for the Mastodon request.                         |
| `MASTODON_VISIBILITY`         | `public` by default; allowed values are `public`, `unlisted`, `private`, and `direct`. |
| `MASTODON_TEXT_FILE`          | Optional path to override the generated default announcement.               |

For example, create the automatically loaded file with shell assignments:

```bash
umask 077
install -d -m 700 "$HOME/.config/intruvia"
cat > "$HOME/.config/intruvia/release.env" <<'EOF'
GITHUB_TOKEN='replace-with-github-token'
MASTODON_INSTANCE='https://mastodon.example'
MASTODON_ACCESS_TOKEN='replace-with-mastodon-token'
MASTODON_VISIBILITY='unlisted'
# Optional: replace the generated default announcement with reviewed UTF-8 text.
MASTODON_TEXT_FILE='/secure/path/to/reviewed-mastodon-post.txt'
EOF
chmod 600 "$HOME/.config/intruvia/release.env"
```

The equivalent flags are `--github-token`, `--mastodon-instance`, `--mastodon-token`, `--mastodon-visibility`, and
`--mastodon-text-file`; `--config-file FILE` selects the config file. For example, the command
`scripts/release.sh --mastodon-visibility public` overrides only visibility. Token values passed as flags can be visible
in process arguments and shell history; prefer the protected file or environment when that exposure is not acceptable.
The script does not print token values and does not pass the Mastodon token as a `curl` argument.

Before running a release, set `MASTODON_INSTANCE` as the HTTPS origin (no path, query or fragment) and provide
`MASTODON_ACCESS_TOKEN`. Unless `MASTODON_TEXT_FILE` is set, the script generates a UTF-8 announcement from the selected
release version and the configured GitHub upstream, including the tag-specific release URL.

To use custom text, set `MASTODON_TEXT_FILE` to a reviewed UTF-8 file. Both default and custom announcements include the
selected release version and canonical GitHub tag URL; the unified workflow appends these details to custom text after a
blank line. The complete composed announcement must fit the 500-character limit, so leave room for the appended details.
The approval plan displays the exact captured post, and later file changes do not change it.

If supplying the token through the environment instead of the protected file, read it without putting it in shell history
or command arguments. Do not enable shell tracing while running the release script or while credentials are in scope;
tracing can expose sourced file assignments and exported values:

```bash
export MASTODON_INSTANCE=https://mastodon.example
# Optional custom announcement override:
# export MASTODON_TEXT_FILE=/path/to/reviewed-mastodon-post.txt
read -r -s -p 'Mastodon access token: ' MASTODON_ACCESS_TOKEN
printf '\n'
export MASTODON_ACCESS_TOKEN
```

## Version selection and run

From the repository root, run:

```bash
scripts/release.sh
```

This default release assembles the distribution with `mvn clean package -DskipTests`. To run the PostgreSQL-backed Maven
verification instead, opt in explicitly:

```bash
scripts/release.sh --with-tests
```

Skipping tests in the release command does not waive product or operational release gates. Complete the required
acceptance checks separately and do not publish until all applicable gates pass.

The script reads the root Maven version and asks whether this is a `major`, `minor`, or `patch` release. It accepts a
plain `MAJOR.MINOR.PATCH` version or that version with `-SNAPSHOT`.

A patch release from a `-SNAPSHOT` uses its existing numeric version (for example, `1.4.2-SNAPSHOT` releases as
`1.4.2`); a patch release from a plain version increments it (for example, `1.4.2` releases as `1.4.3`). Major and
minor selections increment that component and reset lower components, so `minor` from `1.4.2-SNAPSHOT` selects `1.5.0`.
After a successful release, the next development version is the following patch `-SNAPSHOT` (for example,
`1.5.1-SNAPSHOT`).

Before confirmation, the script prints the selected build mode and release plan. It includes the proposed Maven version,
`vVERSION` tag, Docker tags, GitHub assets, next `-SNAPSHOT`, Mastodon destination and visibility, captured announcement,
and the complete GitHub release changelog. The changelog is generated from the current branch head and latest reachable
stable release tag (or all reachable history for a first stable release), and is shown before the approval prompt.

For version `1.5.0`, the image tags are `1`, `1.5`, `1.5.0`, and `latest`. After reviewing the plan and confirming that
release gates have passed, press Enter to approve (`[Y/n]`); `y` or `yes` also approves.

Typing `n` or `no`, any other input, or end-of-file cancels before files change. No second confirmation is required;
release-gate approval remains the release owner's responsibility.

During execution, the script writes concise `[release]` progress messages to standard error before remote/history checks,
Maven verification or packaging, image and bundle creation, Git and registry pushes, GitHub release checks/creation, and
the Mastodon request. These messages identify the current stage without displaying credentials; they remain separate
from captured command output and the release notes piped to GitHub. Failures still stop at the first failed operation and
include the existing completed-step and recovery guidance.

After approval, the script verifies the clean synchronized branch, remote/repository identity, GitHub authentication,
absence of the local/remote tag and GitHub release, absence of the versioned registry image and local output artifacts,
and Docker availability. It rechecks that the branch head and remote stable-tag history are unchanged and regenerates
the changelog; if the head, tag history, or notes differ from the preview, the workflow stops before editing POMs. Both
before and after approval, it requires non-shallow Git history and verifies that every remote stable
`vMAJOR.MINOR.PATCH` tag is available locally with the same tag object. Prerelease and unreachable tags do not set the
changelog boundary. The release page lists each included commit by subject, short hash, and commit link, plus a
comparison link. For a first stable release, it lists all reachable commits and links to the repository's commit history.
Missing or mismatched tags and shallow history stop the workflow before POM edits.

It then:

1. Sets all five Maven POM versions to the selected release version and rebuilds the distribution with
   `mvn clean package -DskipTests` by default, or runs `scripts/verify-postgresql.sh` when invoked with `--with-tests`.
2. Builds `images.strolch.li/intruvia:VERSION` once from the assembled distribution, tags the image with the major,
   major.minor and `latest` aliases, and creates `target/deployment-release/intruvia-deployment-VERSION.tar.gz` plus its
   `.sha256` file.
3. Verifies the archive checksum, commits the release POM versions, creates an annotated `vVERSION` tag, and pushes the
   release branch and tag without force.
4. Pushes the major, major.minor, full-version and `latest` Docker tags, then creates the GitHub release with the captured
   commit changelog and attaches the tarball and checksum. It verifies both asset names are listed.
5. Changes all five POMs to the next patch `-SNAPSHOT` version, commits that development version and pushes the branch
   without force.
6. Posts the exact reviewed Mastodon announcement once to the configured instance with the selected visibility as the
   final action.

The script does not publish Maven artifacts. GitHub's automatic source archives are in addition to the explicitly
attached administrator bundle and checksum. A checksum detects accidental transfer damage; it is not a signature and
does not independently authenticate the publisher.

The standalone `build-and-push-docker.sh` workflow uses the same version-derived tags. A `-SNAPSHOT` qualifier remains
on each version tag—for example, `1-SNAPSHOT`, `1.5-SNAPSHOT`, and `1.5.2-SNAPSHOT`—so snapshots never replace stable
aliases; SNAPSHOT versions do not publish `latest`.

Non-SNAPSHOT versions publish `latest` after their three version tags. This alias is mutable and can move backward if an
older release is published, so serialize releases and inspect the registry before recovery.

## Partial failure and recovery

Git, the container registry and GitHub cannot participate in one transaction. The workflow stops at its first failed
operation, reports completed steps and leaves local state for inspection; it does not roll back, retry, force-push or
overwrite a version. Do not restart the command blindly after a failure.

Before any retry after a partial failure, inspect all five POM versions, local and remote branch/tag refs, local Docker
image tags and registry tags (including mutable aliases), and the GitHub release, tag and asset names. Match each existing
artifact to the intended source commit and release version. If a full-version image tag or GitHub release/asset already
exists, do not overwrite or republish it; manually complete only verified missing steps without force-pushing.

| Failure point                                 | Before another attempt                                                                                                                                                                                                                                     |
|-----------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Version edit, Maven packaging or verification | Inspect all five POMs and Maven output. Resolve the cause and deliberately restore or continue the release-version edit. No image, tag or GitHub release has been published yet.                                                                           |
| Image build or bundle creation                | Inspect the local distribution, Docker image and `target/deployment-release/`. The tarball builder refuses to replace an existing artifact. Remove or move artifacts only after verifying they belong to this failed attempt.                              |
| Release commit, tag or Git push               | Inspect local and remote branch/tag state. Complete only a missing operation after confirming the exact commit and ref; never overwrite a ref.                                                                                                             |
| Docker image tag or push                      | The release branch and tag may already be public, and earlier version aliases may have pushed successfully. Inspect all four references, including mutable `latest`, and the completed-step report before retrying; do not overwrite the full-version tag. |
| GitHub release create or asset verification   | The release may have succeeded despite a client/network error. Inspect its tag and assets before manually uploading anything or retrying.                                                                                                                  |
| Next `-SNAPSHOT` commit/push                  | The GitHub release and Docker image may already be public. Inspect the POMs and branch, then complete the development-version transition manually without force.                                                                                           |
| Mastodon request                              | The server may have accepted the post before the client reported failure. Inspect the account before any manual retry to avoid duplicate public posts; the branch, tag, image, GitHub release and next-SNAPSHOT may already be public.                     |

The combined workflow's local regression tests use disposable Git repositories and controlled `gh`, Docker, Maven,
verification-command and `curl` doubles; they never publish to a registry, GitHub or Mastodon:

```bash
bash -n scripts/release.sh scripts/test-unified-release.sh
bash scripts/test-unified-release.sh
```

For the retained separate source-only workflow, see [GitHub source release](GITHUB_RELEASE.md). For image and
administrator bundle details, the combined script invokes the reviewed helpers `scripts/build-deployment-image.sh` and
`scripts/build-deployment-tarball.sh` after the selected Maven build step.
