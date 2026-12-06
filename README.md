# Consigliere

An offline Android app for hosting the tabletop game Mafia. Deal roles, run the night,
resolve votes and keep an archive of games.

## Build and check

Use a full Git clone, JDK 21 and the Android SDK for API 37. The build derives its
number from Git history. Set `ANDROID_HOME` to your SDK directory or put
`sdk.dir=/path/to/sdk` in the gitignored `local.properties`. The project includes
the Gradle wrapper.

```bash
./gradlew test lint
./gradlew :app:assembleDebug
```

The debug APK is copied to `builds/consigliere-<version>-<build>-debug.apk`.

## Install on a device

Consigliere requires Android 8.0 or later. With a device or emulator connected,
use the serial from `adb devices`:

```bash
ANDROID_SERIAL=your-device-serial ./gradlew :app:installDebug
```

## Licence

The project is [all rights reserved](LICENSE). See [NOTICE](NOTICE.md) for the
terms of the bundled fonts and [SECURITY](SECURITY.md) for private vulnerability
reporting.
