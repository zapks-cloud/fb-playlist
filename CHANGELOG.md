# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and versions follow [Semantic Versioning](https://semver.org/) (`MAJOR.MINOR.PATCH`; Android `versionCode` increases with every release).
The detailed per-build notes of the early 3.x to 7.9 builds are in [docs/history](docs/history).

## [7.13.1] - 2026-12-23
### Changed
- Free playback now sends the exact Facebook Lite identity the reference app used (the `FBAN/EMA` app marker with the Arabic locale), instead of the reconstructed one, so the page comes back public and the traffic is counted inside the free Facebook offer.

## [7.13.0] - 2026-12-23
### Added
- Free playback (Facebook Lite), on by default and switchable in Settings: the page is asked for as the Facebook Lite app, which gets the public page instead of a login wall, and the video and audio files are played from the Lite video front (the same CDN host under its `z-m-` name), which the carrier counts inside the free Facebook offer.
- If that path fails, the same video is fetched again and played over normal data, so a blocked or changed Lite path shows the video rather than an error. Turning the switch off does the same thing deliberately.

## [7.12.1] - 2026-12-23
### Fixed
- The in-app update now shows a real progress window while it works: a bar, the percentage and the megabytes moved, updating about eight times a second, then "downloaded, preparing the install" while the verified file is handed to Android. It closes when the system's own install screen opens.
- Before this, the download only wrote a percentage into a line of text on the update page, and on a fast connection the page was gone before that line changed, so the update looked like it did nothing until Google's panel appeared.

## [7.12.0] - 2026-12-23
### Added
- Every video now shows its own picture: a small rounded thumbnail at the start of each row in a list, on the shared-video card and on the continue-watching card on Home, so a link can be recognised without opening it.
- The picture is read from the same public page the player reads (its `og:image`, then the thumbnail data the page carries), saved once on the phone under the video's own key and reused, so it is not downloaded again on every screen.
- Rows paint immediately with a neutral placeholder and fill in when the picture arrives; the list never waits, never reorders and never shows an error. A video whose picture cannot be read keeps the placeholder and is tried again after six hours, and again whenever the video is played.

## [7.11.0] - 2026-12-23
### Changed
- YouTube is gone from the app: the embedded player, the optional YouTube sign-in, the phone-side YouTube extractor and every screen, setting, string and asset that existed only for it. The app plays Facebook videos only.
- A YouTube link left in an older playlist now shows a plain message that YouTube links are no longer supported, with Next and Home, instead of failing or hanging.
- Facebook: the page reader also accepts the `hd_src`, `sd_src`, `playable_url` and `playable_url_quality_hd` fields, and when the page's data names no file at all it falls back to the first progressive MP4 address on Facebook's CDN found in the page.
- Media requests now send the Facebook Referer, and the signed files are still read fresh on every play (nothing is cached).

## [7.10.19] - 2026-12-01
### Changed
- Embedded YouTube player: the iframe takes no pointer events at all, and the black cover returns for 1.8 s after every pause, seek or buffering, when YouTube shows its own buttons again.
- The embed starts 3 s before the saved position, so the muted start period is replayed once the picture shows (a fresh video loses its first seconds).

## [7.10.18] - 2026-12-01
### Changed
- Rotating the phone no longer reloads a playing YouTube video; it only re-lays it out and keeps playing.
- Sound and picture now start together (the embed starts muted and is unmuted and rewound to the start when the picture is shown).
- YouTube start: if the embed has not started after 14 s it restarts itself once before showing an error.
- The 6-hour shortcut to the embed now also applies when the phone-side player fails during playback.

## [7.10.17] - 2026-12-01
### Changed
- YouTube: after the phone-side chain fails once, the app goes straight to the embedded player for 6 hours (no more ~10 s wait first).
- The loading spinner stays until the first picture is shown, instead of a black screen.
- The YouTube player keeps the full screen and never moves; the controls float over it instead of pushing it.
- The first start waits until YouTube's own start overlay has gone before the picture appears.

