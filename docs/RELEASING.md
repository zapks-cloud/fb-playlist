# Releasing

1. Update `versionCode` and `versionName` in `app/build.gradle` and add the release to `CHANGELOG.md`.
2. Put the signing details in `keystore.properties` next to `gradlew` (never commit it):
   ```
   storeFile=/absolute/path/to/release.p12
   storePassword=...
   keyAlias=fbplaylist
   keyPassword=...
   ```
   Every release must use the same key, otherwise Android refuses to install it over the previous version.
3. `./gradlew testDebugUnitTest lint assembleRelease`
4. Verify the signature: `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`
5. Rename to `fbplaylist-<version>.apk`, create `SHA256SUMS.txt` (`sha256sum fbplaylist-<version>.apk`).
6. Tag `v<version>` and create a GitHub Release with the APK and `SHA256SUMS.txt`; paste the changelog section as release notes.
7. Update `update.json` (versionCode, versionName, apkUrl, sha256, notes) so the in-app updater offers the new version.
