package com.meeqat.app.domain.model

import com.meeqat.app.R
import kotlin.math.roundToLong

/** Half-open interval in the original recording, measured in milliseconds. */
data class ClipRange(val startMs: Long, val endMs: Long) {
    init {
        require(startMs >= 0 && endMs > startMs)
    }
    val lengthMs get() = endMs - startMs

    fun audition(edge: ClipEdge): ClipRange = when (edge) {
        ClipEdge.START -> ClipRange(startMs, startMs + minOf(lengthMs, AUDITION_MS))
        ClipEdge.END -> ClipRange(endMs - minOf(lengthMs, AUDITION_MS), endMs)
    }

    fun zoomWindow(total: Long): ClipRange {
        val context = maxOf(300L, lengthMs / 6)
        return ClipRange((startMs - context).coerceAtLeast(0), (endMs + context).coerceAtMost(total))
    }

    fun adjust(edge: ClipEdge, requested: Long, total: Long): ClipRange {
        val gap = minOf(total, MIN_CLIP_MS)
        val bounded = requested.coerceIn(0, total)
        val snapped = when (bounded) {
            0L, total -> bounded
            else -> (bounded.toDouble() / STEP_MS).roundToLong() * STEP_MS
        }
        return when (edge) {
            ClipEdge.START -> copy(startMs = snapped.coerceIn(0, endMs - gap))
            ClipEdge.END -> copy(endMs = snapped.coerceIn(startMs + gap, total))
        }
    }

    companion object {
        const val STEP_MS = 100L
        const val MIN_CLIP_MS = 100L
        const val AUDITION_MS = 3000L
    }
}

enum class ClipEdge { START, END }

sealed class AudioPlaybackDuration(
    val storageKey: String,
    val labelRes: Int,
    val maxMillis: Long?,
) {
    data object FULL : AudioPlaybackDuration("full", R.string.duration_full, null)
    data object THIRTY_SECONDS : AudioPlaybackDuration("30s", R.string.duration_30s, 30_000L)
    data object SHORT_10S : AudioPlaybackDuration("short", R.string.duration_short, 10_000L)
    data class Custom(val sound: MeeqatSound, val range: ClipRange) : AudioPlaybackDuration(
        "clip|${sound.storageKey}|${range.startMs}|${range.endMs}", R.string.duration_custom, range.lengthMs,
    )

    fun forSound(sound: MeeqatSound): AudioPlaybackDuration =
        if (this is Custom && this.sound != sound) FULL else this

    companion object {
        val presets get() = listOf(FULL, SHORT_10S, THIRTY_SECONDS)
        fun fromStorageKey(key: String?): AudioPlaybackDuration {
            presets.firstOrNull { it.storageKey == key }?.let { return it }
            val fields = key?.split('|', limit = 5) ?: return FULL
            if (fields.size != 4 || fields[0] != "clip") return FULL
            val sound = MeeqatSound.overrideFromKey(fields[1]) ?: return FULL
            val start = fields[2].toLongOrNull() ?: return FULL
            val end = fields[3].toLongOrNull() ?: return FULL
            if (sound == MeeqatSound.SYSTEM_DEFAULT || start < 0 || end <= start || end > Int.MAX_VALUE) return FULL
            return Custom(sound, ClipRange(start, end))
        }
    }
}
