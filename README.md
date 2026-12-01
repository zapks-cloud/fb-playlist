<div align="center">

# FB Playlist

**A clean Android player that turns a list of Facebook and YouTube video links into one continuous playlist.**

[![Build](https://github.com/zapks-cloud/fb-playlist/actions/workflows/build.yml/badge.svg)](https://github.com/zapks-cloud/fb-playlist/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/zapks-cloud/fb-playlist?display_name=tag&sort=semver)](https://github.com/zapks-cloud/fb-playlist/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/license-GPLv3-blue.svg)](LICENSE)
![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white)

</div>

<p align="center">
  <img src="docs/screenshots/home_with_lists.png" width="19%" alt="Home with lists">
  <img src="docs/screenshots/player_controls.png" width="19%" alt="Player controls">
  <img src="docs/screenshots/parts.png" width="19%" alt="Parts sheet">
  <img src="docs/screenshots/lists.png" width="19%" alt="Lists page">
  <img src="docs/screenshots/settings.png" width="19%" alt="Settings">
</p>

## Why

Series and multi-part videos are posted as dozens of separate links. FB Playlist lets you paste them once,
keeps them in named lists, and plays them back to back with nothing around the video: no feed, no
suggestions, no page chrome.

## Features

**Playback**
- Plays each video in the app's own Media3 player and starts the next part when one ends.
- Quality picker (up to 1080p) with an **Auto** mode; the next part is preloaded so playback does not stop.
- Double-tap right or left side to seek +10 s / -10 s. Thin progress line, controls appear on tap and hide by themselves.
- Resume from where you stopped, repeat modes (off, list, one), full screen and landscape layouts.
- Playback stops when you leave the app.

**Library**
- Multiple named lists, per-list link management (rename, edit, delete, reorder, search in parts).
- Paste many links at once: duplicates are ignored, order is kept. One link opens as a standalone video.
- Share a link from another app straight into FB Playlist.
- Copy a list to the clipboard as a backup.

**Interface**
- Native Android UI, dark by default with a light theme, Arabic (RTL) and English.
- Video first: the video is centred at full size and controls overlay it without resizing.
- 48 dp touch targets and content descriptions on every control.

**Sources**
- Facebook video and reel links (`facebook.com/share/v/...`, `fb.watch`, watch and reel URLs).
- YouTube links (`watch`, `youtu.be`, shorts, live, embed), resolved on the phone with
  [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), with YouTube's embedded player as fallback.

## Install

1. Open the [latest release](https://github.com/zapks-cloud/fb-playlist/releases/latest) on your phone.
2. Download `fbplaylist-<version>.apk` and check its checksum against `SHA256SUMS.txt` if you like.
3. Open the file. Android asks you to allow installs from your browser or file manager once.
4. If Google Play Protect asks to scan the app, tap **Scan app**.

New versions install over the old one and keep your lists, because every release is signed with the same key.
You can also check for updates inside the app: **Settings > App update**.

**Requirements:** Android 7.0 (API 24) or newer, and an up-to-date Android System WebView.

## Known limits

- Private, age-restricted and login-only videos cannot be played without an account.
- Facebook refuses to embed some videos; the app shows a clear error with Retry, Next and Open in Facebook.
- YouTube may answer "sign in to confirm you are not a bot" on some networks (mobile carriers and VPNs in
  particular). The app tries several client identities and then the embedded player; when all are refused it
  says so instead of spinning. This depends on YouTube and the network, not on the app.
- `facebook.com/.../story.php` links are not converted automatically.

## Build from source

Requirements: JDK 17, Android SDK platform 34 and build-tools 34.

```bash
git clone https://github.com/zapks-cloud/fb-playlist.git
cd fb-playlist
echo "sdk.dir=/path/to/Android/sdk" > local.properties

./gradlew assembleDebug            # debug APK in app/build/outputs/apk/debug
./gradlew testDebugUnitTest lint   # unit tests (Robolectric) and lint
```

Release builds are signed with a private key that is not in this repository. See
[docs/RELEASING.md](docs/RELEASING.md).

## Project layout

```
app/src/main/java/com/zaid/fbplaylist/   Activity, resolvers, stores, updater
app/src/main/assets/                     Player pages and scripts
app/src/main/res/                        Layouts, strings (ar, en), fonts, icons
app/src/test/                            Robolectric UI and unit tests
docs/                                    Design notes, test plan, release process, history
```

More: [Architecture](docs/ARCHITECTURE.md) · [Design notes](docs/DESIGN.md) · [Test plan](docs/TESTING.md) ·
[Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

## Credits and licenses

FB Playlist is free software under the [GNU GPL v3](LICENSE).
Third-party components: [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPLv3),
AndroidX Media3, WebKit and RecyclerView (Apache-2.0), Tajawal font (SIL OFL 1.1), Material Symbols (Apache-2.0).
See `app/src/main/assets/licenses/`.

FB Playlist is an independent project. It is not affiliated with, endorsed by or sponsored by Meta or Google.
Facebook and YouTube are trademarks of their owners.
