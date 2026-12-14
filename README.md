# Consigliere

An Android app for hosting the tabletop game Mafia. Deal roles, run the night,
resolve votes and keep an archive of games. All game features work offline.

## Updates

Open **Settings → About** to check for updates, choose a channel or switch off the
automatic check. Update notifications are optional. The check contacts the public
[GitHub releases](https://github.com/rstrlnkv/Consigliere/releases) API without
an account. GitHub receives ordinary network request details. Players, games and
archives stay on the device.

Stable shows stable releases. Beta includes Beta and Stable. Dev includes all
three. Your choice stays in place after an update. A Dev or Beta badge describes
the installed app. Stable has no badge. Only compatible newer builds with a signed
update record are offered. You choose whether to open the release page, download
the APK and install it. Export your archive before updating.

On Android 10+, optional automatic APK downloads use only connections Android
marks as unmetered. In **Settings → About**, you can cancel a download or save
the verified APK to **Downloads** for manual installation through Android.
Saving manually can use metered data if the APK still needs downloading.

### Moving from 0.2.1 or a debug build

Version 0.3.0 introduces a dedicated signing certificate. A build signed with
a different key cannot update the old installation in place. Before removing
anything, use **Settings → Export data** in the old app. Keep a second copy
of the JSON outside the app. Test the import on a spare device and check the
players, archive and custom roles. If you cannot verify the backup, keep the
old installation and contact the author.

After confirming the backup, install the new APK on a clean device and use
**Settings → Import data**. Import replaces the club on that device. Device
preferences are separate from the archive. Later official Dev, Beta and
Stable builds use one signing certificate and update the same installation.

## Build and check

Use a full Git clone, JDK 21 and the Android SDK for API 37. A local build uses the
Git count. A distribution build can use a higher reserved number bound to its
source, branch and version. Set `ANDROID_HOME` to your SDK directory or put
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

Use a separate test device for debug builds. An APK signed with a different
certificate cannot update an existing installation. Uninstalling erases local data.

## Licence

The project is [all rights reserved](LICENSE). See [NOTICE](NOTICE.md) for the
terms of the bundled fonts and [SECURITY](SECURITY.md) for private vulnerability
reporting.
