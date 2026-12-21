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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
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
import java.util.Calendar
import kotlin.math.hypot

@Composable
fun HomePage(reset: Int, onSwipeUp: () -> Unit) {
    val context = LocalContext.current
    val sizes = LocalSizes.current
    val haptics = LocalHapticFeedback.current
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
            Spacer(Modifier.height(h * 0.055f))

            // Hora y fecha dentro del círculo de batería, sobre el mismo margen izquierdo que las apps.
            // Tocar la hora abre las alarmas; la fecha, el calendario; el resto del círculo, la batería.
            ClockRing(
                battery = battery,
                showBattery = Store.showBattery,
                modifier = Modifier.padding(start = APP_EDGE),
                onTap = { Launch.battery(context) },
            ) {
                T(
                    clockText(context, now), sizes.clock,
                    Modifier.tap { Launch.alarms(context) },
                    weight = FontWeight.Light,
                )
                T(
                    dateText(now), sizes.date,
                    Modifier.tap { Launch.calendar(context) }.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.height(6.dp))

            val alarm = nextAlarm
            if (Store.showAlarm && alarm != null) {
                Row(
                    Modifier.padding(start = APP_EDGE - 6.dp).tap { Launch.alarms(context) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(R.drawable.ic_alarm, size = 13.dp, color = Mono.dim)
                    Spacer(Modifier.width(5.dp))
                    T(alarmText(context, now, alarm), sizes.small, color = Mono.dim)
                }
            }

            // Favoritos, centrados en el espacio libre y alineados a la izquierda.
            // Cada uno se toca en todo el ancho de la pantalla, de borde a borde.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val favorites = Store.favorites.mapNotNull { Apps.find(it) }
                // Con muchos favoritos y letra grande, las filas se achican para que entren todas.
                val rowHeight = if (favorites.isEmpty()) sizes.row else minOf(sizes.row, maxHeight / favorites.size)
                Column(Modifier.align(Alignment.CenterStart).fillMaxWidth()) {
                    favorites.forEach { app ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .tap(onLongClick = { menuApp = app }) {
                                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                    Launch.app(context, app)
                                }
                                .padding(horizontal = APP_EDGE),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            T(app.label, sizes.item)
                        }
                    }
                    if (favorites.isEmpty() && Apps.loaded) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(sizes.row)
                                .tap { SettingsActivity.open(context, SettingsActivity.FAVORITES) }
                                .padding(horizontal = APP_EDGE),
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
                    Icon(R.drawable.ic_call, size = 25.dp, label = "Teléfono")
                }
                Box(Modifier.size(56.dp).tap { Launch.camera(context) }, contentAlignment = Alignment.Center) {
                    Icon(R.drawable.ic_camera, size = 25.dp, label = "Cámara")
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

/**
 * Un círculo fino alrededor de la hora y la fecha: lleno con la batería al 100 %,
 * se va borrando en sentido antihorario a medida que baja. Late suave mientras carga.
 * El tamaño se calcula una sola vez con la fecha más larga posible, así no cambia día a día.
 */
@Composable
private fun ClockRing(
    battery: Battery,
    showBattery: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sizes = LocalSizes.current
    val font = LocalFont.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = Locale.getDefault()
    val diameter = remember(sizes, font, locale, density) {
        val clockStyle = TextStyle(fontSize = sizes.clock, fontFamily = font, fontWeight = FontWeight.Light)
        val dateStyle = TextStyle(fontSize = sizes.date, fontFamily = font)
        val clock = measurer.measure("00:00", clockStyle).size
        val cal = Calendar.getInstance()
        fun widest(pattern: String, field: Int, count: Int): String = (0 until count).map { i ->
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(field, if (field == Calendar.DAY_OF_WEEK) i + 1 else i)
            SimpleDateFormat(pattern, locale).format(cal.time)
        }.maxBy { measurer.measure(it, dateStyle).size.width }
        val de = if (dateWithDe(locale)) "de " else ""
        val longest = "${widest("EEEE", Calendar.DAY_OF_WEEK, 7)}, 30 $de${widest("MMMM", Calendar.MONTH, 12)}"
        val date = measurer.measure(longest, dateStyle).size
        with(density) {
            val gap = 2.dp.toPx()
            val halfH = (clock.height + gap + date.height) / 2f
            // Las letras no llenan la caja entera: se mide hasta donde llega la tinta.
            val clockCorner = hypot(clock.width / 2f, halfH - clock.height * 0.18f)
            val dateCorner = hypot(date.width / 2f, halfH - date.height * 0.25f)
            (2 * (maxOf(clockCorner, dateCorner) + 14.dp.toPx())).toDp()
        }
    }
    val pulse = if (showBattery && battery.charging && !battery.full) {
        val t = rememberInfiniteTransition(label = "carga")
        t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "pulso").value
    } else 1f

    Box(
        modifier
            .size(diameter)
            .then(if (showBattery) Modifier.semantics { contentDescription = "Batería ${battery.level} %" } else Modifier)
            .tap(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        if (showBattery) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 1.6.dp.toPx()
                val level = battery.level.coerceIn(0, 100) / 100f
                if (level > 0f) {
                    drawArc(
                        color = Mono.fg.copy(alpha = pulse),
                        startAngle = -90f,
                        sweepAngle = 360f * level,
                        useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/** Margen izquierdo de las apps de inicio; el círculo del reloj se alinea con él. */
private val APP_EDGE = 18.dp

/** En castellano y portugués la fecha lleva «de»: «domingo, 20 de diciembre». */
private fun dateWithDe(locale: Locale) = locale.language == "es" || locale.language == "pt"

private fun dateText(now: Long): String {
    val locale = Locale.getDefault()
    return SimpleDateFormat(if (dateWithDe(locale)) "EEEE, d 'de' MMMM" else "EEEE, d MMMM", locale).format(Date(now))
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
