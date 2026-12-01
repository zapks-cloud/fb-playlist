## 7.9 (shared video progress, delete button, stop on leaving the app; not device-tested)
- Shared videos keep their own stopped-at position (SharedVideos.pos, saved with the progress ticks, on pause and on Home). Opening one again resumes from it (respecting the existing "resume" setting); a finished video starts over. Home shows "stopped at m:ss". Playlists and their resume points are untouched.
- Delete: a trash button on the Home shared card and on every saved-link row, with a confirmation. Deleting removes only that saved link (no playlist is touched).
- Leaving the app (onPause/onStop) pauses the video for the native player and the embed path, saves the position and releases keep-screen-on.
- Tests: progress saved/resumed per video, finished resets, delete with cancel/confirm (card and row, last one hides the card), leaving the app pauses and saves.
- Playback, resolver and PlaylistStore unchanged.

## 7.8 (fix: full-screen landscape controls; not device-tested)
- Fix: in full screen the controls used the portrait spacing, so the seek bar and the main row sat at mid-height and only the exit button was at the bottom. Full screen now uses the same compact bottom strip as landscape (one 48dp row plus the 32dp seek strip; play stays centred; the exit button is in the row). Cause: compactForLandscape was skipped when fullscreen was true.
- Test: full-screen standalone landscape layout (seek and main row in the bottom area, play centred, no second row).
- Everything else as 7.7. Playback, resolver and PlaylistStore unchanged.

## 7.7 (player redesign, standalone shared videos, Home exit from full screen; not device-tested)
- Player: 48dp top bar (back, "Part N · name", more), fixed 16:9 video region centred, fixed dark player colours in both themes, 80% bottom scrim. The old second title block is gone (the title is in the top bar only).
- Seek bar 4dp track, 16dp thumb (24dp pressed), 13sp times #A3ABB8, a time bubble while dragging. Main row right to left: previous, back 10 s, play/pause (72dp), forward 10 s, next (48dp). Chips: repeat (left), quality (centre), parts and fullscreen (right).
- Landscape: chips join the main row, one 48dp row plus a 32dp seek strip at the bottom. Fullscreen hides the top bar, repeat, quality and parts.
- States: loading disables every control; error overlay inside the video region with the other tools visible; a single video has no next.
- Behaviour change: at the end of a part a "next" card with Skip shows for 5 s, then the next part starts (before: it started at once). Repeat-one still replays at once.
- New: blurred sides when the video is not 16:9 (a 32x18 picture of the video every 2 s while letterboxed).
- Shared videos (SharedVideos.java, own prefs key): saved separately across restarts, never in a playlist. Home shows "last shared video" with a play button and one row per other saved link; same link not duplicated; invalid text changes nothing; failed link gets a "could not play" badge and is not auto-played. PlaylistStore is unchanged.
- Fix: Home after full screen (back button, Home button) leaves full screen and is locked to portrait, even if the phone is held sideways; opening a video unlocks rotation again. The exit-fullscreen button returns to portrait and frees rotation after 1.5 s.
- Fix: Home content has bottom clearance above the + button.
- Playback, resolver, PlaylistStore.nextIndex unchanged. 148 Robolectric tests; no device, no real playback verified.

## 7.6 (single-video error copy, resume proof; not device-tested)
- Single-video errors no longer mention "next": six single-mode strings (ar/en) used when store.single; playlist copy unchanged.
- handleShare refreshes lastPos from the live player before saveProgress(), which runs before enterSingle().
- Tests: resume stored (idx 3, pos 77.5) and kept after Home; no "next" text in any single error; error actions >= 48dp.

