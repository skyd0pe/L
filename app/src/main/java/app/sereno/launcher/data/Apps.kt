package app.sereno.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.Executors

data class AppEntry(
    /** "paquete/clase#perfil": identifica la app aunque haya una copia en el perfil de trabajo. */
    val key: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    val systemLabel: String,
    val installTime: Long,
    val isWork: Boolean,
) {
    val label: String get() = Store.labels[key] ?: systemLabel
}

/** Lista de apps instaladas, siempre al día gracias a LauncherApps. */
object Apps {
    var list by mutableStateOf(listOf<AppEntry>()); internal set
    var loaded by mutableStateOf(false); internal set

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
        val launcherApps = appContext.getSystemService(LauncherApps::class.java)
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = reload()
            override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
            override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
            override fun onPackagesAvailable(p: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
            override fun onPackagesUnavailable(p: Array<out String>, user: UserHandle, replacing: Boolean) = reload()
            override fun onPackagesSuspended(p: Array<out String>, user: UserHandle) = reload()
            override fun onPackagesUnsuspended(p: Array<out String>, user: UserHandle) = reload()
        }, main)
        reload()
    }

    fun reload() {
        worker.execute {
            val result = runCatching { query() }.getOrNull() ?: return@execute
            main.post {
                list = result
                loaded = true
            }
        }
    }

    fun find(key: String): AppEntry? = list.firstOrNull { it.key == key }

    private fun query(): List<AppEntry> {
        val launcherApps = appContext.getSystemService(LauncherApps::class.java)
        val users = appContext.getSystemService(UserManager::class.java)
        val me = Process.myUserHandle()
        val out = ArrayList<AppEntry>()
        for (user in users.userProfiles) {
            val serial = users.getSerialNumberForUser(user)
            for (info in launcherApps.getActivityList(null, user)) {
                val cn = info.componentName
                out += AppEntry(
                    key = "${cn.packageName}/${cn.className}#$serial",
                    packageName = cn.packageName,
                    component = cn,
                    user = user,
                    systemLabel = info.label?.toString()?.trim().orEmpty().ifEmpty { cn.packageName },
                    installTime = info.firstInstallTime,
                    isWork = user != me,
                )
            }
        }
        return out
    }
}

/** Comparación y búsqueda sin importar mayúsculas ni tildes. */
object Text {
    private val collator: Collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }

    /** Orden alfabético sin tildes ni mayúsculas, con el espacio antes que las letras ("Age of…" antes que "AgendaPro"). */
    fun sort(apps: List<AppEntry>): List<AppEntry> =
        apps.map { it to normalize(it.label) }
            .sortedWith { a, b -> a.second.compareTo(b.second).takeIf { it != 0 } ?: collator.compare(a.first.label, b.first.label) }
            .map { it.first }

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)

    /** Letra para el índice lateral: A–Z, el número tal cual, o # para lo demás. */
    fun initial(s: String): String {
        val c = normalize(s).firstOrNull { !it.isWhitespace() } ?: return "#"
        return when {
            c in 'a'..'z' -> c.uppercaseChar().toString()
            c.isDigit() -> c.toString()
            c.isLetter() -> c.uppercase()
            else -> "#"
        }
    }

    /** Puntaje de búsqueda: 0 no coincide, más alto es mejor. */
    fun score(label: String, query: String): Int {
        val l = normalize(label)
        val q = normalize(query).trim()
        if (q.isEmpty()) return 1
        if (l == q) return 100
        if (l.startsWith(q)) return 80
        if (l.split(' ', '-', '_', '.').any { it.startsWith(q) }) return 60
        if (l.contains(q)) return 40
        // Iniciales: "ww" encuentra "WhatsApp Web"
        val initials = l.split(' ').filter { it.isNotEmpty() }.joinToString("") { it.take(1) }
        if (q.length >= 2 && initials.startsWith(q)) return 30
        return 0
    }
}
