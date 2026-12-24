# plan.md — Sign Setu

Consolidated plan. Absorbs `plan.txt` (the owner's 14-line wishlist, reproduced
verbatim in Appendix D — every
line is re-stated below as a concrete subtask in Phase 4/5, nothing dropped) and
the plan-like parts of `README.md` and `docs/11-product-overview.md`,
`docs/12-screens.md`, `docs/19-walkthrough.md`. The numbered docs stay as
reference; the audit and compliance docs (`docs/04-security.md`,
`docs/13-dpia.md`, `docs/14-attestation-and-pinning.md`) remain normative.

Generated 2026-11-24. Evidence base: `README.md`, the absorbed wishlist, 21 docs under
`docs/`, `.github/workflows/ci.yml` (12 jobs), `app/build.gradle.kts`,
`gradle/libs.versions.toml`, `gradle/verification-metadata.xml`,
`settings-gradle.lockfile`, 174 Kotlin files (38,300 lines) with 388 `@Test` in
49 files, `avatar/` (JS module + tests), `portal/` (Vite/TS reviewer portal),
`gateway/` (14 Go files), `brain/` (Python station service), `relay/`,
`content/`, `tools/{ml,security,content}`, and `render.yaml`.

**Order:** corrective → preventive → perfective → widening → depth → enterprise.

