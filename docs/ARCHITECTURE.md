# Architecture

FB Playlist is a single-activity Android app (`MainActivity`) with plain Java and no UI framework beyond AndroidX.

| Part | Files | Role |
|------|-------|------|
| UI | `MainActivity`, `Rows`, `res/` | Home, lists, player, settings, sheets. Built in code from the design tokens in [DESIGN.md](DESIGN.md). |
| Storage | `PlaylistStore`, `SharedVideos`, `KnownShares` | Lists, resume points, standalone shared videos (SharedPreferences, JSON). |
| Facebook | `FbResolver`, `StoryPost` | Resolves a Facebook video link to playable renditions (video + audio) on the phone. |
| YouTube | `YtNative`, `assets/yt.html` | Resolves YouTube streams with several client identities, then NewPipeExtractor; the embedded player is the fallback. |
| Playback | AndroidX Media3 ExoPlayer (+DASH) | Plays the resolved renditions, quality switching, preloading the next part. |
| Updates | `Updater`, `UpdateReceiver` | Reads an HTTPS manifest, verifies and installs a newer APK. |
| Policy | `PlaybackPolicy`, `SeekMath`, `ShareIntent` | Small pure helpers covered by unit tests. |

## Playback flow
1. A list item (or a shared link) is classified as Facebook or YouTube.
2. The resolver runs on a background thread and returns renditions or a typed error.
3. The player starts at the saved position. When the item ends, the next one is resolved while the current one is still playing.
4. On a resolver error the UI shows the error kind with Retry, Next and an "open in the original app" action. Nothing is skipped silently.

## Tests
Robolectric tests render the real `MainActivity` (Arabic RTL and English, 360 dp and 412 dp, light and dark) and
check the states in [TESTING.md](TESTING.md). Real playback and gestures need a device.
