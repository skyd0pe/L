package app.sereno.launcher.widget

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.sereno.launcher.R
import app.sereno.launcher.data.Store
import app.sereno.launcher.system.Launch
import app.sereno.launcher.system.rememberBattery
import app.sereno.launcher.system.rememberNow
import app.sereno.launcher.system.rememberResumeCount
import app.sereno.launcher.ui.Icon
import app.sereno.launcher.ui.LocalFont
import app.sereno.launcher.ui.Mono
import app.sereno.launcher.ui.T
import app.sereno.launcher.ui.tap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Los widgets propios, todos en blanco y negro. */
val BUILTIN_WIDGETS = listOf(
    Triple("agenda", "Agenda", "tus próximos eventos"),
    Triple("calendar", "Calendario", "el mes, de un vistazo"),
    Triple("note", "Nota", "un texto que queda a mano"),
    Triple("tasks", "Tareas", "una lista para tachar"),
    Triple("battery", "Batería", "carga y tiempo restante"),
)

fun builtinName(type: String) = BUILTIN_WIDGETS.firstOrNull { it.first == type }?.second ?: type

@Composable
fun BuiltinWidget(type: String) {
    when (type) {
        "agenda" -> AgendaWidget()
        "calendar" -> MonthWidget()
        "note" -> NoteWidget()
        "tasks" -> TasksWidget()
        "battery" -> BatteryWidget()
    }
}

@Composable
private fun WidgetTitle(text: String, modifier: Modifier = Modifier) {
    T(text, 12.sp, modifier.padding(bottom = 10.dp), color = Mono.dim, letterSpacing = 1.sp)
}

// ---------------- Agenda ----------------

private data class Event(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean)

@Composable
private fun AgendaWidget() {
    val context = LocalContext.current
    val resumes by rememberResumeCount()
    var granted by remember { mutableStateOf(hasCalendar(context)) }
    var denied by remember { mutableStateOf(false) }
    LaunchedEffect(resumes) { granted = hasCalendar(context) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
    }
    val now by rememberNow()
    val events by produceState(emptyList<Event>(), granted, now) {
        value = if (granted) withContext(Dispatchers.IO) { runCatching { queryEvents(context) }.getOrDefault(emptyList()) } else emptyList()
    }

    Column(Modifier.fillMaxWidth()) {
        WidgetTitle("agenda")
        when {
            !granted -> T(
                if (denied) "sin permiso: tocá para abrir los ajustes" else "tocá para ver tus próximos eventos",
                16.sp,
                Modifier.tap {
                    if (denied) {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        runCatching { context.startActivity(intent) }
                    } else ask.launch(Manifest.permission.READ_CALENDAR)
                },
                color = Mono.soft,
                maxLines = 2,
            )
            events.isEmpty() -> T("nada en los próximos 7 días", 16.sp, color = Mono.dim)
            else -> events.forEach { e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .tap { Launch.event(context, e.id, e.begin, e.end) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(eventWhen(context, e, now), 13.sp, Modifier.width(104.dp), color = Mono.dim)
                    T(e.title, 16.sp, Modifier.weight(1f))
                }
            }
        }
    }
}