## [7.10.16] - 2026-12-01
### Changed
- Embedded YouTube player: the black cover now stays for the first 2.5 seconds of playback, when YouTube shows its own buttons and logo.
- A small diagnostic line at the bottom of the embedded player shows the version, the player state, whether the cover is on and the tap count (temporary).

## [7.10.15] - 2026-12-01
### Added
- Embedded YouTube player: a working seek bar with position and duration (drag to jump).
### Changed
- A transparent layer takes every touch over the embedded player, so YouTube's own pause icon, share, watch-later, "More videos" and logo no longer appear on a tap. A tap shows or hides the app's controls.
- The app's controls (and the status bar) fade after a few seconds in YouTube playback too.
- Known limit: YouTube draws its own soft backdrop beside vertical videos inside the embed; it has no setting to turn it off.

## [7.10.14] - 2026-12-01
### Changed
- The update prompt is a sheet in the app's own style (accent badge, version, notes card, Update and Later buttons).
- YouTube player in landscape or full screen: the status bar hides until the controls show.
- No blurred side bars beside a video that is not 16:9: plain black.
- Embedded YouTube player: black panels hide YouTube's own title, channel, share, watch-later, "More videos" and logo while paused and for the first seconds of playback.

## [7.10.13] - 2026-12-01
### Changed
- When signed in from Settings > YouTube account, stream lookup now sends that session (cookies and SAPISIDHASH) to YouTube, and the error detail says whether a session was used.

## [7.10.12] - 2026-12-01
### Added
- On launch the app checks for a new version in the background and offers it in a dialog (Update / Later).
### Fixed
- An update address saved by 7.9.x (the retired manifest repository) no longer hides new releases.

## [7.10.11] - 2026-12-01
### Fixed
- Settings > YouTube account: the sign-in page never opened (the dialog was built but not shown). It now opens.
### Changed
- The sign-in page shows each step (tap, account list, token) and the reason when a step fails.

## [7.10.10] - 2026-12-01
### Changed
- YouTube: two more client identities are tried before NewPipeExtractor and the embedded player.
### Project
- Source published on GitHub. Release APKs are attached to GitHub Releases with a SHA-256 checksum file.

## [7.10.2 - 7.10.9] - 2026-11-30 to 2026-12-01
### Changed
- YouTube playback moved from the embedded player to native Media3 playback: streams are resolved on the phone
  (several YouTube client identities, then NewPipeExtractor), with the quality picker, and the embedded player
  stays as the last fallback.
- The in-app updater has a built-in manifest address.
- Per-build notes for these releases were not recorded.

## [7.10.1] - 2026-11-30
### Added
- In-app update page (Settings > App update). It reads an HTTPS JSON manifest, downloads the APK to private cache and
  checks SHA-256, package name, a newer `versionCode` and the same signing certificate before handing it to Android.

## [7.10.0] - 2026-11-30
### Added
- YouTube links (`watch`, `youtu.be`, shorts, live, embed) in lists and as standalone videos, played in YouTube's embedded player.

## [7.9] - 2026-11-26
### Added
- Shared videos keep their own playback position and have a delete button.
### Fixed
- Playback stops when the app is left; back never starts another video.

## [7.7] - 2026-11-26
### Added
- Player redesign with a compact bottom control strip, standalone shared videos, exit from full screen to Home.

## [7.5] - 2026-11-25
### Added
- Sharing a Facebook video link to the app plays it as a single video outside any list.

## [7.4] - 2026-11-25
### Added
- 15 UX specifications applied: loading and error states, 48 dp targets, tooltips and content descriptions.

## [4.0] - 2026-11-24
### Added
- Native Media3 playback of resolved Facebook streams with a quality menu.

## [3.0] - 2026-11-24
### Added
- First version: Facebook embedded player in a WebView with native controls and auto-advance.