## 7.5 (shared video plays alone; not device-tested)
- Sharing a Facebook video link to the app (Android share sheet, text/plain) plays it as a single video. It is not added to any list, and no list, resume point or finished flag is changed. The app now has two kinds of playback: a list, and one single video. With several links only the first plays, and a short message says so.
- Single video: top bar title "Shared video", no parts button, no previous/next, no "add video" in the menu. Errors show Retry (and Open in Facebook / Home) and never skip on their own. At the end it just stops. Going Home (or Back) restores the real list and its resume point. A single video is never saved: after the app is closed it is gone.
- Works when the app is already open (onNewIntent, launchMode singleTop): the new share replaces the current single video. A handled share is marked on the Intent and skipped after a recreate or state restore.
- Links go through the existing playback path unchanged (no new extraction, no story.php handling).
- Files: AndroidManifest.xml, ShareIntent.java (new), PlaylistStore.java (enterSingle/exitSingle and write guards), MainActivity.java (handleShare, onNewIntent, leaveSingle, applySingleUi), strings ar/en (single_title, share_first_only).

## 7.4 (UX specs applied on top of 7.3; not device-tested)
Baseline: 7.3 (versionCode 32), source and APK on Drive. Specs: fb-playlist-ux-specs (15 files).
- Player: bottom row 2 holds repeat, quality pill (shows only the value, "720p" or Auto), parts pill and fullscreen. Controls show on pause. 48dp touch targets, tooltips and content descriptions.
- Loading: spinner with short text, "still loading" at 4 s, retry/next buttons at 8 s and 25 s. Errors have separate wording and buttons per kind (network, embed refused, login, invalid link, resolve).
- Embed hint timeout is 8 s (README decision; older docs said 12 s). Facebook page mode stays hidden (README recommendation).
- Parts sheet: search, current part centred and marked, drag handle to reorder, swipe to remove with 5 s undo, "+" add shortcut, "Manage lists" link to Home and the lists page. Reorder is off while searching.
- Settings default quality offers Auto, 1080p, 720p, 480p, 360p, 240p (the player picks the largest available not above it, else the lowest).
- Settings: groups (playback, appearance, about), default quality row, red danger zone "reset all lists" with confirmation. Per-list reset/copy/delete stay on the lists page only (spec 08 vs 12).
- Home card: part number, stopped time, length, thin progress bar, finished and fresh states.
- Terminology unified. Tertiary text colours changed to reach 4.5:1. Text and icons on the accent fill use a dark colour in the dark theme (white was 2.9:1).
- Playback and resolver code unchanged.

## 7.3
- Home page: new floating + button at the bottom right opens Add links for the current list directly. It shows only on the home page; playback, lists and settings are unchanged.

## 3.9 (experimental, not device-tested)
- Page mode now shows the playing video only: a fixed script (assets/page_style_on.js) puts the first <video> centred on black, aspect kept, and hides the rest of the Facebook page. It runs only after the video is really playing, and backs off if a dialog is on the page or the video reports an error. Our controls, tap-to-show and 3 s hide work over it.
- New top-bar button "Facebook page view" switches the original page (captions, Facebook's own quality menu) back on and off. Quality stays Facebook's choice: the embed API has no quality control and the app shows no quality list.
- Audio: the app sets the video unmuted once playing starts and on taps. Not confirmed on a phone.
- Limits: depends on Facebook's page structure. Tested only on a local stand-in page in headless Chrome.

## 3.8 (UI polish, home page, experimental page mode; not device-tested)
- New home page at launch: title, playlist count, a "where you left off" card with Continue (resumes the saved part and position) and "Start from the first video", plus Paste link, Playlist and Settings. Nothing loads until the user taps. A home button in the top control bar returns to it. Empty state: same page with an add prompt.
- Player: soft gradient scrims instead of solid bars, round translucent buttons, larger filled play button. Video centring, status bar and 3 s auto-hide are unchanged.
- Error state: rounded card, one primary action (Play on Facebook page, experimental), then Retry / Next / Open in Facebook as text buttons. Min 48dp targets.
- Playlist sheet: rounded top corners, 56dp rows, numbered, current part highlighted.
- Includes the 3.7 page mode and the 3.6 hint-timer fix.

## 3.7 (experimental, not device-tested)
- New per-part button "Play on Facebook page (experimental)" in the error panel, for parts Facebook refuses to embed. User-tapped only. It opens that video's own Facebook page in the app WebView (https and Facebook hosts only) and reads only the first video's state (ended, paused, time, duration) with one fixed script. No bridge is given to Facebook pages, no login is attempted: a login or checkpoint page stops with a visible error and manual skip. When the video ends the app moves to the next part. The part is remembered as "page mode" so later loads use it.
- Limits: not tested on Android. Facebook's page may differ in the phone WebView, may start muted (use Facebook's own volume button), and may change at any time. Back key shows the app controls in this mode because taps go to Facebook's player.

