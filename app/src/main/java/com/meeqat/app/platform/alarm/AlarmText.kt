package com.meeqat.app.platform.alarm

import android.content.Context
import com.meeqat.app.R
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType

fun Context.ruleDescription(rule: PrayerAlarmRule): String = when (rule.timingMode) {
    AlarmTimingMode.MINUTES_BEFORE_END -> getString(
        when (rule.prayer) {
            PrayerType.QIYAM -> R.string.minutes_before_fajr
            PrayerType.FAJR -> R.string.minutes_before_sunrise
            else -> R.string.minutes_before_end
        }, rule.value.coerceIn(1, 360),
    )
    AlarmTimingMode.PERCENT_ELAPSED -> getString(R.string.elapsed, rule.value.coerceIn(1, 99))
    AlarmTimingMode.OFFSET_FROM_START -> when {
        rule.value == 0 -> getString(if (rule.prayer == PrayerType.QIYAM) R.string.start_third else R.string.at_start)
        rule.value < 0 -> getString(R.string.before_start, -rule.value)
        else -> getString(R.string.after_start, rule.value)
    }
}
