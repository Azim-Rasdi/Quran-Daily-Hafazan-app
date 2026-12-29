# Daily Hafazan

An Android app for memorising the Quran every day: listen, test, go on. With the mushaf, recitations and revision. The text and translations work without internet.

## Releasing a version

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` and merge it into `main`.
2. Publish a release on GitHub from `main`, with a tag that ends with the same version, such as `v1.0`. The app itself asks GitHub for the latest release and compares that number with its own.
3. The workflow **Release APK** tests, builds and signs the app and attaches the APK to the release.

For a published release without an APK: Actions, Release APK, Run workflow. Leave the tag empty for the latest release.

It needs two repository secrets (Settings, Secrets and variables, Actions):

- `HAFAZAN_KEYSTORE_BASE64`: the signing key file as base64 text
- `HAFAZAN_KEYSTORE_PASSWORD`: its password

The key itself never goes into this repository. Without the same key, a new version cannot update the installed app.