## 3.6
- Bug: the "Facebook did not start this video" hint only started when the page sent a ready event, but Facebook's refusal page sends nothing, so users saw a spinner for 25 s with no controls. The 10 s timer now starts when loading starts, and showing any error also shows the controls so the playlist and Next are reachable. This does not make refused videos playable.

## 3.5
- Video is centred (the page used top alignment, so the video sat at the top with black below). Aspect ratio is kept, nothing cropped or stretched.
- The Android status bar (clock, battery) now hides with the controls and shows with them. The window extends under it so showing or hiding it does not move the video; the top control bar is pushed below it.

## 3.4 (consolidates 3.2 and 3.3, which were never sent to the user)
- Debug: Facebook can refuse to embed a video ("can't be embedded", copyright). That page fires no error event, so the player stayed on loading until the 25 s timeout. Now 12 s after the player is ready with nothing playing, a clear message appears with Retry, Next, and a new "Open in Facebook" button (user-tapped, only for a validated Facebook link). The 25 s timeout stays as a fallback. Playback inside the app is not possible for such videos.
- Light-theme accent contrast fix, dp paddings, clearer copy, DESIGN.md, TESTING.md.

## 3.3
- Design review pass: accent colour for the current playlist item had 2.9:1 contrast on the light theme, now 6.4:1 (new colors.xml).
- Sheet paddings were raw pixels, now dp. Added DESIGN.md.

## 3.2
- Error, paste-result and empty-state copy reviewed: errors now say what to do next, one term for adding links, no Arabic plural issue.
- Added TESTING.md (device test plan; not executed).

## 3.1
- Navigation outside Facebook is blocked, never passed to other apps.
- Mixed content blocked and content access off on both WebViews.

# What changed per file (v2 -> v3)

- MainActivity.java: rewritten. Controls hidden on open, tap overlay shows them with a fade and hides after 3 s. Playlist sheet, repeat modes, resume position, loading/error/empty states, dark/light theme, fullscreen, WebMessageListener bridge restricted to the local origin, navigation limited to Facebook hosts (others open in the browser).
- PlaylistStore.java: new. Loads assets/playlist.json, saves the list to SharedPreferences, drops duplicates, extracts links from pasted text, decides the next index for each repeat mode. Pure logic, unit tested.
- activity_main.xml: new layout. WebView, transparent tap overlay, top bar (title, playlist, add link, fullscreen, settings), bottom bar (repeat, previous, play/pause, next), error panel, empty panel, loading indicator.
- player.html: now takes the video, token and resume position from the URL, checks the URL pattern, subscribes to Facebook player events and posts them through window.fbBridge. Exposes play/pause to the native buttons.
- strings.xml (values = Arabic, values-en = English): all text, nothing hardcoded in code or layout.
- AndroidManifest.xml: icon and round icon, allowBackup=false, RTL support, INTERNET only, no cleartext.
- build.gradle (app): androidx.webkit dependency, JUnit, release signing read from keystore.properties outside the source.
- playlist.json: the original 19 parts in order, ids and titles (17-19 are share links, not verified as public).
- Icons (drawable/): Material Symbols vectors, skip/queue mirrored for RTL. Fonts: Tajawal in res/font.

