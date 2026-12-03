# Intruvia release procedure

This guide is for release owners. Administrators should use the [installation and recovery guide](DEPLOYMENT.md), not this document. The recommended one-command workflow is `scripts/release.sh`: by default it assembles the application with Maven tests skipped, while `--with-tests` opts into PostgreSQL-backed verification; either mode builds the versioned Docker image and administrator tarball, commits the release POM versions and pushes an annotated Git tag, pushes the image and creates a GitHub release with the tarball and checksum, advances the Maven reactor to the next `-SNAPSHOT` version, and posts one reviewed Mastodon announcement as its final action.

The older [GitHub source-release procedure](GITHUB_RELEASE.md) remains available for a source-only GitHub release and Mastodon announcement. It is separate and does not publish the image or administrator bundle.

## Release gates and prerequisites

Before starting a release, the release owner must review and resolve all product and operational release gates. In particular, consider the [0.0.1 MVP release acceptance](verification/022-acceptance.md), the [0.0.2 deployment verification](verification/023-acceptance.md), current release notes, dependency provenance, and any recorded limitations. These historical records do not replace review of the proposed release; the script's clean Maven verification does not grant approval to release.

Use a release checkout on the intended branch with its configured upstream. The working tree must be clean, and the local branch must exactly match the remote branch. Confirm the Git remote identifies the intended GitHub.com repository. The command needs permission to push the branch and tag, push to `repo.strolch.li/intruvia`, and create GitHub releases.

Required tools are Bash, Git, Python 3, Java 25, Maven 3.10, Docker, `curl`, `sha256sum`, and GitHub CLI (`gh`) authenticated to the intended GitHub account. Docker must be running and logged in to `repo.strolch.li`; when using `--with-tests`, it must also be able to run the project's PostgreSQL 18 verification container. Configure the Git author and committer identity before starting. Serialize releases and enforce immutable full-version tags in the registry; major, minor and `latest` aliases are intentionally mutable. Publishing an older version can move `latest` backward. The script checks the full-version image before publication, but cannot make an external registry's tag creation atomic with its preflight.

## Version selection and run

Before running the release, export `MASTODON_INSTANCE` as the HTTPS origin (no path, query or fragment), load a publishing token into `MASTODON_ACCESS_TOKEN`, and set `MASTODON_TEXT_FILE` to a reviewed UTF-8 text file containing 1–500 characters. The script validates and captures the text before displaying it, so changes to the file after approval do not change the post. Read the token without putting it in shell history or command arguments, and do not enable shell tracing while it is exported:

```bash
export MASTODON_INSTANCE=https://mastodon.example
export MASTODON_TEXT_FILE=/path/to/reviewed-mastodon-post.txt
read -r -s -p 'Mastodon access token: ' MASTODON_ACCESS_TOKEN
printf '\n'
export MASTODON_ACCESS_TOKEN
```

From the repository root, run:

```bash
scripts/release.sh
```

This default release assembles the distribution with `mvn clean package -DskipTests`. To run the PostgreSQL-backed Maven verification instead, opt in explicitly:

```bash
scripts/release.sh --with-tests
```

Skipping tests in the release command does not waive product or operational release gates. Complete the required acceptance checks separately and do not publish until all applicable gates pass.

The script reads the current root Maven version and asks whether this is a `major`, `minor`, or `patch` release. It accepts a plain `MAJOR.MINOR.PATCH` version or that version with `-SNAPSHOT`. A patch release from a `-SNAPSHOT` uses its existing numeric version (for example, `1.4.2-SNAPSHOT` releases as `1.4.2`); a patch release from a plain version increments it (for example, `1.4.2` releases as `1.4.3`). Major and minor selections increment that component and reset lower components, so `minor` from `1.4.2-SNAPSHOT` selects `1.5.0`. After a successful release, the next development version is always the following patch `-SNAPSHOT` (for example, `1.5.1-SNAPSHOT`).

Before editing the POMs, the script prints the selected Maven build mode, proposed Maven version, `vVERSION` tag, Docker image tags, GitHub asset names, next `-SNAPSHOT` version, Mastodon destination and exact captured announcement, along with the planned release actions. For version `1.5.0`, the image tags are `1`, `1.5`, `1.5.0` and `latest`. After reviewing the plan and confirming that required release gates have passed, press Enter to approve (`[Y/n]`); typing `y` or `yes` also approves. Typing `n` or `no`, any other input, or reaching end-of-file cancels before release files are changed. No second confirmation is required; release-gate approval remains the release owner's responsibility.

