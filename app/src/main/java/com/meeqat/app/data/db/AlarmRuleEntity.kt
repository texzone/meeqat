package com.meeqat.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.MAX_REPEAT_MINUTES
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
    @ColumnInfo(defaultValue = "0") val repeatMinutes: Int = 0,
) {
    fun toDomain(): PrayerAlarmRule = PrayerAlarmRule(
        id = id,
        prayer = PrayerType.fromStorageKey(prayerKey),
        enabled = enabled,
        timingMode = AlarmTimingMode.fromStorageKey(timingModeKey),
        value = value,
        weekdayMask = weekdayMask,
        sound = MeeqatSound.overrideFromKey(soundKey),
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes.coerceIn(1, 30),
        label = label,
        repeatMinutes = repeatMinutes.coerceIn(0, MAX_REPEAT_MINUTES),
    )

    companion object {
        fun fromDomain(rule: PrayerAlarmRule): AlarmRuleEntity = AlarmRuleEntity(
            id = rule.id,
            prayerKey = rule.prayer.storageKey,
            enabled = rule.enabled,
            timingModeKey = rule.timingMode.storageKey,
            value = rule.value,
            weekdayMask = rule.weekdayMask,
            soundKey = rule.sound?.storageKey.orEmpty(),
            vibrate = rule.vibrate,
            crescendo = rule.crescendo,
            snoozeMinutes = rule.snoozeMinutes.coerceIn(1, 30),
            label = rule.label,
            repeatMinutes = rule.repeatMinutes.coerceIn(0, MAX_REPEAT_MINUTES),
        )
    }
}
