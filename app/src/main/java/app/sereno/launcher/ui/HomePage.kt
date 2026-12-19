package app.sereno.launcher.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.sereno.launcher.R
import app.sereno.launcher.SettingsActivity
import app.sereno.launcher.data.AppEntry
import app.sereno.launcher.data.Apps
import app.sereno.launcher.data.Store
import app.sereno.launcher.system.Battery
import app.sereno.launcher.system.Launch
import app.sereno.launcher.system.rememberBattery
import app.sereno.launcher.system.rememberNextAlarm
import app.sereno.launcher.system.rememberNow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin

@Composable
fun HomePage(reset: Int, onSwipeUp: () -> Unit) {
    val context = LocalContext.current
    val sizes = LocalSizes.current
    val now by rememberNow()
    val battery by rememberBattery()
    val nextAlarm by rememberNextAlarm()
    var menuApp by remember { mutableStateOf<AppEntry?>(null) }
    var homeMenu by remember { mutableStateOf(false) }
    val swipeUp by rememberUpdatedState(onSwipeUp)

    // Al tocar el botón de inicio se cierran los menús abiertos.
    LaunchedEffect(reset) {
        menuApp = null
        homeMenu = false
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onLongPress = { homeMenu = true }) }
            .pointerInput(Unit) {
                val threshold = 72.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total > threshold && Store.swipeDownNotifications) Launch.expandNotifications(context)
                        else if (total < -threshold && Store.swipeUpSearch) swipeUp()
                    },
                    onVerticalDrag = { change, dy ->
                        total += dy
                        change.consume()
                    },
                )
            }
            .systemBarsPadding()
    ) {
        val h = maxHeight
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(h * 0.05f))
            Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) {
                if (Store.showBattery) {
                    BatteryArc(battery, Modifier.size(width = 40.dp, height = 20.dp).tap { Launch.battery(context) })
                }
            }
            Spacer(Modifier.height(h * 0.04f))

            // Reloj: un toque abre las alarmas.
            T(
                clockText(context, now), sizes.clock,
                Modifier.align(Alignment.CenterHorizontally).tap { Launch.alarms(context) }.padding(horizontal = 12.dp),
                weight = FontWeight.Medium,
            )
            T(
                SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)), sizes.date,
                Modifier.align(Alignment.CenterHorizontally).tap { Launch.calendar(context) }.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            val alarm = nextAlarm
            if (Store.showAlarm && alarm != null) {
                Row(
                    Modifier.align(Alignment.CenterHorizontally).tap { Launch.alarms(context) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(R.drawable.ic_alarm, size = 13.dp, color = Mono.dim)
                    Spacer(Modifier.width(5.dp))
                    T(alarmText(context, now, alarm), sizes.small, color = Mono.dim)
                }
            }

            // Favoritos, centrados en el espacio libre y alineados a la izquierda.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 18.dp)) {
                    val favorites = Store.favorites.mapNotNull { Apps.find(it) }
                    favorites.forEach { app ->
                        Box(
                            Modifier
                                .height(sizes.row)
                                .tap(onLongClick = { menuApp = app }) { Launch.app(context, app) },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            T(app.label, sizes.item)
                        }
                    }
                    if (favorites.isEmpty() && Apps.loaded) {
                        Box(
                            Modifier.height(sizes.row).tap { SettingsActivity.open(context, SettingsActivity.FAVORITES) },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            T("elegí tus apps de inicio", sizes.item, color = Mono.dim)
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.size(56.dp).tap { Launch.dialer(context) }, contentAlignment = Alignment.Center) {
                    Icon(R.drawable.ic_call, size = 25.dp)
                }
                Box(Modifier.size(56.dp).tap { Launch.camera(context) }, contentAlignment = Alignment.Center) {
                    Icon(R.drawable.ic_camera, size = 25.dp)
                }
            }
        }
    }

    menuApp?.let { AppOptionsDialog(it, fromHome = true) { menuApp = null } }

    if (homeMenu) {
        MonoDialog({ homeMenu = false }) {
            DialogOption("elegir apps de inicio") {
                homeMenu = false
                SettingsActivity.open(context, SettingsActivity.FAVORITES)
            }
            DialogOption("ajustes") {
                homeMenu = false
                SettingsActivity.open(context, null)
            }
        }
    }
}

/** Un arco fino que se completa con la carga de la batería; late suave mientras carga. */
@Composable
fun BatteryArc(battery: Battery, modifier: Modifier = Modifier) {
    val pulse = if (battery.charging && !battery.full) {
        val t = rememberInfiniteTransition(label = "carga")
        t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "pulso").value
    } else 1f
    Canvas(modifier) {
        val stroke = 1.7.dp.toPx()
        val sweep = 110f
        val radius = (size.width - stroke) / 2f / sin(Math.toRadians(sweep / 2.0)).toFloat()
        val center = Offset(size.width / 2f, size.height / 2f - (radius * (1 - kotlin.math.cos(Math.toRadians(sweep / 2.0)).toFloat())) / 2f + radius)
        val topLeft = Offset(center.x - radius, center.y - radius)
        val arc = Size(radius * 2, radius * 2)
        val start = -90f - sweep / 2
        drawArc(Mono.faint, start, sweep, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        val level = battery.level.coerceIn(0, 100) / 100f
        if (level > 0f) {
            drawArc(
                Mono.fg.copy(alpha = if (battery.level <= 15 && !battery.charging) 0.55f else pulse),
                start, sweep * level, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}

private fun is24h(context: android.content.Context) = when (Store.clockFormat) {
    1 -> false
    2 -> true
    else -> DateFormat.is24HourFormat(context)
}

fun clockText(context: android.content.Context, now: Long): String =
    SimpleDateFormat(if (is24h(context)) "H:mm" else "h:mm", Locale.getDefault()).format(Date(now))

private fun alarmText(context: android.content.Context, now: Long, alarm: Long): String {
    val time = clockText(context, alarm)
    return if (alarm - now < 24 * 60 * 60 * 1000L) time
    else SimpleDateFormat("EEE", Locale.getDefault()).format(Date(alarm)).trimEnd('.') + " " + time
}
