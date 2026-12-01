# 7.7 to 7.9 changed files
7.9 edits: MainActivity.java (playStandalone resumes from the saved position, saveProgress stores it per shared video, confirmDeleteShared, delete buttons, onPause/onStop stop playback); SharedVideos.java (pos, setPos, remove); activity_main.xml (delete button on the card); drawable/ic_delete.xml (new); strings ar/en (4 new); tests PlayerStatesTest and ScreenShots; build.gradle; CHANGES.md.
7.8 edit: compactForLandscape also in full screen. (each with a 2-line explanation)
Playback entry point is unchanged: MainActivity.go(int, double) (resolver/ExoPlayer code untouched). New functions in MainActivity: handleShare/playStandalone/refreshSharedCard (shared videos), showSeekBubble, compactForLandscape, startNextCountdown/cancelNextCountdown, leaveFullscreenState/releaseOrientationLock.

- app/src/main/java/com/zaid/fbplaylist/MainActivity.java: player layout logic (16:9 region, top bar, states, 5 s next card, seek bubble, landscape compaction, blur, fullscreen-to-Home orientation fix) and the standalone shared-video flow with the Home rows.
  Playback, resolver and PlaylistStore calls are unchanged.
- app/src/main/java/com/zaid/fbplaylist/SharedVideos.java (new): separate store (own key, max 50, newest first, no duplicates, failed flag); does not touch PlaylistStore.
  Every saved link can be played from Home.
- app/src/main/java/com/zaid/fbplaylist/ShareIntent.java (new, from 7.5): reads shared text and keeps valid Facebook links only.
  Same link extraction as before; nothing new.
- app/src/main/java/com/zaid/fbplaylist/PlaylistStore.java: single-video mode guards from 7.5 only (no change in 7.7).
  nextIndex untouched.
- app/src/main/AndroidManifest.xml: share-sheet entry (text/plain) from 7.5.
  No change in 7.7.
- app/src/main/res/layout/activity_main.xml: new player layout (top bar, seek strip, main row, chip groups, error overlay, next card, Home shared rows, bottom clearance).
  Colours and sizes follow DESIGN.md and the spec.
- app/src/main/res/drawable/bg_ctl_*.xml, bg_err_panel.xml (new): fixed dark circle/pill/accent/error backgrounds for the player.
  They look the same in both themes.
- app/src/main/res/drawable/bg_scrim_bottom.xml, seek_progress.xml, seek_thumb.xml: 80% scrim, 4dp track, 16dp thumb growing to 24dp when touched.
  Accent #2E9BFF.
- app/src/main/res/values/colors.xml, styles.xml: fixed player colours (#F5F7FA, #A3ABB8) and the control button style.
  Contrast 4.5:1 or better.
- app/src/main/res/values/strings.xml and values-en/strings.xml: every new text (Arabic default, English in values-en).
  No hardcoded text in code or layout.
- app/build.gradle: version 7.7 (code 36), same applicationId and signing.
  Update-compatible by signature, package and version only until tried on a device.
- tests: PlayerUiTest, PlayerStatesTest, ErrorFontTest, SharedVideosTest, ShareFlowTest, ShareIntentTest (new) and ScreenShots (edited, labelled QA frame).
  Existing tests are unchanged apart from the isShown() check in the single-error test.

Limits: no device test; real playback, gestures, TalkBack, WebView/ExoPlayer and the blur (PixelCopy) were not exercised.