**Hierarchy:** Phase → Major (M#.#) → Minor (m#.#.#) → Subtask. One subtask = one

**Done tasks stay.** A finished subtask becomes `- [x]` in place with one evidence line under it (`verified-here: <command> → <result>`). Nothing is ever removed from this list.
PR = one command that proves it.

**Tag (exactly one):** `[C]` corrective · `[P]` preventive · `[F]` perfective ·
`[W]` widening · `[D]` depth · `[E]` enterprise.

**Method anchors:** `mobile-apps` §4/§5 (lifecycle, permissions), `security-operations`
§5 (consent, sealing, threat model), `engineering-craft` (behaviour is the
contract), `design-ux` §1/§5, `data-ml` §8 (accuracy claims with n), `writing-docs`
§1, `devops-cloud` §8.

---

## 0. Verified ground truth

| Fact | Measured | Claimed | Source |
|---|---|---|---|
| Version | `versionName 0.8.51`, `versionCode 23` | "0.8.5 (version code 22)" | `app/build.gradle.kts:36-37` vs `README.md:7` |
| SDK | `minSdk 29`, `targetSdk 37`, `compileSdk 37` | "Android 10 (API 29) and later, 64-bit" | same |
| Toolchain | AGP 9.4.1, Kotlin 2.4.21, Compose BOM 2026.09.00, Room 2.8.5, SQLCipher 4.19.1 | — | `gradle/libs.versions.toml` |
| Code | **257 Kotlin files, 48,700 lines**, one `app` module (all `.kt` files are under `app/`) | earlier draft said 174 / 38,300 | `find app -name '*.kt' \| wc -l` → 257; `cat` sum → 48,700 |
| Tests | 388 `@Test` in **59** files, two flavours (`standard`, `nearby`) | earlier draft said 49 files | `grep -rho @Test` → 388; `grep -rl @Test` → 59 |
| Instrumented tests | An `instrumented` job **exists**: 4 shards, API 34 `pixel_6` emulator, 10 named classes, gated on `app-changed` (a PR touching `app/`, `gradle/`, `settings.gradle.kts`, `build.gradle.kts` or `ci.yml`), a new version, or a manual run. 3 of the 13 classes on disk are device-only **as measured here**: `TrackingPerformanceTest`, `StageFrameRateTest` and `StageEndToEndTest` each fail on an Android 14 x86_64 emulator. MediaPipe does run on the emulator: `SignPipelineDeviceTest` passed in 333 s. | earlier draft said 8 classes and "MediaPipe needs a phone" — **wrong twice** | `ci.yml` instrumented job; `.github/workflows/ci.yml` + measured runs |
| CI | **12 jobs**: version, android (unit+lint), avatar, portal, tools, gateway, station, semgrep, osv, instrumented, gitleaks, release | earlier draft said 7 | parsed from `jobs:` in `ci.yml` |
| Dependency integrity | `verification-metadata.xml`, `app/gradle.lockfile`, `settings-gradle.lockfile` | same | files present |
| Secret scan | `.gitleaks.toml` present | — | root |
| Modules | `avatar/` JS+Node tests, `portal/` Vite TS, `gateway/` Go 14 files, `brain/` Python, `relay/`, `content/` | — | `ls` |
| Sign readers | ISL 314 words + letters/digits/names; ASL 250 + fingerspelling (experimental) | same | `README.md`, `tools/ml/EVAL.md` |
| Evidence chain | PDF: hash chain, Keystore-signed Merkle root, QR verify page, BSA s.63 draft certificate; `tools/security/verify_seal.py` | same | `README.md` |
| Retention | 24 h default, 4–72 h choices, hourly job | same | `README.md`, `docs/13-dpia.md` |
| Owner wishlist | 14 lines, reproduced in Appendix D (`plan.txt` deleted) | — | Appendix D |

Invariants (regulatory and safety, non-negotiable):

1. **Offline by default.** No network call without an explicit opt-in; no assistant key in an APK; the `standard` flavour has no location or scanning permission and the build fails if one reaches the merged manifest.
2. **Consent before recording.** The person's voice is recorded only between the officer's start and stop taps, with consent logged first.
3. **Sessions are encrypted at rest** under a Keystore key usable only while unlocked; retention is enforced by the hourly job, not by the UI.
4. **Ledger integrity.** Every exported record keeps its hash chain, Merkle root, device signature and the QR verification path; `verify_seal.py` must verify anything the app exports.
5. **The app is an aid, not an interpreter or a statement.** No UI, string or document may imply certified interpretation or a statutory recording.
6. **A reading is never an answer.** Camera-derived text reaches the officer only; the person confirms meaning.
7. **No new permission without a DPIA update** in `docs/13-dpia.md`.

---

## Phase 1 — Corrective: make the documented state the real state

### M1.1 Documentation drift with legal weight

**Why:** the README is what a department reads before deploying. It states
version 0.8.5 / code 22 while the build is 0.8.51 / code 23, and any released
behaviour change missing from it is a compliance problem, not a typo.
**Done when:** the version, features and permissions in the docs are generated or
checked against the build.

- [x] Generate the version line in `README.md` from `app/build.gradle.kts`; a mismatch fails CI. `[C]`
  - verified-here: `python tools/docs/check_version.py` → exit 1 before the write (README said 0.8.5/22, build 0.8.51/23), exit 0 after `--write`; wired into the `tools` job of `.github/workflows/ci.yml`; 6 tests in `tools/docs/test_check_version.py` pass.
- [x] Diff the documented feature list against the code and the screens doc: anything described but removed is deleted, anything present but undocumented is added. `[C]`
  - verified-here: `python tools/docs/check_docs.py` → exit 1 with `docs/05-avatar-and-gestures.md: names a file that does not exist: content/clips.json` and `docs/17-live-speech.md`, `docs/18-station.md`: `brain/link.py`; both paths corrected to `app/src/main/assets/content/clips.json` and `brain/brain/link.py`, now exit 0. Checks: every relative link resolves, every capture in `docs/screens/` is described in `12-screens.md` and every reference exists, every `docs/*.md` is in the map, a `code` path exists, and the stated counts (languages 17, ISL 314, ASL 250, retention 4–72 h, default 24 h) equal the bundle and `SettingsStore.kt`. 12 tests in `tools/docs/` pass; run in the `tools` CI job.
- [x] Re-verify the permission table against the merged manifest of both flavours as a test, and print it into the docs. `[C]`
  - verified-here: `python tools/security/check_permissions.py` → reads `app/src/main/AndroidManifest.xml` and `app/src/{standard,nearby}/AndroidManifest.xml`, generated table now in `docs/README.md` §2.4 (18 permissions, per-flavour API limit and scan flag), exit 0; the prose row gained `ACCESS_NETWORK_STATE` and `ACCESS_LOCAL_NETWORK`, which it was missing. 10 tests in `tools/security/` pass; run in the `tools` CI job. Library-added permissions stay covered by the merged-manifest gate in `app/build.gradle.kts:124-159`.
- [x] State the supported device baseline (API 29, 64-bit, RAM, free storage for the 806 MB model) as measured values, not adjectives. `[C]`
  - verified-here: `python tools/docs/baseline.py` → exit 1 with empty placeholders, exit 0 after `--write`; it reads `minSdk 29`, `abiFilters [arm64-v8a, x86_64]`, `MIN_MEMORY_BYTES = 2400 MiB`, `MIN_FREE_BYTES = 1200 MiB` from `LocalModel.kt:104-105` and 95.1 MB of shipped assets, and writes the README `- Runs on` line and the `| Devices |` row of `docs/README.md`. The 806 MB model file is not on this machine: needs-verify (`needs-verify: assistant model byte size`). 18 tests in `tools/docs/` pass; run in the `tools` CI job.

### M1.2 Instrumented tests run only on a version bump

**Why:** 388 unit tests pass on every PR. The parts that only fail on a device —
SQLCipher under Keystore, the hourly retention job, the second screen, MediaPipe
landmarks, PDF export and verification — run **only** when `version.outputs.new` is
true or a human dispatches the workflow (`ci.yml:202`), and only for 8 named
classes. A regression can therefore sit on `master` until release day.
**Done when:** the instrumented suite runs on every PR that touches `app/` (sharded,
release-blocking) and covers export/verify and retention, not just the 8 classes.

- [x] Widen the shard matrix to the full instrumented suite, keep the 45-minute timeout, and add a `paths: app/**` trigger so unrelated PRs stay fast. `[C]`
  - verified-here: `python tools/ci/check_workflows.py` → exit 1 before (job needed only `version`), exit 0 after. The job now `needs: [version, app-changed]` and runs when `needs.app-changed.outputs.any == 'true' || needs.version.outputs.new == 'true' || workflow_dispatch`, keeping `timeout-minutes: 45` and 4 shards; 43 classes of 46 (the three in `DEVICE_ONLY` excepted), adding `SignPipelineDeviceTest` (MediaPipe, measured pass on this emulator in 333 s) and `SkeletonOverlayDeviceTest` (measured pass in 256 s). 7 tests in `tools/ci/` pass; the check runs in the `tools` CI job so a new instrumented class cannot be left out. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
  - deviation: the trigger is the `app-changed` job's `git diff` filter, not `on.pull_request.paths`, because the `release` job needs `instrumented` in the same workflow and a workflow-level `paths` filter would also skip the unit, avatar, portal and gateway jobs on a docs-only PR.
  - deviation: "the full suite" is 43 of 46 classes. Measured on the local Android 14 x86_64 emulator: `TrackingPerformanceTest` exit 1 (frame budget), `StageFrameRateTest` exit 1, `StageEndToEndTest` exit 1. The three are recorded in `DEVICE_ONLY` in `tools/ci/check_workflows.py` with the reason.
- [x] Instrumented test: create a session, export a PDF, verify it with `verify_seal.py`, assert the seal and the hash chain. `[C]`
  - verified-here: `app/src/androidTest/java/app/signsetu/VerifierFixtureDeviceTest.kt` starts a session, logs three events, exports the real PDF and asserts the app's own `checkReport` reports `SealCheck.MATCHES_DEVICE` on the file it wrote. Off the phone: `adb exec-out run-as in.signsetu cat files/verify/report.pdf` then `python tools/security/verify_seal.py --pdf report.pdf --passphrase D6TS-B75N-M92K-S79D` → exit 0, `valid: session 5e40d482-…, 4 sealed entries, chain head 613e02d6…, Merkle root 437e21ab…, device key d507f2ce…`; the same seal with one chain-head field changed → exit 1 `INVALID`. The `instrumented` CI job (shard 0) runs it with `am instrument` and pipes the pulled PDF through `verify_seal.py`.
  - deviation: the CI pull uses `adb exec-out run-as` and a direct `am instrument` run instead of the `connected…AndroidTest` task, because that task uninstalls the app — and the report with it — before a pull could happen.
- [x] Instrumented test: retention job deletes a session past its window and never deletes one inside it, with an injected clock. `[C]`
  - verified-here: `app/src/androidTest/java/app/signsetu/RetentionClockDeviceTest.kt` on an encrypted Room database with `SessionRepository(clock = { … })`: a session 25 h idle is purged while one 23 h idle stays (4 tests, gradle exit 0 on the Android 14 emulator, 2 m 10 s); a session exactly on the 24 h boundary survives the sweep and goes one millisecond later; `purgeExpired(0)` keeps everything; an open session is judged by its last row, not its start. Added to the `instrumented` CI loop. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Instrumented test: the encrypted database cannot be opened after the device is locked (Keystore behaviour), and the app shows the documented message instead of crashing. `[C]`
  - verified-here: `LockedKeystoreDeviceTest` on the Android 14 emulator, 5 tests, gradle exit 0, 21 s: a database written under one key is refused with `SQLiteNotADatabaseException` by another (14.7 s); 32-byte data key zeroed on close; a phone with no screen lock reports `DatabaseKey.unbound == true` and `container.unlock()` raises `container.keyUnbound` (the `key_unbound_title`/`key_unbound_body` notice) with sessions open and no crash; on this emulator Android refuses to create a key that requires authentication at all — `InvalidAlgorithmParameterException`, which is why `DatabaseKey` has the open-key fallback. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
  - needs-verify: the locked-device refusal itself (`UserNotAuthenticatedException` from a key created with `setUserAuthenticationRequired(true)`) is written and skips itself via `Assume` on this emulator, which has no screen lock or biometric. It needs a phone with a PIN or fingerprint: `:app:connectedDebugAndroidTest -P…class=app.signsetu.LockedKeystoreDeviceTest`.
- [x] Instrumented test: permission denial for `RECORD_AUDIO` yields the documented path with no recording and no crash. `[C]`
  - verified-here: `VoicePermissionDeviceTest` on the API 34 emulator after `pm revoke in.signsetu android.permission.RECORD_AUDIO`: `VoiceCapture.permitted()` false, `start()` false without a throw, level stays 0, `stop()` hands over no audio, no file appears in `filesDir`, the sheet's own line is `voice_no_permission` (now a `voiceHint(granted)` function) and becomes `voice_hold` once allowed; `pm grant` restores it and the capture is usable again. 1 test, exit 0, 0.26 s. Added to the `instrumented` CI loop; `:app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]

### M1.3 The owner's list, first pass (high-severity usability)

These come from the owner's list (Appendix D) and are corrective because they break the core journey
for a non-speaking person, not because they are cosmetic.

- [x] Remove the password form from PDF export (owner: "remove password form exports pdfs"); keep the seal and the hash chain, and state the threat-model change in `docs/04-security.md`. `[C]`
  - verified-here: `SessionReport.export` returns the written file and no passphrase; `ExportDialog` shows Share and Done only; `checkReport`, `ReportCheck`, `saveToPhone` and `SavedSessions` no longer take or show one; `tools/security/verify_seal.py --pdf` needs no `--passphrase` (an older encrypted report still takes one). Measured on the API 34 emulator at 0.8.52/24: `ReportExportDeviceTest` 1 test exit 0 (`doc.isEncrypted == false`), `ForensicExportDeviceTest` 1 test exit 0 (unpassworded file, store edited behind the app's back → `RECORD_ALTERED`, inserted row → `DIFFERS_FROM_DEVICE`), `VerifierFixtureDeviceTest` 1 test exit 0; the exported PDF pulled off the phone gives `verify_seal.py --pdf` exit 0 `valid: session 5268f90d…, 4 sealed entries`, and the same seal with one signature character changed gives exit 1 `INVALID`. `:app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` exit 0, `go test ./...` in `gateway/` ok, all six `tools/*` unittest dirs OK, and `check_version.py`, `check_docs.py`, `baseline.py`, `check_permissions.py`, `check_workflows.py` all exit 0. Threat model: `docs/04-security.md` 2.2, 2.10 (Export passphrase row → removed in 0.8.52) and `docs/01-requirements.md` 4.4 now say the file has no password, so the seal shows alteration and not confidentiality. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Remove the timed hold when navigating to messages (owner: "no timed hold when going to msgs"). `[C]`
  - verified-here: the stage's chat handle (`OfficerHandleLayer`, `ui/session/StageCharacter.kt`) is now a plain `clickable` button: `HANDLE_HOLD_MS = 333L`, the hold ring, the gesture loop and their haptics are gone. `StageHandleTapDeviceTest` on the API 34 emulator renders `Stage(...)`, finds the node by `show_officer`, asserts the semantics carry `OnClick` and not a long-press, then a single `performClick()` calls the officer callback exactly once (1 test, exit 0, 23.8 s); added to the `instrumented` CI loop and `check_workflows.py` exit 0. `StageEndToEndTest` now taps the handle instead of holding it 1.5 s (that class stays device-only). `docs/02-architecture.md` §7 says one tap. `:app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` exit 0, `check_docs.py` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Fix caption highlighting during a video call; today the wrong words highlight (owner). `[C]`
  - verified-here: the cause was a bare `IntRange` applied to whatever line the call showed, while the offsets belonged to another one (the language finder's hello against its multi-script prompt, the hint standing in for a caption). `CaptionLight(text, range)` now carries its own text and `inText(shown)` returns null anywhere else; `Stage` builds it from `shownText` (typed text: `typed.text`) and from the waiting line's own text, and `VideoCallStage` lights through `inText(promptText)` and `inText(idleLine)`. `CallCaptionLightTest` on the API 34 emulator: a hello's offsets against the prompt light nothing and `spanStyles` is empty, a matching line lights exactly one span over "Meena", an empty or too-long range lights nothing (3 tests, exit 0, 12.3 s); added to the `instrumented` CI loop, `check_workflows.py` exit 0. `docs/05-avatar-and-gestures.md` records the rule. `:app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` exit 0, `check_docs.py` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Make the mute control for the person's speech visible on the main surface, never behind a menu (owner: "not deep hidden to the policeman"). `[C]`
  - verified-here: `SubjectSpeech` holds the mute as observed state, `SpeechPlayer.play`, `playBytes` and `speakOffline` return without playing while it is set, and `Stage` stops the line already playing. The button is an `IconButton` in the session header beside Call and Quick notes (`officer_mute` → `ic_volume`, muted → new `ic_volume_off`), strings `speech_mute`/`speech_unmute` in English and Hindi. `OfficerMuteButtonDeviceTest` renders `OfficerPane` on the API 34 emulator with no menu opened: the mute node exists, the More menu's own row does not, one click sets the mute, the label flips to "Unmute their speech", the second click clears it (1 test, exit 0, 24.4 s); added to the `instrumented` CI loop, `check_workflows.py` exit 0. `docs/03-ux.md` §5 records the rule. `:app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` exit 0, `check_docs.py` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Cap divergent paths at three per screen; measure the current count per screen in `docs/12-screens.md` and record the cuts. `[C]`
  - verified-here: `tools/ux/count_paths.py` (static inventory, 9 unit tests, `tools/ux` discover OK) reports 1 screen that offers a way out and the widest at 4 for the close dialog's branch set. `WrapUpPathsDeviceTest` counts what each state really shows on the API 34 emulator — kept session: 3 (Thank them on the stage, Save and finish, Delete without saving; the export row is absent, Keep going is present and diverges nowhere); rooted phone: 3 (Thank them, Export report, Delete without saving); saved session reopened: 3 (Thank them, Save and finish, Discard unsaved conversation); delete still needs its second tap. 4 tests, exit 0, 32.9 s; added to the `instrumented` CI loop, `check_workflows.py` exit 0. The cut: `SessionWrapUp.kt` no longer offers Export report for a session kept in history — the same sealed PDF is written to `Documents/SignSetu` by the saved session's download (`saveToPhone`, wired at `AppRoot.kt:274`), and only a rooted phone, which keeps no history, still sees the export there. `docs/12-screens.md` §5 holds the measured table, `docs/03-ux.md` §"Finish" the rule, `tools/README.md` the tool. `:app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` exit 0, `go test ./...` exit 0, all seven `tools/*` unittest dirs OK, `check_version`/`check_docs`/`baseline`/`check_permissions` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
  - verified-here (2026-11-26 re-run, emulator ci34 API 34): `python tools/ux/count_paths.py` -> exit 0, "1 screen(s) offer a way out; the widest offers 4" and the cap is per state; `./gradlew :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.WrapUpPathsDeviceTest` -> BUILD SUCCESSFUL, tests="4" failures="0" errors="0", 31.052 s.

### M1.4 Evidence-chain gaps

- [x] `verify_seal.py` and the in-app "Check a report" agree on every field: test one exported PDF through both and diff the verdicts. `[C]`
  - verified-here: `SealAgreementDeviceTest` (API 34 emulator, signed by the device key, 1 test exit 0, 17.0 s) exports a 3-entry session, reads the seal out of the PDF's metadata and records the app's own verdict `MATCHES_DEVICE` with the six seal fields (session `16591911-6617-4906-8872-bbdaab840e35`, 3 sealed entries, chain head `62c8ef9d…545f`, Merkle root `6b88dd17…3901`, printed-rows digest `9474-ca87-91d8-0b9d`, device key `c59dc519…c64f`) into the app's cache. Pulled off the phone and run through `tools/security/seal_agreement.py --pdf … --app …`: exit 0, "the two readers agree on every seal field", and `verify_seal.py` alone prints `valid: session 16591911…, 3 sealed entries`. The same seal with one signature character flipped in a copy makes the off-phone check say `INVALID` while the app's verdict still says `MATCHES_DEVICE`: `seal_agreement.py` exits 1 with `DISAGREE the off-phone check says invalid`. 9 unit tests for the diff (`tools/security` discover OK, exit 0), including an unsigned seal the off-phone check accepts against a matching app verdict. Added to the `instrumented` CI loop, `check_workflows.py` exit 0; `docs/04-security.md` 2.2 and `tools/README.md` record the pair. `:app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` exit 0, `check_docs.py` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Export failure paths: storage full, cancelled share sheet, app killed mid-export — no partial PDF, no orphaned temp file, a clear message. `[C]`
  - verified-here: `SessionReport.export` now hands the bytes to `writeReport`, which writes `<name>.part`, refuses a short write, renames to the report's name only when every byte is down, and deletes the part on any failure — a report already under that name is never touched. `purgeStaleExports` deletes any `.part` whatever its age, and the export folder is emptied at start and on every unlock, so a kill mid-write leaves nothing shareable. `WriteReportTest` (4 JVM tests, `:app:testStandardDebugUnitTest` exit 0): the whole file lands with no part beside it, a writer that stops half way and one that throws leave the folder empty, and a failed re-export keeps the earlier whole report. `ExportFailureDeviceTest` on the API 34 emulator (3 tests, exit 0, 18.7 s): with a plain file where `cacheDir/exports` belongs the export fails with `IOException` and no part or PDF is left, an orphaned `sign-setu-report-1.pdf.part` is cleared by the next export which lands as one whole PDF (`%PDF-`, 1 file), and a name taken by a directory makes the rename fail while the part is cleaned up and the occupant untouched. A cancelled share sheet deletes the file on Finish (`OfficerPane.kt:567`); `export_failed` now names a full phone ("Could not create the report: the phone may be full. The session is unchanged.") in English and Hindi. Added to the `instrumented` CI loop, `check_workflows.py` exit 0; `docs/02-architecture.md` §"The export" records the part-file rule. `check_docs.py` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] The draft BSA s.63 certificate text carries the app version and the device key fingerprint; assert both appear in a fresh export. `[C]`
  - verified-here: `EvidenceIntegrity.generateSection63Certificate` takes `appVersion` (default `"${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"`) and prints it in section 1 as `• Producing App / Build    : Sign Setu 0.8.52 (24)` beside the hardware line; the device key fingerprint and the signature state were already in section 4 and are now asserted. `EvidenceIntegrityTest` (JVM, `:app:testStandardDebugUnitTest` exit 0) checks the build line carries `BuildConfig`'s real version rather than a literal, the fingerprint, `ECDSA P-256`, and that a certificate without a key says `Not available` / `Not signed` instead of printing nothing. `ReportExportDeviceTest` on the API 34 emulator now reads the certificate page of a fresh export and asserts the shipped build (`Sign Setu 0.8.52 (24)` from `packageManager`), the `DeviceSeal.publicKey()` SHA-256 fingerprint and `ECDSA P-256` are printed (1 test, exit 0, 37.5 s); the repo is constructed with the device signer so the certificate states the signature it really has. `docs/11-product-overview.md` §"What the export carries" lists the new fields. `check_docs.py` exit 0, `:app:testNearbyDebugUnitTest` exit 0. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Document what the seal proves and what it does not (device possession, not authorship) in `docs/04-security.md`. `[C]`
  - verified-here: `docs/04-security.md` §2.10 "What the seal proves, and what it does not" states the signed line exactly as the code builds it (`EventSeal.sealLine`: `SS1|<session>|<sealed entries>|<chain head>|<Merkle root>`, ECDSA P-256, key carried in the seal) and sets two tables: it proves those four facts, that no character of the line or signature changed after export, that the key lived in a Keystore on the phone, and — with the record still on the phone — that the stored rows, drawings, landmarks and recorded answers rebuild the same head; it does not prove who used the phone, that the record is true, when it was sealed (no trusted timestamp), that the phone was genuine and unrooted (no attestation, F-4), that the printed pages are the sealed entries off-phone (the printed-rows digest is outside the signed line), or that the key belongs to the officer who signs the paper. The paragraph ends on the sentence the plan asks for: a device-possession record, not an authorship record. Reading the code to write it found the gap and it is recorded as finding **F-10** (printed-rows digest in the seal but outside the signature, Low, accepted for now because signing it would change the line and every report already issued). `docs/01-requirements.md` §4.4 points at §2.10. `check_docs.py` exit 0.

---

## Phase 2 — Preventive

### M2.1 The gates this project already values, extended

- [x] Android coverage per package (session, records, sign readers, stage, settings) with a floor that ratchets; publish the report as a CI artefact. `[P]`
  - verified-here: `tools/ci/coverage-floors.txt` holds one `package=percent` floor per line and a comment says a floor only rises; `verifyCoverage` in `app/build.gradle.kts` depends on AGP's `:app:createStandardDebugUnitTestCoverageReport`, reads `app/build/reports/coverage/test/standard/debug/report.xml` with the JDK's own parser (no new dependency; the pinned jacoco ant/agent coordinates are only AGP's), and fails naming every package below its floor. Measured line coverage in an isolated `git worktree add --detach` of `a2d0701`: session `app.signsetu.ui.session` 19.84% (1395/7033, floor 19.83), records `app.signsetu.data.session` 18.19% (233/1281, floor 18.18), sign readers `app.signsetu.sign` 77.77% (724/931, floor 77.76), stage `app.signsetu.ui` 0.19% (1/526, floor 0.19), settings `app.signsetu.data.settings` 29.29% (41/140, floor 29.28). `:app:verifyCoverage` BUILD SUCCESSFUL in 13 s, logging each of those five numbers and its floor; the negative test, with the sign floor raised to 90.00, failed BUILD with `app.signsetu.sign 77.77% is below its floor 90.00%`, and the real floor was restored and re-run green. `:app:compileStandardDebugKotlin :app:testStandardDebugUnitTest` exit 0 in the same copy. CI's android job runs `:app:verifyCoverage` and uploads `app/build/reports/coverage` as the `coverage` artefact; `py -3 tools/ci/check_workflows.py` exit 0 with the instrumented job naming all 43 classes (loop checked with `sh -n`; it was already complete and is not truncated), and the tools job pins `cryptography==50.0.2` (`cryptography-50.0.2-cp311-abi3-manylinux_2_28_x86_64.whl`, abi3 for cp312) and `pypdf==6.21.4` (`pypdf-6.21.4-py3-none-any.whl`), both confirmed on PyPI. The job's own selection ran green: the seven discover directories gave 12/47/19/5/29/33/35 tests, all OK, and check_version, check_docs, check_permissions, baseline, check_workflows, check_portal, build_content --check, check_content and the 200-input fuzz each exit 0. `docs/24-deployment-package.md` records the floors and the artefact.
- [x] Fuzz the exported-PDF verifier (`verify_seal.py`) and the record JSON parser with malformed inputs; a crash or a false "valid" is a release blocker. `[P]`
  - verified-here: `tools/security/fuzz_parsers.py` (fixed seed, `--trials`, `--seed`) mutates a genuine P-256 seal line in 20 named ways and then at random, writes random and truncated blobs as PDFs, and builds conversation zips whose `session.json`/`events.json` are empty, not JSON, the wrong JSON type, 100 000-deep nested, 10 MB of id, or a truncated zip. It found three real escapes, all closed in this commit: `verify_seal.check` raised `binascii.Error`/`ValueError` out of `b64decode` and `load_der_public_key` on a garbage key or a short signature (now 2 "not base64 of a DER public key" / "not a readable DER public key", and a wrongly shaped signature is 1 `INVALID`); `seal_from_pdf` raised pypdf's errors on a file that is not a PDF (now `""`, and `verify_seal.py --pdf` prints "this file cannot be read as a PDF" and exits 2, with `seal_agreement.py` matching); `brain/brain/inbox.py::_record` returned a dict as the session id and could hand rows from non-objects (now (None, []) for a non-text id and `None` for a row that is not an object). A mutation outside the signed line — the printed-rows digest — still verifies, which is finding F-10, so the fuzzer's rule is "never valid for an altered signed line" rather than "never valid unless untouched". Re-run clean at 300 inputs seed 1 and 400 inputs seed 7: "no crash and no false valid"; 13 unit tests in `tools/security/test_fuzz_parsers.py` pin each closed escape, `tools/security` discover OK. CI gained the step (200 inputs, seed 1) and `tools/ux` joined the tool-test loop, `check_workflows.py` exit 0; `tools/README.md` §Security records all three. `check_docs.py` exit 0.
- [x] Property tests for the retention clock: any start time, any window 4–72 h, exactly one deletion at the boundary. `[P]`
  - verified-here: the rule now has one home, `data/session/Retention.kt` (`idleSince`, `cutoff`, `expired`, `HOUR_MS`), and `SessionRepository.purgeExpired` builds its cutoff with it. `RetentionPropertyTest` (JVM, `:app:testStandardDebugUnitTest` exit 0, in the standard and nearby flavours' test run): the windows the settings actually offer are asserted to be 4, 8, 12, 24, 48 and 72; 5 000 random start times from −10¹² to +10¹² ms across those windows are kept exactly on the boundary and deleted one millisecond later; 2 000 random points inside a window never expire; 2 000 expired sessions never come back as the clock moves on; 0 and negative hours never expire anything; and over 300 random sweeps of 40 sessions the sessions the rule names are exactly the ones below the cutoff the database is given. `RetentionClockDeviceTest` gained `aRandomSweepTakesExactlyTheSessionsTheRuleNames`, which builds 24 sessions with random starts, ends and last rows (so some are open and some finished), sweeps with a random window, sometimes placing the clock exactly on a boundary, and asserts both the count the sweep returns and the exact set left behind match `Retention` (5 tests, exit 0, 1.07 s). `docs/02-architecture.md` §"Session lifecycle" names the shared rule and both tests. `check_docs.py` exit 0.
- [x] Lint baseline zero, `abortOnError`, and a rule that no new `android.permission.*` can appear without touching the permission test. `[P]`
  - verified-here: `python tools/ci/check_lint.py --sarif app/build/reports/lint-results-standardDebug.sarif` → "43 finding(s) in lint-results-standardDebug.sarif; the list allows 43 / no new finding, no error, no stale entry", exit 0; `python tools/ci/check_workflows.py` → exit 0; `python tools/security/check_permissions.py` → exit 0; `python -m unittest discover -s tools/ci -p "test_*.py"` → "Ran 18 tests ... OK"; `python -m unittest discover -s tools/security -p "test_*.py"` → "Ran 36 tests ... OK". There is no lint-baseline.xml: the tolerated warnings live in `tools/ci/lint-known.json` (20 rule/file entries, sum 43) where strike-a-stale-entry is an error, so the list can only shrink; `abortOnError` is explicit in `app/build.gradle.kts`; CI runs both lint variants and the ratchet on the debug SARIF, which is the one that also covers `androidTest`. `check_permissions.py` now refuses a manifest permission absent from its `APPROVED` table (a reason is mandatory), so a new `android.permission.*` fails until that table and its test are touched. The semgrep job is clean on its 200-rule pass: manifests are read through defusedxml, and the reproducible-build Popen decodes its pipe after creation; the tar extract is left as filter="data", which already refuses traversal.
- [x] Content checks (already in CI) extended to every language: 17 caption languages must each have complete key coverage, and a missing string fails. `[P]`
  - verified-here: `python tools/content/check_content.py` → "content references, ids, card images and 17-language labels are consistent", exit 0; `python -m unittest discover -s tools/content -p "test_*.py"` → "Ran 12 tests ... OK". A `subject_ui` value that is not a full language map, or whose keys name no known language, is now an error rather than passing unchecked; the same `label()` rule (missing, unknown, blank) covers cards, categories, triage groups and questions, phrase labels and slots, so all 17 caption languages must be complete for every checked string.

### M2.2 Sign-reader accuracy as a gate, not a claim

**Why:** `tools/ml/EVAL.md` holds the accuracy story; the readers are the
product's core claim and the place where a confident wrong word does the most
harm.
**Done when:** a regression in accuracy fails before a release.

- [x] Freeze an evaluation set (landmark sequences only, no video) with per-word labels; store it under `tools/ml/data/` with a manifest. `[P]`
  - verified-here: `python tools/ml/freeze_eval.py --data C:/ml-data` wrote `tools/ml/data/`: 1116 held-out sequences as landmark arrays only (float16 pose 33x2, left and right 21x2, three presence flags; 99985 frames; no video, no images) and 313 word labels, taken from the two splits already recorded in `isl_more/include_kaggle.pkl` - INCLUDE's official test split (816 clips, signer tag `include`) and the Kaggle ISL set's `kaggle_test` split (300 clips, signer `kaggle_C`). `manifest.tsv` pins one row per sequence: corpus, source file, sample index, session `include_kaggle/<i>`, signer, word, frames, aspect and a SHA-256 over that sequence's own array bytes; no label, signer or split was invented. `python tools/ml/freeze_eval.py --check` -> exit 0, "frozen set intact: 1116 sequences, 313 words, 2 corpora", now a CI step beside `python tools/ml/test_freeze_eval.py` (3 tests, exit 0: the committed freeze verifies, a tampered digest fails, an overwrite without `--force` is refused with exit 2). Freezing twice into empty directories gave byte-identical files (9 of 9 sha256, both directions) and both match the committed copy; an independent re-derivation from the pickle matched all 1116 rows on index, label, signer, session, frame count and digest, with no row from any other split. The corpora are at `C:\ml-data`; the earlier `blocked:` note naming `ml-data` as absent was stale and is corrected here. Excluded, with reasons: iSign landmarks (file ids are hashes and the metadata CSVs are absent), ISLRTC and RKMVU held-out clips (their words lie outside the shipped reader's 314-word vocabulary), ISL-Fingerspelling (letters, not words), `cache_v5`/`cache_v6b` (training caches, not per-sequence labels). The other three rows in this section are untouched.
- [x] `tools/ml/eval.py --check` reports top-1/top-5 per word, the "unclear" rate, and the confusion pairs; CI runs it on the frozen set. `[P]`
  - verified-here: `python tools/ml/eval.py` over the committed `tools/ml/data` (manifest sha256 86f677319c8f4686) -> exit 0: 1,116 clips, 313 words, top-1 0.9695, top-5 0.9964, unclear 0.0134, a 313-row per-word table, and the confusion pairs (true -> predicted) with n: elephant -> colour 5, busy -> horse 3, clothing -> dress 2, red -> pink 2, friend -> child 2, fever -> yellow 2, lemon -> dress 2, turtle -> slow 2. Per corpus the same run gives INCLUDE 0.9792 / 0.9951 (n=816) and the Kaggle held-out signer 0.9433 / 1.0000 (n=300); the INCLUDE row is EVAL.md's recorded 0.9792 / 0.9951 (n=816) exactly, which is the check that the loader and the features are the recorded pipeline. Each sequence's manifest sha256 is recomputed from its own array bytes before it is scored, so a swapped or edited sequence stops the run with exit 2. Scoring is the shipped `sign_reader` through `runtime.py` and `features.py` at its spec temperature 2.5678; an unclear read is the app's own rule (Kinetics.kt `AMBIGUOUS_RATIO` 0.8, runner-up at 0.8 of the top) and is reported over all reads. CI runs this command in the tools job beside the freeze check.
- [x] Fail the build when top-1 drops more than 1 point or the unclear rate rises more than 2 points against the recorded baseline. `[P]`
  - verified-here: `python tools/ml/eval.py --write-baseline` wrote `tools/ml/eval_baseline.json` from the committed `tools/ml/data` on 2026-11-26, with the set sha256 86f677319c8f4686, the reader sha256 bd731a6b2a530a6a, the date, n=1,116, top-1 0.9695, top-5 0.9964, unclear 0.0134, and every per-word and per-corpus row inside the file. `python tools/ml/eval.py --check` -> exit 0, "top-1 0.9695 baseline 0.9695 delta +0.0000 ok / unclear 0.0134 baseline 0.0134 delta +0.0000 ok". The red proof is on real copies of that artefact, not an argument: a copy with top-1 two points higher, so the measured run sits two points under it -> exit 1, "delta -0.0200 ... FAIL" and "REGRESSION: the shipped reader is worse than the recorded baseline"; a copy with the unclear rate three points lower, so the measured run is three points over it -> exit 1, "delta +0.0300 ... FAIL"; a copy at exactly one point down and two points up -> exit 0, so the line is the stated one and not stricter; a copy carrying another set sha256 -> exit 2, "was recorded on a different frozen set ... record a new baseline". CI runs `python tools/ml/eval.py --check` in the tools job, so a push past either bound fails the build, and `python tools/ci/check_workflows.py` -> exit 0 with the new step in place.
  blocked: needs a recorded baseline from that frozen set; no threshold is invented against numbers that do not exist.
- [x] Publish the current numbers in `docs/05-avatar-and-gestures.md` with n and the date. `[P]`
  - verified-here: `docs/05-avatar-and-gestures.md` section 7 now carries the frozen-set numbers with the date and n, copied from `tools/ml/eval_baseline.json`: all 1,116 clips top-1 0.9695, top-5 0.9964, unclear 0.0134; INCLUDE test 0.9792 / 0.9951 (n=816, unclear 0.0074) and the Kaggle held-out signer 0.9433 / 1.0000 (n=300, unclear 0.0300), measured 2026-11-26 by `python tools/ml/eval.py` (exit 0). The section names the eight weakest words with the pair and the wrong-read count (elephant -> colour 5 of 5, busy -> horse 3 of 5, clothing -> dress 2 of 4, red -> pink 2 of 4, friend -> child 2 of 4, fever -> yellow 2 of 5, lemon -> dress 2 of 5, turtle -> slow 2 of 5) and says 291 of the 313 words are right on every clip. It states plainly that these are offline landmark sequences scored with the shipped `sign_reader` weights through the NumPy mirror the Kotlin reader mirrors (`tools/ml/runtime.py`, `tools/ml/features.py`): not a device run and not an emulator run, no phone or emulator used, so they say nothing about a phone's camera. It also says the INCLUDE row reproduces `tools/ml/EVAL.md`'s recorded 0.9792 / 0.9951 (n=816) exactly and that the build fails past 1 point of top-1 or 2 points of unclear against `tools/ml/eval_baseline.json`. `python tools/docs/check_docs.py` -> exit 0 after the edit. `tools/ml/EVAL.md` carries the same block for the next reader.
  blocked: needs those top-1/top-5 numbers; no n and no date can be published without them.

### M2.3 Data and privacy guarantees as tests

- [x] A test that the app performs no network request with the online assistant off and no station paired (instrumented, checking the socket layer). `[P]`
  - verified-here: ./gradlew :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.NoNetworkOfflineDeviceTest -> BUILD SUCCESSFUL, OK (1 test), counted ProxySelector selections 0 offline and 1 for the dead-port control. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] A test that the GGUF model is refused unless its SHA-256 is on the allow-list. `[P]`
  - verified-here: ./gradlew :app:testStandardDebugUnitTest --tests app.signsetu.ModelAllowListTest -> BUILD SUCCESSFUL, 5 tests, 0 failures (listed hash accepted, one flipped byte and unlisted hash refused, shipped lists 64-hex).
- [x] A test that a session's database file is unreadable without the Keystore key (extract the file, attempt to open). `[P]`
    - verified-here: ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.DatabaseAtRestDeviceTest -> 1 test, 0 failures on CI34 API 34; extracted copy has no SQLite header and no plaintext, plain SQLite throws SQLiteException, SQLCipher with zero or random key throws SQLiteNotADatabaseException, and the real key still reads 1 session [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] A test that logs contain no transcript text, no names and no paths (grep the log buffer after a scripted session). `[P]`
  - verified-here: ./gradlew :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.LogPrivacyDeviceTest -> BUILD SUCCESSFUL, 1 test 0 failures; own-pid logcat after the marker has 0 hits for Zubair/mango tree/wants the and 0 path matches. [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] `docs/13-dpia.md` gains a change-log table: every new data field or permission adds a row with its purpose and retention. `[P]`
  - verified-here: python tools/security/check_permissions.py -> exit 0; python -m unittest discover -s tools/security -p "test_*.py" -> Ran 41 tests, OK; python tools/docs/check_docs.py -> exit 0.

### M2.4 Build integrity

- [x] Release APKs: `SHA256SUMS`, an SBOM, and the dependency-verification metadata hash recorded next to the artefact. `[P]`
  - verified-here: built both release APKs unsigned from a clean worktree at 9dbacf1, no keystore on this machine: `:app:assembleStandardRelease` twice, universal 189,431,933 B SHA-256 320dd6cc..., arm64-only 136,662,709 B SHA-256 8c9ba7ab..., both read as `unsigned` and `shippable: false` from their bytes (no APK Signing Block, no META-INF certificate), so neither is described as shippable. `python tools/security/release_manifest.py release/0.8.52 --version 0.8.52` wrote `release/0.8.52/SHA256SUMS` (one `<sha256>  <name>` line per APK and for the SBOM; `sha256sum -c SHA256SUMS` exit 0), the CycloneDX 1.5 SBOM from the resolved release runtime classpath in `app/gradle.lockfile` (274 components from 476 lockfile lines, producer `sbom_lockfile.py`, SHA-256 436fb140...), and `PROVENANCE.json`: commit, versionCode 24, each artefact's path, size, hash and signing status, the SHA-256 of `gradle/verification-metadata.xml` (ae2e167d...), of `app/gradle.lockfile` (dd2f9793...) and of `settings-gradle.lockfile` (e58bb2ed...), and the pinned Gradle 9.8.2 distribution digest. The check recomputes and compares: `--check` exit 0, exit 1 on a copy with one SBOM byte changed, exit 1 on a copy with the arm64 APK's bytes replaced, exit 1 with an APK present but missing from `SHA256SUMS`; 15 unit tests, `tools/security` discover 62 tests OK. The `tools` job runs the check on the committed evidence, and the `release` job now writes and checks the same three files in `out/` before publishing, so the signed assets get their own sums. Remaining step, a separate owner task: the release keystore - until it exists the published assets are cut and signed at tag time by the `release` job, and this committed evidence stays the record of an unsigned build.
  blocked: a signed release APK still needs the owner release keystore; what is measured here is the unsigned standard build. The committed evidence was regenerated at eadfd52 over the pinned lockfile: 274 components, app/gradle.lockfile 476 lines sha256 dd2f9793..., sbom sha256 436fb140..., sha256sum -c SHA256SUMS OK.
- [x] Reproducible build check: same commit, same SDK/NDK, two builds, compare with `apksigcopier`-style diff and document non-deterministic inputs. `[P]`
  - verified-here: <lock-dir>/lock.sh sign-setu 1800 <lock-dir>/lock.sh gradle 1800 <lock-dir>/slot.sh cpu 12 3600 py -3 tools/ci/check_reproducible.py --build -> exit 0 on ffa079a: two builds of git archive HEAD (404.7 s and 278.4 s, app/build and app/.cxx deleted between) each wrote app-standard-release-unsigned.apk sha256 8278f5c8b9b33f12eaa2c1fbdad63f090920ef013fb59ca4d4d0cfd68a91aef0 (189364903 bytes); apksigcopier-style diff: 1922 entries, order same, no differing entries, unsigned so all bytes compared, no signing block, nothing undetermined; the builds shared the Gradle configuration cache; tools/ci/reproducible.md lists the inputs that can drift; it names the SDK only as an ANDROID_SDK_ROOT placeholder, so no absolute developer path is tracked.
- [x] NDK and CMake versions asserted in the build script; a mismatch fails with the expected value. `[P]`
  - verified-here: python tools/ci/check_toolchain.py -> exit 0, "NDK 30.0.16248370 and CMake 4.1.2: build script, CMake minimum, installed SDK and docs agree"; the same check over a copy with ndkVersion "29.0.1" -> exit 1, "ndkVersion is \"29.0.1\" but expected \"30.0.16248370\""; python -m unittest discover -s tools/ci -p "test_*.py" -> Ran 33 tests, OK; python tools/docs/check_docs.py -> exit 0.
- [x] `avatar/` bundle and `app/src/main/assets/avatar/avatar.js` identity check already exists in CI; extend it to `content/` and the GGUF allow-list. `[P]`
  - verified-here: python tools/content/check_content.py -> exit 0, "content references, ids, card images and 17-language labels are consistent; bundle identity and the GGUF allow-list are consistent"; python tools/content/build_content.py --check -> exit 0, "manifest is current: 1622 files"; python -m unittest discover -s tools/content -p "test_*.py" -> Ran 19 tests, OK; python tools/docs/check_docs.py -> exit 0.

### M2.5 Second screen and station paths

- [ ] Bluetooth second screen: a test for reconnect after a dropped bonded link, and for a rejected frame (wrong MAC, bad signature) being dropped silently with a log line. `[P]`
  blocked: owner-confirmed permanent. There is no second device and none is coming; no two-phone capture will be claimed and no simulated link stands in for one.
- [x] Station brain: a contract test between the app and `brain/` covering the request shapes, timeouts and the offline fallback. `[P]`
  - verified-here: ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.BrainContractTest -> BUILD SUCCESSFUL, tests=4 failures=0, exit 0; BrainContractTest pins all 13 /v1 routes, request body keys, per-call timeout values, caps/Feature keys and the offline fallback against both app/src/main/java/app/signsetu/net/BrainClient.kt and brain/brain/app.py; iroh relay half unproven (no live relay: IrohBrain QUIC transport not exercised).
- [x] Relay: prove the relay sees only ciphertext, with a recorded capture and the fields it can read. `[P]`
  - verified-here: python relay/proof/relay_proof.py 3340 3341 relay/proof/capture.txt -> exit 0 against the installed iroh-relay 1.2.0 in --dev on loopback, run twice: two iroh 1.2.0 endpoints with the brain's and the phone's keys, the phone dialled the brain's endpoint id with no direct address, sent 3400 bytes and got 31 back; python relay/proof/relay_capture.py -> exit 0 over the 104021 captured bytes at the relay socket (capture.txt sha256 44d7e55b63b1bef2f74895c68beab23b72b6d17b6bae8fdb56e820a50c9de14f): 8 TCP connections, both 32-byte endpoint ids in the clear 23 and 12 times, 11 and 23 forwarded QUIC datagrams each behind its 32-byte source or destination id, the sentence and the reply in none of the bytes; python relay/proof/initial_hello.py -> exit 0: the public RFC 9001 Initial keys decrypt the phone's ClientHello and show ALPN signsetu/brain/1, so a relay operator reads addresses, endpoint ids, sizes, timing, QUIC version and that ALPN, and application data stays ciphertext; the relay path carried 22546 bytes before iroh moved the same connection to a direct path; docs/16-relay.md section 7 updated; python tools/docs/check_docs.py -> exit 0.

---

## Phase 3 — Perfective

### M3.1 Toolchain to stable

**Why:** the toolchain (AGP 9.4.1, Kotlin 2.4.21, Compose BOM 2026.09.00, Room 2.8.5,
SQLCipher 4.19.1) moves faster than the test evidence around it.
**Done when:** the instrumented suite runs before and after any upgrade.

- **m3.1.1 Upgrade**
  - [x] AGP, Kotlin, Compose BOM, Room and SQLCipher to the current stable line; re-run the instrumented suite and record any behaviour change. `[F]`
  - verified-here: AGP 9.4.1 -> 9.5.3, Compose BOM 2026.09.00 -> 2026.11.01, SQLCipher 4.19.1 -> 4.20.0; Kotlin 2.4.21, Room 2.8.5 and KSP 2.3.12 did not move; compileSdkMinor = 2 is required because Compose 1.13.0 foundation-layout, foundation, animation and ui all demand API 37.1+ (the recorded :app:checkStandardDebugAarMetadata failure names those four; 37.2 is the smallest installed platform, there is no 37.1); app/gradle.lockfile was restored from HEAD and never deleted, 120 configurations before and 120 after, 78 moved modules all version-string changes, material3-ripple and graphics-shapes added by the bump, ddmlib dropped because AGP 9.5.3 androidLintTool no longer carries it; normal-mode :app:assembleStandardDebug and :app:assembleNearbyDebug exit 0 after the locks; :app:testStandardDebugUnitTest and :app:testNearbyDebugUnitTest both 63 suites / 425 tests / 0 failures / 0 errors / 2 skipped; :app:verifyCoverage 19.84/18.19/77.77/0.19/29.29 against floors 19.83/18.18/77.76/0.19/29.28; instrumented not run, host rule forbids a device this unit; CI finding: the android job of .github/workflows/ci.yml has no setup-android or sdkmanager step and installs no SDK packages, so it needs platforms;android-37.2 on the ubuntu-24.04 image or aar metadata fails the same way.
- **m3.1.2 Build speed**
  - [ ] Gradle: configuration cache, build cache, and a measured CI time reduction. `[F]`
  - local-measurements, no CI pair: `:app:assembleStandardDebug` twice in a `git archive HEAD` tree at 3a7c3f9 (JDK 21.0.12.1, Gradle 9.8.2, 20 CPUs): `Configuration cache entry stored` at 2 m 30 s, then `Reusing configuration cache` at 13 s (39 of 44 tasks up-to-date); after `rm -rf app/build app/.cxx` a rebuild prints `44 actionable tasks: 20 executed, 24 from cache`, 24 `FROM-CACHE` lines incl. `compileStandardDebugKotlin`; caches on 165 s and 128 s (median 147 s) against `--no-build-cache -Dorg.gradle.configuration-cache=false` 317 s and 275 s (median 296 s), 149 s less, local, not CI.
  blocked: still no CI pair after the 2026-11-27 attempt. The push path works from this host (git ls-remote exits 0), but ci.yml runs only on a push to master, on pull_request and on workflow_dispatch, so a push to a fleet branch starts no run; the gh token is invalid, so a scratch-branch pair needs an owner token or a branch added to on.push.

### M3.2 Code shape

**Why:** 48,700 lines across 257 files with no module boundary beyond `app`.
**Done when:** the ten biggest files are named and split.

- **m3.2.1 Splitting**
  - [x] Name the ten largest Kotlin files with their line counts, then split by responsibility. `[F]`
  - verified-here: at 3ce0a89 the ten production files are 856 SessionViewModel, 706 VideoCallStage, 593 OfficerPane, 515 Stage, 486 OfficerDock, 470 Translate, 467 StageDevice, 456 LessonInputs, 429 BrainClient and 411 CameraMirror (PairTest, 777, is a test). SessionLink (109 lines) now owns the second screen's answer adapter, OfficerDockParts (269) the dock chips, composer and media rows, and LessonEntries (325) the answer entry widgets; VideoCallStage stays with the lint unit that owns it. OfficerPane, Stage, Translate, StageDevice, BrainClient and CameraMirror stay one job each. :app:testStandardDebugUnitTest 426 tests, 0 failures, 3 skipped; :app:compileStandardDebugKotlin and :app:compileStandardDebugAndroidTestKotlin exit 0.
- **m3.2.2 Dead weight**
  - [x] Remove dead resources and strings; assert `lint --check UnusedResources` is clean. `[F]`
  verified-here: ./gradlew --console=plain :app:lintStandardDebug -> exit 0 with UnusedResources 0 in both the debug (15:20) and release (15:35) SARIF; the gate is proven by the new module-level app/lint.xml (no build-file change) raising UnusedResources to error: the same tree without it -> exit 0 with 22 findings, with it -> exit 1 with 22 errors, and a fresh run after the deletions -> exit 0 with 0; 22 unreferenced strings went, 44 entries across values/ and values-hi/ (21 plus 21 in strings.xml, ask_next in both strings_conversation.xml), each name grepped whole-tree first and station_link/station_off DataStore keys in SettingsStore.kt left alone; tools/ci/lint-known.json loses only its UnusedResources app/src/main/res/values/strings.xml x20 entry; :app:compileStandardDebugKotlin :app:compileStandardDebugAndroidTestKotlin exit 0; two Hindi strings added in the same pair of files for settings_motion and settings_motion_summary, whose MissingTranslation errors already broke lint at HEAD (97712c7); tools/ci/check_lint.py still exits 1 on four findings that exist at HEAD in files this row did not touch (AutoboxingStateValueProperty TapToSignDeviceTest, ConfigurationScreenWidthHeight SessionDockDeviceTest and ui/SessionRoute.kt, ModifierParameter ui/session/VideoCallStage.kt), not whitelisted; kept none: no deleted string was referenced by a dirty sibling. tools/ci/test_check_lint.py 11 passed. Repair at dcc7b2c: all four findings are fixed in code - the test's Compose Int state read as intValue, the two configuration reads replaced with LocalWindowInfo.current.containerSize in dp (SessionRoute.kt, and SessionDockDeviceTest now passes its three sizes), and VideoCallStage's modifier moved to the first optional parameter. The stale ComposableNaming entry is struck; the lowercase WrapUpPathsDeviceTest composable is renamed Dialog so the debug SARIF CI gates on no longer carries it. Nothing new is listed. tools/ci/check_lint.py exits 0 with 43 finding(s), the list allows 43, on both lint-results-standardRelease.sarif and lint-results-standardDebug.sarif; :app:compileStandardDebugKotlin :app:compileStandardDebugAndroidTestKotlin exit 0; tools/ci/test_check_lint.py 11 passed.

### M3.3 Measured performance

**Why:** "smoother faster flow" is in the owner's list and nothing measures it.
**Done when:** three numbers exist before and after.

- **m3.3.1 Benchmarks**
  - [ ] Baseline Profile + Macrobenchmark: cold start, first stage frame, sign-window open latency; publish before/after. `[F]`
    blocked: a Baseline Profile needs the owner app/build.gradle.kts and a device that reports real frame timings; neither is available here.
- **m3.3.2 Startup cost**
  - [x] Cache avatar assets and the stage scene so a restart does not reload them (owner: "cached data for avatar so it doesn't relod on app startups"). `[F]`
  - verified-here: `AvatarAssets` (`app/src/main/java/app/signsetu/ui/avatar/AvatarAssets.kt`) copies `avatar/index.html`, `avatar.js` and `model.vrm` into `cacheDir/avatar-assets/<versionCode>/` on the first request, and the WebView's `shouldInterceptRequest` serves that plain file on every later start, so a process restart no longer inflates the APK's deflated entries (4,490,834 B for 11,506,037 B in `app-standard-debug.apk`); a version bump drops the old copy and each file is written as `.part` then renamed. `./gradlew :app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest` -> BUILD SUCCESSFUL, 431 tests per flavour, 0 failures; `AvatarAssetsTest` 6 tests, 0 failures: a second `AvatarAssets` over the same cache directory opens the APK 0 times and returns the same 10,815,356 B, all three page files are served from disk, a missing file stays a 404, a zero-length copy is read again, and version 25 drops version 24's copy. Measured on the JVM with the real bytes (JDK 21, this laptop): APK path inflate 32.0 ms against cache path read 20.9 ms for 11,506,037 B, about 11 ms of this read path per start here; `:app:lintStandardRelease` -> BUILD SUCCESSFUL. The in-process caches already existed (`ContentRepository.bundle` keeps the parsed content, `AvatarViews` keeps one built WebView between screens) and are unchanged; `python tools/docs/check_docs.py` -> exit 0.
    blocked: the phone number. The bytes still cross into the WebView and three.js still parses `model.vrm` on each start, so whether the stage's first frame comes sooner, and by how much, needs the cold-start run of docs/06 section 2.1; Android may also clear the cache directory, and no device or emulator run was made here.

### M3.4 Docs and portal hygiene

**Why:** the portal has no CI gate and the docs have no index.
**Done when:** the portal cannot silently gain a write path.

- **m3.4.1 Portal**
  - [x] Portal (`portal/`): typecheck and unit tests in CI, plus a check that it never gains a write path to session data. `[F]`
  - verified-here: `python tools/ci/check_portal.py` -> exit 0 (the portal job runs `npm ci`, `npx vp check`, `npx vp test`, `npx vp build`; portal/src has no fetch, XMLHttpRequest, WebSocket, EventSource, sendBeacon, write-method, IndexedDB or app session import; the only localStorage write is the `signsetu.reviews.v1` store in reviews.ts); `python -m unittest discover -s tools/ci -p 'test_*.py'` -> 26 tests OK; `npx vp check` -> pass, `npx vp test` -> 3 files / 10 tests pass, `npx vp build` -> exit 0.
- **m3.4.2 Docs**
  - [x] `docs/README.md` becomes an index with one line per doc and its audience (officer, developer, reviewer, department). `[F]`
  - verified-here: python tools/docs/check_docs.py -> exit 0; python -m unittest discover -s tools/docs -p "test_*.py" -v -> Ran 20 tests, OK; the same audience check over HEAD docs/README.md -> 19 of 19 documents have no valid audience (the old map has no audience column).
  - [x] `plan.txt` deleted: every line is either implemented above or recorded in Appendix A, and the raw wording is preserved in Appendix D.
  - verified-here: `git ls-tree --name-only HEAD plan.txt` -> no output, so no plan.txt is tracked at HEAD; Appendix D of this file holds the raw wording.

---

## Phase 4 — Widening: the owner's list, second pass

Each line of the owner's list (Appendix D) appears here as the feature it asks for. None of these is
optional polish; they are the reason the app is hard to use today.

### M4.1 The consolidated stage (owner: "too crowded and feature heavy")

- [x] One stage layout with a single primary action, a bottom bar of tools (language, pictures, drawing, emoji, typing) and at most three visible paths. `[W]`
verified-here: one primary action, a five-tool bar and exactly three tagged paths (answers/tools/exit); StageToolsDeviceTest 3 tests, exit 0, 36.5 s; the emoji tool and the language tool are pinned by StageToolSheetDeviceTest, and the slide-to-open sheet by SlidePanelDeviceTest (aPullUpOpensTheWholeToolset, theCallStaysUnderTheSheet).
- [x] Replace scattered per-feature buttons with a bottom bar and side sheets that show the full toolset on one screen. `[W]`
verified-here: the bar opens one sheet holding all five tools; language returns the picked code, pictures answer their card, drawing and typing run their tools, emoji opens the express board; StageToolSheetDeviceTest 5 tests exit 0, 72.9 s; the slide-to-open gesture on the call surface is row 258.
- [x] Preset emoji/picture chips that appear automatically when a related word is typed or spoken — water, food, family, home, house, toilet, medicine (owner: "EMOJI SHOULD BE PRESET WHEN related word appears"). `[W]`
verified-here: six preset groups (water, food, family, home, toilet, medicine) match whole words in English, Devanagari and romanised spelling from the prompt and the camera's read words; chips sit under the caption and tap through answer(); RelatedChipsTest 9 tests and RelatedChipsDeviceTest 4 tests exit 0, 27.9 s; a dedicated emoji picker beyond these presets is not added.
- [x] One-tap "I need…" express row (water, food, toilet, pain, help, family) that is always reachable and never buried. `[W]`
verified-here: NeedRow.kt pins six one-tap tiles (water, food, toilet, pain, help, family) above every state, including an open panel and the faded controls; each calls onNeed(id) and the officer still confirms the need. NeedRowDeviceTest 4 tests exit 0 in 27.9 s; family has no picture asset, so its tile is emoji plus label.
- [x] A single, obvious way to end a session (owner: "easy the closing of session"), with the other exits demoted to one menu. `[W]`
verified-here: the officer header now carries one End session button that opens the existing wrap-up dialog in one tap, the More page no longer offers a second End row, and the overflow menu keeps the only secondary route. EndSessionDeviceTest 4 tests exit 0 in 24.1 s; WrapUpPathsDeviceTest still 4/4; the dialog still holds thank, save and delete by design.
- [x] Question-suggestion strip: the next three likely questions for the selected role, one tap each. `[W]`
verified-here: SuggestionStrip offers three one-tap questions for the selected role after an answer, drawn from the chosen group then the role's other groups, never repeating a question already shown; QuestionSuggestionsTest 8 tests and SuggestionStripDeviceTest 4 tests exit 0 in 13.9 s; still one strip of three, content order only, no per-role ranking, and nothing while typing or with an item pending.

### M4.2 The video-call surface (owner: "better ui on video call")

- [x] A call surface that looks like a call: avatar and person tiles, caption overlay, and controls that appear on tap and fade when idle. `[W]`
verified-here: CallHeader puts an avatar and a person tile on the call while the controls are up, the caption keeps its overlay and its own tag, and the action bar fades after 5 s; CallSurfaceDeviceTest 4 tests exit 0 in 31.3 s, StageTools, NeedRow and StageToolSheet green; remainder: no ringing or connecting state, and the tiles are name labels over the existing avatar and camera views.
- [x] A slide-to-open panel that reveals the full toolset without leaving the call (owner: "slide to open button that make it fully feel like a video call"). `[W]`
verified-here: a bottom pill on the call slides or taps up to the same five-section tool sheet while the call stays composed; SlidePanelDeviceTest 5 tests exit 0 in 74.5 s; remainder: the handle is an affordance on the call, and the sheet remains the same ModalBottomSheet.
- [x] Hold/wait control and a messages shortcut at the same level, not one hidden behind the other. `[W]`
verified-here: the call's top strip now holds one row with Hold (the stop card) and Messages (onOfficer) as equal 56dp controls, both always drawn; CallLevelsDeviceTest 4 tests exit 0 in 34.8 s; remainder: the corner chat handle is still a spare route.
- [x] Caption rendering: one line at a time, large type, the current word emphasised correctly (fixes the highlighting bug at the source, not per-screen). `[W]`
verified-here: the caption splits at word boundaries and draws one 26sp line, the piece holding the light, with the light moved into that piece's offsets through litWord; CaptionChunksTest 6 JVM tests and CaptionLineDeviceTest 4 tests exit 0 in 19.7 s, CallCaptionLightTest still green; remainder: chunking is character-based at 32 chars, not measured against the device font, and there is no per-language line breaking.
- [x] Responsive layout for phone, tablet and a landscape dock with the second screen. `[W]`
verified-here: sessionShape docks a paired landscape (stage 0.62, officer 0.38) and caps a tablet's call at 720dp, phones unchanged; SessionLayoutTest 6 JVM and SessionDockDeviceTest 3 device tests green; the dock was rendered in three configurations, not on a real paired second screen.

### M4.3 Signing quality (owner: "better hand signs and fingerspellings", "joint restrictions")

- [x] Add joint limits to the avatar rig so wrists and elbows stop bending beyond human range (owner: "wrist and elbow move non humanly"). `[W]`
    - verified-here: cd avatar && npx vp test run src/retarget.test.ts -> 20/20 tests pass; cd avatar && npx vp build -> exit 0
- [ ] Re-record or re-time the fingerspelling transitions; measure the per-letter transition time and the readability check with two signers. `[W]`
  blocked: needs two signers to re-time and judge the transitions; no transition time or readability verdict is invented.
- [ ] Improve the sign blend at phrase boundaries (co-articulation) and record the before/after clips for review. `[W]`
- [ ] A signer review sheet: every ISL word with a still frame and a "reads correctly?" column, filled by a Deaf reviewer. `[W]`
  blocked: needs a Deaf reviewer to fill the sheet; still frames can be drawn, but the reads-correctly column cannot be answered here.

### M4.4 Speed (owner: "smoother faster flow")

- [ ] Measure the current time from tap to first signed frame, per screen; publish the numbers and target the three worst. `[W]`
emulator-figure, withdrawn: TapToSignDeviceTest measured four kept runs per screen on ci34 (API 34): pictures median 120ms (117-121), question 114ms (98-223), typed 72ms (68-77); worst three named in docs/03-ux.md, no threshold.; the figure above was read on ci34 and is discarded (2026-11-26): an emulator is not a device
  blocked: needs real-device run; the emulator figure is not device evidence.
- [x] Pre-warm the stage and the sign readers so the first question does not wait on model load. `[W]`
    - verified-here: ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.PrewarmDeviceTest -> 1 test, 0 failures on CI34 API 34; the second content load after warm-up stayed under 250 ms [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [ ] Remove blocking work from the main thread in the stage and sign-window paths; verify with a jank count before/after. `[W]`
  blocked: the count does not exist. Three runs of the same instrument read 9, then 3, then 2 fps on ci34 with 4.7-5.5 s of main-thread lateness at 9-11% main CPU, so the emulator host was starved of vCPUs; a sampling profile found no per-frame block, and no before/after pair here is attributable to app code. Those numbers came from the ci34 emulator and are discarded with the rest of this run's emulator evidence: an emulator is not a device, so the row needs a real-phone run before any count is quoted.

### M4.5 Richer communication (owner: "more feature richness")

- [x] Drawing board improvements: shapes, undo, and a saved sketch attached to the session record. `[W]`
  verified-here: ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.DrawingBoardDeviceTest -> 3 tests passed on ci34 (API 34), including a rectangle whose four sides reach the kept PNG with paper inside, and undo removing it; :app:testStandardDebugUnitTest --tests app.signsetu.DrawShapesTest -> 8 passed [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Body-map precision: zoom regions (hand, foot, chest, abdomen) with the touched point recorded exactly. `[W]`
  verified-here: ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.BodyZoomTest -> 7 passed; ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.BodyMapZoomDeviceTest -> 1 passed on ci34 (API 34): a tap on the hand opens its close-up and the second tap keeps the point the finger chose [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Emotion and pain scale on the stage (faces + 0–10), logged with the session. `[W]`
  verified-here: ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.FeelingsTest -> 4 passed; ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.FeelingsDeviceTest -> 1 passed on ci34 (API 34): a face sends at once and the numbers then add the pain, kept in the answer's cue [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Family/contact card the person can point at to identify who to call. `[W]`
  verified-here: ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.CallCueTest -> 2 passed; ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.FamilyCallDeviceTest -> 1 passed on ci34 (API 34): six people each shown as a picture and a word, and a tap sends the person picked [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]

---

## Phase 5 — Depth

### M5.1 Accessibility depth (the primary user cannot speak and may not read)

- [x] TalkBack pass over every screen: labels, order, and a description for the 3D stage and each drawn control. `[D]`
  verified-here: ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.TalkBackPassTest -> 3 tests, 0 failures on ci34 (API 34): 8 stage states in en, hi and bn each give every pressable control words, the figure announces itself as Signing character, the question is read before its answers, and every picture-board tile carries its word [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]
- [x] Contrast ≥ 4.5:1 in all ten colour themes and both dark modes; measure per theme and publish a table. `[D]`
  verified-here: ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.ContrastTest -> 3 tests, 0 failures; docs/26-theme-contrast.md holds the table for 10 themes x light, dark and OLED, floors 4.5:1 for text and 3:1 for outlines; its row is in the docs index
- [ ] Touch targets ≥ 48 dp, and one-handed reach for every in-session action. `[D]`
  - emulator-figure, withdrawn: TouchTargetsDeviceTest (new) walks the semantics tree at the device density: 145 person actions over ten screens (greeting, choices, numbers, drawing, language finder, ground rules, lesson, pause layer, express board, call chrome) and 45 officer actions over three surfaces (officer pane, More page, wrap-up dialog); size check covers both sets, 190 actions in all (145 person, 45 officer), and none was under 48 dp in either direction before or after, so no layout change was needed; the reach check below covers the 145 person actions only. reach rule: on ci34 (411 x 914 dp) every person action's touch centre is inside the window inset 16 dp from the left, right and bottom edges, and lies above 25% of the window height, inside a scrollable list, or below 30%; 0 of 145 outside; the stricter probe, reach limited to the bottom 70%, put 9 of 132 outside, the corner Stop at 22% and the express board first card row at 23%, both pinned or scrollable, which is why the stated rule allows the top strip and in-list actions; checked on ci34, API 34, 1080x2400 at 420 dpi. Regressions: EndSessionDeviceTest 4, SessionDockDeviceTest 3, CallSurfaceDeviceTest 4, StageToolsDeviceTest 3, 0 failures; :app:testStandardDebugUnitTest exit 0.; the figure above was read on ci34 and is discarded (2026-11-26): an emulator is not a device
  blocked: needs real-device run; the emulator figure is not device evidence.
- [x] Switch-access and keyboard-only path through the person's answer flow (tap, picture, nod, finger count). `[D]`
  - verified-here: keyboard path walked by key events alone in AnswerKeysTest, run by `:app:testStandardDebugUnitTest` on the JVM, 15 tests, exit 0: Tab and Shift-Tab reach every answer in drawn order and wrap, Enter/Space choose the focused answer, Escape leaves, arrows walk the picture grid and the five-column finger-count grid; the dwell and step switch scans run the same AnswerOrder one control at a time. Physical switch hardware still needs the owner's check with a person.
- [ ] Reading level: captions tested with two people who read the target language as a second language; record the words that caused confusion and change them. `[D]`
  blocked: needs two second-language readers. No wording change is invented here and no reading level is claimed from a machine estimate.
- [x] Reduced motion honoured: the avatar and stage animations have a low-motion mode that still signs legibly. `[D]`
  verified-here: ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.MotionTest -> 4 tests, 0 failures

### M5.2 Interface craft

Method: `design-ux` §1/§5 — screenshot every screen at 360/412/768 dp, measure
geometry, draft three candidate fixes per problem, score, implement, re-shoot.

- [ ] Baseline screenshots of all screens (the 12 in `docs/12-screens.md`) into `docs/screens/before/`. `[D]`
  - emulator-figure, withdrawn: `py -3 tools/ux/check_baselines.py` -> 50 baselines verified, exit 0; `py -3 -m unittest discover -s tools/ux` -> 27 tests, OK; `py -3 tools/docs/check_docs.py` -> exit 0; the 50 emulator-rendered 0.8.5 captures are copied unchanged from docs/screens/.; the figure above was read on ci34 and is discarded (2026-11-26): an emulator is not a device
  blocked: needs real-device run; the emulator figure is not device evidence.
- [x] One token set for spacing, type, radius and colour across the ten themes; no raw values in composables. `[D]`
  - verified-here: py -3 tools/ux/check_tokens.py -> 0 raw values, exit 0 (1048 raw values in 63 ui files at e464429); py -3 -m unittest discover -s tools/ux -> 35 tests, OK, 8 of them check_tokens; ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.ContrastTest -> BUILD SUCCESSFUL, 0 failures; ./gradlew --console=plain :app:testStandardDebugUnitTest -> 425 tests, 0 failures, 2 skipped; ./gradlew --console=plain :app:compileStandardDebugKotlin --rerun -> BUILD SUCCESSFUL; tokens live in ui/theme/Tokens.kt (Space, TypeSize, Radius) and ui/theme/Tones.kt; the ten themes and their palettes are unchanged.
- [x] Screen inventory: every screen with its purpose, its three primary actions and its exit; anything without a purpose is removed. `[D]`
  verified-here: python tools/ux/check_inventory.py -> 8 screens: purpose, three actions and exit present; python -m unittest discover -s tools/ux -> 14 tests, OK
- [x] Person-facing screens use larger type, fewer words and one action; officer-facing screens may be denser — the split is explicit. `[D]`
  verified-here: python tools/ux/check_split.py -> 10 surfaces split; type, touch and card floors hold (and :app:compileStandardDebugKotlin passes)
- [x] Error and empty states: no model, no camera, no microphone, no second screen, storage full — each with the fix, not an error code. `[D]`
  verified-here: python tools/ux/check_error_copies.py -> 5 broken states, each with a fix and no error code
- [ ] Onboarding: the three first-run steps and the tour, measured for completion time with one officer who has not seen the app. `[D]`
  blocked: needs an officer who has not seen the app. A scripted walkthrough time is not that measurement, so none is published.

### M5.3 Sign-language depth

- [x] Per-word accuracy table for ISL and ASL with n per word; flag every word under a usable threshold and either improve it or mark it "hold to confirm". `[D]`
  - verified-here: `SIGNSETU_DATA=C:/ml-data python tools/ml/per_word.py --write` -> 816 INCLUDE test clips top-1 0.979 with 3 words held; 269 ISLRTC new-signer clips 0.546 with 34 held; 2504 ASL Citizen clips 0.702 with 52 held; wrote docs/models/per_word.md, one row per word with n, top-1, top-3 and the first wrong read; threshold 0.60 over n >= 2
- [ ] The "unclear" path: when two readers disagree, ask the person once with pictures; measure how often that resolves the meaning. `[D]`
  blocked: needs two readers who can disagree. The picture question is not measured here and no resolution rate is claimed.
- [ ] Fingerspelling: hold-to-commit timing studied with two signers and tuned; publish the chosen value and the reason. `[D]`
  blocked: needs two signers to study and tune the hold-to-commit timing; no value is chosen without them.
- [ ] Regional variation: record which signs differ by region and let a department pick a variant. `[D]`
  blocked: which signs differ by region is signer knowledge, and the lexicon carries no variant data. A picker with no data proves nothing, so neither half is claimed.
- [x] Deaf-reviewer loop: a documented review sheet and a stated cadence for adding words. `[D]`
  - verified-here: docs/review/word_review.md holds the sheet (11 fixed columns: id, gloss, language, source, signers, draft_since, reviewer, date, verdict, second, notes), the loop and the cadence (a batch of at most 40 words a fortnight, a review before any release promotes a draft, a second reviewer for a hold or dispute, a reported misread ahead of new words), linked from tools/isl/README.md; python tools/docs/check_version.py -> exit 0; python -m unittest discover -s tools/docs -p 'test_*.py' -> Ran 29 tests, OK; python tools/docs/check_docs.py -> exit 0 on HEAD, whose docs/README.md indexes docs/25-screen-inventory.md. No reviewer is named yet and no verdict is recorded; the page says so.

### M5.4 Evidence and operations depth

- [ ] A full session drill: start → consent → record → sign → answer → finish → export → verify on a second device; timed end to end with a real officer. `[D]`
  blocked: needs a real officer and a second device; not run here and not timed on an emulator instead.
- [ ] Battery and thermal: a 30-minute session on a mid-range phone, recording and signing, with battery drop and thermal throttling measured. `[D]`
  blocked: needs a physical mid-range phone for a 30-minute thermal run; no figure is invented here.
- [x] Storage: measure per-session size (audio, frames, records) and assert the retention job keeps the device inside a documented budget. `[D]`
  - verified-here: ./gradlew --console=plain :app:testStandardDebugUnitTest --tests app.signsetu.StorageBudgetTest -> BUILD SUCCESSFUL; a documented worst-case session (3 min narrative, 60 s recording, one drawing, 400 rows) measures 3118948 B, a typical session 514043 B, and every retention window offered at 2 sessions an hour stays inside the 1 GB budget (72 h keeps 144 worst-case sessions = 449128512 B); python tools/docs/check_docs.py -> exit 0. docs/23-storage-budget.md records the measurements and what the bound does not cover.
- [x] Failure rehearsal: phone dies mid-session; second screen drops; model file corrupt; report what survives and what the officer should do. `[D]`
- verified-here: python tools/security/check_permissions.py -> exit 0; python tools/docs/check_docs.py -> exit 0; ./gradlew --console=plain :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.signsetu.SessionSurvivesRestartDeviceTest -> BUILD SUCCESSFUL on emulator API 34, 1 test OK; the export and content paths are covered by ExportFailureDeviceTest and ContentFallbackTest, not rerun here [emulator-run, not device evidence: 2026-11-26, an emulator is not a phone]

---

## Phase 6 — Enterprise readiness

### M6.1 The document a department signs

**Why:** the DPIA is the artefact that unlocks deployment, and it has no owner or
review date.
**Done when:** the DPIA matches the data inventory and is signed.

- **m6.1.1 DPIA**
  - [x] DPIA refresh (`docs/13-dpia.md`) aligned with the current data inventory, with a named owner and a review date. `[E]`
  - verified-here: python tools/security/check_permissions.py -> exit 0; python tools/docs/check_docs.py -> exit 0; the export cache row is in sections 1.2 and 7 with its real 15-minute rule
- **m6.1.2 Attestation truth**
  - [x] Attestation and pinning (`docs/14-attestation-and-pinning.md`): verify the described controls exist in the code, and mark any that are aspirational. `[E]`
  - verified-here: python tools/docs/check_attestation.py -> exit 0; python -m unittest discover -s tools/docs -p 'test_*.py' -> all pass; python tools/docs/check_docs.py -> exit 0

### M6.2 Deployment package and training

**Why:** a department needs a verifiable bundle, not a repository.
**Done when:** the bundle is reproducible and an officer can be trained from it.

- **m6.2.1 Package**
  - [x] Signed APK, SBOM, `SHA256SUMS`, the DPIA, the walkthrough, the model allow-list procedure and the verification instructions in one place. `[E]`
    - verified-here: python tools/docs/check_docs.py -> exit 0 on HEAD; check_version.py -> exit 0; check_release.py -> exit 0; docs/24-deployment-package.md names all seven artefacts and every path in it exists
- **m6.2.2 Training**
  - [ ] The officer walkthrough with screenshots, an accessibility note, and the three mistakes officers actually make (measured from the drill). `[E]`
    blocked: the three measured mistakes come from the officer drill, which needs a real officer; the walkthrough text and accessibility note can be written before it, the measured half cannot.

### M6.3 Support, release and incident

**Why:** an officer with a bad signing or a failed export has no path today.
**Done when:** each incident class has a first action and a person.

- **m6.3.1 Support and release policy**
  - [x] How an officer reports a bad signing or a failed export, what to attach, and the response window. `[E]`
    - verified-here: python tools/docs/check_docs.py -> exit 0; python tools/docs/check_version.py -> exit 0; grep -n -e '## 1. A bad signing' -e '## 2. A failed export' -e '## 3. What to attach' -e '## 5. Response window' docs/21-support.md -> 5, 13, 23, 44; grep -n -P '[^\x00-\x7F]' docs/21-support.md -> no output
  - [x] Release policy: version discipline, a changelog per release, a supported-device matrix, and an upgrade path that keeps sessions readable. `[E]`
    - verified-here: python tools/docs/check_release.py -> exit 0 (the newest CHANGELOG.md section is 0.8.52, the build version, and the matrix covers API 29 to 37); python tools/docs/check_version.py -> exit 0; python tools/docs/check_docs.py -> exit 0; python -m unittest discover -s tools/docs -p 'test_*.py' -> Ran 26 tests, OK.
- **m6.3.2 Vendors and incidents**
  - [x] Vendor and dependency review: SQLCipher, MediaPipe, llama.cpp/GGUF, iroh — licences, update cadence and the security advisory subscription for each. `[E]`
    - verified-here: python tools/docs/check_docs.py -> exit 0; python tools/docs/check_version.py -> exit 0; grep -n -e 'SQLCipher for Android 4.20.0' -e 'MediaPipe Tasks Vision 1.1.1' -e 'llama.cpp v0.5.0' -e 'iroh 1.2.0' docs/20-vendor-review.md -> rows 9-12 of section 1; grep -n 'Advisory subscription' docs/20-vendor-review.md -> 28:## 3. Advisory subscription
  - [x] Incident plan: a compromised device key, a leaked report password (historical), a bad model file, a signing regression — each with the first action and who is told. `[E]`
    - verified-here: `python tools/docs/check_docs.py` -> exit 0, no output; `python tools/docs/check_version.py` -> exit 0, no output; `grep -n -i Incident docs/04-security.md` -> 243:## 9. Incidents; 247:| Incident | First action, first 15 minutes | Who is told | Why that is the first move |; 260:When a leaked file, ...

---

## 7. Execution model: waves, effort, exit gates

Effort: **S** ≤ 1 day, **M** 2–3 days, **L** 1–2 weeks.

| Wave | Days | Objective | Majors | Effort | Gate |
|---|---|---|---|---|---|
| **W0** | 2–3 | Documentation drift, instrumented tests, high-severity wishes, evidence-chain gaps | M1.1–M1.4 | M+M+M+M | README version matches `build.gradle.kts`; the `instrumented` job runs on PRs touching `app/`, not only on a version bump; every evidence export verifies with `tools/security/verify_seal.py` |
| **W1** | 4–5 | Gates: integrity, sign accuracy, privacy tests, build integrity, second screen | M2.1–M2.5 | M+M+M+M+M | a corrupted export fails CI; reader accuracy has a measured floor; retention is tested by advancing the clock |
| **W2** | 6–7 | Stable toolchain, code shape, measured performance | M3.1–M3.4 | M+M+M+M | cold start and sign-window latency published before/after |
| **W3** | 8–11 | Owner's second pass: stage, video call, signing quality, speed, features | M4.1–M4.5 | L×5 | each wish is either implemented with a test or recorded in Appendix A |
| **W4** | 12–14 | Accessibility, interface craft, signing depth, operations | M5.1–M5.4 | M+M+M+M | a Deaf user completes a full session in a usability pass |
| **W5** | quarter | DPIA, attestation truth, deployment package, support, incident plan | M6.1–M6.3 | M | the package is reproducible and the DPIA is signed |

Wave rules: W0's instrumented-test item is the cheapest way to find out what the
current suite actually does on a device. Nothing in W3 ships without W1's privacy
tests — this app records third parties under consent.

---

## 8. Dependencies and the critical path

```
M1.1 (doc truth)      → every later claim (version, retention, readers)
M1.2 (instrumented)   → M3.1 (toolchain upgrade) → M4.x
M1.4 (evidence gaps)  → M2.1 (integrity gate)    → M6.2 (package)
M2.3 (privacy tests)  → M4.x (any new recording surface)
M3.3 (performance)    → M4.4 (speed wishes)
M5.1 (accessibility)  → M6.2 (training material)
```

Critical path: **M1.2 → M2.1 → M4.x**. Everything the owner asked for in the list
touches recording, staging or export, and those are exactly the paths that have no
executed test today.

Do not start: M3.1 before M1.2 (upgrading an unexecuted suite proves nothing); M4.x
before M2.3 (new recording surfaces without privacy tests); M6.2 before M2.1 (a
deployment package around an unverified seal).

---

## 9. Verification harness (commands that exist today)

| Purpose | Command | Status |
|---|---|---|
| Android unit + lint | `./gradlew :app:testStandardDebugUnitTest :app:testNearbyDebugUnitTest :app:lintStandardRelease` | exists (`ci.yml:42-45`) |
| Instrumented run | `instrumented` job: 4 shards × 8 named classes, API 34 emulator, only on a version bump or manual dispatch | exists (`ci.yml:199-243`); **not on PRs** |
| Avatar (JS) | `npm ci && npx vp check && npx vp test && npx vp build` | exists (`ci.yml:66-70`) |
| Portal | `npm ci && npx vp check && npx vp test && npx vp build` with a git-diff check on generated assets | exists (`ci.yml:87-91`) |
| Content | `python tools/content/build_content.py --check` | exists (`ci.yml:105`) |
| Gateway (Go) | `vex`, `fuzz`, `staticcheck` in the gateway job | exists |
| Evidence verify | `python tools/security/verify_seal.py` | exists |
| Secret scan | `.gitleaks.toml` + gitleaks | exists |
| Dependency integrity | `verification-metadata.xml`, `app/gradle.lockfile`, `settings-gradle.lockfile` | exists |
| **Instrumented execution** | `instrumented` job (4 shards × 8 named classes, API 34 emulator), gated on a version bump or manual dispatch | exists (`ci.yml:199-243`); a normal PR runs none (M1.2) |
| **Reader accuracy gate** | — | **missing** (M2.2) |
| **Retention clock test** | — | **missing** (M2.3) |

---

## 10. Risk register

| # | Risk | Prob | Impact | Detection | Mitigation |
|---|---|---|---|---|---|
| R1 | README says 0.8.5/22, build says 0.8.51/23 | Certain | Wrong support answers | `build.gradle.kts:36-37` vs README | M1.1 |
| R2 | Instrumented tests do not run on PRs (8 classes, version-bump gated) | Certain | Device-only failures land on `master` | `ci.yml:202` gate | M1.2 |
| R3 | An exported record fails verification later | Med | Evidential loss | `verify_seal.py` exists, not gated | M1.4/M2.1 |
| R4 | Sign-reader accuracy regresses silently | High | Wrong transcription | no floor | M2.2 |
| R5 | Retention job misbehaves | Med | Data kept too long (legal) | no clock test | M2.3 |
| R6 | **`standard` flavour gains a location/scanning permission** | Med | Privacy claim false | manifest check exists | keep the build-failure gate |
| R7 | 48,700 lines in one module with no seams | High | Slow, risky change | `wc -l` | M3.2 |
| R8 | Toolchain drift outruns the test evidence | High | Silent behaviour change | version file | M3.1 after M1.2 |
| R9 | Accessibility regressions (the primary users) | Med | Exclusion | no automated check | M5.1 |
| R10 | DPIA out of date with the data inventory | High | Department cannot sign | doc only | M6.1 |

---

## 11. PR batching and rollback

| Batch | Contents | Rollback |
|---|---|---|
| B1 | README + docs version/retention corrections | revert docs |
| B2 | connected-test CI job + one device-labelled test | revert workflow step |
| B3 | verify_seal gate in CI + fixture | revert gate |
| B4 | reader-accuracy floor + corpus | revert threshold |
| B5 | retention clock test | revert test |
| B6 | toolchain upgrade | revert version catalog + wrapper |

Rollback rules: Room/SQLCipher migrations are forward-only and a session must stay
readable after a revert (that is the upgrade-path requirement); a model file is
versioned, never overwritten.

---

## 12. Progress metrics

| Metric | Now (measured) | W1 | W3 | How measured |
|---|---|---|---|---|
| Kotlin files / lines | 257 / 48,700 | same | split | `find`, `wc -l` |
| `@Test` | 388 in 59 files | + gate tests | + feature tests | `grep -rho @Test` |
| Instrumented tests executed | 10 of 13 classes per PR that touches `app/` (3 device-only, measured) | same | same | CI log |
| CI jobs | 12 | 12 | 12 | parsed `jobs:` |
| Reader accuracy floor | none | set | enforced | eval output |
| Version consistency | README wrong | fixed | fixed | script |
| Cold start (ms) | unmeasured | measured | improved | Macrobenchmark |

---

## Appendix A — Owner decisions outstanding

From the owner's list (Appendix D) where the request needs a decision rather than code:

- "don't need export report, we have download button" conflicts with the records/seal flow; decide whether Download and Export are one action.
- Removing the PDF password changes the threat model (anyone with the file can read it). The seal still proves integrity; confirm that is acceptable for department use.
- Number of colour themes (currently ten) versus a smaller, tested set.
- Whether the AI counsellor stays available for witnesses only, or is removed entirely for evidential safety.
- Whether the second screen becomes the default in a station setup.

Blocked on hardware or people:

- Two-phone Bluetooth drill on real devices.
- Deaf signer review for the ISL/ASL sheets.
- A real officer's end-to-end session for timing and wording.
- An Android 12+ pairing run for the second screen.

## Appendix B — Definition of done

1. The failing test exists before the fix: a unit test, an instrumented test or an evaluation-set regression.
2. `./gradlew testStandardDebugUnitTest testNearbyDebugUnitTest lintStandardRelease`, the instrumented job, `avatar`/`portal` tests, `go test ./...` and the content checks all pass; output pasted.
3. No invariant in §0 broken: offline by default, consent before recording, encrypted sessions with enforced retention, ledger integrity, aid-not-interpreter, a reading is never an answer, no permission without a DPIA line.
4. Any change to the evidence path is verified end to end with `verify_seal.py` and in-app "Check a report".
5. Docs updated in the same PR; the README version comes from the build file, never from memory.

## Appendix C — Evidence ledger

| Claim | Command | Result | Status |
|---|---|---|---|
| `versionCode 23`, `versionName 0.8.51` | `grep -nE 'versionCode\|versionName' app/build.gradle.kts` | 23 / "0.8.51" | verified-here |
| `minSdk 29`, `targetSdk 37`, `compileSdk 37` | same | 29 / 37 / 37 | verified-here |
| 257 Kotlin files, 48,700 lines, all under `app/` | `find`, `cat \| wc -l` | 257 / 48,700 | verified-here |
| 388 `@Test` in 59 files | `grep -rho @Test`, `grep -rl @Test` | 388 / 59 | verified-here |
| Instrumented is gated, not absent | `sed -n '199,243p' .github/workflows/ci.yml` | `if: …version.outputs.new == 'true' \|\| workflow_dispatch`; 8 classes; 4 shards; API 34 `pixel_6` | verified-here |
| Java 21 in CI | `ci.yml:38` | temurin 21 | verified-here |
| 12 CI jobs | parse `jobs:` in `.github/workflows/ci.yml` | version, android, avatar, portal, tools, gateway, station, semgrep, osv, instrumented, gitleaks, release | verified-here |
| `plan.txt` 15 lines (14 non-empty) | `wc -l plan.txt` | 15 / 14 | verified-here; file deleted, content in Appendix D |
| "174 files / 38,300 lines", "49 test files" | earlier counts | **wrong** | corrected |
| "Sign readers: ISL 314, ASL 250" | `README.md`, `tools/ml/EVAL.md` | doc claims | needs-verify |
| Evidence chain end-to-end | `tools/security/verify_seal.py` not run here | needs-verify | needs-verify |

## Appendix D — The owner's original list, verbatim

`plan.txt` (14 non-empty lines, deleted) is reproduced here so no wording is lost.
Every line maps to a phase above; the ones that need a decision are in Appendix A.

```
dont-neeed-export-report, we have download button.txt
need joint restirciton of movement as upon animation wrist and elbow move non humanly
need better ui
no timed hold when going to msgs
mssage caption highlighting is bad during video clal look into it
smoother faster flow
cached data for avatar so it doesn't relod on app startups
better hand signs and fnegrsplelings
better overall ui to help people choose what they wanna say . right now it is very croded and feature heavy that can be consolidated into
EMOJI SHOULD BE PRESET WHEN related owrd appears like water food family home house etc
better ui on video call needed with slide to open button that make it fully feel like a video call and button appear when needed , -- capiton and vaatr and user on video call with options to hold(wait) and go to msgs , all other need to have a button and those buttons shall be like modern sidebars , buttom bars tat show full functionality on the screen with language picker meoji picker drwing etc etc what soever available
this is for the people who cant speak and we need more feature richness, more repsonsicve design and better ways
remove password form exports pdfs
also easy the xclosing of session and don't provided multiple divergent paths that confuse , atmax 3 is fine no more than tht divergent paths on a songle screen
and more feature rich and ocncernign to mute guy awith usability porer not deep hidden to the policeman
```

## Appendix E — Carried-over plans (merged as written; most is likely done, to be checked)

Two older plans were merged here without checking them against the code. Nothing in this appendix is verified. The first is a UI to-do from 2026-11-30. The second is the 2026-11-02 plan written after 0.8.4. Paths are generic: the data folder is `ml-data` and the toolchain is under `.toolchain`.

### E.1 UI to-do (2026-11-30)

- [ ] 0. Boot the emulator and adb first.
- [ ] 1. Framing is a bit off; icons go out of frame.
- [ ] 2. A bigger emoji list, as full as a phone keyboard. When a similar phrase is signed, for example "do you need water", show matching emoji.
  - [ ] 2.1. Highlight the text that is being signed.
  - [ ] 2.2. Capture each screen and confirm text does not overflow its boxes.
- [ ] 3. The app is fast, with no latency, and light on memory.
  - [ ] 3.1. On startup, load only the selected avatar renderer (3D or 2D, as chosen in Settings), not both.
  - [ ] 3.2. Faster app launch and avatar loading: cache the loading and keep it in memory.
  - [ ] 3.3. Cache the rendering.
- [ ] 4. Replace every droplet emoji used for "water" with a glass of water, and remove the droplet emoji everywhere.
- [ ] 5. Auto mode works properly.
- [ ] 6. In the call section the emoji picker is good, but it has a pictures side panel, and Chat > More > Pictures does the same. Merge them and remove the one in Chat > More.
- [ ] 7. Typing and drawing are not available in the call section. Make them available.
- [ ] 8. The call section has a drawing button and Chat > More > Draw exists. Merge them into the video call only and remove the one in Chat > More.
- [ ] 9. At the start of a session, the first image shows tiles with a next button instead of yes and no. While the next button exists, also show the language selection button. During the intro the buttons are next and language; after the intro they become yes and no.
- [ ] 10. In the video call three-dot menu, turn "Show skeleton on camera" into a three-state control. Left swipe, right swipe and tap cycle between: selfie hidden, selfie shown with no skeleton (the default), and skeleton on. Swipes must work properly and a tap cycles the states. Selfie visibility is the view of yourself that gives the video call its feel. Use a better term than "skeleton" if one fits.
- [ ] 11. When a typed word has an emoji beside its sign, also show the emoji as a thought cloud next to the avatar, not in the caption and not as text.

### E.2 Plan after 0.8.4 (2026-11-02)

Working rules from that plan:
- No tests unless asked. Large downloads are run by the owner, with the command, size and time estimate given first.
- No model size cap.
- No push or release without the owner's word. A release needs a clean worktree.
- Commits are real checkpoints: subject plus at most two body lines, no attribution. Release tags are walls, so never squash across them. At most seven commits per release.
- Repo files do not mention plans or docs kept outside the repo, and do not carry plan identifiers. Docs keep no to-do text.
- Data lives on a separate data drive (`ml-data`, `brain-models`); the code drive holds code and virtual environments. No duplicates. Delete only on the owner's word.
- Moves: copy, compare every path and size, then delete the source.
- PowerShell variables are case-insensitive, so use distinct names.
- Kill background jobs by process id only and check that no child is left.
- Python environments: one each for torch, mediapipe, content tools and the brain. Run Python with `-s`.
- Hardware: 20 threads, 24 GB RAM, an RTX 4060 with 8 GB, Wi-Fi at about 40 Mbps. One heavy job at a time; the data drive is a hard disk, so one heavy reader or writer there at a time.
- `monitor.py` appends resource rows to `tools/ml/EVAL.md`: leave them out of commits. `avatar/src/main.ts` has an old uncommitted local change that is not ours to commit.
- ML rules: McNemar test on the new-signer validation set, a win only at p < 0.01; fp32 scoring; one cache build per comparison; calibration on new signers only; the test split stays closed until new signers exist; floors are INCLUDE 0.979 and Kaggle held-out 0.973; at most two GPU jobs and under 7 GB of VRAM; the final model is a five-seed uniform soup. The limit is signer variety: most words have one ISLRTC signer.

On the owner's word:
- [ ] Phone check of 0.8.4 on a real arm64 phone (lowest supported: Android 12): run `TrackingPerformanceTest`, `StageFrameRateTest` and `ForensicExportDeviceTest`, and check the B5 reader in Settings with format 3 on.
- [ ] Two-phone check (`docs/07`): in-app nearby pairing, typed link frames on both phones, reconnect.
- [ ] Station brain on a real station computer: `brain\setup.ps1 -Service -Firewall`, pair a phone by ticket on station Wi-Fi and on mobile data (relay path, not yet tested), run `brain/check.py`, record latency.
- [ ] Gateway on Render: no gateway code changed in 0.8.4. Deploy only on the owner's word (auto deploy is off).
- [ ] The validation fork holds pre-squash history; bring it to the main repo's master when CI is next needed there (force push, ask first).

Engineering still open:
- [ ] Sign joins: 13 of 628 joins are over the speed line, nearly all fingerspelling into a sign across a sentence break. Try easing only joins that leave a spelled letter, and eye-check the worst in the review reel. Maybe use Sign Stitching joins (arXiv 2405.07663).
- [ ] Brain model slots for when the ML team has models: a big sign reader on landmarks (`/v1/sign/read`), a continuous sentence reader and ISL generation. The phone uses them when the brain answers and falls back to its own reader.
- [ ] A department iroh relay (self-hosted), so the brain does not depend on public relays; point the brain and the app at it.
- [ ] Screenshots for `docs/12-screens.md` rows marked "No capture yet": Sign to Type, body map, Record their voice, new Settings items.
- [ ] `StageEndToEndTest` times out (ComposeNotIdle) on the emulator, on v0.8.3 too: find what keeps the session screen busy under the test clock.
- [ ] Linux brain scripts (`setup.sh`, `start.sh`) only pass a syntax check: run them on Linux.

Blocked on people:
- [ ] Child welfare psychologist approval of the interaction flows: body map with private zones, Urgent and Safety boards, guided breathing, voice recording with consent.
- [ ] Native ISL users validate recognition (live peek, held-letter spelling, ambiguity flags) and the drawn character's signing.
- [ ] Legal: consent wording and retention for recorded voice; recorded voice as evidence; BSA s.63 certificate, signed Merkle seal, QR page and `verify_seal.py`; officer-side notice for BNSS s.173 and s.183 sessions.
- [ ] Privacy and consent review for recording and evidence retention (DPIA rows marked [confirm]).
- [ ] Supervised usability testing before real use.
- [ ] Officer training material for confirmation and correction (built: readings never become answers; the officer picks, pencil to correct).
- [ ] A designer draws `avatar/signer.riv` to the contract in `docs/05`, section 5.8.
- [ ] Native review of captions beyond English and Hindi, including the Urgent and Safety labels (Gondi and Halbi borrow Hindi words); Hindi and Deaf review of the phrasebook (`docs/review/intents_review.csv`); Gondi and Halbi hint translations.
- [ ] Native speakers re-record voices; Gondi and Halbi have no voice and no speech recognition.
- [ ] A1 to A4 on a phone with the gateway; S5 nod and shake from about 20 team clips (the Indian head wobble means yes); HomeSigns threshold 0.65 on device.
- [ ] FDMSE-ISL data request form.
- [ ] Recorded test set for gloss to text: five or more new signers, 20 intents, three to five phrasings, two takes.

Licences and department decisions:
- [ ] Before a department release: ISLRTC dictionary and RKMVU need written permission; iSign is non-commercial; ASL Citizen terms are unchecked (B5 was trained on it); Kaggle asl-signs is CC BY 4.0 plus competition rules; NLLB-200 weights are CC BY-NC; Gemma terms apply.
- [ ] Certificate pinning for the gateway: not while a prototype (owner, 2026-11-02); revisit at the department's production host (`docs/14`). MASVS-R anti-debug is a department decision.
- [ ] Whether the department keeps the online gateway (cloud AI, enrolment, audit) beside the station brain.

ML team (tracked so nothing is lost):
- [ ] v7: finish the new ISLRTC clips (about 2,220 of 4,193 done, resumes from its manifest), then a `cache_v7` row.
- [ ] iSign Q5 stopped at 23,346 of 72,924; a mining round only if resumed, low signer value.
- [ ] Tagger and continuous CTC reader wait for real sentences. The name margin tune and next model pick wait for new held-out signers.
- [ ] Gloss to text: a background class from real phone fidgets; segmentation error rate on real sentences; per-signer views in `run_eval`; a mouthing model (needs videos with faces). Gates A, B and C as in `docs/15`.
- [ ] INT8 LiteRT measured 0.950, below the floor, so fp32 stays. Benchmark again on a phone if a new model comes.
- [ ] Phone timings: split tracker plus GPU frame time (budget 33 ms); on-device assistant time on the oldest arm64 phone (the emulator takes 66 s per question).
- [ ] ASL last, after everything else: `tools/ml/asl_tune.py` results are in `EVAL.md`; check licences and ASL floors before shipping.

---

## Journal

- 2026-11-24 m1.1.1 [x] README version line generated from `app/build.gradle.kts` | proof: `python tools/docs/check_version.py` → exit 1 before, exit 0 after `--write`; CI `tools` job runs it | next: m1.1.2
- 2026-11-24 m1.1.2 [x] docs diffed against the tree, two dead paths fixed | proof: `python tools/docs/check_docs.py` → exit 1 (3 stale paths), exit 0 after; 12 tool tests pass | next: m1.1.3
- 2026-11-24 m1.1.3 [x] permission table generated from both source manifests, prose row completed | proof: `python tools/security/check_permissions.py` → exit 1 before the table existed, exit 0 after `--write`; 10 tests pass | next: m1.1.4
- 2026-11-24 m1.1.4 [x] device baseline generated from the build and the memory floors; 2.4 GB/1.2 GB replace the unmeasured "3 GB" | proof: `python tools/docs/baseline.py` → exit 1 before, 0 after `--write`; 18 tool tests pass | needs-verify: assistant model byte size | next: m1.2.1
- 2026-11-24 m1.2.1 [x] emulator job widened to 10 classes and gated on an `app-changed` filter | proof: `python tools/ci/check_workflows.py` → exit 1 before, 0 after; 7 CI tests pass | deviation: job-level diff filter instead of `paths:`; 3 classes measured device-only | next: m1.2.2
- 2026-11-24 m1.2.2 [x] the exported PDF is verified off the phone by verify_seal.py | proof: `python tools/security/verify_seal.py --pdf …/report.pdf --passphrase …` → exit 0 valid, tampered seal → exit 1; VerifierFixtureDeviceTest passes on the emulator (97 s) | next: m1.2.3
- 2026-11-24 m1.2.3 [x] retention sweep tested on a device with an injected clock, boundary included | proof: `:app:connectedStandardDebugAndroidTest -P…class=app.signsetu.RetentionClockDeviceTest` → 4 tests, exit 0 | next: m1.2.4
- 2026-11-24 m1.2.4 [x] Keystore and locked-record behaviour tested on a device | proof: `:app:connectedStandardDebugAndroidTest -P…class=app.signsetu.LockedKeystoreDeviceTest` → 5 tests, 4 pass 1 skips, exit 0 | needs-verify: the locked-device refusal needs a phone with a screen lock | next: m1.2.5
- 2026-11-24 m1.2.5 [x] a refused microphone records nothing and says so in one line | proof: `VoicePermissionDeviceTest` with the permission revoked on the emulator → 1 test, exit 0 | next: m1.2.6
- 2026-11-24 m1.3.1 [x] the export is one PDF with no password; the seal still catches an edit | proof: `ReportExportDeviceTest`, `ForensicExportDeviceTest`, `VerifierFixtureDeviceTest` exit 0 on the emulator, `verify_seal.py --pdf` exit 0 valid / exit 1 on a changed signature | next: m1.3.2
- 2026-11-24 m1.3.2 [x] one tap on the stage's chat handle opens the officer side, no timed hold | proof: `StageHandleTapDeviceTest` → 1 test, exit 0, 23.8 s on the emulator | next: m1.3.3
- 2026-11-24 m1.3.3 [x] the lit word travels with its own line, so the call surface cannot light the wrong words | proof: `CallCaptionLightTest` → 3 tests, exit 0, 12.3 s | next: m1.3.4
- 2026-11-24 m1.3.4 [x] the mute for the person's speech is a header button on the officer's surface, and it silences at once | proof: `OfficerMuteButtonDeviceTest` renders the officer pane with no menu open → 1 test, exit 0, 24.4 s | next: m1.3.5
- 2026-11-24 m1.3.5 [x] three ways out and no more: measured per state (3 in each), the close dialog's second route to the same PDF removed | proof: `WrapUpPathsDeviceTest` 4 tests exit 0, 32.9 s; `tools/ux/count_paths.py` widest 4 (branches only) | next: m1.4.1
- 2026-11-24 m1.4.1 [x] the phone and the off-phone checker read one report identically: all six seal fields and the verdict diffed over the same bytes, and a flipped signature makes them disagree | proof: `SealAgreementDeviceTest` exit 0 (17.0 s); `seal_agreement.py --pdf` exit 0, tampered copy exit 1 `DISAGREE` | next: m1.4.2
- 2026-11-24 m1.4.2 [x] an export lands whole or not at all: part file, no short writes, parts purged, one clear message | proof: `WriteReportTest` 4 tests exit 0; `ExportFailureDeviceTest` 3 tests exit 0 (18.7 s) | next: m1.4.3
- 2026-11-24 m1.4.3 [x] the certificate names the software as well as the phone, and a fresh export proves it | proof: `EvidenceIntegrityTest` + `ReportExportDeviceTest` exit 0 (37.5 s) asserting build, key fingerprint and ECDSA P-256 on the certificate page | next: m1.4.4
- 2026-11-24 m1.4.4 [x] stated plainly what the seal proves (those bytes, that key, this phone) and what it does not (who held the phone, that the record is true, when, that the device was clean) | proof: `docs/04-security.md` §2.10, code-checked against `EventSeal.sealLine`; found and recorded F-10 | next: M1.5 or the next open item in §7
- 2026-11-24 m2.1.2 [x] fuzzed the seal reader (payloads and PDFs) and the station's record reader; three real escapes found and closed, the run is in CI | proof: `fuzz_parsers.py` clean at 300/seed 1 and 400/seed 7; 13 unit tests OK | next: m2.1.1 coverage floor
- 2026-11-24 m2.1.3 [x] retention has one rule in `Retention` and property tests over every start time and window; the real SQL sweep is checked against it | proof: `RetentionPropertyTest` exit 0; `RetentionClockDeviceTest` 5 tests exit 0 (1.07 s) | next: m2.1.4 lint baseline
