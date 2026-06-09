# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/).


## [0.32.2] - 2026-06-08

### Fixed

- Race condition in `DevToolsPdfGenerator` where `page.loadEventFired().first()` could hang indefinitely. The `events { onLoadEventFired(it) }` helper returns a cold `callbackFlow`, so the CDT listener was registered only when `.first()` subscribed; any `Page.loadEventFired` event Chrome emitted between `setDocumentContent` returning and `.first()` collecting was lost — the CDT client buffers no past events. Chrome 147 surfaces this much more often because Blink can now fire the load event synchronously inside the renderer's `setDocumentContent` handler for HTML with no subresources, so the CDP event arrives before the command response and is missed. Fixed by registering the listener eagerly via the new `Page.nextLoadEvent()` helper before issuing `setDocumentContent`.

### Added

- `Page.nextLoadEvent()` and the underlying `Wrapper.nextEvent()` helper for eager listener registration — the race-free pattern for awaiting a single CDP event triggered by a subsequent command.
- 30-second timeout on the load-event wait. `TimeoutCancellationException` is logged at ERROR with the configured duration before being rethrown so the consumer's queue can retry instead of deadlocking.


## [0.32.1] - 2026-05-18

### Added

- Debug logging at each CDP step in `DevToolsPdfGenerator`.


## [0.32.0] - 2026-03-28

### Added

- Unit tests for all pure-logic code.
- GitHub Actions CI workflow.
- KDoc for all public API.
- CHANGELOG.md.
- CLAUDE.md.

### Changed

- Migrated to fluid-gradle 3.0.0 (Kotlin 2.3.20, Gradle 9.4.1, JDK 21+).
- Updated Ktor from 3.3.1 to 3.4.1.
- Updated kotlinx-serialization from 1.9.0 to 1.10.0.
- Updated PDFBox from 3.0.6 to 3.0.7.
- Replaced `error()` with `check()` for state violation assertions in `AbstractPdfGeneratorService`.
- Renamed default branch from `master` to `main`.
