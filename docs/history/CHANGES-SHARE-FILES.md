# Share-to-play: cumulative affected files against 7.4 (as delivered), build 7.6 (versionCode 35)

Playback function: MainActivity.go(int i, double resumeAt), line 464 of MainActivity.java. handleShare (line 253) calls go(0, 0) at line 264 after store.enterSingle(). go() itself is unchanged from 7.4.

1. app/src/main/AndroidManifest.xml
   Adds an ACTION_SEND text/plain intent filter so the app appears in the Android share sheet.
   Sets MainActivity to launchMode singleTop so a share while the app is open arrives in onNewIntent.
2. app/src/main/java/com/zaid/fbplaylist/ShareIntent.java (new)
   Pulls Facebook links out of the shared text (linksFrom, linksFromText) using the existing link rules; no new extraction.
   isFreshShare and an EXTRA_HANDLED flag stop the same share intent from replaying after rotation or relaunch.
3. app/src/main/java/com/zaid/fbplaylist/PlaylistStore.java
   Adds the in-memory single flag with enterSingle(url, title) and exitSingle(); the shared video is never added to a list.
   While single, save, setResume, setDuration and setFinished do nothing, so the saved list and its resume point stay untouched. nextIndex is unchanged.
4. app/src/main/java/com/zaid/fbplaylist/MainActivity.java
   onNewIntent (246) and handleShare (253) take the share: refresh lastPos from the live player, saveProgress(), enterSingle, then go(0, 0). leaveSingle (281), applySingleUi (292) and singleErrorText (268) handle exit, single-mode UI (no parts, previous or next, no "add video") and error wording.
   showHome leaves single mode first; playback stops at the end of a single video; only the first link of a multi-link share plays (toast share_first_only).
5. app/src/main/res/values/strings.xml (Arabic)
   Adds single_title, share_first_only and six single-mode error strings (no "next" wording).
   Playlist error strings are unchanged.
6. app/src/main/res/values-en/strings.xml (English)
   The same eight keys in English, so nothing is hardcoded.
   Keys match the Arabic file one to one.
7. app/src/test/java/com/zaid/fbplaylist/ShareIntentTest.java (new)
   Pure store tests: single mode blocks all saves, exit restores the list, resume and nextIndex are unaffected.
   Link extraction and the already-handled guard are covered.
8. app/src/test/java/com/zaid/fbplaylist/ShareFlowTest.java (new)
   Robolectric tests with the real MainActivity: share while open, resume stored before single mode (idx 3, pos 77.5) and kept after Home.
   Single errors never say "next", every visible error action is at least 48dp, playlist copy is unchanged.
9. app/src/test/java/com/zaid/fbplaylist/ScreenShots.java
   Adds the singleVideo render (controls, loading, errors) at 360dp, 412dp, landscape and light theme.
   Existing renders are untouched.
10. app/build.gradle
   7.4 was versionCode 33; now versionCode 35 and versionName 7.6.
   Signing config unchanged.
11. CHANGES.md
   Adds the 7.5 and 7.6 entries on top of 7.4.
   Notes that nothing was device-tested.

Not in 7.4 originally: ShareIntent, handleShare and the share filter did not exist, so they were built here.
