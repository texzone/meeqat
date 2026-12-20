package com.meeqat.app.domain.model

enum class SnoozeKind { STANDARD, SUPER, FINAL }

data class SnoozeOptions(
    val superEnabled: Boolean = false,
    val finalEnabled: Boolean = false,
    val minutesBeforeEnd: Int = 15,
) {
    init { require(minutesBeforeEnd in MINUTES_RANGE) }

    // The screen and the action handler check the same clock boundaries.
    fun deadline(kind: SnoozeKind, now: Long, snoozeMinutes: Int, end: Long): Long? {
        val interval = snoozeMinutes * 60_000L
        return when (kind) {
            SnoozeKind.STANDARD -> (now + interval).takeIf { it < end }
            SnoozeKind.SUPER -> (now + 2 * interval).takeIf { superEnabled && it < end }
            SnoozeKind.FINAL -> (end - minutesBeforeEnd * 60_000L).takeIf {
                finalEnabled && end - now >= 30 * 60_000L && it > now
            }
        }
    }

    companion object {
        val MINUTES_RANGE = 1..60
    }
}