private fun hasCalendar(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

private fun queryEvents(context: Context): List<Event> {
    val now = System.currentTimeMillis()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().let {
        android.content.ContentUris.appendId(it, now - 24 * 3600_000L)
        android.content.ContentUris.appendId(it, now + 7 * 24 * 3600_000L)
        it.build()
    }
    val projection = arrayOf(
        CalendarContract.Instances.EVENT_ID,
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY,
    )
    val out = ArrayList<Event>()
    context.contentResolver.query(
        uri, projection, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC",
    )?.use { c ->
        while (c.moveToNext()) {
            val e = Event(
                id = c.getLong(0),
                title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "(sin título)",
                begin = c.getLong(2),
                end = c.getLong(3),
                allDay = c.getInt(4) == 1,
            )
            val end = if (e.allDay) utcDayToLocal(e.end) else e.end
            if (end > now) out += e
        }
    }
    return out.take(6)
}

/** Los eventos de día completo vienen en medianoche UTC: los paso al día local. */
private fun utcDayToLocal(utc: Long): Long {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
    return Calendar.getInstance().apply {
        clear()
        set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun eventWhen(context: Context, e: Event, now: Long): String {
    val start = if (e.allDay) utcDayToLocal(e.begin) else e.begin
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val day = Calendar.getInstance().apply { timeInMillis = start }
    val diff = daysBetween(today, day)
    val dayText = when {
        diff <= 0 -> "hoy"
        diff == 1 -> "mañana"
        else -> SimpleDateFormat("EEE d", Locale.getDefault()).format(Date(start)).replace(".", "")
    }
    if (e.allDay) return dayText
    if (diff < 0 || (diff == 0 && e.begin < now)) return "ahora"
    return dayText + " " + app.sereno.launcher.ui.clockText(context, e.begin)
}

private fun daysBetween(a: Calendar, b: Calendar): Int {
    fun startOf(c: Calendar) = (c.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return Math.round((startOf(b) - startOf(a)) / 86_400_000.0).toInt()
}

// ---------------- Calendario del mes ----------------

@Composable
private fun MonthWidget() {
    val context = LocalContext.current
    val now by rememberNow()
    var offset by remember { mutableIntStateOf(0) }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val month = (today.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, offset)
    }
    val first = month.firstDayOfWeek
    val lead = (month.get(Calendar.DAY_OF_WEEK) - first + 7) % 7
    val days = month.getActualMaximum(Calendar.DAY_OF_MONTH)
    val isThisMonth = offset == 0
    val todayNum = today.get(Calendar.DAY_OF_MONTH)

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            T(
                SimpleDateFormat("LLLL yyyy", Locale.getDefault()).format(month.time).lowercase(),
                12.sp, Modifier.weight(1f).tap { offset = 0 }, color = Mono.dim, letterSpacing = 1.sp,
            )
            T("‹", 18.sp, Modifier.tap { offset-- }.padding(horizontal = 14.dp), color = Mono.dim)
            T("›", 18.sp, Modifier.tap { offset++ }.padding(horizontal = 14.dp), color = Mono.dim)
        }
        val names = (0 until 7).map { i ->
            val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, (first - 1 + i) % 7 + 1) }
            SimpleDateFormat("EEE", Locale.getDefault()).format(c.time).take(1).uppercase()
        }
        Row(Modifier.fillMaxWidth()) {
            names.forEach { n ->
                Box(Modifier.weight(1f).height(26.dp), contentAlignment = Alignment.Center) { T(n, 11.sp, color = Mono.dim) }
            }
        }
        val cells = lead + days
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val day = r * 7 + c - lead + 1
                    Box(Modifier.weight(1f).height(36.dp), contentAlignment = Alignment.Center) {
                        if (day in 1..days) {
                            val isToday = isThisMonth && day == todayNum
                            val past = (offset < 0) || (isThisMonth && day < todayNum)
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .background(if (isToday) Mono.fg else Color.Transparent, CircleShape)
                                    .tap {
                                        val t = (month.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day); set(Calendar.HOUR_OF_DAY, 9) }
                                        Launch.calendar(context, t.timeInMillis)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                T(
                                    day.toString(), 14.sp,
                                    color = when {
                                        isToday -> Mono.bg
                                        past -> Mono.dim
                                        else -> Mono.fg
                                    },
                                    weight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Nota ----------------

@Composable
private fun NoteWidget() {
    Column(Modifier.fillMaxWidth()) {
        WidgetTitle("nota")
        PlainField(
            value = Store.note,
            onValueChange = Store::changeNote,
            placeholder = "escribí algo…",
            singleLine = false,
        )
    }
}

// ---------------- Tareas ----------------

@Composable
private fun TasksWidget() {
    var draft by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth()) {
        WidgetTitle("tareas")
        Store.tasks.forEach { task ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .tap { Store.toggleTask(task.id) }
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(15.dp)
                        .border(1.dp, if (task.done) Mono.dim else Mono.fg, RoundedCornerShape(3.dp))
                        .background(if (task.done) Mono.dim else Color.Transparent, RoundedCornerShape(3.dp))
                )
                Spacer(Modifier.width(14.dp))
                T(
                    task.text, 16.sp, Modifier.weight(1f),
                    color = if (task.done) Mono.dim else Mono.fg,
                    strike = task.done,
                    maxLines = 3,
                )
                if (task.done) {
                    Box(Modifier.size(30.dp).tap { Store.removeTask(task.id) }, contentAlignment = Alignment.Center) {
                        Icon(R.drawable.ic_close, size = 16.dp, color = Mono.dim)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        PlainField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = "+ nueva tarea",
            singleLine = true,
            onDone = {
                Store.addTask(draft)
                draft = ""
            },
        )
    }
}

// ---------------- Batería ----------------

@Composable
private fun BatteryWidget() {
    val b by rememberBattery()
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().tap { Launch.battery(context) }) {
        WidgetTitle("batería")
        Row(verticalAlignment = Alignment.Bottom) {
            T(b.level.toString(), 44.sp, weight = FontWeight.Light)
            T("%", 18.sp, Modifier.padding(bottom = 8.dp, start = 2.dp), color = Mono.dim)
            Spacer(Modifier.weight(1f))
            val status = when {
                b.full -> "cargada"
                b.charging && b.minutesToFull > 0 -> "cargando · falta ${duration(b.minutesToFull)}"
                b.charging -> "cargando"
                b.level <= 15 -> "batería baja"
                else -> ""
            }
            T(status, 13.sp, Modifier.padding(bottom = 10.dp), color = Mono.dim)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(Mono.faint)) {
            Box(Modifier.fillMaxWidth(b.level / 100f).height(2.dp).background(Mono.fg))
        }
    }
}

private fun duration(minutes: Long): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h h"
        else -> "$h h $m min"
    }
}

// ---------------- Campo de texto simple ----------------

@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    onDone: (() -> Unit)? = null,
) {
    val style = TextStyle(color = Mono.fg, fontSize = 16.sp, fontFamily = LocalFont.current, lineHeight = 24.sp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        textStyle = style,
        singleLine = singleLine,
        minLines = 1,
        cursorBrush = SolidColor(Mono.fg),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        decorationBox = { inner ->
            Box(Modifier.padding(vertical = 6.dp)) {
                if (value.isEmpty()) T(placeholder, 16.sp, color = Mono.dim)
                inner()
            }
        },
    )
}
