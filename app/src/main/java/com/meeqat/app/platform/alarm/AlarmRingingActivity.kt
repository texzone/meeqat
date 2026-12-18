package com.meeqat.app.platform.alarm

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.localized
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.MeeqatTheme
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.ObsidianDeep
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

class AlarmRingingActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(newBase.localized())
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        configureLockScreenWindow()

        val initialPrayerKey = intent.getStringExtra(AlarmRingingService.EXTRA_PRAYER_KEY) ?: "fajr"
        val initialPrayerName = intent.getStringExtra(AlarmRingingService.EXTRA_PRAYER_NAME) ?: getString(R.string.alarm_title)
        val initialRuleDesc = intent.getStringExtra(AlarmRingingService.EXTRA_RULE_DESC).orEmpty()
        val initialWindowEnd = intent.getStringExtra(AlarmRingingService.EXTRA_WINDOW_END_TEXT).orEmpty()
        val initialSnooze = intent.getIntExtra(AlarmRingingService.EXTRA_SNOOZE_MIN, 5)

        setContent {
            MeeqatTheme {
                val ringing by AlarmRingingService.isRinging.collectAsState()
                val livePayload by AlarmRingingService.activePayload.collectAsState()

                // Prevent accidental Back press from hiding UI while alarm keeps ringing
                BackHandler(enabled = true) { /* require explicit Dismiss or Snooze */ }

                LaunchedEffect(ringing) {
                    if (!ringing) finish()
                }

                val prayerType = PrayerType.fromStorageKey(livePayload?.prayerKey ?: initialPrayerKey)
                val prayerName = livePayload?.prayerName ?: initialPrayerName
                val ruleDesc = livePayload?.ruleDesc ?: initialRuleDesc
                val windowEnd = livePayload?.windowEndText ?: initialWindowEnd
                val snoozeMin = livePayload?.snoozeMinutes ?: initialSnooze

                AlarmRingingScreen(
                    prayerType = prayerType,
                    prayerName = prayerName,
                    ruleDesc = ruleDesc,
                    windowEndText = windowEnd,
                    snoozeMinutes = snoozeMin,
                    repeat = livePayload?.repeat,
                    onDismiss = {
                        AlarmRingingService.dismiss(this)
                        finish()
                    },
                    onSnooze = {
                        AlarmRingingService.snooze(this)
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val payload = AlarmRingingService.activePayload.value
            if (payload?.repeat != null && System.currentTimeMillis() + payload.snoozeMinutes * 60_000L >= payload.repeat.endMillis) return true
            AlarmRingingService.snooze(this)
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun configureLockScreenWindow() {
        // Never call requestDismissKeyguard() — show cleanly OVER the lock screen without popping PIN/biometrics
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun AlarmRingingScreen(
    prayerType: PrayerType,
    prayerName: String,
    ruleDesc: String,
    windowEndText: String,
    snoozeMinutes: Int,
    repeat: RepeatSpec?,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val context = LocalContext.current
    val is24h = remember(context) { DateFormat.is24HourFormat(context) }
    val timePattern = remember(is24h) { DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h:mm") }
    val amPmPattern = remember { DateTimeFormatter.ofPattern("a") }

    val transition = rememberInfiniteTransition(label = "alarm_halo")
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    var canSnooze by remember(repeat) { mutableStateOf(true) }
    var nowText by remember { mutableStateOf(LocalTime.now().format(timePattern)) }
    var amPm by remember { mutableStateOf(if (is24h) "" else LocalTime.now().format(amPmPattern)) }
    LaunchedEffect(is24h, repeat, snoozeMinutes) {
        while (true) {
            canSnooze = repeat == null || System.currentTimeMillis() + snoozeMinutes * 60_000L < repeat.endMillis
            val t = LocalTime.now()
            nowText = t.format(timePattern)
            amPm = if (is24h) "" else t.format(amPmPattern)
            delay(1_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ObsidianDeep, Color(0xFF121830), Color(0xFF1D172B)),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.36f)
            val baseRadius = size.minDimension * 0.34f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ChampagneGold.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = baseRadius * 1.45f * pulse,
                ),
                radius = baseRadius * 1.45f * pulse,
                center = center,
            )
            drawCircle(
                color = ChampagneGold.copy(alpha = 0.30f),
                radius = baseRadius * pulse,
                center = center,
                style = Stroke(width = 1.5f),
            )
            drawCircle(
                color = ChampagneGold.copy(alpha = 0.16f),
                radius = baseRadius * 1.24f * pulse,
                center = center,
                style = Stroke(width = 1f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 28.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.alarm_title),
                    style = MeeqatTypography.labelMedium,
                    letterSpacing = 3.sp,
                    color = ChampagneGold.copy(alpha = 0.85f),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = prayerType.arabicName,
                    style = MeeqatTypography.arabicCalligraphy,
                    fontSize = 30.sp,
                    color = ChampagneGold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = prayerName,
                    style = MeeqatTypography.displaySerif,
                    fontSize = 44.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                if (ruleDesc.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .background(ChampagneGold.copy(alpha = 0.14f), RoundedCornerShape(50))
                            .border(1.dp, ChampagneGold.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = ruleDesc,
                            style = MeeqatTypography.labelMedium,
                            color = ChampagneGold,
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = nowText,
                        style = MeeqatTypography.tabularHero,
                        fontSize = 74.sp,
                        color = Color.White,
                    )
                    if (amPm.isNotBlank()) {
                        Text(
                            text = " $amPm",
                            style = MeeqatTypography.bodyMedium,
                            fontSize = 20.sp,
                            color = ChampagneGold.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 14.dp),
                        )
                    }
                }
                if (windowEndText.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.window_ends, windowEndText),
                        style = MeeqatTypography.bodyMedium,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = ObsidianDeep,
                    ),
                ) {
                    Text(
                        text = if (repeat != null) stringResource(R.string.acknowledge) else stringResource(R.string.dismiss_alarm),
                        style = MeeqatTypography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                    )
                }

                OutlinedButton(
                    onClick = onSnooze,
                    enabled = canSnooze,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = if (canSnooze) stringResource(R.string.snooze) + " · " + stringResource(R.string.minute_count, snoozeMinutes) else stringResource(R.string.snooze_exceeds),
                        style = MeeqatTypography.labelLarge,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
