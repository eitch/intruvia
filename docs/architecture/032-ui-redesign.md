# Task 032 — Intruvia web interface refresh

## Direction

Use a dark, high-contrast security-console visual language with teal as the primary action and event-map accent, amber for
warnings and live highlights, and restrained red for destructive administration actions. The shared CSS tokens and
system-font stack keep the interface self-contained and aligned with the self-hosted deployment model.

The login is a focused sign-in panel; the viewer presents rolling-window counts above the map and recent-event timeline;
administration retains its accessible user/machine tabs and list-first workflows. At narrow viewports, the map and event
list stack and the four summary metrics become a two-column grid.

## Behavior and security boundaries

All existing page IDs, user-visible button labels, authentication and API flows, accessible tab semantics, safe
`textContent` rendering, hidden-state behavior, and one-time token handling remain unchanged. Summary metrics are
computed from the current bounded client-side snapshot/live model only: event count, coordinate-mapped count, distinct
source IPs, and distinct reporting instance IDs. No external fonts, CDNs, map tiles, inline style attributes, or new
runtime dependencies are introduced.

## Verification

See the task 032 entry in [backlog status](../INTRUVIA_BACKLOG_STATUS.md) for exact browser, package, and visual evidence.