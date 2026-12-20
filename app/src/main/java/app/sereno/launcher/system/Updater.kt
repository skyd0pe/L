package app.sereno.launcher.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Actualización desde GitHub: cada versión que compila el repo queda publicada
 * como "release" con su APK. Sereno mira la última, la baja y la instala encima
 * (misma firma, así que favoritos, carpetas y widgets se mantienen).
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/skyd0pe/L/releases/latest"
    private const val CHECK_EVERY = 6 * 60 * 60 * 1000L

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val build: Long, val url: String) : State
        data class Downloading(val percent: Int) : State
        data object Installing : State
        data class Failed(val message: String) : State
    }

    var state by mutableStateOf<State>(State.Idle); private set

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var lastCheck = 0L
    private var offered: State.Available? = null

    private val busy get() = state is State.Checking || state is State.Downloading || state is State.Installing

    /** Número de esta versión (lo pone la compilación de GitHub; 1 en una copia hecha a mano). */
    fun build(context: Context): Long = runCatching {
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
    }.getOrDefault(0L)

    /** Mira en silencio cada algunas horas (al volver al launcher). */
    fun checkIfDue(context: Context) {
        if (System.currentTimeMillis() - lastCheck > CHECK_EVERY) check(context)
    }

    fun check(context: Context) {
        if (busy || state is State.Available) return
        val app = context.applicationContext
        lastCheck = System.currentTimeMillis()
        state = State.Checking
        worker.execute {
            val next = runCatching { latest(app) }.getOrElse { State.Failed("No se pudo buscar. Revisá la conexión.") }
            main.post {
                offered = next as? State.Available
                state = next
            }
        }
    }

    private fun latest(context: Context): State {
        val conn = open(LATEST).apply { setRequestProperty("Accept", "application/vnd.github+json") }
        try {
            if (conn.responseCode == 404) return State.UpToDate // todavía no hay ninguna versión publicada
            if (conn.responseCode != 200) error("GitHub respondió ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val build = json.getString("tag_name").filter { it.isDigit() }.toLong()
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first { it.getString("name").endsWith(".apk") }
            return if (build > build(context)) State.Available(build, apk.getString("browser_download_url")) else State.UpToDate
        } finally {
            conn.disconnect()
        }
    }

    fun install(context: Context, update: State.Available) {
        if (busy) return
        val app = context.applicationContext
        // La primera vez Android pide permitirle a Sereno instalar apps.
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            Launch.toast(app, "Permití instalar apps desde Sereno y volvé a tocar «instalar»")
            runCatching {
                app.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        state = State.Downloading(0)
        worker.execute {
            val installer = app.packageManager.packageInstaller
            var sessionId = -1
            runCatching {
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(app.packageName)
                    // Desde la segunda actualización Android puede instalarla sin preguntar.
                    if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    val conn = open(update.url)
                    try {
                        if (conn.responseCode != 200) error("descarga ${conn.responseCode}")
                        val total = conn.contentLengthLong
                        conn.inputStream.use { input ->
                            session.openWrite("sereno.apk", 0, total).use { out ->
                                val buffer = ByteArray(64 * 1024)
                                var done = 0L
                                var shown = -1
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    out.write(buffer, 0, n)
                                    done += n
                                    val percent = if (total > 0) (done * 100 / total).toInt() else 0
                                    if (percent != shown) {
                                        shown = percent
                                        main.post { state = State.Downloading(percent) }
                                    }
                                }
                                session.fsync(out)
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    main.post { state = State.Installing }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val result = PendingIntent.getBroadcast(app, sessionId, Intent(app, UpdateReceiver::class.java), flags)
                    session.commit(result.intentSender)
                }
            }.onFailure {
                if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
                main.post { state = State.Failed("No se pudo bajar la versión nueva. Probá de nuevo.") }
            }
        }
    }

    internal fun onResult(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android muestra su propia ventana para confirmar la instalación.
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm != null) runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PackageInstaller.STATUS_SUCCESS -> state = State.UpToDate
            PackageInstaller.STATUS_FAILURE_ABORTED -> state = offered ?: State.Idle // cancelada: se puede volver a tocar
            else -> state = State.Failed("Android no instaló la versión nueva.")
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Sereno")
        }
}

/** Recibe de Android cómo va la instalación. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onResult(context, intent)
}
