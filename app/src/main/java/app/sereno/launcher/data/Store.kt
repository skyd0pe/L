package app.sereno.launcher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Folder(val id: String, val name: String, val apps: List<String>)

/** type: "system" para widgets de Android; si no, uno propio: agenda, calendar, note, tasks, battery. */
data class WidgetItem(
    val id: String,
    val type: String,
    val appWidgetId: Int = -1,
    val heightDp: Int = 0,
    /** 0 = colores originales, 1 = monocromo, 2 = monocromo invertido. */
    val tint: Int = 1,
)

data class TaskItem(val id: String, val text: String, val done: Boolean)

const val MAX_FAVORITES = 12

/**
 * Todo lo que el launcher recuerda. Cada cambio se guarda al instante y,
 * como son estados de Compose, la interfaz se actualiza sola.
 */
object Store {
    private lateinit var prefs: SharedPreferences

    // Pantalla de inicio
    var favorites by mutableStateOf(listOf<String>()); private set
    var clockFormat by mutableStateOf(0); private set          // 0 sistema, 1 12 h, 2 24 h
    var showBattery by mutableStateOf(true); private set
    var showAlarm by mutableStateOf(true); private set
    var hideStatusBar by mutableStateOf(true); private set
    var textSize by mutableStateOf(1); private set             // 0 chico, 1 mediano, 2 grande
    var systemFont by mutableStateOf(false); private set

    // Gestos
    var drawerRight by mutableStateOf(true); private set       // true: menú de apps a la derecha, widgets a la izquierda
    var swipeDownNotifications by mutableStateOf(true); private set
    var swipeUpSearch by mutableStateOf(true); private set

    // Menú de apps
    var autoKeyboard by mutableStateOf(false); private set
    var showRecent by mutableStateOf(true); private set
    var hidden by mutableStateOf(setOf<String>()); private set
    var labels by mutableStateOf(mapOf<String, String>()); private set
    var folders by mutableStateOf(listOf<Folder>()); private set
    var expanded by mutableStateOf(setOf<String>()); private set

