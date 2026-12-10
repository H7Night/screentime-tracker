# Android Collector Implementation Plan

> **For agentic workers:** Use executing-plans to implement this plan task-by-task. User approved implementation with “start”; execute inline in this directory on a feature branch.

**Goal:** Install a real Android collector and verify an immutable export on the connected rooted phone and PC.

**Architecture:** Room indexes immutable file batches. A serialized repository collects Usage APIs and libsu snapshots, writes checksummed manifests, recovers interrupted work and exports ZIP through SAF. Compose observes Room and WorkManager runs the same collector periodically.

**Tech Stack:** Kotlin 2.2.21, AGP 8.13.2, Gradle 8.13, compile/target SDK 36, min SDK 26, Compose, Material 3 Expressive, Room 2.8.3, WorkManager 2.10.1, libsu 6.0.0.

**Spec:** ../specs/2026-12-10-android-collector-design.md

## Global Constraints

- Android only; no NAS service and no real data or credentials in Git.
- UTC RFC3339 metadata; integer epoch milliseconds for source records; half-open query ranges.
- Immutable UUID batches; all five sources required for complete status; only complete batches advance cursor.
- Current Android user only. Never automatically delete committed raw batches.
- Four top-level screens, app-owned Line theme, English and Chinese string resources.

## Review Focus

- Invalid/future ranges: reject before starting a batch.
- Corrupt or truncated files: validation rejects export and recovery marks incomplete data failed.
- Partial capture: preserve evidence and errors without advancing cursor.
- Process interruption: reconcile manifests with Room and report abandoned temporary batches.
- Permission denial / SAF cancellation: actionable UI state, no false success.

### Task 1: Archive contract and build

**Files:** root Gradle files and wrapper; app/build.gradle.kts; app/src/main/java/io/github/h7night/screentime/data/Archive.kt; app/src/test/java/io/github/h7night/screentime/data/ArchiveTest.kt.

**Interfaces:** `CaptureRange(startMs: Long, endMs: Long)` validates ranges; `Archive.commit(directory: File, metadata: JSONObject): File` computes manifest; `Archive.verify(directory: File)` rejects corruption; `Archive.zip(directory: File, output: OutputStream)` verifies before export.

- [x] Write JUnit tests for reversed range, corruption, missing file, immutable destination and ZIP content; run and observe failure.
- [x] Implement contract with streaming SHA-256 and atomic directory rename; run `gradlew testDebugUnitTest` expecting all pass.

### Task 2: Device capture and recovery

**Files:** data/Collector.kt, data/Database.kt, data/DeviceSettings.kt; worker/CaptureWorker.kt; instrumentation CaptureTest.kt.

**Interfaces:** `Collector.capture(range: CaptureRange): Batch` serialized across workers/UI; `Collector.recover()`; `Collector.export(id: String, output: OutputStream)`; Room Flow of Batch. Preferences retain UUID/name/cursor and background choice.

- [x] Add instrumentation assertions: actual five sources, manifest checksums, two captures have distinct IDs, ZIP validation. Run after install and observe missing implementation failure where feasible.
- [x] Implement libsu root capture using controlled paths and safe quoting; record source failures; enforce space/range checks and recovery; reconcile cursor only after complete commit.
- [x] Implement 15-minute unique periodic work with explicit delayed scheduling expectations, errors and retries visible in batch history.

### Task 3: Compose UI and export

**Files:** MainActivity.kt, ui/AppViewModel.kt, ui/AppContent.kt, ui/theme/AppTheme.kt, ui/component/Panel.kt, res/values*/strings.xml, AndroidManifest.xml.

- [x] Build four typed navigation destinations: overview, capture, batches, device; settings reachable from device.
- [x] Wire Usage Access settings, Root request, date range inputs, progress, batches and SAF ZIP export; device name and explicit identity export/import confirmation.
- [x] Add WebDAV preparation screen without claiming implemented network sync; no credentials required for offline milestone.
- [x] Run `gradlew testDebugUnitTest lintDebug assembleDebug connectedDebugAndroidTest`; install and exercise UI on connected device.

### Task 4: Local acceptance and documentation

**Files:** scripts/verify_export.py, README.md, docs/local-validation.md.

- [x] Copy actual App export to ignored exports/ on PC, independently validate ZIP paths, sizes, SHA-256 and source parseability.
- [x] Document exact verification results, real-device permission requirements and remaining limitations.
- [x] Run final diff checks and fresh whole-branch review; resolve important findings, commit implementation. Do not publish private device artifacts.

## Completion notes

Full offline milestone verified on device and PC; see docs/local-validation.md. UI recreation initially failed while locked and passed after unlock. Root capture initially denied, then passed after user granted the App. WebDAV is explicitly deferred to the next connected-NAS milestone.
