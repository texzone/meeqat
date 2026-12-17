# Meeqat (ميقات)

Meeqat calculates prayer times on your Android device and schedules alarms that follow each day's prayer windows. It includes a Qibla compass, a Hijri calendar, and home screen widgets.

[Download Meeqat for Android](https://github.com/texzone/meeqat/releases/latest)

![Meeqat prayer timelines and alarm editor](docs/screenshots/meeqat-gallery-primary.png)

## Install on Android

1. On Android 8.0 or later, download the `.apk` file from the latest release.
2. Open the APK. If Android asks, allow your browser or file manager to install it.
3. Open Meeqat. Allow location access, search for a city offline, or enter coordinates. If you close setup without a selection, Meeqat uses Makkah.
4. Open **Settings → Alarm permissions** to set the permissions for alarms and notifications.

Open **Settings → App updates → Check for updates** to check the GitHub releases for `texzone/meeqat`.

## Features

- Calculate prayer times offline with 14 calculation methods. Find your city in the built-in database or use your device location.
- Set alarms before a prayer ends, at a percentage of the prayer window, or relative to the prayer start. Choose the next Fajr or Islamic midnight as the end of the Isha window.
- Choose a built-in Athan or chime, or import audio from your device.
- Use the Qibla compass and view 13 months of prayer times. Export the timetable as CSV or PDF, or sync it with the Android calendar.
- Choose a 2 × 2 next prayer widget, a 4 × 1 countdown widget, or a 4 × 2 daily schedule. Meeqat uses HTTPS for optional GitHub update checks and includes no analytics.

![Meeqat Qibla compass, timetable, and lock screen alarm](docs/screenshots/meeqat-gallery-features.png)

[Today at Maghrib](docs/screenshots/meeqat-today-maghrib.png) · [Today at Isha](docs/screenshots/meeqat-today-isha.png) · [Alarms](docs/screenshots/meeqat-alarms.png) · [Alarm editor](docs/screenshots/meeqat-rule-editor.png) · [Qibla](docs/screenshots/meeqat-qibla.png) · [Timetable](docs/screenshots/meeqat-calendar.png) · [Lock screen alarm](docs/screenshots/meeqat-alarm-ringing.png)

## Home screen widgets

![Prayer countdowns](app/src/main/res/drawable-nodpi/widget_strip_preview.png)

The 4 × 1 widget shows the next start of each prayer in 24-hour time. The gold timer below each time counts down to that start. A gold line marks the next prayer. **+1** means tomorrow. The 4 × 2 schedule includes sunrise and keeps today’s times visible. The 2 × 2 and 4 × 2 widgets change their sky with the current prayer period.

To change an alert, reminder, or time offset, go to **Settings → Sound & notifications** and select a prayer.

## Build from source

Install JDK 21 and the Android SDK Platform 35. Meeqat uses Kotlin and Jetpack Compose.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## Automated GitHub releases

Push a new stable version tag. GitHub Actions builds from the tagged commit, runs tests and lint, verifies APK alignment and signing, and publishes the APK with its SHA-256 checksum. To supply release notes, add `.github/releases/<tag>.md` to the tagged commit.

The release workflow uses four Actions secrets (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`). Keep a secure backup of the key and use the same key for every release so Android can install updates over earlier releases.

## License

Meeqat uses the [MIT License](LICENSE). See the [third-party notices](THIRD_PARTY_NOTICES.md) for bundled libraries, data, fonts, and audio.
