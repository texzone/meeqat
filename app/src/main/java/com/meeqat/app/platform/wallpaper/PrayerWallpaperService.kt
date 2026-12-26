package com.meeqat.app.platform.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.meeqat.app.data.prefs.SettingsRepository
import com.meeqat.app.data.updater.NightSky
import com.meeqat.app.localized
import com.meeqat.app.platform.PrayerSchedule
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun Context.wallpaperPreviewIntent() =
    Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, PrayerWallpaperService::class.java),
    )

// A test lives only in this process. Never save the draft or swap the user's photo.
internal class PositionTrial(val style: WallpaperStyle, val until: Long) {
    fun applyTo(saved: WallpaperStyle, now: Long): WallpaperStyle = if (now >= until) saved else saved.copy(
        x = style.x, y = style.y, inset = style.inset, size = style.size, serif = style.serif, gold = style.gold,
        showText = style.showText,
    )

    companion object {
        val current = MutableStateFlow<PositionTrial?>(null)
    }
}

internal fun Context.hasMeeqatLockWallpaper(): Boolean {
    // Earlier Android versions share the home wallpaper and restrict wallpaper queries.
    if (Build.VERSION.SDK_INT < 34) {
        val manager = WallpaperManager.getInstance(this)
        return PrayerWallpaperService.activeEngines > 0 && manager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0
    }
    return runCatching {
        WallpaperManager.getInstance(this).getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component ==
            ComponentName(this, PrayerWallpaperService::class.java)
    }.getOrDefault(false)
}

class PrayerWallpaperService : WallpaperService() {
    internal companion object {
        var activeEngines = 0
            private set
    }

    override fun onCreateEngine(): Engine = PrayerEngine()

    private inner class PrayerEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var updates: Job? = null
        private var ready = false
        private var image: Bitmap? = null
        private var scene: Triple<Background, Int?, NightSky?>? = null
        private var style = WallpaperStyle()
        private var label: WallpaperLabel? = null
        private val changes = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            if (!isPreview) activeEngines++
            setOffsetNotificationsEnabled(false)
            ContextCompat.registerReceiver(this@PrayerWallpaperService, changes, IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_LOCALE_CHANGED)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            ready = true
            refresh()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = draw()

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) refresh() else updates?.cancel()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            ready = false
            updates?.cancel()
            image = null
            scene = null
        }

        override fun onDestroy() {
            if (!isPreview) activeEngines--
            scope.cancel()
            unregisterReceiver(changes)
            super.onDestroy()
        }

        private fun refresh() {
            updates?.cancel()
            if (!ready || !isVisible) return
            updates = scope.launch {
                val settings = SettingsRepository(applicationContext).settingsFlow
                try {
                    combine(settings, wallpaperStyles(), PositionTrial.current, ::Triple).collectLatest { (app, selected, trial) ->
                        while (isActive) {
                            val schedule = withContext(Dispatchers.Default) { PrayerSchedule(app, Instant.now()) }
                            val timer = WallpaperCountdown(schedule)
                            val background = selected.background
                            val artwork = background.artwork(schedule.scenePeriod)
                            val sky = selected.skyAt(schedule.prayerSlot)
                            val key = Triple(background, artwork, sky)
                            if (scene != key || style.photoRevision != selected.photoRevision) {
                                image = try {
                                    loadWallpaperImage(background, artwork, sky = sky)
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (error: Exception) {
                                    Log.w("MeeqatWallpaper", "Image unavailable", error)
                                    null
                                }
                                scene = key.takeUnless { sky != null && image == null }
                            }
                            style = if (trial != null && !isPreview && showingLockScreen()) {
                                trial.applyTo(selected, SystemClock.elapsedRealtime())
                            } else selected
                            label = if (style.showText) timer.label(localized()) else null
                            draw()
                            val nextTick = timer.nextRefreshAt(style.showText).toEpochMilli() - System.currentTimeMillis()
                            val remaining = (trial?.until ?: 0L) - SystemClock.elapsedRealtime()
                            delay((if (remaining > 0) minOf(nextTick, remaining) else nextTick).coerceAtLeast(1))
                        }
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    Log.w("MeeqatWallpaper", "Could not update wallpaper", error)
                }
            }
        }

        private fun showingLockScreen(): Boolean {
            if (Build.VERSION.SDK_INT >= 34) {
                if (wallpaperFlags == WallpaperManager.FLAG_SYSTEM) return false
                if (wallpaperFlags == WallpaperManager.FLAG_LOCK) return true
            }
            return getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        }

        private fun draw() {
            if (!ready || !surfaceHolder.surface.isValid) return
            val canvas = surfaceHolder.lockCanvas() ?: return
            try {
                canvas.drawWallpaper(style, image, label)
            } finally {
                surfaceHolder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
