# 7.9.3 to 7.9.4 changed files
Request: a portrait (9:16) video must use the whole screen; the blurred sides came from the app's fixed 16:9 video region, not from the video.

- app/src/main/java/com/zaid/fbplaylist/MainActivity.java: new tallVideo() (native video, started, portrait video on a portrait screen). applyLayout gives such a video the whole window instead of the 16:9 region; fitSurface still fits it by its own aspect (no crop, no stretch), turns the blur off for it (plain black bars if the phone is taller than 9:16), and re-runs applyLayout when the state changes.
  Landscape videos, loading/error panels, full screen and the embed path keep the 16:9 region as before. Playback, resolver and PlaylistStore are unchanged.
- app/src/test/java/com/zaid/fbplaylist/PlayerStatesTest.java: new test portraitVideoUsesTheWholeWindowAndLandscapeKeepsTheRegion (portrait fills the window, landscape and loading keep 16:9). Existing tests unchanged.
- app/src/test/java/com/zaid/fbplaylist/ScreenShots.java: new QA render tallVideoFillsWindow (before/after frames).
- app/build.gradle: versionCode 42, versionName 7.9.4.
