# Third-Party Notices

Meeqat is an original clean-room Android application built strictly with open-source libraries, openly licensed fonts, open geographic data, verified CC0 Public Domain Athan recordings, and original synthesized chimes.

The [license texts](app/src/main/assets/licenses) are included in the APK under `assets/licenses/`.

## Open-Source Libraries
- **Adhan Kotlin (`com.batoulapps.adhan:adhan2`)** — Batoul Apps, MIT License.
- **AndroidX, Jetpack Compose, Room, DataStore, WorkManager, Glance, Media3 ExoPlayer** — The Android Open Source Project, Apache License 2.0.
- **Kotlin & kotlinx.coroutines** — JetBrains s.r.o., Apache License 2.0.
- **SunCalc astronomical formulas** — Adapted from Vladimir Agafonkin's SunCalc, BSD 2-Clause License.

## Open Typography (SIL Open Font License 1.1)
- **Cormorant Garamond** — Christian Thalmann (Catharsis Fonts), SIL OFL 1.1.
- **Amiri** — Khaled Hosny, SIL OFL 1.1.
- **Plus Jakarta Sans** — Tokotype, SIL OFL 1.1.

## Open Geographic Data
- **GeoNames `cities15000` & `admin1CodesASCII`** — The Meeqat city database converts the GeoNames exports into a SQLite database for offline search, time zone lookup, and reverse geocoding. [GeoNames exports](https://download.geonames.org/export/dump/), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## Built-in Audio
- **Athan — Aaqib Azeez (`meeqat_athan_aaqib.ogg`):** Transcoded and loudness-normalized from *"The Adhan - Muslim Call to Prayer - Aaqib Azeez.mp3"* by Aaqib Azeez (Wikimedia Commons: https://commons.wikimedia.org/wiki/File:The_Adhan_-_Muslim_Call_to_Prayer_-_Aaqib_Azeez.mp3), dedicated to the Public Domain under **CC0 1.0 Universal**.
- **Athan — Classic (`meeqat_athan_classic.ogg`):** Transcoded and loudness-normalized from *"Beautiful_adhan.ogg"* by Adam-synagda (Wikimedia Commons: https://commons.wikimedia.org/wiki/File:Beautiful_adhan.ogg), dedicated to the Public Domain under **CC0 1.0 Universal**.
- **Acoustic Chimes (`meeqat_hijaz_dawn.ogg`, `meeqat_brass_sanctuary.ogg`, `meeqat_fajr_horizon.ogg`, `meeqat_crescent_echo.ogg`, `meeqat_medina_breeze.ogg`, `meeqat_soft_pulse.ogg`):** Original clean-room synthesized chimes dedicated to this project (MIT / CC0). Users may also import any personal Athan recording from local device storage via Android's Storage Access Framework (`ACTION_OPEN_DOCUMENT`).