## 4.0 (versionCode 13)
- New native player: the app reads the public video page itself (one request per part, no cookies, no login, no page scripts), finds the real video and audio files (FbResolver), and plays them with AndroidX Media3 ExoPlayer (Apache-2.0). No Facebook page, suggestions, or controls are shown. Only app buttons, shown on tap and hidden after 3 s.
- Quality menu lists the real renditions found, labelled by pixel size (for example 360x640, 540x960, 720x1280). Default is the highest available. There is no "Auto": no adaptive switching is implemented. The choice is remembered.
- Checks: https only, Facebook hosts for pages and fbcdn.net/facebook.com for media, manual redirects (max 4), login/checkpoint pages stop visibly, video id must match.
- If a part cannot be read: visible error with Retry, Next (manual), Facebook page mode, Open in Facebook. Never auto-skips.
- On a playback error: tries the single-file version once, then fetches fresh links once, then shows the error.
- Back while controls are shown closes the video and returns to the home page.
- Tests: FbResolverTest (7 cases, stand-in page structure with fake hosts, no real signed links).
- Not tested on a device. See TESTING.md.

## 4.1 (versionCode 14)
- Real Auto quality: the app builds an on-demand DASH manifest from the files and byte ranges found on the page (FbResolver.buildMpd, text made from validated numbers and https links only) and plays it with Media3 DASH. The player picks the quality from the measured connection speed. Auto is the default and the label says "adapts to your connection". A fixed size can still be chosen from the real list and switches live with the position kept.
- Fallback ladder, always visible at the end: adaptive -> fixed video+audio -> single combined file -> fresh links once -> error with Retry / Next / page mode / Open in Facebook.
- Fetch-ahead: when 40 s or less remain in the current part, the next playlist part only (never more) is resolved and a second player buffers at most about 8 s of it. When the current part ends, that player is used, so the next part starts without the resolve and first-buffer wait. Dropped if the user jumps elsewhere. Not done for repeat-one or the last part.
- Unverified: the manifest ranges are read from the page and have not been tested against the media files on a phone. The fallback exists for that case.

## 4.2 (versionCode 15)
- Quality labels use a left-to-right isolate so Arabic layout cannot reverse them. Portrait sizes read width x height, for example 720x1280.

## 4.3 (versionCode 16)
- Cause of part 5 opening Facebook's page on the phone: earlier versions saved "play on Facebook page" per link and that saved choice sent the part to page mode before native was tried. Page mode is now per session only, the saved list is cleared at start, and native is tried first for every part.
- Quality button is always shown in native mode. When a video offers only one file, the dialog says so. The dialog title shows the mode (Adaptive / Fixed (fallback) / Single file).
- Errors now end with a short diagnostic tag, for example [http 429], [no media for this video], or [Fixed (fallback): ERROR_CODE_...]. No URLs or tokens.
- Bottom progress bar with times, drag to seek; -10 and +10 second buttons.
- 4.3 revision 2: seek math moved to SeekMath and covered by tests (jump clamping at 0 and just before the end, bar/position conversions, clock text); page-mode choice check moved to PlaylistStore.pageModeFor and tested (native first unless chosen this session). The saved-list deletion at start uses Android preferences and is not unit tested.

## 5.0 (versionCode 17)
- Named lists: a dedicated "My lists" page (from the start page). Create, rename, copy links, add links and delete are only there, inside each list's menu. Each list has its own links and resume point. Opening a list shows it on the start page.
- Migration: the existing list becomes "Main list" with all links and its resume point. The old stored list is kept as a copy. Dark mode, repeat and quality settings are not touched.
- Settings moved to their own full-screen page (from the start page). The player page only has video and playback controls: home, parts list, quality, full screen, repeat, previous, play, +/-10 s, next.
- The add-links button and the copy/reset buttons are gone from the player and settings pages. "Reset to the 19 default parts" was removed, because with several lists it could overwrite a named list by mistake.
- Double tap on the left half of the video seeks back 10 s, on the right half forward 10 s, with a short +10/-10 mark on that side. Physical sides, not flipped in Arabic. One tap still shows or hides the controls (in the native player it waits about 300 ms to tell a single tap from a double tap).
- 5.0: the list menu has "Reset to default parts" (confirmation names the list, replaces its links and resume only; cancel changes nothing).

## 6.0 (versionCode 18)
- New native UI from the supplied design: splash, player with controls (16:9 video, info, progress, controls, repeat pill, next card), immersive mode, playlist sheet, add-video sheet with link check, empty state, error/stop state, settings page, lists page, sheets for list menu, confirmations and quality. Design tokens as theme attributes (dark and light).
