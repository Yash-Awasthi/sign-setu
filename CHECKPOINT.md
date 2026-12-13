# Checkpoint, 14 Dec 2026 (second pass)

Branch `call-flow-and-hardening` on origin (`Yash-Awasthi/sign-setu`), not merged to master. The 200 working commits are squashed into eight; the unsquashed history is the local branch `backup/pre-squash-1214`. The parked emoji board and caption work is merged in by hand;
its branch and checklist are retired, with what is still open listed below.

## Done in this pass

- d925903: fingerprint lock and app pinning are off by default, including before settings load.
- 18760e9: the call's emoji keyboard beside the picture cards (Emoji | Pictures); a picked emoji fills the caption.
- f34b7b5: Typing and Drawing open on the call over any panel except a sign read-back; chat > More loses Pictures
  and Draw (`Tool.DRAW` removed, so the officer can no longer ask for a drawing from the chat).
- 4931aa8: during the introduction the footer's second row is Next, Language, water, food; a language pick switches
  the session at once (the finder keeps its 5 s settle). After the introduction the row is Yes, No, water, food.
- e62b9e7: emoji typed with a line show as a thought cloud beside the character's head (`ThoughtCloud.kt`); the
  caption and the signs keep only the words.
- 1027373: officer menu "Their camera": Hidden, Selfie (default), Skeleton. Tap steps right and wraps, a sideways
  swipe moves one step. Hidden keeps the camera reading behind an invisible, untouchable window.
- af7fdd7: the one-line caption pieces are gone; `CaptionLineDeviceTest` checks the wrapped caption.
- 52c25cb: the emoji sheet covers 70% and clears the gesture bar; its backdrop is a plain tap.
  `TalkBackPassTest` and `TouchTargetsDeviceTest` pass.
- 0e24c14: `StageEndToEndTest` tearDown no longer hides its setup error.
- 5f40c62: emoji suggestions match card labels in the subject's language too, and keep the typed word
  (`EmojiSuggestDeviceTest`).
- 5f25405: a new session opens straight on the call; a stand-in (call backdrop and the character's last picture)
  replaces the blank frame. Call up at about 350 ms after Start session, from about 700 ms plus a crossfade.
- cc09ee9: picture categories in even rows of four. 3b61d38: with a panel open the camera window shrinks to the
  character's area instead of covering the panel.

## Known bugs

- Device tests still failing, not re-run in this pass unless named above:
  - `StageFrameRateTest`: "frames were drawn: 0".
  - `SkeletonOverlayDeviceTest`: "a person is found" fails.
  - `LockedKeystoreDeviceTest.aKeystoreKeyThatNeedsAuthenticationRefusesToWorkWithoutIt`: no
    UserNotAuthenticatedException on this phone.
  - `ReportExportDeviceTest`: a ligature in "qualified" breaks the certificate page's text match.
  - `VoicePermissionDeviceTest`: "the permission is back" fails.
- `connectedAndroidTest` uninstalls the app afterwards and wipes its data and camera grant. Run it with
  `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` to keep the phone's sessions.
- With the camera on the ceiling, the sign reader logs "App's reading" guesses into the chat.
- When the phone voice reads English while the caption shows a translation, no spoken word is lit; the signed word is.

## Open work

- Framing sweep: no text or icon outside its box on any screen at 1080x2424 (home, chat, call, board, settings,
  saved sessions, second screen, tour).
- Auto mode end to end.
- The lit caption word: Hindi checked on the phone; English, Urdu (right to left) and three-line captions are not.
- Water is a glass everywhere: sweep the emoji picker, cards, suggested chips and chat for 💧, 🚰 and 🌊.

## Working notes

- adb is not on PATH; use `<sdk.dir from local.properties>\platform-tools\adb.exe`. The app id is `in.signsetu`
  (`in.signsetu.nearby` for the nearby flavour).
- `adb shell input text` cannot type Devanagari; check Hindi input through a device test.
- The RMX5061 (Android 16) refuses permission grants from adb and has no "Disable permission monitoring" option.
  Camera tests use the app's own grant (`ensureCameraGranted`): allow the camera in the app once, and keep it by
  running device tests with `leaveApksInstalledAfterRun=true`.
- The avatar bundle builds with `npm run build` in `avatar/` (needs the VC++ x64 runtime, now installed).
- Card pictures: edit `content/symbols`, then `python tools/content/build_content.py --only <id>`; `--check` must pass.
- A stale release Kotlin cache once showed false "Conflicting declarations" in StageFooter.kt;
  `:app:compileStandardReleaseKotlin --rerun` cleared it.
- `installNearbyDebug` gives a fresh first-run install beside the main app without touching its data.
