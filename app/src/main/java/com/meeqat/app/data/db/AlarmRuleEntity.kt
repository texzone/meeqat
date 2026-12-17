package com.meeqat.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType

@Entity(tableName = "alarm_rules")
data class AlarmRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val prayerKey: String,
    val enabled: Boolean,
    val timingModeKey: String,
    val value: Int,
    val weekdayMask: Int,
    val soundKey: String,
    val vibrate: Boolean,
    val crescendo: Boolean,
    val snoozeMinutes: Int,
    val label: String,
) {
    fun toDomain(): PrayerAlarmRule = PrayerAlarmRule(
        id = id,
        prayer = PrayerType.fromStorageKey(prayerKey),
        enabled = enabled,
        timingMode = AlarmTimingMode.fromStorageKey(timingModeKey),
        value = value,
        weekdayMask = weekdayMask,
        sound = MeeqatSound.fromStorageKey(soundKey),
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes.coerceIn(1, 30),
        label = label,
    )

    companion object {
        fun fromDomain(rule: PrayerAlarmRule): AlarmRuleEntity = AlarmRuleEntity(
            id = rule.id,
            prayerKey = rule.prayer.storageKey,
            enabled = rule.enabled,
            timingModeKey = rule.timingMode.storageKey,
            value = rule.value,
            weekdayMask = rule.weekdayMask,
            soundKey = rule.sound.storageKey,
            vibrate = rule.vibrate,
            crescendo = rule.crescendo,
            snoozeMinutes = rule.snoozeMinutes.coerceIn(1, 30),
            label = rule.label,
        )
    }
}
