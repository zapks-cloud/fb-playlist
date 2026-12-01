# 7.10.0: YouTube links
- youtube.com/watch, youtu.be, /shorts, /live, /embed links are accepted anywhere a Facebook link was (add, paste, share from YouTube app, lists, standalone).
- Plays in YouTube's official embedded player (assets/yt.html, IFrame API). Our controls: play/pause, +-10 s, double-tap seek, previous/next, repeat, auto-next, resume position, stop when leaving the app.
- Not available for YouTube: quality picker (YouTube decides), seek-bar dragging.
- Videos with embedding disabled show an error with "Open in YouTube".

# 7.10.1: in-app update page (Settings > App update)
- Reads an https JSON manifest {versionCode, versionName, apkUrl, sha256, notes}, downloads the APK to the app's private cache, checks SHA-256, package name, newer versionCode and the same signing certificate, then hands it to Android's PackageInstaller. Android always shows its own install confirmation, and the first time asks for the "install unknown apps" permission for this app.
- The manifest link is pasted in the update page (not built in); no hosting is chosen yet.
