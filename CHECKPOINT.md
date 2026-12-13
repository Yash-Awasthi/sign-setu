# Checkpoint, 14 Dec 2026

Branch `fix/lifecycle-leaks`, no upstream, not pushed. Unfinished emoji board and caption work from 30 Nov is parked on
`park/emoji-caption-1214` (commit 20b6266), with the user checklist `TODO-user-30nov.md`.

## Done in this checkpoint

- 36b2fe9: one 3D avatar view per process, moved between screens; a cached picture of the character shows until the
  model draws; shaders compile before it shows.
- 37f7d7d: lint clean (unused stage strings removed, `cancelBondProcess` NewApi suppressed).
- 120955b: session database opens with its raw key; launch to home went from about 1.8 s to 0.8 s on the RMX5061.
  Old files are re-keyed once (`session.db-rawkey` marks it).
- e2924fc: one-page setup; officer chat drops the build line, puts the mode toggles on one "Show as" row, shows Send
  only once there is something to send, and suggests emoji for the word being typed (`EmojiSuggest`, `assets/emoji.txt`).
- 82d53b8: the caption lights the word being spoken (phone voice by word, clips by playback position) and lights
  translated captions as they are signed.
- a554c89: water is a glass card everywhere (`content/symbols/sign-setu/water.svg`).

## Known bugs

- 12 device tests fail, the same 12 before and after this checkpoint:
  - `CaptionLineDeviceTest` (4): the RMX5061 refuses `GRANT_RUNTIME_PERMISSIONS` to the shell; enable "Disable
    permission monitoring" in developer options, or grant the camera in the test differently.
  - `TalkBackPassTest.everyStageStateInEveryLanguageAnnouncesItself`: on the EXPRESS state a full-screen control with
    only a Close action has no spoken label.
  - `TouchTargetsDeviceTest.everyPersonActionSitsInTheReachRule`: 5 of 148 stage actions are outside the reach rule.
  - `StageEndToEndTest`: fails in setup, then `tearDown` hits an uninitialised `db` (StageEndToEndTest.kt:90).
  - `StageFrameRateTest`: "frames were drawn: 0".
  - `SkeletonOverlayDeviceTest`: "a person is found" fails.
  - `LockedKeystoreDeviceTest.aKeystoreKeyThatNeedsAuthenticationRefusesToWorkWithoutIt`: no
    UserNotAuthenticatedException on this phone.
  - `ReportExportDeviceTest`: sealing key check on the certificate page fails (a ligature in "qualified" breaks the
    text match).
  - `VoicePermissionDeviceTest`: "the permission is back" fails.
- Session screen: about 300 ms of blank screen right after Start session.
- Emoji suggestions for Hindi typing (card label to emoji) are not yet checked on a device.
- When the phone voice reads English while the caption shows a translation, no spoken word is lit; the signed word is.

## Open work (user checklist, `TODO-user-30nov.md` on the parked branch)

- Call: Typing and Drawing tiles open (item 7); one picture board on the call, remove chat > More > Pictures (6);
  drawing only on the call, remove chat > More > Draw (8).
- Stage intro footer: Next and language during the intro, then Yes and No (9).
- Three-dot menu: three-state camera skeleton toggle, tap and swipe, default selfie without skeleton (10).
- A typed word with an emoji shows the emoji as a thought cloud beside the avatar's head (11).
- Framing sweep: no text or icon outside its box on any screen at 1080x2424 (1, 2.2).
- Auto mode end to end (5).
- Parked emoji board: finish it and fix `TalkBackPassTest.kt:81` and `TouchTargetsDeviceTest.kt:111` (no `onEmoji`).

## Working notes

- adb is not on PATH; use `<sdk.dir from local.properties>\platform-tools\adb.exe`.
- The avatar bundle builds with `npm run build` in `avatar/` (needs the VC++ x64 runtime, now installed).
- Card pictures: edit `content/symbols`, then `python tools/content/build_content.py --only <id>`; `--check` must pass.
- A stale release Kotlin cache once showed false "Conflicting declarations" in StageFooter.kt;
  `:app:compileStandardReleaseKotlin --rerun` cleared it.
- `installNearbyDebug` gives a fresh first-run install beside the main app without touching its data.
