package com.meeqat.app.platform.wallpaper

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.meeqat.app.data.prefs.SettingsRepository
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun Context.wallpaperPreviewIntent() =
    Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, PrayerWallpaperService::class.java),
    )

class PrayerWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = PrayerEngine()

    private inner class PrayerEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var updates: Job? = null
        private var ready = false
        private var image: Bitmap? = null
        private var scene: Pair<Background, Int?>? = null
        private var style = WallpaperStyle()
        private var label = ""
        private val changes = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setOffsetNotificationsEnabled(false)
            ContextCompat.registerReceiver(this@PrayerWallpaperService, changes, IntentFilter().apply {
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
                    combine(settings, wallpaperStyles(), ::Pair).collectLatest { (app, selected) ->
                        while (isActive) {
                            val schedule = withContext(Dispatchers.Default) { PrayerSchedule(app, Instant.now()) }
                            val timer = WallpaperCountdown(schedule)
                            val background = selected.background
                            val artwork = background.artwork(schedule.active.currentPrayer)
                            val key = background to artwork
                            if (scene != key || style.photoRevision != selected.photoRevision) {
                                image = try {
                                    loadWallpaperImage(background, artwork)
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (error: Exception) {
                                    Log.w("MeeqatWallpaper", "Image unavailable", error)
                                    null
                                }
                                scene = key
                            }
                            style = selected
                            label = timer.label(localized())
                            draw()
                            delay((timer.refreshAt.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1))
                        }
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    Log.w("MeeqatWallpaper", "Could not update wallpaper", error)
                }
            }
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
