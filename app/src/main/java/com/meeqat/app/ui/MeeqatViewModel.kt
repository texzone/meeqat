package com.meeqat.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meeqat.app.BuildConfig
import com.meeqat.app.R
import com.meeqat.app.data.db.AlarmRepository
import com.meeqat.app.data.db.AlarmTimeChange
import com.meeqat.app.data.db.MeeqatDatabase
import com.meeqat.app.data.export.CalendarExporter
import com.meeqat.app.data.location.DeviceLocationProvider
import com.meeqat.app.data.location.OfflineCity
import com.meeqat.app.data.location.OfflineCityDatabase
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.data.updater.GitHubReleaseClient
import com.meeqat.app.data.updater.GitHubReleaseInfo
import com.meeqat.app.data.updater.SecureTokenStore
import com.meeqat.app.data.updater.UpdateCheckOutcome
import com.meeqat.app.data.updater.UpdateCheckWorker
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AlarmPlaybackDuration
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.AppSettings
import com.meeqat.app.domain.model.AudioPlaybackDuration
import com.meeqat.app.domain.model.CalculationMethodOption
import com.meeqat.app.domain.model.HighLatitudeOption
import com.meeqat.app.domain.model.HijriCalendarMode
import com.meeqat.app.domain.model.IshaWindowEndMode
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.MethodUpdateBanner
import com.meeqat.app.domain.model.PerPrayerNotificationConfig
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TodayTheme
import com.meeqat.app.domain.model.TravelerAlarms
import com.meeqat.app.domain.model.shouldRefreshLocation
import com.meeqat.app.domain.model.suggestTravelerMode
import com.meeqat.app.domain.model.withHomeBase
import com.meeqat.app.domain.model.withPrayerLocation
import com.meeqat.app.domain.share.SettingsShareCodec
import com.meeqat.app.domain.share.ShareCategory
import com.meeqat.app.localized
import com.meeqat.app.locationLabel
import com.meeqat.app.platform.alarm.AlarmPermissions
import com.meeqat.app.platform.alarm.RepeatScheduler
import com.meeqat.app.platform.alarm.ScheduleCoordinator
import com.meeqat.app.platform.notification.AthanPlaybackService
import com.meeqat.app.platform.sensors.CompassReading
import com.meeqat.app.platform.sensors.CompassSensorManager
import com.meeqat.app.platform.wallpaper.saveWallpaper
import com.meeqat.app.platform.wallpaper.wallpaperStyles
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ReliabilityStatus(
    val notificationsGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val canInstallUnknownApps: Boolean,
)

sealed class UpdaterUiState {
    data object Idle : UpdaterUiState()
    data object Checking : UpdaterUiState()
    data class UpToDate(val latestTag: String) : UpdaterUiState()
    data class Available(val release: GitHubReleaseInfo) : UpdaterUiState()
    data class Downloading(val release: GitHubReleaseInfo, val downloadedBytes: Long, val totalBytes: Long) : UpdaterUiState()
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFile: File, val sha256Verified: Boolean) : UpdaterUiState()
    data class Error(@androidx.annotation.StringRes val message: Int) : UpdaterUiState()
}

class MeeqatViewModel(application: Application) : AndroidViewModel(application) {

