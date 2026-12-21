# Verification tools

This directory contains focused browser regression suites.
Run browser suites through the single runner from the repository root:

```bash
bash docs/verification/run-browser-regressions.sh
```

The runner builds the app with `mvn -B -pl intruvia-app -am package`, starts one disposable PostgreSQL 18 container
bound to loopback, and runs the selected browser suites. It checks that fixture databases were removed and removes only
the container it created.

Screenshots, fixture logs, and per-suite output go under `target/verification/browser/<run-id>/`; set
`INTRUVIA_BROWSER_OUTPUT_DIR` to choose another output root. No production service or database is used.

## Suites

| Selection        | What it covers                                                                                                                                                                        |
|------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `all` (default)  | All standard viewer and administration browser regressions; excludes the long capacity workload.                                                                                      |
| `viewer`         | Login, viewer rendering, snapshot behavior, live highlights, and stream recovery.                                                                                                     |
| `admin`          | Responsive administration tables/dialogs and user, machine, and token workflows.                                                                                                      |
| `viewer-ui`      | Viewer layout, navigation, account menu, and mobile rendering.                                                                                                                        |
| `snapshot`       | Login/session behavior, bounded snapshots, map/list rendering, unmapped events, and safe text handling.                                                                               |
| `live`           | WebSocket arrivals, highlights, duplicates, reduced motion, latency, and reconnect behavior.                                                                                          |
| `recovery`       | Replay across disconnects, cursor handling, snapshot recovery, pruning, and session expiry.                                                                                           |
| `admin-tables`   | User/machine tables, dialogs, cancellation safety, keyboard focus, and mobile layout.                                                                                                 |
| `admin-workflow` | User lifecycle, machine credentials, token rotation/revocation, installer download, and CSRF behavior.                                                                                |
| `capacity`       | Explicit, resource-intensive load run: 100,000 retained events, two browsers/server identities, a default 3,000-event five-minute stream at 10 events/second, then a 100-event burst. |

Select a group or individual suite, for example:

```bash
bash docs/verification/run-browser-regressions.sh viewer
bash docs/verification/run-browser-regressions.sh admin-tables
bash docs/verification/run-browser-regressions.sh capacity
```

`capacity` starts a fixture with an 8 GiB JVM heap and can take several minutes; it is not included in `all`. Its
measurements and screenshots are written to that run's `capacity/` output directory.

Set `CAPACITY_EVENTS` to change the sustained event count. The 100-event burst and 100,000-event seed remain part of the
workload.

## Prerequisites and configuration

- JDK 25 or newer and Maven 3.10, available on `PATH` (the runner prints both versions).
- Docker with permission to start the configured PostgreSQL image and loopback port
  publishing. `INTRUVIA_TEST_POSTGRES_IMAGE` can select another compatible PostgreSQL 18
  image.
- Node.js 18 or newer and an existing Playwright installation; no project Node build or dependency
  install is needed. Set `NODE` to the Node executable if the supported version is not the
  default on `PATH`. By default the runner resolves the `playwright` module from the
  project context. Set `PLAYWRIGHT_MODULE` to a package name or absolute module path when
  Playwright is installed elsewhere.
- A Chromium executable available to Playwright. Set `CHROMIUM_EXECUTABLE_PATH` if it is
  not discoverable by the Playwright installation.
- The local Maven cache must contain JUnit 4.13.2 for the real-service fixtures. Set
  `JUNIT_JAR` if it is not at `$HOME/.m2/repository/junit/junit/4.13.2/junit-4.13.2.jar`.

For SDKMAN installations, select the versions in the same shell before running the
checks, for example:

```bash
source "${SDKMAN_DIR:-$HOME/.sdkman}/bin/sdkman-init.sh"
sdk use java 25.0.5.0+8-tem
sdk use maven 3.10.0
bash docs/verification/run-browser-regressions.sh viewer
```

Use the runner's `--help` for supported selections. It validates prerequisites before building and reports failures
without suppressing tests.

Browser suites require an available Docker daemon, even when a test uses a mock response. Application fixtures connect
only to the runner's disposable PostgreSQL container.

## Other checks

Current deployment and release checks live in [`scripts/`](../../scripts/) and are
described in the [deployment guide](../DEPLOYMENT.md), [advanced deployment guide](../ADVANCED_DEPLOYMENT.md),
[release procedure](../RELEASE.md), and [development guide](../DEVELOPMENT.md). Use these current checks for release and
deployment validation; the browser suites here focus on application UI regressions.

## OIDC development baseline

The default OIDC integration baseline is the published Strolch `2.9.0` release. To test
uncommitted framework changes from a Strolch source checkout, explicitly build and
install that complete reactor first; the snapshot name alone cannot identify its source.
With dependencies cached, run from Intruvia:

```bash
STROLCH=/path/to/strolch
bash scripts/verify-strolch-source.sh "$STROLCH" &&
  (cd "$STROLCH" && mvn -B -o install) &&
  scripts/verify-postgresql.sh -o -Dstrolch.version=2.9.0-SNAPSHOT \
    -pl intruvia-app -am -Dit.test=OidcSessionIT,ViewerSessionIT
```

The check fingerprints production sources and POMs. Install the complete reactor together to avoid mixing snapshot
versions; the explicit Maven property overrides the stable default only for this local check. Omit the override for
verification against the published release. For releases, follow the [stable dependency requirement](../RELEASE.md).
