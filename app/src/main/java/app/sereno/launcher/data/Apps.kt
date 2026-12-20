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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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
    /** Número de serie del perfil (0 = el principal), para guardar la lista en disco. */
    val serial: Long = 0,
) {
    val label: String get() = Store.labels[key] ?: systemLabel
}

/**
 * Lista de apps instaladas, siempre al día gracias a LauncherApps.
 *
 * Leer la lista del sistema es lento (carga el nombre de cada app, a veces
 * segundos), así que la última lista se guarda en disco y se muestra al
 * instante cuando Android cerró el launcher en segundo plano; la lista
 * fresca la reemplaza en cuanto está lista.
 */
object Apps {
    var list by mutableStateOf(listOf<AppEntry>()); internal set
    var loaded by mutableStateOf(false); internal set

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var appContext: Context
    private val cacheFile get() = File(appContext.filesDir, "apps.json")

    fun init(context: Context) {
        appContext = context.applicationContext
        readCache()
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
            runCatching { writeCache(result) }
        }
    }

    private fun readCache() {
        val file = cacheFile
        if (!file.exists()) return
        runCatching {
            val users = appContext.getSystemService(UserManager::class.java)
            val me = Process.myUserHandle()
            val array = JSONArray(file.readText())
            val out = ArrayList<AppEntry>(array.length())
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val serial = o.getLong("s")
                val user = users.getUserForSerialNumber(serial) ?: continue
                val cn = ComponentName(o.getString("p"), o.getString("c"))
                out += AppEntry(
                    key = "${cn.packageName}/${cn.className}#$serial",
                    packageName = cn.packageName,
                    component = cn,
                    user = user,
                    systemLabel = o.getString("l"),
                    installTime = o.getLong("t"),
                    isWork = user != me,
                    serial = serial,
                )
            }
            if (out.isNotEmpty()) {
                list = out
                loaded = true
            }
        }
    }

    private fun writeCache(apps: List<AppEntry>) {
        val array = JSONArray()
        apps.forEach {
            array.put(
                JSONObject()
                    .put("p", it.component.packageName)
                    .put("c", it.component.className)
                    .put("s", it.serial)
                    .put("l", it.systemLabel)
                    .put("t", it.installTime)
            )
        }
        // Se escribe aparte y se renombra: si el teléfono se apaga a mitad, queda la copia anterior entera.
        val tmp = File(cacheFile.path + ".tmp")
        tmp.writeText(array.toString())
        tmp.renameTo(cacheFile)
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
                    serial = serial,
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
