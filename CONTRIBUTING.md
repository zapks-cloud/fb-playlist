# Contributing

Thanks for helping. Bug reports, ideas and pull requests are welcome.

## Report a bug
Open an issue with the template. Include the app version (Settings > About), your Android version, the kind of link
(Facebook or YouTube) and the exact error text the app shows. Do not post private links or account details.

## Pull requests
1. Fork and create a branch from `main`.
2. Keep the change focused. One fix or feature per pull request.
3. Run `./gradlew testDebugUnitTest lint` and make sure it passes.
4. Update `CHANGELOG.md` under an `Unreleased` heading.
5. Strings go in both `values` (Arabic) and `values-en`. Keep touch targets at 48 dp and give every icon button a content description.

## Code style
Java 8 source level (core library desugaring is on), 4 spaces, no wildcard imports, small methods, comments only where the reason is not obvious.

## Commit messages
Short imperative summary, for example `Fix back key during loading`. Reference an issue number when there is one.
