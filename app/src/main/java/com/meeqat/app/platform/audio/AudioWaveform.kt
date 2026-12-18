package com.meeqat.app.platform.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import com.meeqat.app.domain.model.MeeqatSound
import java.io.DataInputStream
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Decode only amplitudes, never keep the full PCM recording in memory. */
internal object AudioWaveform {
    suspend fun read(
        context: Context, sound: MeeqatSound, path: String?, onDuration: (Long) -> Unit,
    ): FloatArray = withContext(Dispatchers.IO) {
        if (sound.rawResId != null) {
            // Stable storage keys also work when the release resource optimizer renames drawables.
            val asset = "waveforms/meeqat_${sound.storageKey}.wave"
            val cached = runCatching {
                DataInputStream(context.assets.open(asset)).use { input ->
                    val ms = input.readInt().toLong()
                    val bytes = input.readBytes()
                    require(ms > 0 && bytes.isNotEmpty())
                    ms to FloatArray(bytes.size) { (bytes[it].toInt() and 255) / 255f }
                }
            }.getOrNull()
            if (cached != null) {
                withContext(Dispatchers.Main) { onDuration(cached.first) }
                return@withContext cached.second
            }
        }
        val extractor = MediaExtractor()
        try {
            val uri = context.soundUri(sound, path)
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            val micros = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0
            val total = if (micros > 0) micros / 1000 else {
                val metadata = MediaMetadataRetriever()
                try {
                    metadata.setDataSource(context, uri)
                    metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                } finally {
                    metadata.release()
                }
            }
            require(total in 1..Int.MAX_VALUE.toLong())
            withContext(Dispatchers.Main) { onDuration(total) }
            decode(extractor, format, total)
        } finally {
            extractor.release()
        }
    }

    private suspend fun decode(source: MediaExtractor, format: MediaFormat, total: Long): FloatArray {
        val decoder = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
        // Sample the mean energy in short bins. A single loud peak must not
        // flatten the shape of an entire phrase, especially when zoomed out.
        val energy = FloatArray((total / 15).coerceIn(256, 32_768).toInt())
        val counts = IntArray(energy.size)
        try {
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var eof = false
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floating = false
            var lastOutput = SystemClock.elapsedRealtime()
            while (true) {
                currentCoroutineContext().ensureActive()
                check(SystemClock.elapsedRealtime() - lastOutput < 8000)
                val input = if (eof) -1 else decoder.dequeueInputBuffer(2_000)
                if (input >= 0) {
                    val buffer = requireNotNull(decoder.getInputBuffer(input))
                    val size = source.readSampleData(buffer, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        eof = true
                    } else {
                        decoder.queueInputBuffer(input, 0, size, source.sampleTime, 0)
                        source.advance()
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, 2_000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val pcm = decoder.outputFormat
                    rate = pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floating = pcm.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        pcm.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
                if (output < 0) continue
                lastOutput = SystemClock.elapsedRealtime()
                val pcm = decoder.getOutputBuffer(output)?.order(ByteOrder.LITTLE_ENDIAN)
                if (pcm != null && info.size > 0) {
                    val frameBytes = (if (floating) 4 else 2) * channels
                    // One point per 16 frames gives sub-millisecond spacing at common sample rates.
                    for (frame in 0 until info.size / frameBytes step 16) {
                        val timeUs = info.presentationTimeUs + frame * 1_000_000L / rate
                        val bucket = ((timeUs * energy.size) / (total * 1000)).coerceIn(0, energy.lastIndex.toLong()).toInt()
                        val offset = info.offset + frame * frameBytes
                        for (channel in 0 until channels) {
                            val value = if (floating) pcm.getFloat(offset + 4 * channel)
                                else pcm.getShort(offset + 2 * channel) / 32768f
                            energy[bucket] += value * value
                            counts[bucket]++
                        }
                    }
                }
                decoder.releaseOutputBuffer(output, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } finally {
            decoder.release()
        }
        for (i in energy.indices) energy[i] = sqrt(energy[i] / counts[i].coerceAtLeast(1))
        val high = energy.sortedArray()[energy.size * 98 / 100].coerceAtLeast(.001f)
        for (i in energy.indices) energy[i] = (energy[i] / high).coerceIn(0f, 1f)
        return energy
    }
}
