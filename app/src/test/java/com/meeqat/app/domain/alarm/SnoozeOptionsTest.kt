package com.meeqat.app.domain.alarm

import com.meeqat.app.domain.model.SnoozeKind
import com.meeqat.app.domain.model.SnoozeOptions
import org.junit.Assert.*
import org.junit.Test

class SnoozeOptionsTest {
    private val minute = 60_000L
    private val both = SnoozeOptions(superEnabled = true, finalEnabled = true)
    private val now = 1_800_000_000_000L

    @Test fun optInAndExactBoundaries() {
        val end = now + 30 * minute
        val defaults = SnoozeOptions()
        assertNull(defaults.deadline(SnoozeKind.SUPER, now, 5, end))
        assertNull(defaults.deadline(SnoozeKind.FINAL, now, 5, end))
        assertEquals(now + 5 * minute, defaults.deadline(SnoozeKind.STANDARD, now, 5, end))
        assertNull(both.deadline(SnoozeKind.SUPER, now, 15, end))
        assertEquals(end, both.deadline(SnoozeKind.SUPER, now, 15, end + 1))
        assertEquals(now + 15 * minute, both.deadline(SnoozeKind.FINAL, now, 5, end))
        assertNull(both.deadline(SnoozeKind.FINAL, now + 1, 5, end))
        assertNull(both.deadline(SnoozeKind.STANDARD, now, 5, now + 5 * minute))
    }

    @Test fun supportsLongDelaysWithoutChangingTheBaseIntervalOrSchedulingInThePast() {
        val options = both.copy(minutesBeforeEnd = 45)
        val end = now + 240 * minute
        assertEquals(now + 60 * minute, options.deadline(SnoozeKind.SUPER, now, 30, end))
        assertEquals(now + 195 * minute, options.deadline(SnoozeKind.FINAL, now, 5, end))
        assertNull(options.deadline(SnoozeKind.FINAL, now, 5, now + 45 * minute))
        assertNull(options.deadline(SnoozeKind.FINAL, now, 5, now + 40 * minute))
    }
}
