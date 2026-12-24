package com.meeqat.app.domain.model

/**
 * Alarm playback duration policy.
 *
 * - [Timed]: rings for at least [seconds] (default 60 s = 1 min). Shorter clips repeat in
 *   complete cycles so audio never stops mid-phrase (e.g. a 7 s clip repeats 9 times for 63 s).
 *   Longer clips stop cleanly at [seconds].
 * - [Full]: plays the entire recording from start to finish (ideal for long Athans or custom
 *   recordings). If the recording is shorter than [DEFAULT_SECONDS], loops complete cycles
 *   to reach at least one minute so an alarm never stops after a few seconds.
 * - [Custom]: plays a user-trimmed [ClipRange] from the waveform editor. When [loopToSeconds]
 *   is set and the trimmed range is shorter than that target, repeats complete plays of the
 *   trimmed clip to reach at least [loopToSeconds].
 */
sealed class AlarmPlaybackDuration(val storageKey: String) {
    data class Timed(val seconds: Int = DEFAULT_SECONDS) : AlarmPlaybackDuration("timed|$seconds") {
        init {
            require(seconds in SECONDS_RANGE)
        }

        val millis: Long get() = seconds * 1_000L
    }

    data object Full : AlarmPlaybackDuration("full")

    data class Custom(
        val sound: MeeqatSound,
        val range: ClipRange,
        val loopToSeconds: Int? = null,
    ) : AlarmPlaybackDuration(
        if (loopToSeconds != null) {
            "clip|${sound.storageKey}|${range.startMs}|${range.endMs}|loop|$loopToSeconds"
        } else {
            "clip|${sound.storageKey}|${range.startMs}|${range.endMs}"
        },
    ) {
        init {
            if (loopToSeconds != null) require(loopToSeconds in SECONDS_RANGE)
        }
    }

    fun forSound(sound: MeeqatSound, fallback: AlarmPlaybackDuration = DEFAULT): AlarmPlaybackDuration =
        when {
            this is Custom && (this.sound != sound || sound == MeeqatSound.SYSTEM_DEFAULT) -> fallback
            this is Full && sound == MeeqatSound.SYSTEM_DEFAULT -> fallback
            else -> this
        }

    companion object {
        const val DEFAULT_SECONDS = 60
        const val STEP_SECONDS = 15
        const val SHORT_CUSTOM_AUTO_LOOP_MS = 15_000L
        val SECONDS_RANGE = 15..600
        val PRESET_SECONDS = listOf(30, 60, 120, 180, 300)
        val DEFAULT: AlarmPlaybackDuration = Timed(DEFAULT_SECONDS)

        fun fromStorageKey(key: String?): AlarmPlaybackDuration {
            if (key == null) return DEFAULT
            if (key == "full") return Full
            val fields = key.split('|')
            if (fields.size == 2 && fields[0] == "timed") {
                val sec = fields[1].toIntOrNull() ?: return DEFAULT
                return if (sec in SECONDS_RANGE) Timed(sec) else DEFAULT
            }
            if ((fields.size == 4 || fields.size == 6) && fields[0] == "clip") {
                val sound = MeeqatSound.overrideFromKey(fields[1]) ?: return DEFAULT
                val start = fields[2].toLongOrNull() ?: return DEFAULT
                val end = fields[3].toLongOrNull() ?: return DEFAULT
                if (sound == MeeqatSound.SYSTEM_DEFAULT || start < 0 || end <= start || end > Int.MAX_VALUE) {
                    return DEFAULT
                }
                val loopSec = if (fields.size == 6) {
                    if (fields[4] != "loop") return DEFAULT
                    fields[5].toIntOrNull()?.takeIf { it in SECONDS_RANGE } ?: return DEFAULT
                } else {
                    null
                }
                return Custom(sound, ClipRange(start, end), loopSec)
            }
            return DEFAULT
        }

        fun overrideFromStorageKey(key: String?): AlarmPlaybackDuration? =
            if (key.isNullOrBlank()) null else fromStorageKey(key)
    }
}

