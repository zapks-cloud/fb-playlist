# Security policy

## Supported versions
Only the latest release receives fixes.

## Reporting a vulnerability
Please do not open a public issue for a security problem. Use GitHub's private vulnerability reporting
(Security tab > Report a vulnerability). You will get a first answer within a few days.

## Notes on the app's design
- The JavaScript bridge only accepts messages from the app's own local origin (`androidx.webkit` WebMessageListener); `addJavascriptInterface` is not used.
- Only canonical Facebook and YouTube video URLs reach a player page. Other navigation is ignored.
- In-app updates are accepted only over HTTPS and only when SHA-256, package name, a newer `versionCode` and the signing certificate all match.
- Release APKs are signed with a private key kept outside the repository.
