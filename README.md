# Meeqat (ميقات) — Private Android Prayer Times & Native Alarm Clock

Meeqat is a clean-room, strictly private, offline-first Android prayer times and daily auto-updating native alarm clock app built with Kotlin and Jetpack Compose.

## Highlights
- **Celestial Architectural Craft UI:** Living sky hero shifting across all 6 prayer periods with subtle 8-pointed Girih geometric filigree, shaded lunar phase, parallax night stars, and bundled SIL OFL typography (`Cormorant Garamond`, `Amiri`, `Plus Jakarta Sans`).
- **Multi-Rule Native Android Alarm Clock:** Powered by `AlarmManager.setAlarmClock()`, `USE_FULL_SCREEN_INTENT`, and `AudioAttributes.USAGE_ALARM` (bypasses silent/Doze, survives reboots & Direct Boot, auto-updates every day with zero duplicate alarms). Supports unlimited Room-backed rules per prayer across 3 timing modes:
  - `x` minutes before prayer ends (safely clamped on short windows)
  - `p%` of prayer window elapsed (DST-safe UTC epoch math)
  - `±m` offset from prayer start (e.g. Suhoor / Tahajjud)
  - Configurable Isha window end (**Next Day's Fajr** or **Islamic Midnight**)
- **100% Offline Prayer & Location Engine:** Batoul Apps `adhan2` (12 standard + Jordan & Edmonton regional methods, Tehran, Umm Al-Qura Ramadan +30m rule, Shafi/Hanafi, 3 high-latitude rules, `SunnahTimes`), bundled 34,295-city offline GeoNames SQLite database, and AOSP `LocationManager` (zero Google Play Services, zero Firebase, zero analytics).
- **Qibla Astrolabe, 13-Month Timetable & Widgets:** Full-screen brass-and-obsidian Qibla astrolabe compass with haptic alignment, CSV/PDF export, Android `CalendarContract` sync, custom device audio import (SAF), Reliability Health Check, and Jetpack Glance home-screen widgets.
- **Isolated HTTPS-Only GitHub Releases Self-Updater:** Checks your public or private GitHub repository (`api.github.com` allowlist, cleartext disabled, Android Keystore AES-256-GCM encrypted PAT for private repos, SHA-256 checksum & APK package verification).

## Building Locally
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## Install on Android

Download the APK from the [latest release](https://github.com/texzone/meeqat/releases/latest). Meeqat requires Android 8.0 or later. Open the APK and allow your browser or file manager to install apps if Android asks. In Meeqat, open **Settings → Reliability Health Check** to set the permissions for alarms and notifications.

## Automated GitHub Releases

Push a stable version tag (`git tag v1.0.1 && git push origin v1.0.1`). GitHub Actions builds from the tagged commit, runs tests and lint, and publishes the signed APK and its SHA-256 checksum. To supply release notes, add `.github/releases/<tag>.md` to the tagged commit.

The release workflow uses four Actions secrets (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`). Keep a secure backup of the key and use the same key for every release so Android can install updates over earlier releases.

## License
MIT License — see [`LICENSE`](LICENSE) and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