    private val appCtx: Context = application.applicationContext
    val settingsRepo = SettingsRepository(appCtx)
    private val alarmRepo = AlarmRepository(MeeqatDatabase.getInstance(appCtx).alarmRuleDao())
    val cityDb = OfflineCityDatabase(appCtx)
    private val locationProvider = DeviceLocationProvider(appCtx)
    val tokenStore = SecureTokenStore(appCtx)
    val compassManager = CompassSensorManager(appCtx)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val alarmRules: StateFlow<List<PrayerAlarmRule>> = alarmRepo.observeRules()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val alarmDefaults = alarmRepo.observeDefaults()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AlarmDefaults())
    private data class ProfileChange(val alarms: List<AlarmTimeChange>, val resumed: Boolean)
    private val profileChanges = ArrayDeque<ProfileChange>()
    private val profileLock = Mutex()
    private val _canUndoProfile = MutableStateFlow(false)
    val canUndoProfile = _canUndoProfile.asStateFlow()

    val pendingRepeats = RepeatScheduler.observe(appCtx)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun acknowledgeRepeat(key: String) = RepeatScheduler.acknowledge(appCtx, key)

    val compassReading: StateFlow<CompassReading> = compassManager.reading
    val isAthanPlaying: StateFlow<Boolean> = AthanPlaybackService.isPlaying

    private val _now = MutableStateFlow(Instant.now())
    val now: StateFlow<Instant> = _now.asStateFlow()

    private val _cityResults = MutableStateFlow<List<OfflineCity>>(emptyList())
    val cityResults: StateFlow<List<OfflineCity>> = _cityResults.asStateFlow()

    private var locationJob: Job? = null
    private val _isLocating = MutableStateFlow(false)
    val isLocating: StateFlow<Boolean> = _isLocating.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _updaterState = MutableStateFlow<UpdaterUiState>(UpdaterUiState.Idle)
    val updaterState: StateFlow<UpdaterUiState> = _updaterState.asStateFlow()

    private val _hasSavedToken = MutableStateFlow(tokenStore.hasToken())
    val hasSavedToken: StateFlow<Boolean> = _hasSavedToken.asStateFlow()

    private val _reliability = MutableStateFlow(computeReliability())
    val reliability: StateFlow<ReliabilityStatus> = _reliability.asStateFlow()

    private val _updatedPermissionReminder = MutableStateFlow(false)
    val updatedPermissionReminder: StateFlow<Boolean> = _updatedPermissionReminder.asStateFlow()

    private val _showPermissionBanner = MutableStateFlow(false)
    val showPermissionBanner: StateFlow<Boolean> = _showPermissionBanner.asStateFlow()

    internal val soundPreview = SoundPreview(appCtx)

    init {
        val afterUpdate = AlarmPermissions.recordAppOpen(appCtx)
        _updatedPermissionReminder.value = afterUpdate
        syncPermissionReminderState(_reliability.value, notify = false)

        viewModelScope.launch {
            alarmRepo.seedDefaultsIfEmpty()
            runCatching { UpdateCheckWorker.clearIfInstalled(appCtx) }
            val loaded = settingsRepo.getCurrent()
            compassManager.updateLocationForDeclination(loaded.location.latitude, loaded.location.longitude)
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "app_init")
            UpdateCheckWorker.syncSchedule(
                appCtx,
                loaded.updateCheckInterval,
                loaded.updateWifiOnly,
            )
            _cityResults.value = cityDb.topPopularCities(20)
        }

        viewModelScope.launch {
            while (true) {
                _now.value = Instant.now()
                delay(1_000L)
            }
        }
    }

    fun consumeToast() {
        _statusToast.value = null
    }

    private fun showToast(resId: Int, vararg args: Any) =
        showToast(appCtx.localized().getString(resId, *args))

    fun showToast(msg: String) {
        _statusToast.value = msg
    }

    fun refreshReliability() {
        val status = computeReliability()
        _reliability.value = status
        syncPermissionReminderState(status, notify = true)
    }

    fun dismissPermissionBanner() {
        AlarmPermissions.dismissBannerForCurrentVersion(appCtx, _reliability.value)
        _showPermissionBanner.value = false
        _updatedPermissionReminder.value = false
    }

    private fun syncPermissionReminderState(status: ReliabilityStatus, notify: Boolean) {
        val afterUpdate = AlarmPermissions.isPostUpdateReminderPending(appCtx)
        _updatedPermissionReminder.value = afterUpdate
        _showPermissionBanner.value = AlarmPermissions.shouldShowBanner(appCtx, status)
        if (notify) {
            // Silently update or cancel any active shade notification without popping a loud
            // heads-up alert while the user is actively using the app.
            AlarmPermissions.syncNotification(
                appCtx,
                afterUpdate = afterUpdate,
                onlyIfActive = true,
                statusOverride = status,
            )
        }
    }

    /**
     * Silently refreshes GPS location on resume when user opted into Current Location,
     * so travel across cities/timezones updates automatically without clobbering same-country method choices.
     */
    fun refreshGpsIfTrackingEnabled() {
        if (!locationProvider.hasLocationPermission() || _isLocating.value || locationJob?.isActive == true) return
        locationJob = viewModelScope.launch {
            // On a cold start the settings StateFlow can still contain its placeholder.
            val current = settingsRepo.getCurrent()
            if (!current.location.useCurrentLocation) return@launch
            val fix = locationProvider.getSingleFix(timeoutMillis = 6_000L) ?: return@launch
            val coordinates = current.location.copy(latitude = fix.latitude, longitude = fix.longitude)
            if (current.shouldRefreshLocation(coordinates)) {
                val loc = cityDb.resolveCoordinateToLocation(fix.latitude, fix.longitude, useCurrentLocation = true)
                applyNewLocation(loc)
            }
        }
    }

    private fun computeReliability(): ReliabilityStatus = AlarmPermissions.status(appCtx)

    fun searchCities(query: String) {
        viewModelScope.launch {
            _cityResults.value = cityDb.searchCities(query, limit = 30)
        }
    }

    fun selectOfflineCity(city: OfflineCity) {
        locationJob?.cancel()
        locationJob = viewModelScope.launch { applyNewLocation(city.toLocationConfig(useCurrentLocation = false)) }
    }

    fun selectManualCoordinates(rawText: String): Boolean {
        val parsed = cityDb.parseCoordinates(rawText) ?: return false
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            val loc = cityDb.resolveCoordinateToLocation(parsed.first, parsed.second, useCurrentLocation = false)
            applyNewLocation(loc)
        }
        return true
    }

    fun dismissLocationSetup() {
        locationJob?.cancel()
        viewModelScope.launch { settingsRepo.update { it.copy(needsLocationSetup = false) } }
    }

    fun detectCurrentLocation() {
        if (_isLocating.value) return
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            _isLocating.value = true
            try {
                val fix = locationProvider.getSingleFix()
                if (fix == null) {
                    showToast(R.string.location_error)
                } else {
                    val loc = cityDb.resolveCoordinateToLocation(fix.latitude, fix.longitude, useCurrentLocation = true)
                    applyNewLocation(loc)
                    showToast(R.string.location_saved, appCtx.localized().locationLabel(loc))
                }
            } finally {
                _isLocating.value = false
            }
        }
    }

    private suspend fun applyNewLocation(newLoc: LocationConfig) {
        compassManager.updateLocationForDeclination(newLoc.latitude, newLoc.longitude)
        settingsRepo.update { curr ->
            val cc = newLoc.countryCode?.uppercase()
            var method = curr.calculationMethod
            var banner = curr.pendingMethodBanner
            var handled = curr.handledAutoMethodCountry
            // Only auto-switch when entering a DIFFERENT country so deliberate method overrides stay intact
            if (!cc.isNullOrBlank() && handled != cc) {
                val rec = CalculationMethodOption.recommendedFor(cc, newLoc.latitude, newLoc.longitude)
                if (rec != curr.calculationMethod) {
                    banner = MethodUpdateBanner(oldMethod = curr.calculationMethod, newMethod = rec, countryCode = cc)
                    method = rec
                }
                handled = cc
            }
            curr.withPrayerLocation(newLoc).copy(
                calculationMethod = method,
                highLatitudeRule = HighLatitudeOption.recommendedFor(newLoc.latitude),
                handledAutoMethodCountry = handled,
                pendingMethodBanner = banner,
            )
        }
        ScheduleCoordinator.rescheduleAll(appCtx, reason = "location_changed")
    }

    fun setHomeBase(place: LocationConfig) {
        viewModelScope.launch { settingsRepo.update { it.withHomeBase(place) } }
    }

    fun setHomeCoordinates(text: String): Boolean {
        val (latitude, longitude) = cityDb.parseCoordinates(text) ?: return false
        viewModelScope.launch {
            val home = cityDb.resolveCoordinateToLocation(latitude, longitude, useCurrentLocation = false)
            settingsRepo.update { it.withHomeBase(home) }
        }
        return true
    }

    fun markTravelerPromptSeen() {
        viewModelScope.launch {
            settingsRepo.update { if (it.suggestTravelerMode) it.copy(travelPromptSeen = true) else it }
        }
    }

    fun setTravelerMode(enabled: Boolean) {
        viewModelScope.launch {
            profileLock.withLock {
                val before = settingsRepo.getCurrent()
                if (before.travelerMode == enabled) return@launch
                if (enabled) {
                    alarmRepo.seedDefaultsIfEmpty()
                    alarmRepo.ensureTravelerTargets()
                }
                val rules = alarmRepo.getAllRules()
                val defaults = alarmRepo.getDefaults()
                val previous = TravelerAlarms.effective(rules, defaults, before.travelerMode)
                val current = TravelerAlarms.effective(rules, defaults, enabled)
                settingsRepo.update { it.copy(travelerMode = enabled, travelPromptSeen = true) }
                previous.zip(current).forEach { (old, new) ->
                    if (old.enabled && !new.enabled) ScheduleCoordinator.cancelSnoozeForRule(appCtx, old.id)
                }
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "traveler_mode")
        }
    }

    fun undoMethodUpdate() {
        viewModelScope.launch {
            settingsRepo.update { curr ->
                val b = curr.pendingMethodBanner ?: return@update curr
                curr.copy(calculationMethod = b.oldMethod, pendingMethodBanner = null)
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "method_undo")
        }
    }

    fun acknowledgeMethodUpdate() {
        viewModelScope.launch {
            settingsRepo.update { it.copy(pendingMethodBanner = null) }
        }
    }

    fun selectTodayTheme(theme: TodayTheme) {
        updateSettingsAndReschedule { it.copy(todayTheme = theme) }
    }

    fun selectTodayLayout(showSeven: Boolean) {
        viewModelScope.launch { settingsRepo.update { it.copy(showSevenTimes = showSeven) } }
    }

    fun updateSettingsAndReschedule(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = settingsRepo.update(transform)
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "settings_changed")
            UpdateCheckWorker.syncSchedule(
                appCtx,
                updated.updateCheckInterval,
                updated.updateWifiOnly,
            )
        }
    }

    fun updateHijri(mode: HijriCalendarMode? = null, dayOffset: Int? = null) {
        updateSettingsAndReschedule { curr ->
            curr.copy(
                hijri = curr.hijri.copy(
                    mode = mode ?: curr.hijri.mode,
                    dayOffset = (dayOffset ?: curr.hijri.dayOffset).coerceIn(-2, 2),
                ),
            )
        }
    }

    fun updatePrayerNotification(prayer: PrayerType, transform: (PerPrayerNotificationConfig) -> PerPrayerNotificationConfig) {
        updateSettingsAndReschedule { curr ->
            val map = curr.prayerNotifications.toMutableMap()
            val existing = map[prayer] ?: PerPrayerNotificationConfig.defaultFor(prayer)
            map[prayer] = transform(existing)
            curr.copy(prayerNotifications = map)
        }
    }

    fun toggleGlobalSilentMode(silent: Boolean) {
        updateSettingsAndReschedule { curr ->
            val map = curr.prayerNotifications.toMutableMap()
            PrayerType.obligatoryPrayers.forEach { p ->
                val existing = map[p] ?: PerPrayerNotificationConfig.defaultFor(p)
                map[p] = existing.copy(athanSoundEnabled = !silent)
            }
            curr.copy(prayerNotifications = map)
        }
    }

    fun applyAlarmDefaults(defaults: AlarmDefaults) {
        viewModelScope.launch {
            profileLock.withLock { alarmRepo.applyDefaults(defaults) }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "alarm_defaults_changed")
            showToast(R.string.saved_defaults)
        }
    }

    fun applyAlarmProfile(profile: AlarmProfile) {
        viewModelScope.launch {
            profileLock.withLock {
                val changes = alarmRepo.applyProfile(profile)
                val resumed = !settingsRepo.getCurrent().alarmsMasterEnabled
                if (resumed) settingsRepo.update { it.copy(alarmsMasterEnabled = true) }
                if (changes.isEmpty() && !resumed) return@launch
                if (profileChanges.size == 5) profileChanges.removeFirst()
                profileChanges.addLast(ProfileChange(changes, resumed))
                _canUndoProfile.value = true
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "alarm_profile_changed")
        }
    }

    fun undoAlarmProfile() {
        viewModelScope.launch {
            profileLock.withLock {
                val changes = profileChanges.lastOrNull() ?: return@launch
                if (!alarmRepo.undoProfile(changes.alarms)) {
                    clearProfileHistory()
                    showToast(R.string.undo_conflict)
                    return@launch
                }
                if (changes.resumed) settingsRepo.update { it.copy(alarmsMasterEnabled = false) }
                for (change in changes.alarms) {
                    if (change.before?.enabled != true) ScheduleCoordinator.cancelSnoozeForRule(appCtx, change.after.id)
                }
                profileChanges.removeLast()
                _canUndoProfile.value = profileChanges.isNotEmpty()
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "alarm_profile_undone")
        }
    }

    private fun clearProfileHistory() {
        profileChanges.clear()
        _canUndoProfile.value = false
    }

    fun saveAlarmRule(rule: PrayerAlarmRule) {
        if (!rule.enabled && rule.id != 0L) ScheduleCoordinator.cancelSnoozeForRule(appCtx, rule.id)
        viewModelScope.launch {
            profileLock.withLock {
                val primary = alarmRules.value.firstOrNull { it.prayer == rule.prayer }
                alarmRepo.upsert(rule)
                if (rule.prayer.isObligatory && primary?.id == rule.id &&
                    (primary.value != rule.value || primary.timingMode != rule.timingMode)
                ) clearProfileHistory()
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "alarm_rule_saved")
        }
    }

    fun toggleAlarmRule(rule: PrayerAlarmRule, enabled: Boolean) {
        if (!enabled) ScheduleCoordinator.cancelSnoozeForRule(appCtx, rule.id)
        viewModelScope.launch {
            profileLock.withLock { alarmRepo.setEnabled(rule, enabled) }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "alarm_toggled")
        }
    }

    fun deleteAlarmRule(ruleId: Long) {
        viewModelScope.launch {
            ScheduleCoordinator.cancelSnoozeForRule(appCtx, ruleId)
            profileLock.withLock {
                val current = alarmRules.value
                val rule = current.firstOrNull { it.id == ruleId }
                alarmRepo.delete(ruleId)
                if (rule != null && rule.prayer.isObligatory && current.first { it.prayer == rule.prayer }.id == ruleId) {
                    clearProfileHistory()
                }
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "alarm_rule_deleted")
        }
    }

    fun setAlarmsMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            profileLock.withLock {
                settingsRepo.update { it.copy(alarmsMasterEnabled = enabled) }
                for (i in profileChanges.indices) profileChanges[i] = profileChanges[i].copy(resumed = false)
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "alarm_master_changed")
        }
    }

    fun setIshaWindowEndMode(mode: IshaWindowEndMode) {
        updateSettingsAndReschedule { it.copy(ishaWindowEndMode = mode) }
    }

    fun scheduleTestAlarm5s() {
        val scheduled = ScheduleCoordinator.scheduleTestAlarmIn5Seconds(appCtx.localized(), settings.value)
        if (scheduled) {
            showToast(R.string.test_in_5)
        } else {
            showToast(R.string.check_alarms)
        }
    }

    fun scheduleTestAthan5s() {
        ScheduleCoordinator.scheduleTestAthanIn5Seconds(appCtx.localized(), settings.value)
        showToast(R.string.test_in_5)
    }

    fun stopPlayingAthan() {
        AthanPlaybackService.stop(appCtx)
        soundPreview.stop()
    }

    /**
     * Imports user-selected device audio into Device-Protected Storage so Direct Boot alarms & Athan
     * can read it even before PIN unlock after an overnight reboot.
     */
    fun importCustomAudio(uri: Uri) {
        soundPreview.stop()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = appCtx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: "Custom Audio"

                    val dpCtx = appCtx.createDeviceProtectedStorageContext()
                    val audioDir = File(dpCtx.filesDir, "custom_audio").apply { mkdirs() }
                    audioDir.listFiles()?.forEach { it.delete() }
                    val ext = displayName.substringAfterLast('.', "ogg").take(8).replace(Regex("[^A-Za-z0-9]"), "")
                    val destFile = File(audioDir, "user_athan.${ext.ifBlank { "ogg" }}")
                    appCtx.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Could not read selected audio file.")
                    displayName to destFile.absolutePath
                }
            }
            result.onSuccess { (name, path) ->
                alarmRepo.clearCustomImportedClips()
                updateSettingsAndReschedule {
                    it.copy(
                        customAudioDisplayName = name,
                        customAudioFilePath = path,
                        playbackDuration = it.playbackDuration.takeUnless { duration ->
                            duration is AudioPlaybackDuration.Custom && duration.sound == MeeqatSound.CUSTOM_IMPORTED
                        } ?: AudioPlaybackDuration.FULL,
                        alarmPlaybackDuration = it.alarmPlaybackDuration.takeUnless { duration ->
                            duration is AlarmPlaybackDuration.Custom && duration.sound == MeeqatSound.CUSTOM_IMPORTED
                        } ?: AlarmPlaybackDuration.DEFAULT,
                        prayerNotifications = it.prayerNotifications.mapValues { (_, config) ->
                            val length = config.playbackOverride
                            if (length is AudioPlaybackDuration.Custom && length.sound == MeeqatSound.CUSTOM_IMPORTED)
                                config.copy(playbackOverride = null) else config
                        },
                    )
                }
                showToast(R.string.imported_audio, name)
            }.onFailure {
                showToast(R.string.audio_error)
            }
        }
    }

    private var activeLanguage: String? = null

    fun refreshLanguage(language: String) {
        val previous = activeLanguage
        activeLanguage = language
        if (previous != null && previous != language) {
            viewModelScope.launch { ScheduleCoordinator.rescheduleAll(appCtx, reason = "language_changed") }
        }
    }

    fun setAppLanguage(languageTag: String?) {
        val locales = if (languageTag.isNullOrBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun importShareCode(rawCode: String, selectedCategoryMask: Int) {
        viewModelScope.launch {
            val bundle = runCatching { SettingsShareCodec.decode(rawCode) }.getOrNull() ?: return@launch
            val selected = ShareCategory.entries.filter { (selectedCategoryMask and it.bitMask) != 0 }.toSet()
            if (selected.isEmpty()) return@launch

            val currentSettings = settingsRepo.getCurrent()
            val currentRules = alarmRepo.getAllRules()
            val currentDefaults = alarmRepo.getDefaults()
            val currentWallpaper = appCtx.wallpaperStyles().first()
            val currentLang = AppCompatDelegate.getApplicationLocales()[0]?.toLanguageTag()?.substringBefore('-')
            val hasCustomAudio = currentSettings.customAudioFilePath?.let { File(it).isFile } == true
            val hasAlarmPhoto = File(appCtx.filesDir, "alarm-background.jpg").isFile
            val hasWallPhoto = File(appCtx.filesDir, "wallpaper.jpg").isFile

            val applied = SettingsShareCodec.apply(
                bundle = bundle,
                selectedCategories = selected,
                currentSettings = currentSettings,
                currentAlarmRules = currentRules,
                currentAlarmDefaults = currentDefaults,
                currentWallpaperStyle = currentWallpaper,
                currentLanguageCode = currentLang,
                hasLocalCustomAudio = hasCustomAudio,
                hasLocalAlarmPhoto = hasAlarmPhoto,
                hasLocalWallpaperPhoto = hasWallPhoto,
            )

            profileLock.withLock {
                settingsRepo.save(applied.settings)
                if (ShareCategory.ALARMS in applied.appliedCategories) {
                    currentRules.forEach { ScheduleCoordinator.cancelSnoozeForRule(appCtx, it.id) }
                    alarmRepo.replaceAll(applied.alarmDefaults, applied.alarmRules)
                    if (applied.settings.travelerMode) alarmRepo.ensureTravelerTargets()
                    clearProfileHistory()
                }
            }
            if (ShareCategory.WALLPAPER in applied.appliedCategories) {
                appCtx.saveWallpaper(applied.wallpaperStyle, photo = null)
            }
            if (ShareCategory.APP_PREFERENCES in applied.appliedCategories) {
                UpdateCheckWorker.syncSchedule(
                    appCtx,
                    applied.settings.updateCheckInterval,
                    applied.settings.updateWifiOnly,
                )
            }
            ScheduleCoordinator.rescheduleAll(appCtx, reason = "share_code_imported")

            if (applied.languageChanged) {
                setAppLanguage(applied.appLanguageCode)
            }

            val count = applied.appliedCategories.size
            if (count == 1) {
                showToast(R.string.import_applied_one)
            } else if (count > 1) {
                showToast(R.string.import_applied_count, count)
            }
        }
    }

    fun saveGithubToken(rawToken: String) {
        if (rawToken.isBlank()) {
            tokenStore.clearToken()
            _hasSavedToken.value = false
            showToast(R.string.token_deleted)
        } else {
            tokenStore.saveToken(rawToken)
            _hasSavedToken.value = tokenStore.hasToken()
            showToast(R.string.token_saved)
        }
    }

    fun checkForUpdatesNow() {
        viewModelScope.launch {
            val repo = BuildConfig.DEFAULT_GITHUB_REPO
            _updaterState.value = UpdaterUiState.Checking
            val token = tokenStore.readToken()
            val currentVersion = BuildConfig.VERSION_NAME.removeSuffix("-debug")
            when (val outcome = GitHubReleaseClient.checkLatestRelease(repo, currentVersion, token)) {
                is UpdateCheckOutcome.UpdateAvailable -> {
                    _updaterState.value = UpdaterUiState.Available(outcome.release)
                    settingsRepo.update { it.copy(availableUpdateTag = outcome.release.tagName) }
                }
                is UpdateCheckOutcome.UpToDate -> {
                    _updaterState.value = UpdaterUiState.UpToDate(outcome.latestTag)
                    settingsRepo.update { it.copy(availableUpdateTag = null) }
                    androidx.core.app.NotificationManagerCompat.from(appCtx).cancel(UpdateCheckWorker.NOTIF_ID)
                }
                is UpdateCheckOutcome.Error -> {
                    _updaterState.value = UpdaterUiState.Error(R.string.update_error)
                }
            }
        }
    }

    fun downloadUpdate(release: GitHubReleaseInfo) {
        viewModelScope.launch {
            _updaterState.value = UpdaterUiState.Downloading(release, 0L, release.apkAsset?.sizeBytes ?: -1L)
            val token = tokenStore.readToken()
            val res = GitHubReleaseClient.downloadAndVerifyApk(
                context = appCtx,
                release = release,
                token = token,
                onProgress = { dl, total ->
                    _updaterState.value = UpdaterUiState.Downloading(release, dl, total)
                },
            )
            res.onSuccess { dl ->
                _updaterState.value = UpdaterUiState.ReadyToInstall(release, dl.apkFile, dl.sha256Verified)
            }.onFailure {
                _updaterState.value = UpdaterUiState.Error(R.string.download_error)
            }
        }
    }

    fun exportCsv(prayerNameResolver: (PrayerType) -> String, onFileReady: (File) -> Unit) {
        viewModelScope.launch {
            val f = CalendarExporter.writeCsvFile(appCtx.localized(), settings.value, prayerNameResolver)
            onFileReady(f)
        }
    }

    fun exportPdf(prayerNameResolver: (PrayerType) -> String, onFileReady: (File) -> Unit) {
        viewModelScope.launch {
            val f = CalendarExporter.writePdfFile(appCtx.localized(), settings.value, prayerNameResolver)
            onFileReady(f)
        }
    }

    fun syncCalendar(
        prayers: Set<PrayerType>,
        monthsAhead: Int,
        alertMinutes: Int?,
        prayerNameResolver: (PrayerType) -> String,
    ) {
        viewModelScope.launch {
            val res = CalendarExporter.syncToDeviceCalendar(
                appCtx.localized(),
                settings.value,
                prayers,
                monthsAhead,
                alertMinutes,
                prayerNameResolver,
            )
            res.onSuccess { count -> showToast(R.string.sync_count, count) }
                .onFailure { showToast(R.string.sync_error) }
        }
    }

    fun removeSyncedCalendar() {
        viewModelScope.launch {
            CalendarExporter.removeDeviceCalendar(appCtx)
                .onSuccess { showToast(R.string.calendar_removed) }
                .onFailure { showToast(R.string.remove_error) }
        }
    }

    override fun onCleared() {
        soundPreview.stop()
        compassManager.stop()
        super.onCleared()
    }
}