/**
 * Resolved deterministic execution plan for an alarm ring.
 *
 * @property clipRange Optional media-timeline slice of the source audio (`null` = full source).
 * @property repeatCount Exact number of complete plays (`null` only when source duration is unknown
 *   for a [AlarmPlaybackDuration.Timed] target, in which case playback loops until [expectedTotalMs]).
 * @property expectedTotalMs Total expected duration in milliseconds.
 */
data class AlarmPlaybackPlan(
    val clipRange: ClipRange?,
    val repeatCount: Int?,
    val expectedTotalMs: Long,
) {
    companion object {
        const val MAX_REPEAT_CYCLES = 6_000
        const val UNKNOWN_FULL_SAFETY_MS = 10 * 60_000L

        /** Exact number of complete plays needed to cover at least [targetMs]: ceil(targetMs / unitMs). */
        fun wholeCycles(targetMs: Long, unitMs: Long): Int {
            require(targetMs > 0L && unitMs > 0L)
            return (((targetMs - 1L) / unitMs) + 1L).coerceIn(1L, MAX_REPEAT_CYCLES.toLong()).toInt()
        }

        fun resolve(
            playback: AlarmPlaybackDuration,
            sourceDurationMs: Long?,
            minRingSeconds: Int = AlarmPlaybackDuration.DEFAULT_SECONDS,
        ): AlarmPlaybackPlan {
            val validSource = sourceDurationMs?.takeIf { it > 0L }
            val minRingMs = minRingSeconds.coerceIn(AlarmPlaybackDuration.SECONDS_RANGE) * 1_000L
            return when (playback) {
                is AlarmPlaybackDuration.Timed -> {
                    val targetMs = playback.millis
                    when {
                        validSource == null -> AlarmPlaybackPlan(
                            clipRange = null,
                            repeatCount = null,
                            expectedTotalMs = targetMs,
                        )
                        validSource < targetMs -> {
                            val count = wholeCycles(targetMs, validSource)
                            AlarmPlaybackPlan(
                                clipRange = null,
                                repeatCount = count,
                                expectedTotalMs = count.toLong() * validSource,
                            )
                        }
                        validSource == targetMs -> AlarmPlaybackPlan(
                            clipRange = null,
                            repeatCount = 1,
                            expectedTotalMs = validSource,
                        )
                        else -> AlarmPlaybackPlan(
                            clipRange = ClipRange(0L, targetMs),
                            repeatCount = 1,
                            expectedTotalMs = targetMs,
                        )
                    }
                }

                AlarmPlaybackDuration.Full -> when {
                    validSource == null -> AlarmPlaybackPlan(
                        clipRange = null,
                        repeatCount = 1,
                        expectedTotalMs = UNKNOWN_FULL_SAFETY_MS,
                    )
                    validSource < minRingMs -> {
                        val count = wholeCycles(minRingMs, validSource)
                        AlarmPlaybackPlan(
                            clipRange = null,
                            repeatCount = count,
                            expectedTotalMs = count.toLong() * validSource,
                        )
                    }
                    else -> AlarmPlaybackPlan(
                        clipRange = null,
                        repeatCount = 1,
                        expectedTotalMs = validSource,
                    )
                }

                is AlarmPlaybackDuration.Custom -> {
                    val boundedRange = if (validSource != null) {
                        val start = playback.range.startMs.coerceIn(0L, (validSource - 1L).coerceAtLeast(0L))
                        val end = playback.range.endMs.coerceIn(start + 1L, validSource)
                        ClipRange(start, end)
                    } else {
                        playback.range
                    }
                    val clipMs = boundedRange.lengthMs
                    val loopTargetMs = playback.loopToSeconds?.let { it * 1_000L }
                    if (loopTargetMs != null && clipMs < loopTargetMs) {
                        val count = wholeCycles(loopTargetMs, clipMs)
                        AlarmPlaybackPlan(
                            clipRange = boundedRange,
                            repeatCount = count,
                            expectedTotalMs = count.toLong() * clipMs,
                        )
                    } else {
                        AlarmPlaybackPlan(
                            clipRange = boundedRange,
                            repeatCount = 1,
                            expectedTotalMs = clipMs,
                        )
                    }
                }
            }
        }
    }
}