    // Widgets
    var widgets by mutableStateOf(listOf<WidgetItem>()); private set
    var note by mutableStateOf(""); private set
    var tasks by mutableStateOf(listOf<TaskItem>()); private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("sereno", Context.MODE_PRIVATE)
        favorites = prefs.getString("favorites", "")!!.lines().filter { it.isNotBlank() }
        clockFormat = prefs.getInt("clockFormat", 0)
        showBattery = prefs.getBoolean("showBattery", true)
        showAlarm = prefs.getBoolean("showAlarm", true)
        hideStatusBar = prefs.getBoolean("hideStatusBar", true)
        textSize = prefs.getInt("textSize", 1)
        systemFont = prefs.getBoolean("systemFont", false)
        drawerRight = prefs.getBoolean("drawerRight", true)
        swipeDownNotifications = prefs.getBoolean("swipeDownNotifications", true)
        swipeUpSearch = prefs.getBoolean("swipeUpSearch", true)
        autoKeyboard = prefs.getBoolean("autoKeyboard", false)
        showRecent = prefs.getBoolean("showRecent", true)
        hidden = prefs.getStringSet("hidden", emptySet())!!.toSet()
        labels = readMap("labels")
        folders = readFolders()
        expanded = prefs.getStringSet("expanded", emptySet())!!.toSet()
        widgets = readWidgets()
        // El widget de batería ya no existe: la batería se ve en el círculo del inicio.
        if (widgets.any { it.type == "battery" }) saveWidgets(widgets.filterNot { it.type == "battery" })
        note = prefs.getString("note", "")!!
        tasks = readTasks()
    }

    // ---------- Ajustes simples ----------

    fun changeClockFormat(v: Int) { clockFormat = v; prefs.edit().putInt("clockFormat", v).apply() }
    fun changeShowBattery(v: Boolean) { showBattery = v; putBool("showBattery", v) }
    fun changeShowAlarm(v: Boolean) { showAlarm = v; putBool("showAlarm", v) }
    fun changeHideStatusBar(v: Boolean) { hideStatusBar = v; putBool("hideStatusBar", v) }
    fun changeTextSize(v: Int) { textSize = v; prefs.edit().putInt("textSize", v).apply() }
    fun changeSystemFont(v: Boolean) { systemFont = v; putBool("systemFont", v) }
    fun changeDrawerRight(v: Boolean) { drawerRight = v; putBool("drawerRight", v) }
    fun changeSwipeDownNotifications(v: Boolean) { swipeDownNotifications = v; putBool("swipeDownNotifications", v) }
    fun changeSwipeUpSearch(v: Boolean) { swipeUpSearch = v; putBool("swipeUpSearch", v) }
    fun changeAutoKeyboard(v: Boolean) { autoKeyboard = v; putBool("autoKeyboard", v) }
    fun changeShowRecent(v: Boolean) { showRecent = v; putBool("showRecent", v) }

    private fun putBool(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()

    // ---------- Favoritos ----------

    fun isFavorite(key: String) = key in favorites

    /** Devuelve false si ya hay demasiados. */
    fun addFavorite(key: String): Boolean {
        if (key in favorites) return true
        if (favorites.size >= MAX_FAVORITES) return false
        saveFavorites(favorites + key)
        return true
    }

    fun removeFavorite(key: String) = saveFavorites(favorites - key)

    fun moveFavorite(key: String, delta: Int) {
        val list = favorites.toMutableList()
        val i = list.indexOf(key)
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.removeAt(i)
        list.add(j, key)
        saveFavorites(list)
    }

    private fun saveFavorites(list: List<String>) {
        favorites = list
        prefs.edit().putString("favorites", list.joinToString("\n")).apply()
    }

    // ---------- Ocultas y nombres ----------

    fun setHidden(key: String, value: Boolean) {
        hidden = if (value) hidden + key else hidden - key
        prefs.edit().putStringSet("hidden", hidden).apply()
    }

    fun setLabel(key: String, label: String?) {
        labels = if (label.isNullOrBlank()) labels - key else labels + (key to label.trim())
        writeMap("labels", labels)
    }

    // ---------- Carpetas ----------

    fun folderOf(key: String): Folder? = folders.firstOrNull { key in it.apps }

    fun createFolder(name: String): Folder {
        val f = Folder(UUID.randomUUID().toString(), name.trim(), emptyList())
        saveFolders(folders + f)
        expanded = expanded + f.id
        saveExpanded()
        return f
    }

    fun renameFolder(id: String, name: String) =
        saveFolders(folders.map { if (it.id == id) it.copy(name = name.trim()) else it })

    fun deleteFolder(id: String) = saveFolders(folders.filterNot { it.id == id })

    fun moveToFolder(key: String, folderId: String?) {
        saveFolders(folders.map { f ->
            val without = f.apps - key
            if (f.id == folderId) f.copy(apps = without + key) else f.copy(apps = without)
        })
    }

    fun toggleFolder(id: String) {
        expanded = if (id in expanded) expanded - id else expanded + id
        saveExpanded()
    }

    private fun saveExpanded() = prefs.edit().putStringSet("expanded", expanded).apply()

    private fun saveFolders(list: List<Folder>) {
        folders = list
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(JSONObject().put("id", f.id).put("name", f.name).put("apps", JSONArray(f.apps)))
        }
        prefs.edit().putString("folders", arr.toString()).apply()
    }

    private fun readFolders(): List<Folder> = runCatching {
        val arr = JSONArray(prefs.getString("folders", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val apps = o.getJSONArray("apps")
            Folder(o.getString("id"), o.getString("name"), (0 until apps.length()).map { apps.getString(it) })
        }
    }.getOrDefault(emptyList())

    // ---------- Widgets ----------

    fun addWidget(item: WidgetItem) = saveWidgets(widgets + item)

    fun updateWidget(item: WidgetItem) = saveWidgets(widgets.map { if (it.id == item.id) item else it })

    fun removeWidget(id: String) = saveWidgets(widgets.filterNot { it.id == id })

    fun moveWidget(id: String, delta: Int) {
        val list = widgets.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        val w = list.removeAt(i)
        list.add(j, w)
        saveWidgets(list)
    }

    private fun saveWidgets(list: List<WidgetItem>) {
        widgets = list
        val arr = JSONArray()
        list.forEach { w ->
            arr.put(
                JSONObject().put("id", w.id).put("type", w.type).put("appWidgetId", w.appWidgetId)
                    .put("heightDp", w.heightDp).put("tint", w.tint)
            )
        }
        prefs.edit().putString("widgets", arr.toString()).apply()
    }

    private fun readWidgets(): List<WidgetItem> = runCatching {
        val arr = JSONArray(prefs.getString("widgets", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            WidgetItem(
                id = o.getString("id"),
                type = o.getString("type"),
                appWidgetId = o.optInt("appWidgetId", -1),
                heightDp = o.optInt("heightDp", 0),
                tint = o.optInt("tint", 1),
            )
        }
    }.getOrDefault(emptyList())

    fun changeNote(text: String) {
        note = text
        prefs.edit().putString("note", text).apply()
    }

    fun addTask(text: String) {
        if (text.isBlank()) return
        saveTasks(tasks + TaskItem(UUID.randomUUID().toString(), text.trim(), false))
    }

    fun toggleTask(id: String) = saveTasks(tasks.map { if (it.id == id) it.copy(done = !it.done) else it })

    fun removeTask(id: String) = saveTasks(tasks.filterNot { it.id == id })

    fun removeDoneTasks() = saveTasks(tasks.filterNot { it.done })

    private fun saveTasks(list: List<TaskItem>) {
        tasks = list
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done)) }
        prefs.edit().putString("tasks", arr.toString()).apply()
    }

    private fun readTasks(): List<TaskItem> = runCatching {
        val arr = JSONArray(prefs.getString("tasks", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TaskItem(o.getString("id"), o.getString("text"), o.optBoolean("done"))
        }
    }.getOrDefault(emptyList())

    // ---------- Utilidades ----------

    private fun readMap(key: String): Map<String, String> = runCatching {
        val o = JSONObject(prefs.getString(key, "{}")!!)
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    private fun writeMap(key: String, map: Map<String, String>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString(key, o.toString()).apply()
    }
}
