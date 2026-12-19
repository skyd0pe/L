package app.sereno.launcher.system

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Escucha transmisiones del sistema mientras el composable esté en pantalla. */
@Composable
private fun SystemBroadcast(vararg actions: String, onReceive: (Intent?) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(context, *actions) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = onReceive(intent)
        }
        val filter = IntentFilter().apply { actions.forEach(::addAction) }
        val sticky = ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (sticky != null) onReceive(sticky)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
}

/** La hora actual, que cambia cada minuto y al volver al launcher. */
@Composable
fun rememberNow(): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    SystemBroadcast(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) {
        now.longValue = System.currentTimeMillis()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now.longValue = System.currentTimeMillis() }
    return now
}

/** Un contador que sube cada vez que el launcher vuelve a primer plano. */
@Composable
fun rememberResumeCount(): State<Int> {
    val count = remember { mutableStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { count.value++ }
    return count
}

@Immutable
data class Battery(val level: Int, val charging: Boolean, val full: Boolean, val minutesToFull: Long)

@Composable
fun rememberBattery(): State<Battery> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Battery(100, false, false, -1)) }
    SystemBroadcast(Intent.ACTION_BATTERY_CHANGED) { intent ->
        if (intent == null) return@SystemBroadcast
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || (plugged && status != BatteryManager.BATTERY_STATUS_DISCHARGING)
        val full = status == BatteryManager.BATTERY_STATUS_FULL
        val minutes = if (charging && Build.VERSION.SDK_INT >= 28) {
            val ms = context.getSystemService(BatteryManager::class.java)?.computeChargeTimeRemaining() ?: -1
            if (ms > 0) ms / 60000 else -1
        } else -1
        state.value = Battery(if (level >= 0) level * 100 / scale else 100, charging, full, minutes)
    }
    return state
}

/** Momento de la próxima alarma, o null si no hay ninguna. */
@Composable
fun rememberNextAlarm(): State<Long?> {
    val context = LocalContext.current
    val alarms = remember { context.getSystemService(AlarmManager::class.java) }
    val state = remember { mutableStateOf(alarms?.nextAlarmClock?.triggerTime) }
    SystemBroadcast(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) { state.value = alarms?.nextAlarmClock?.triggerTime }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state.value = alarms?.nextAlarmClock?.triggerTime }
    return state
}
