# CI and releases

Use JDK 21, Python 3.11+, Android SDK 37.0 / 37.2 and Build Tools 37.0.0.
Configure `ANDROID_HOME` or ignored `local.properties` with `sdk.dir`.

```sh
python3 -m unittest discover -s scripts -p 'test_release.py'
python3 scripts/release.py check
./gradlew --no-daemon --stacktrace --continue -PunsignedRelease=true :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:verifyDebugApkNativeLibs :app:verifyReleaseApkNativeLibs
```

CI builds both variants, verifies native library packaging, and uploads reports
and the main application debug APK. It requires no release signing secrets.
HyperOS Bridge is built and released in its
[independent repository](https://github.com/nyakang/nyaterm-hyperos-bridge).
Historical releases containing both APKs remain available and are not changed.

For a release, update `nyaterm.versionName` and increment `nyaterm.versionCode`,
add a nonempty dated CHANGELOG section, and validate using
`python3 scripts/release.py check --tag v<version>`. The tag must exactly match
versionName. Pushing that tag triggers verification, signing and publication.

Configure the GitHub `release` environment with `ANDROID_KEYSTORE_BASE64`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`.
Retain the existing application signing certificate for in-place upgrades.
For local signed builds, use ignored `sign.properties` or environment variables
`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, and pass
`-PrequireReleaseSigning=true`. Never commit signing files or credentials.

Release CI runs Build Tools 37.0.0 `apksigner verify --verbose`, then packages only
`nyaterm-<version>.apk`, `SHA256SUMS` and release notes. It also retains the app's
R8 mapping as a workflow artifact. `scripts/release.py package` checks metadata;
it must only be run on already signature-verified APKs.
Published releases are not overwritten; failed draft publication may be retried.
Protocol changes must follow the [Bridge notification contract](bridge-notification-protocol.md).
