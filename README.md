# Meeqat (ميقات)

Meeqat calculates prayer times on your Android device and schedules alarms that follow each day's prayer windows. It includes a Qibla compass, a Hijri calendar, and home screen widgets.

[Download Meeqat for Android](https://github.com/texzone/meeqat-android/releases/latest)

![Meeqat prayer timelines and alarm editor](docs/screenshots/meeqat-gallery-primary.png)

## Install on Android

1. On Android 8.0 or later, download the `.apk` file from the latest release.
2. Open the APK. If Android asks, allow your browser or file manager to install it.
3. Open Meeqat. Allow location access, search for a city offline, or enter coordinates. If you close setup without a selection, Meeqat uses Makkah.
4. Tap **Settings** in the bottom bar. Open **Alarm permissions** to set the permissions for alarms and notifications. If any required alarm permission is missing (or reset by Android after an app update), Meeqat reminds you on **Today** and posts a notification with direct actions to grant each missing permission.

To open the 13-month timetable, tap the calendar icon at the top of **Today**. Each row shows the Gregorian day and the Hijri day. A gold heading marks each Hijri month. The timetable and its PDF and CSV exports use your Hijri calendar method and day correction. Tap **Back** to return to **Today**.

Open **Settings → App updates → Check for updates** to check the GitHub releases for `texzone/meeqat-android`.

## Today themes

Open **Settings → Themes**. Choose **Lakeside** or **Architecture**, then tap a miniature screen to select a layout. The arrows preview the seven scenes with your local prayer times. Meeqat saves the artwork and layout separately.

- **Seven times** shows the daily schedule. Tap the list to open the details.
- **Swipe up** shows the current prayer and a countdown. Swipe up once or tap **All prayer times** to see all seven times on the bottom half of the screen. Swipe up again or tap **Swipe up for advanced options** to open the full schedule. You can try both steps in **Themes**.

In the schedule, choose a day, adjust alerts or tap a prayer to open **Alarms**. Tap the date for the Hijri calendar. The Qiyam scene starts at the last third of the night. It does not turn on an alarm.

Both themes work offline. Today and the live wallpaper share 14 individually redrawn scenes, exported at 1,440 × 3,200 pixels. The theme picker loads smaller previews. Turn off **Living sky** to keep the night scene throughout the day.

## Features

- Calculate prayer times offline with 14 calculation methods. Find your city in the built-in database or use your device location.
- Set alarms before a prayer ends, at a percentage of the prayer window, or relative to the prayer start. Choose the next Fajr or Islamic midnight as the end of the Isha window.
- Choose a built-in Athan or chime, or import audio from your device.
- Use the Qibla compass and view 13 months of prayer times. Export the timetable as CSV or PDF, or sync it with the Android calendar.
- Choose a 2 × 2 next prayer widget, a 4 × 1 countdown widget, or a 4 × 2 daily schedule. Meeqat uses HTTPS for app updates and optional wallpaper downloads from GitHub. It includes no analytics.

![Meeqat Qibla compass, timetable, and lock screen alarm](docs/screenshots/meeqat-gallery-features.png)

[Today at Maghrib](docs/screenshots/meeqat-today-maghrib.png) · [Today at Isha](docs/screenshots/meeqat-today-isha.png) · [Alarms](docs/screenshots/meeqat-alarms.png) · [Alarm editor](docs/screenshots/meeqat-rule-editor.png) · [Qibla](docs/screenshots/meeqat-qibla.png) · [Timetable](docs/screenshots/meeqat-calendar.png) · [Lock screen alarm](docs/screenshots/meeqat-alarm-ringing.png)

## Alarms and notifications

Open **Alarms**. Tap a profile to set and enable the first alarm for each of the five prayers. You can tap the highlighted profile again to turn those alarms back on. Profiles keep your days, repeat intervals and sounds. They leave Sunrise, Qiyam and extra alarms unchanged. If you paused all alarms, Meeqat asks before resuming them.

Open **Alarms → Default settings** to choose the days for all alarms. Turn on **Repeat alarm** to set the interval in minutes. It starts at five minutes. Tap **Apply to all alarms** to replace the days and repeat intervals for existing alarms and set the defaults for new alarms. You can then edit an individual alarm. Notifications have separate settings.

| Profile | Alarm time | Example with Fajr at 5:30 and sunrise at 7:00 |
| --- | --- | --- |
| Punctual | 15 minutes after the prayer starts | 5:45 |
| Balanced | Halfway through the prayer window | 6:15 |
| Delayed | After 80% of the window | 6:42 |

New installs start with **Punctual**, all alarm switches off, and no early Fajr reminder. Upgrades keep your saved times until you choose a profile. The Fajr window ends at sunrise. For Isha, choose the end of the window in **Sounds & options**.

- **Skip next** — Tap this button under an enabled alarm to skip the date shown, including its repeats. Tap **Undo** before that time to restore it. Other alarms, Athan alerts and reminders keep their schedules.
- **Edit a profile** — Tap a time. Adjust the preset value or select **Measure from** to change how Meeqat calculates the time. Tap **Save alarm**. Meeqat highlights a preset only when all five first alarm times match it.
- **Replace a profile** — Meeqat asks before replacing custom times. Tap **Undo** to reverse up to five recent profile changes in the current session. Editing a first alarm time clears this history.
- **Optional alarms** — Sunrise appears above Fajr. Qiyam appears after Isha. Tap **Qiyam** to set an alarm at the start of the last third of the night, or select **Measure from → Before Fajr**. Qiyam repeats stop at Fajr. Use **+** for an extra alarm.
- **Notification** — Tap the bell for the prayer. You can turn on a notification, an early reminder, or both. These switches work independently of the alarm.
- **Sounds** — Open **Sounds & options** to set the default alarm and notification sounds. To override one, tap a prayer time or bell and choose a sound. Select **Use default** to follow the default again. To import audio, open **Settings → Sound & notifications**.
- **Repeats** — Turn on **Repeat alarm** or **Repeat notification**. Enter the interval in minutes and tap **Apply**. For an alarm, also tap **Save alarm**.

**Acknowledge** stops the selected series for this prayer. You can also acknowledge a pending repeat on the **Alarms** screen. **Snooze** delays the next ring. Unanswered alarms follow your configured ring duration (default 1 minute, completing the final loop for shorter chimes, playing the full recording, or playing a trimmed clip). Repeats leave a quiet gap before ringing again and stop at the end of the prayer window. The next scheduled prayer keeps its settings. Early reminders occur once.

### Alarm backgrounds and snooze options

Open **Settings → Alarm settings**. The preview shows the full-screen alarm. Choose **Prayer theme** to use the scene for each prayer from your selected theme. Use **Preview prayer** to check another scene. Choose **Classic** for the original dark background. **Choose photo** imports a private copy. **Choose live wallpaper** opens the Night Skies gallery. These choices leave your phone wallpaper unchanged. If a photo or download is unavailable before the first unlock, Meeqat uses the prayer scene.

Both extra snooze buttons are optional and start off. They appear only on the full-screen alarm.

- **Super Snooze** doubles the normal delay. It appears only if the new ring time is before the end of the prayer window.
- **Final reminder** rings when 15 minutes remain by default. You can set 1 to 60 minutes. The button appears only when at least 30 minutes remain and the reminder time is still ahead.

The 30-minute limit controls when the button appears. Recommended prayer times vary by prayer and school of thought. See the [Hanafi guidance](https://seekersguidance.org/answers/hanafi-fiqh/until-what-time-can-i-delay-prayer/) and [Shafi‘i guidance](https://seekersguidance.org/answers/prayer-shafii-fiqh/can-one-pray-just-before-the-time-expires/). Allow enough time to prepare and complete the prayer.

With notifications enabled, the snooze notification shows the next ring time on your phone clock. Expand it and tap **Dismiss alarm** to cancel that occurrence and its repeats. Swiping away the notification leaves the alarm scheduled. You can also dismiss it from **Alarms**.

### Alarm ring duration and waveform trimming

Open **Settings → Alarm settings → Alarm sound** (or **Settings → Sound & notifications → Alarm sound**, **Alarms → Sounds & options → Alarm sound**, or tap any individual prayer alarm).

- **Ring duration** defaults to **1 min** and can be configured from 15 seconds to 10 minutes with preset chips (**30 s**, **1 min**, **2 min**, **3 min**, **5 min**) and a 15-second stepper.
- **Complete loops for shorter sounds** — Recordings shorter than the configured ring duration repeat in whole cycles so they never stop midway (for example, a 7-second sound repeats 9 times for 1:03).
- **Full clip** — For long recordings such as **Athan — Classic**, **Athan — Aaqib Azeez**, or imported audio, choose **Full** to play the entire recording from start to finish before stopping or repeating.
- **Custom** — Trim any built-in or imported alarm sound in the waveform editor (**Trim alarm**). Longer clips play once by default; shorter trimmed clips can optionally repeat to fill your ring duration.
- **Per-alarm overrides** — Individual prayer alarms can inherit the default or use their own sound, ring duration, full clip, or trimmed clip. Replacing an imported audio file clears stale custom clip markers automatically.

### Notification sound and playback duration

Open **Settings → Sound & notifications → Notification sound**. You can also open **Alarms → Sounds & options → Notification sound**. To adjust just one prayer, tap its notification bell and open **Notification sound** there.

1. Tap the play button next to a recording to hear it without selecting it. Previews repeat until you stop them or leave the screen. Tap the name to select a sound.
2. Select **Full**, **10 s**, **30 s** or **Custom**. Android controls its system notification tone. Use a built-in or imported recording to trim a clip.
3. For **Custom**, drag the gold handles on the waveform. The start handle plays forward. The end handle plays the last three seconds up to the cut. Shorter clips play in full. Turn off **Preview as you trim** for quiet editing.
4. Use the magnifier to zoom into a selection, or use **+** and **−** to move either end by a tenth of a second. Tap inside the selection to listen from that point. **Hear start**, **Hear end** and **Play selection** let you check the result. Looping applies only to previews.
5. Tap **Use clip** to return to the sound list. Tap **Save** to apply the sound and timing together. Cancel to keep the previous settings.

Clips store time markers on the device. They do not change the source audio. A default clip applies only to notifications that use that recording. You can override it for individual prayers. Replacing an imported recording clears its old clip markers. A repeating notification can stop early to leave time for the next repeat or the end of the prayer window. Alarm and early reminder audio are independent.

The app analyzes imported audio locally. After replacing built-in audio during development, run `node tools/build-waveforms.mjs` with FFmpeg and FFprobe installed to refresh the small waveform files.

## Traveler mode

In **Alarms**, use the **Traveler mode** switch. Tap the info button for details. Leaving Alarms closes the explanation.

| Alarm | While Traveler mode is on |
| --- | --- |
| Dhuhr and Maghrib | Meeqat pauses all alarms for these prayers, including extra alarms. |
| Asr | Meeqat turns on the first alarm. If it is blank, it uses the first Dhuhr alarm’s settings. |
| Isha | Meeqat turns on the first alarm. If it is blank, it uses the first Maghrib alarm’s settings. |
| Fajr, Sunrise, Qiyam and extra Asr and Isha alarms | No change. |

A blank alarm is off with its initial settings, or has no selected days. Meeqat keeps custom settings even for a disabled alarm. It calculates borrowed times in the new prayer window. For example, 15 minutes after Dhuhr starts becomes 15 minutes after Asr starts.

A lock marks switches controlled by Traveler mode. Turn the mode off to restore your usual alarms. If you edit a time or apply a profile, that edit also applies at home. The main alarm switch, Athan notifications and reminders stay independent.

**Home base** starts with your first selected prayer location. On upgrade, Meeqat uses your saved location when available. Tap **Alarms → Home base** to use your prayer location, choose a city or enter coordinates. This leaves your prayer location unchanged.

At least 80 km from home, the Alarms tab pulses. Open it to see the highlighted switch. Meeqat suggests the mode once per trip and resets the suggestion when you return within 80 km. You always turn the mode on and off yourself. The distance uses your selected prayer location. If you use GPS, Meeqat checks it when you open the app.

## Live wallpaper

1. Open **Settings → Live wallpaper**. Select **Crescent**, **Lakeside**, **Architecture**, **Choose photo** or **Night Skies**. Lakeside and Architecture change with the prayer period.
2. **Show entire photo** is on for new photos. Meeqat keeps the original proportions and fills any unused space with colors from the photo. To fill the screen, turn this option off and adjust **Photo crop**. Existing photos keep their saved framing until you change it. Meeqat stores a private copy on your device. Saving a built-in scene removes the copy.
3. Adjust the text size, font and color. Tap **Position text** to open the full-screen editor.
4. Tap or drag on the wallpaper to position the countdown. The two rows of arrows move it by 1 or 5 pixels per tap. Hold an arrow to move continuously. Tap the coordinates to enter the left and top position in pixels. The center button keeps the line centered as the countdown changes.
5. Tap **Clock** to switch between a small clock, a large clock and no clock. Tap **Alerts** to show icons, two sample notifications or neither. The eye hides the controls. Tap the screen to show them again.
6. Tap the check mark to keep your edits. Tap **Save and preview**. In Android, tap **Set wallpaper** and choose **Lock screen** if available. Some devices only offer the home screen or both screens.

The editor estimates the system layout and uses the next alarm time when available. To check the actual layout after you set Meeqat as your lock screen wallpaper, open **Position text → Test**. Lock the phone and wake the screen. The test shows the new text position on your saved wallpaper for up to two minutes. Close the test to restore your saved position. The clock and sample notifications only appear in the editor.

If Meeqat is already your live wallpaper, saving updates it immediately. Android draws its clock and notifications over the wallpaper. If they cover the countdown, move the text and save again.

The countdown follows the five daily prayers and uses your prayer time adjustments. At Fajr it switches to Dhuhr. At Isha it switches to the next Fajr. The wallpaper needs no notification or widget.

### Night Skies

Open **Settings → Live wallpaper → Night Skies**. Tap **All · 60** to choose an album. [Stargazing, Cosmos, Landscapes, Night lights and Dreamscapes](https://github.com/texzone/meeqat-android/releases/tag/night-skies-v2) each have ten wallpapers. [Originals](https://github.com/texzone/meeqat-android/releases/tag/night-skies-v1) contains the first ten. Meeqat downloads a small preview sheet when you first browse an album. The APK contains no images from this collection.

- For a single wallpaper, choose a sky and tap **Use this sky**. Use **Position text** to check the layout, then **Save and preview** to apply it.
- For rotation, check **Change at each prayer** and select at least two skies. You can mix albums. The numbers show the order. Tap **Use selection**, then **Save and preview**. Meeqat changes the wallpaper at Fajr, Dhuhr, Asr, Maghrib and Isha. It skips all unchecked skies.
- **Downloaded** shows only skies on the device. **Select all** and **Clear** apply to the visible list. To go back to a single scene, uncheck **Change at each prayer** and choose a sky.
- Tap the trash icon to remove an unused download. To remove a sky in the active rotation, save a different selection first.

All 60 wallpapers use lossless WebP files from 1,440 × 3,200 exports. The source images were individually generated and upscaled for these exports. The 50 new wallpapers total about 181 MB. The originals total about 26 MB. The button shows the size of the files still needed before you confirm.

Meeqat checks the size and SHA-256 checksum of each file before saving it on the device. The wallpaper uses these local files, even in airplane mode. If a file is missing, Meeqat shows its built-in night sky until you download the missing scene again.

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