After approval, the script verifies the clean synchronized branch, remote/repository identity, GitHub authentication, absence of the local/remote tag and GitHub release, absence of the versioned registry image and local output artifacts, and Docker availability. It then:

1. Sets all five Maven POM versions to the selected release version and rebuilds the distribution with `mvn clean package -DskipTests` by default, or runs `scripts/verify-postgresql.sh` when invoked with `--with-tests`.
2. Builds `repo.strolch.li/intruvia:VERSION` once from the assembled distribution, tags the image with the major, major.minor and `latest` aliases, and creates `target/deployment-release/intruvia-deployment-VERSION.tar.gz` plus its `.sha256` file.
3. Verifies the archive checksum, commits the release POM versions, creates an annotated `vVERSION` tag, and pushes the release branch and tag without force.
4. Pushes the major, major.minor, full-version and `latest` Docker tags, then creates the GitHub release using generated release notes and attaches the tarball and checksum. It verifies both asset names are listed.
5. Changes all five POMs to the next patch `-SNAPSHOT` version, commits that development version and pushes the branch without force.
6. Posts the exact reviewed Mastodon announcement once to the configured instance as the final action.

The script does not publish Maven artifacts. GitHub's automatic source archives are in addition to the explicitly attached administrator bundle and checksum. A checksum detects accidental transfer damage; it is not a signature and does not independently authenticate the publisher.

The standalone `build-and-push-docker.sh` workflow uses the same version-derived tags. A `-SNAPSHOT` qualifier is retained on every version tag—for example `1-SNAPSHOT`, `1.5-SNAPSHOT` and `1.5.2-SNAPSHOT`—so a snapshot never replaces a stable alias; SNAPSHOT versions never publish `latest`. Non-SNAPSHOT versions publish `latest` after their three version tags. This alias is mutable and can move backward if an older release is published, so serialize releases and inspect the registry before recovery.

## Partial failure and recovery

Git, the container registry and GitHub cannot participate in one transaction. The workflow stops at its first failed operation, reports completed steps and leaves local state for inspection; it does not roll back, retry, force-push or overwrite a version. Do not restart the command blindly after a failure.

| Failure point | Before another attempt |
|---|---|
| Version edit, Maven packaging or verification | Inspect all five POMs and Maven output. Resolve the cause and deliberately restore or continue the release-version edit. No image, tag or GitHub release has been published yet. |
| Image build or bundle creation | Inspect the local distribution, Docker image and `target/deployment-release/`. The tarball builder refuses to replace an existing artifact. Remove or move artifacts only after verifying they belong to this failed attempt. |
| Release commit, tag or Git push | Inspect local and remote branch/tag state. Complete only a missing operation after confirming the exact commit and ref; never overwrite a ref. |
| Docker image tag or push | The release branch and tag may already be public, and earlier version aliases may have pushed successfully. Inspect all four references, including mutable `latest`, and the completed-step report before retrying; do not overwrite the full-version tag. |
| GitHub release create or asset verification | The release may have succeeded despite a client/network error. Inspect its tag and assets before manually uploading anything or retrying. |
| Next `-SNAPSHOT` commit/push | The GitHub release and Docker image may already be public. Inspect the POMs and branch, then complete the development-version transition manually without force. |
| Mastodon request | The server may have accepted the post before the client reported failure. Inspect the account before any manual retry to avoid duplicate public posts; the branch, tag, image, GitHub release and next-SNAPSHOT may already be public. |

The combined workflow's local regression tests use disposable Git repositories and controlled `gh`, Docker, Maven, verification-command and `curl` doubles; they never publish to a registry, GitHub or Mastodon:

```bash
bash -n scripts/release.sh scripts/test-unified-release.sh
bash scripts/test-unified-release.sh
```

For the retained separate source-only workflow, see [GitHub source release](GITHUB_RELEASE.md). For image and administrator bundle details, the combined script invokes the reviewed helpers `scripts/build-deployment-image.sh` and `scripts/build-deployment-tarball.sh` after the selected Maven build step.
