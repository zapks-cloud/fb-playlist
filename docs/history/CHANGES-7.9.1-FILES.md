# 7.9 to 7.9.1 changed files
Bug: the user left the app while "Loading part 1" was shown; when the load finished it started playing in the background.

- app/src/main/java/com/zaid/fbplaylist/MainActivity.java: new flag `bg` (set in onPause, cleared in onResume). startNative now calls setPlayWhenReady(!bg), so a native load that finishes in the background stays paused.
  onPlayerEvent "started"/"continued" (embed) and pollPage (page mode) pause again if bg is true. Resolver, ExoPlayer setup and PlaylistStore are unchanged.
- app/src/test/java/com/zaid/fbplaylist/PlayerStatesTest.java: new test loadFinishingAfterLeavingTheAppStaysPaused (leave while loading, load completes, stays paused; after returning, normal play works). Existing tests unchanged.
- app/build.gradle: versionCode 39, versionName 7.9.1.
