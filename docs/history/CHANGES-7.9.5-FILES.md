# 7.9.3 to 7.9.5 changed files (7.9.4 display fix + 7.9.5 add/list flow)
7.9.4: a portrait video uses the whole window (no blurred 16:9 sides).
7.9.5: the Home + sheet adds by what is pasted; lists open numbered with their own menu.

- app/src/main/java/com/zaid/fbplaylist/MainActivity.java:
  7.9.4: tallVideo(), applyLayout and fitSurface give a portrait native video the whole window (fit, never cropped or stretched; no blur).
  7.9.5: showAddSmart() (Home + and "add first video"): one link goes to the shared-video store and plays (same path as a shared link); several links create a new auto-named list ("قائمة N"), make it current, add the links and open it.
  7.9.5: Home list cards open the list page (numbered videos: edit/delete per link, "Play this list" button); that page has a top-bar menu (listActions: add video, rename, copy, reset, delete) that reopens with fresh state (refreshAfterListChange). Playback, resolver and PlaylistStore are unchanged.
- app/src/main/res/values/strings.xml and values-en/strings.xml: 6 new strings for the add sheet (subtitle, two button labels, two status lines, auto list name).
- app/src/test/java/com/zaid/fbplaylist/ScreenShots.java: smartAdd (one link plays, several make a list), listPageActions (menu, delete from the page), tallVideoFillsWindow (QA render).
- app/src/test/java/com/zaid/fbplaylist/PlayerStatesTest.java: portraitVideoUsesTheWholeWindowAndLandscapeKeepsTheRegion.
- app/build.gradle: versionCode 43, versionName 7.9.5.
