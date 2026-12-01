# Device test plan (not yet run: no Android device was available to the builder)

JVM unit tests and lint pass. Everything below needs a real phone with Android System WebView updated.

| # | Case | Steps | Expected |
|---|------|-------|----------|
| 1 | First play | Fresh install, open app | Part 1 loads, controls hidden, tap shows them, hide after 3 s |
| 2 | Auto-advance | Seek near end of part 1 | Part 2 starts when part 1 really ends |
| 3 | Unavailable part | Paste a private or deleted video link | Visible error with Retry and manual Next, no auto-skip |
| 4 | Paste many | Paste text with 5 links, 2 duplicates | Added 3, ignored 2, order kept |
| 5 | Resume | Play 30 s, close app, reopen | Resumes near 30 s |
| 6 | Repeat modes | Cycle none, list, one | Icon and behaviour match; list wraps at end |
| 7 | Rotation / fullscreen | Rotate, toggle fullscreen | Playback resumes at saved position |
| 8 | No network | Airplane mode, open | Error state, no crash; Retry works after reconnect |
| 9 | Non-Facebook link | (dev only) any off-Facebook navigation | Silently ignored, no other app opens |
| 10 | Export | Settings, copy list, paste in notes | All links present |
| 11 | RTL / English | Switch phone language | Layout mirrors, strings switch |
| 12 | TalkBack | Enable TalkBack | Every button announces its Arabic label |
| 13 | Embed-refused video | Play a part Facebook refuses to embed (for example part 5 reported on the user's phone) | After about 12 s a message appears with Retry, Next, Open in Facebook; no endless spinner; Open in Facebook opens that part in the Facebook app or browser |
| 14 | Centre and status bar | Play a portrait video, do not touch | Video centred vertically and horizontally; no clock or battery bar; tap shows controls and status bar together, both hide after 3 s; video does not move |
| 15 | Page mode | On a refused part tap the page-mode button | Facebook's page loads, video starts (maybe muted), at the end the app goes to the next part; login page shows an error with Next; back key shows controls |

## 4.0 device checks (not yet run on a phone)
1. Part 1..N plays natively with sound (video and audio are two files merged by Media3).
2. Quality menu shows only real sizes; switching keeps the position.
3. VP9 decode on the phone; if it fails the app should fall back to the single file.
4. Video ends: next part starts. Back with controls shown: home page.
5. Part that needs login: visible stop with manual skip.
6. Links expire: resume after a long pause re-fetches.

## 7.4: rendered screens (Robolectric, real MainActivity)
`ScreenShots` / `ScreenShots412` run the real activity under Robolectric (native graphics, Arabic, 360dp and 412dp) and write PNGs to /tmp/shots: home card states, loading steps (0 s, 4 s, 8 s), all five error kinds, player controls, parts sheet (start and mid-list), settings, danger confirmation, default-quality sheet, lists page. They also check: cancel keeps lists, confirm resets all lists, removing parts keeps the playing index. Not covered: drag and swipe gestures, TalkBack, long-press tooltips, real playback, real device. Run: `./gradlew testDebugUnitTest`.
Contrast: dark theme uses dark text (#04111F) on the accent #2E9BFF (about 6.6:1); light theme keeps white on #0B5CBF (6.4:1).
