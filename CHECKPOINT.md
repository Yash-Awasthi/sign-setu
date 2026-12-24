# Checkpoint, 14 Dec 2026 (third pass)

Branch `call-flow-and-hardening` on origin (`Yash-Awasthi/sign-setu`), not merged to master. This pass's commits are
local until pushed.

## Done in this pass

- b0d6bc9: nothing is read from the camera without a person in view. `FramePipeline` passes landmarks and cues on
  only once a body and a face agree on the head (`PersonGate`, held 2 s while the body stays, so a face hidden by
  signing hands keeps the person). The cause: on a bare ceiling the trackers reported a ghost body or hand on 70 of
  90 frames, and `BowDetector` needs only a body, so a ghost bow was proposed as Namaste. `SplitTracker` also kept the
  last face forever; it now clears a face it no longer finds. `PersonGateDeviceTest`: ceiling, ghost bow, real signer.
- 0d18a43: `StageEndToEndTest`'s fake body had every point on one spot; it now has a person's shape.
- 0181fa0: the failing device tests.
  - `ReportExportDeviceTest`: report Latin runs are drawn without `liga`, `clig`, `calt` and `ccmp`, so "fi",
    "SHA-256" and "05:39" copy and search as text. Other scripts keep their shaping.
  - `LockedKeystoreDeviceTest`: the key is time-bound (1 s); a key for every use opens its cipher by design.
  - `SkeletonOverlayDeviceTest`: tracked at timestamp 1; the GPU probe already spent 0.
  - `VoicePermissionDeviceTest`: skips where adb can revoke but not grant (this phone), instead of leaving the app
    without its microphone. It reads stderr to tell.
  - `StageFrameRateTest` passes as it is.
- Auto mode run end to end on the phone with no change needed: timed advance, re-ask, skip after no answer, pause
  when the chat opens, resume, wrap-up, the two closing steps, then "No more suggested items".
- d1406b0: when the phone voice reads typed English under a translated caption, its word lights the caption word with
  the same words.json entry (`spokenInCaption`). English, Urdu (right to left) and three-line captions checked on the
  phone and light correctly.
- 4d6e234: framing sweep at 1080x2424 (density 476, 363 dp wide) over home, chat, More, menu, call and its panels,
  board, settings, saved sessions, second screen and tour. Only the chat header cut text; the language now shows as
  its own name over the English one, each shrinking to fit.
- 61d9548: drop, droplets, tap, crossed tap and wave are off the emoji keyboard and suggestions
  (`WATER_LOOKALIKES`); cards and chips already draw a glass.

- 352b2a6: help matches the app: tour steps 2 and 8, the menu and ending pages, and the report pages (reports have no
  password). `StringParityTest` fails if help names a removed control again.
- 8e2454d: the asking sign lights the closing "?" with its word ("brother?"), in English and translated captions.
- 3ff50de: once answered, the character reacts and rests; react's end no longer restarts the question, and the idle
  hint does not run. `StageEndToEndTest.anAnsweredQuestionIsNotSignedAgain` reads the motions sent to the character
  (`AvatarViews.lastMotion`); it fails without the fix.

- b35f7b4: a motion's finish is ignored once the stage has asked for the next, so a question ending as it is answered
  cannot cancel the react.
- c648987: the stage cuts in instead of crossfading; the 220 ms fade showed the officer's page (drafts and notes too)
  through it. Likely the one-frame doubled "water" seen in a caption.
- 72b76bf: `VoicePermissionDeviceTest` refuses the microphone through a wrapped context instead of revoking it (a
  revoke kills the test process on the emulator and cannot be undone on the realme), so it now runs everywhere.
  `TouchTargetsDeviceTest` no longer measures grid rows scrolled half out of view (failed at 1080x2424).

Full device suite on the phone at the end: 155 tests, no failures, 1 skip (no-screen-lock case). 650 unit tests.
The emulator (`signsetu_px9`) needs `-gpu host`: with the GPU off the nod test times out, at HEAD too.

- Report PDFs copy and search every script as its letters. Android hands Skia glyph ids without the text, so
  conjuncts, pre-base vowel signs and joined Arabic had no Unicode. Lines in Indic or Arabic script are now drawn as
  outlines (`drawLines`), and the PDFBox pass writes their text invisibly over them (render mode 3, visual order,
  stretched to the line) with the phone's own Noto fonts (`PdfTextLayer.kt`). Latin lines stay real text.
  `ReportExportDeviceTest.everyScriptCopiesOutAsItsLetters` (Hindi, Urdu, Tamil, Bengali, mixed) fails without it.
  Selection covers a whole line rather than single letters; emoji in such a line are not in its copied text.

Full device suite on the phone after it: 156 tests, no failures, 1 skip (no-screen-lock case).

## Known bugs

None open.

## Standing decisions

- The station link stays on iroh/QUIC: improve it, do not migrate it (docs/18-station.md). It exists so a phone can use a
  remote computer with a stronger sign model.

## Open work

- Typed text has no offline translation outside Hindi, so an Urdu session shows typed English as it is.

## Working notes

- adb is not on PATH; use `<sdk.dir from local.properties>\platform-tools\adb.exe`. The app id is `in.signsetu`
  (`in.signsetu.nearby` for the nearby flavour).
- `adb shell input text` cannot type Devanagari; check Hindi input through a device test.
- The RMX5061 (Android 16) refuses permission grants from adb, and taps injected on a permission dialog do nothing.
  Camera tests use the app's own grant (`ensureCameraGranted`): run device tests with
  `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` to keep it and the phone's sessions.
- The phone is 1264x2780 at density 476 (a user override). For a 1080x2424 sweep: `wm size 1080x2424`, then
  `wm size reset`.
- Starting a session ends any unfinished one into Saved sessions; tapping a saved session reopens it.
- Uiautomator does not see the call caption; read it from screenshots.
- Commit messages from PowerShell 5.1 lose their line breaks with `-m`; write the message to a file and use `-F`.
- The avatar bundle builds with `npm run build` in `avatar/` (needs the VC++ x64 runtime, now installed).
- Card pictures: edit `content/symbols`, then `python tools/content/build_content.py --only <id>`; `--check` must pass.
- A stale release Kotlin cache once showed false "Conflicting declarations" in StageFooter.kt;
  `:app:compileStandardReleaseKotlin --rerun` cleared it.
- `installNearbyDebug` gives a fresh first-run install beside the main app without touching its data.
