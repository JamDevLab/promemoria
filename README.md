<div align="center">

<img src="docs/icon.svg" width="96" alt="">

# ProMemoria

### Private reminders with a real alarm

**English** · [Deutsch](README.de.md)

[![Release](https://badgen.net/github/tag/JamDevLab/promemoria?label=release)](https://github.com/JamDevLab/promemoria/releases/latest)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-blue)](LICENSE)
[![CI](https://github.com/JamDevLab/promemoria/actions/workflows/ci.yml/badge.svg)](https://github.com/JamDevLab/promemoria/actions/workflows/ci.yml)

</div>

ProMemoria is an Android app that reminds you of tasks and medication, once or on a schedule. It rings like an alarm clock and repeats up to 12 times if you do not answer, also after a reboot. By default the lock screen only says that something is due, not what.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Today">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="Alarm">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="History">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="New reminder">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="200" alt="All entries">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="200" alt="Stock">
</p>

> **Note:** ProMemoria is a reminder aid, not a medical device. Do not rely on it alone for critical medication. See [Disclaimer](#disclaimer).

## Features

- **Schedules**: one-off, daily, on weekdays, monthly, yearly or every n days, with several times per day.
- **Alarm or notification**: full-screen alarm or plain notification, repeated every few minutes until you confirm, at most 12 times. An alarm sounds for up to 10 minutes each time. Each reminder can have its own sound or only vibrate.
- **Medication**: dose, stock with a refill warning, and "repeat X hours after confirmation".
- **Just this once**: tap an entry to postpone or skip it, or to change its time, dose, amount or note.
- **Pause**: stop a reminder until a date, for example during a holiday.
- **History**: rate, streak and average delay, a searchable list of all entries, and CSV export.
- **Templates**: start new reminders from your own presets with custom fields.
- **Widgets and shortcuts**: three home screen widgets, plus shortcuts on the launcher icon.
- **Look**: light, dark or system theme, four preset colors or your own.
- **Languages**: English and German.

## Privacy

- No internet permission, no account, no ads, no tracking.
- Your data stays in the app's private folder and is not part of Android's cloud backup. It leaves the phone only when you export a file or move to a new device with Android's device-to-device transfer.
- Reminders are hidden on the lock screen by default. You can give each one a cover name or show it openly.

## Quick start

Requires Android 9 (API 28) or newer.

1. Download `ProMemoria-X.Y.Z.apk` from the [latest release](https://github.com/JamDevLab/promemoria/releases/latest) and open it on the phone. Android asks once whether your browser or file manager may install apps.
2. Open **Settings → Reliability**, allow what is missing and run the test alarm.
3. Create your first reminder with **+**.

To check the download, get `SHA256SUMS.txt` from the same release and run `sha256sum -c SHA256SUMS.txt`. Updates install over the existing app and keep your data.

## Reliable alarms

Some phone makers (Xiaomi, Samsung, OnePlus and others) stop background apps aggressively. Turn battery optimization off for ProMemoria and run the test alarm on your own device. [dontkillmyapp.com](https://dontkillmyapp.com) lists the steps per maker.

The app schedules only the next alert of each reminder as an exact alarm. When it fires, the following one is planned before the alert is shown. A reboot, an app update or a change of clock or time zone plans everything again, and so does a daily check at 00:05.

## Development

Requirements: JDK 17 and the Android SDK (platform 36).

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

### Screenshots and graphics

The screenshots are rendered on the JVM from demo data, no phone needed. They are written to `.tools/shots/` (German) and `.tools/shots/en/` (English); copy the ones you need to `fastlane/metadata/android/`.

```sh
./gradlew testDebugUnitTest -Pscreenshots --tests '*DesignShotsTest*' --rerun
SHOTS_LANG=en ./gradlew testDebugUnitTest -Pscreenshots --tests '*DesignShotsTest*' --rerun
node tools/make-social.mjs   # docs/social-preview.png, needs Node 22 and Chrome
```

### Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, name the section in both changelogs after the version and add `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`.
2. Push the tag `vX.Y.Z`. The release workflow runs the tests, signs the APK and publishes it with checksums and the changelog section.

The workflow needs the repository secrets `SIGNING_KEYSTORE_BASE64` and `SIGNING_STORE_PASSWORD`. Local release builds read `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) and use the debug key without it.

## Contributing

Issues and pull requests are welcome, see [CONTRIBUTING.md](CONTRIBUTING.md). Please report security issues privately as described in [SECURITY.md](SECURITY.md).

## AI assistance

This project was developed with the help of AI tools (Claude by Anthropic). The maintainer set the requirements, made the design decisions and reviewed and tested the results.

The code is covered by automated tests (`./gradlew testDebugUnitTest`) but has not been independently audited. Review it yourself, or have it reviewed, before using it for critical medication. Please report bugs as an issue and security vulnerabilities privately (see [SECURITY.md](SECURITY.md)).

## License

ProMemoria is licensed under the [Apache License 2.0](LICENSE) (Apache-2.0). Copyright (C) 2026 JamDevLab. Third-party components: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

### Disclaimer

The software is provided without warranty (Apache-2.0, sections 7 and 8). ProMemoria is not a medical device and gives no medical advice. An alarm can fail, for example when the battery is empty, the phone is off or the system stops the app. Follow the instructions of your doctor or pharmacist, and keep a second reminder for medication you must not miss.
