# 7.9.1 to 7.9.2 changed files
Bug: closing a full-screen shared video went to Home, then Home rotated back to portrait and started the saved playlist's video ("Part 19") instead of staying on Home.

- app/src/main/java/com/zaid/fbplaylist/MainActivity.java: onConfigurationChanged returns early when the Home panel is showing. Before, after Home restored the playlist, the rotation called go(idx, lastPos) and started it.
  Playback, resolver and PlaylistStore are unchanged; rotation during a video behaves as before.
- app/src/test/java/com/zaid/fbplaylist/PlayerStatesTest.java: new test closingAFullScreenSharedVideoReturnsHomeAndDoesNotStartAnotherVideo (playlist set aside, shared video full screen, back to Home, rotation does not call go). It fails without the fix. Existing tests unchanged.
- app/build.gradle: versionCode 40, versionName 7.9.2.
