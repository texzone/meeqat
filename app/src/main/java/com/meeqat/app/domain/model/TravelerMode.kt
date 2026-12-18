package com.meeqat.app.domain.model

import com.meeqat.app.domain.model.PrayerType.ASR
import com.meeqat.app.domain.model.PrayerType.DHUHR
import com.meeqat.app.domain.model.PrayerType.ISHA
import com.meeqat.app.domain.model.PrayerType.MAGHRIB

private const val TRAVEL_METERS = 80_000.0

fun LocationConfig.distanceTo(other: LocationConfig): Double =
    CalculationMethodOption.haversineMeters(latitude, longitude, other.latitude, other.longitude)

val AppSettings.awayFromHome: Boolean
    get() = homeBase?.let { it.distanceTo(location) >= TRAVEL_METERS } == true

val AppSettings.suggestTravelerMode: Boolean
    get() = !needsLocationSetup && !travelerMode && !travelPromptSeen && awayFromHome

fun AppSettings.withHomeBase(base: LocationConfig): AppSettings {
    val fixed = base.copy(useCurrentLocation = false)
    return if (homeBase == fixed) this else copy(homeBase = fixed, travelPromptSeen = false)
}

fun AppSettings.withPrayerLocation(place: LocationConfig): AppSettings {
    val updated = copy(location = place, needsLocationSetup = false,
        homeBase = homeBase ?: place.copy(useCurrentLocation = false))
    return if (updated.awayFromHome) updated else updated.copy(travelPromptSeen = false)
}

fun AppSettings.shouldRefreshLocation(fix: LocationConfig): Boolean =
    location.distanceTo(fix) > 3_000 || awayFromHome != copy(location = fix).awayFromHome

/** The primary alarm is the first rule in database ID order. The stored rules remain intact. */
object TravelerAlarms {
    val sources = mapOf(ASR to DHUHR, ISHA to MAGHRIB)

    fun controls(prayer: PrayerType, primary: Boolean): Boolean =
        prayer in sources.values || (primary && prayer in sources)

    fun effective(
        saved: List<PrayerAlarmRule>,
        defaults: AlarmDefaults,
        enabled: Boolean,
    ): List<PrayerAlarmRule> {
        if (!enabled) return saved
        val primary = saved.distinctBy { it.prayer }.associateBy { it.prayer }
        return saved.map { rule ->
            val source = sources[rule.prayer]
            when {
                rule.prayer in sources.values -> rule.copy(enabled = false)
                source == null || primary[rule.prayer] !== rule -> rule
                else -> {
                    // A switched-off custom alarm is still configured. Only an empty schedule
                    // or an untouched disabled starter rule can borrow the earlier prayer's settings.
                    val blank = rule.weekdayMask == WeekdayMask.EMPTY ||
                        rule == defaults.newRule(rule.prayer).copy(id = rule.id)
                    val template = if (blank) {
                        primary[source]?.takeIf { it.weekdayMask != WeekdayMask.EMPTY } ?: defaults.newRule(rule.prayer)
                    } else rule
                    template.copy(id = rule.id, prayer = rule.prayer, enabled = true)
                }
            }
        }
    }
}
