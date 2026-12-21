package app.sereno.launcher.ui

import android.app.role.RoleManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.launcher.R
import app.sereno.launcher.SettingsActivity
import app.sereno.launcher.data.Apps
import app.sereno.launcher.data.MAX_FAVORITES
import app.sereno.launcher.data.Store
import app.sereno.launcher.data.Text
import app.sereno.launcher.system.Launch
import app.sereno.launcher.system.Updater
import app.sereno.launcher.system.rememberResumeCount

private enum class Screen { Main, Favorites, Pick, Hidden }

@Composable
fun SettingsScreen(start: String?, close: () -> Unit) {
    val openedOnFavorites = start == SettingsActivity.FAVORITES
    var screen by rememberSaveable { mutableStateOf(if (openedOnFavorites) Screen.Favorites else Screen.Main) }

    fun back() {
        when (screen) {
            Screen.Main -> close()
            Screen.Pick -> screen = Screen.Favorites
            Screen.Favorites -> if (openedOnFavorites) close() else screen = Screen.Main
            Screen.Hidden -> screen = Screen.Main
        }
    }
    BackHandler { back() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Mono.bg)
            .systemBarsPadding()
            .imePadding()
    ) {
        when (screen) {
            Screen.Main -> MainSettings(go = { screen = it }, back = ::back)
            Screen.Favorites -> FavoritesSettings(back = ::back, pick = { screen = Screen.Pick })
            Screen.Pick -> PickApps(back = ::back)
            Screen.Hidden -> HiddenApps(back = ::back)
        }
    }
}

@Composable
private fun MainSettings(go: (Screen) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val resumes by rememberResumeCount()
    val isDefault = remember(resumes) { Launch.isDefaultLauncher(context) }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!Launch.isDefaultLauncher(context)) Launch.homeSettings(context)
    }

    fun makeDefault() {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                runCatching { roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                    .onFailure { Launch.homeSettings(context) }
                return
            }
        }
        Launch.homeSettings(context)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        TopBar("Ajustes", back)

        if (!isDefault) {
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .border(1.dp, Mono.faint)
                    .tap(onClick = ::makeDefault)
                    .padding(18.dp)
            ) {
                T("Usar Sereno como launcher", 17.sp, weight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                T("Elegilo como app de inicio y el botón de inicio te trae acá.", 13.sp, color = Mono.dim, maxLines = 3)
            }
        }

        Section("inicio")
        NavRow("Apps de inicio", "${Store.favorites.size} de $MAX_FAVORITES") { go(Screen.Favorites) }
        ChoiceRow("Formato de hora", listOf("del sistema", "12 horas", "24 horas"), Store.clockFormat, onSelect = Store::changeClockFormat)
        ToggleRow("Círculo de batería", Store.showBattery, Store::changeShowBattery)
        ToggleRow("Próxima alarma", Store.showAlarm, Store::changeShowAlarm)
        ToggleRow("Ocultar la barra de estado", Store.hideStatusBar, Store::changeHideStatusBar)
        ChoiceRow("Tamaño del texto", listOf("chico", "mediano", "grande"), Store.textSize, onSelect = Store::changeTextSize)
        ChoiceRow("Tipografía", listOf("Montserrat", "del sistema"), if (Store.systemFont) 1 else 0) { Store.changeSystemFont(it == 1) }

        Section("gestos")
        ChoiceRow(
            "Abrir el menú de apps",
            listOf("deslizando ←", "deslizando →"),
            if (Store.drawerRight) 0 else 1,
            hint = "Los widgets quedan del lado contrario.",
        ) { Store.changeDrawerRight(it == 0) }
        ToggleRow("Deslizar ↓ baja las notificaciones", Store.swipeDownNotifications, Store::changeSwipeDownNotifications)
        ToggleRow("Deslizar ↑ abre el buscador", Store.swipeUpSearch, Store::changeSwipeUpSearch)

        Section("menú de apps")
        ToggleRow("Abrir el teclado al entrar", Store.autoKeyboard, Store::changeAutoKeyboard)
        ToggleRow("Instaladas recientemente", Store.showRecent, Store::changeShowRecent)
        NavRow("Apps ocultas", Store.hidden.size.toString()) { go(Screen.Hidden) }

        Section("sistema")
        UpdateRow()
        NavRow("Launcher predeterminado", if (isDefault) "Sereno" else "otro") { Launch.homeSettings(context) }

        Spacer(Modifier.height(36.dp))
        T("Sereno, versión ${Updater.build(context)}", 12.sp, color = Mono.dim)
        T("Tipografía Montserrat, licencia SIL OFL.", 12.sp, color = Mono.dim)
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun FavoritesSettings(back: () -> Unit, pick: () -> Unit) {
    val favorites = Store.favorites
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        TopBar("Apps de inicio", back)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(favorites, key = { it }) { key ->
                val app = Apps.find(key)
                val i = favorites.indexOf(key)
                Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(app?.label ?: "(no instalada)", 18.sp, Modifier.weight(1f), color = if (app == null) Mono.dim else Mono.fg)
                    SmallIcon(R.drawable.ic_up, "Subir", enabled = i > 0) { Store.moveFavorite(key, -1) }
                    SmallIcon(R.drawable.ic_down, "Bajar", enabled = i < favorites.lastIndex) { Store.moveFavorite(key, +1) }
                    SmallIcon(R.drawable.ic_close, "Quitar del inicio") { Store.removeFavorite(key) }
                }
            }
            item {
                Spacer(Modifier.height(10.dp))
                if (favorites.size < MAX_FAVORITES) {
                    T("+ agregar apps", 17.sp, Modifier.tap(onClick = pick).padding(vertical = 12.dp))
                } else {
                    T("Llegaste al máximo de $MAX_FAVORITES.", 14.sp, color = Mono.dim)
                }
                Spacer(Modifier.height(14.dp))
                T(
                    "También podés mantener presionada cualquier app del menú y elegir “agregar al inicio”.",
                    13.sp, color = Mono.dim, maxLines = 4,
                )
            }
        }
    }
}

@Composable
private fun PickApps(back: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val sorted = remember(Apps.list, Store.labels) { Text.sort(Apps.list) }
    val shown = if (query.isBlank()) sorted else sorted.filter { Text.score(it.label, query) > 0 }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        TopBar("Elegir apps", back, trailing = "listo")
        UnderlineField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "buscar",
            imeAction = ImeAction.Search,
            capitalize = false,
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp)) {
            items(shown, key = { it.key }) { app ->
                val selected = Store.isFavorite(app.key)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .tap {
                            if (selected) Store.removeFavorite(app.key)
                            else if (!Store.addFavorite(app.key)) Launch.toast(context, "El inicio admite hasta $MAX_FAVORITES apps")
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(app.label, 17.sp, Modifier.weight(1f), color = if (selected) Mono.fg else Mono.soft)
                    Box(
                        Modifier
                            .size(12.dp)
                            .border(1.dp, if (selected) Mono.fg else Mono.dim, CircleShape)
                            .background(if (selected) Mono.fg else Color.Transparent, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenApps(back: () -> Unit) {
    val hidden = remember(Apps.list, Store.hidden, Store.labels) { Text.sort(Apps.list.filter { it.key in Store.hidden }) }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        TopBar("Apps ocultas", back)
        if (hidden.isEmpty()) {
            T("No hay apps ocultas.", 16.sp, Modifier.padding(top = 12.dp), color = Mono.dim)
            Spacer(Modifier.height(8.dp))
            T("Para ocultar una, mantenela presionada en el menú. Igual la vas a encontrar con el buscador.", 13.sp, color = Mono.dim, maxLines = 4)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(hidden, key = { it.key }) { app ->
                Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(app.label, 18.sp, Modifier.weight(1f))
                    T("mostrar", 14.sp, Modifier.tap { Store.setHidden(app.key, false) }.padding(10.dp), color = Mono.dim)
                }
            }
        }
    }
}

// ---------- Piezas ----------

@Composable
private fun TopBar(title: String, back: () -> Unit, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).tap(onClick = back), contentAlignment = Alignment.CenterStart) {
            Icon(R.drawable.ic_back, size = 26.dp, label = "Volver")
        }
        Spacer(Modifier.width(4.dp))
        T(title, 26.sp, Modifier.weight(1f), weight = FontWeight.Light)
        if (trailing != null) T(trailing, 15.sp, Modifier.tap(onClick = back).padding(10.dp), weight = FontWeight.Medium)
    }
}

@Composable
private fun Section(title: String) {
    T(title, 12.sp, Modifier.padding(top = 30.dp, bottom = 4.dp), color = Mono.dim, letterSpacing = 1.sp)
}

@Composable
private fun ToggleRow(title: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().tap { onChange(!value) }.padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(title, 17.sp, Modifier.weight(1f).padding(end = 12.dp), maxLines = 2)
        Toggle(value)
    }
}

/** Todas las opciones a la vista, la elegida en blanco y subrayada: se cambia de un toque. */
@Composable
private fun ChoiceRow(title: String, options: List<String>, selected: Int, hint: String? = null, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp)) {
        T(title, 17.sp, maxLines = 2)
        if (hint != null) T(hint, 12.sp, Modifier.padding(top = 4.dp), color = Mono.dim, maxLines = 2)
        FlowRow {
            options.forEachIndexed { i, option ->
                val on = i == selected
                T(
                    option, 15.sp,
                    Modifier
                        .semantics { this.selected = on; role = Role.RadioButton }
                        .tap { onSelect(i) }
                        .padding(top = 12.dp, bottom = 12.dp, end = 24.dp),
                    color = if (on) Mono.fg else Mono.dim,
                    underline = on,
                )
            }
        }
    }
}

/** Buscar e instalar la última versión publicada en GitHub. Al abrir ajustes ya se fija sola. */
@Composable
private fun UpdateRow() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Updater.check(context) }
    val state = Updater.state
    val (value, note, action) = when (state) {
        Updater.State.Idle -> Triple("buscar", null, { Updater.check(context) })
        Updater.State.Checking -> Triple("buscando…", null, null)
        Updater.State.UpToDate -> Triple("al día", null, { Updater.check(context) })
        is Updater.State.Available -> Triple("instalar", "Hay una versión nueva (${state.build}). Se instala encima, sin perder favoritos, carpetas ni widgets.", { Updater.install(context, state) })
        is Updater.State.Downloading -> Triple("bajando ${state.percent} %", null, null)
        Updater.State.Installing -> Triple("instalando…", null, null)
        is Updater.State.Failed -> Triple("reintentar", state.message, { Updater.check(context) })
    }
    Column(Modifier.fillMaxWidth().tap { action?.invoke() }.padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Actualizar Sereno", 17.sp, Modifier.weight(1f).padding(end = 12.dp))
            T(value, 15.sp, color = if (state is Updater.State.Available) Mono.fg else Mono.soft, weight = if (state is Updater.State.Available) FontWeight.Medium else FontWeight.Normal)
        }
        if (note != null) T(note, 12.sp, Modifier.padding(top = 4.dp), color = Mono.dim, maxLines = 3)
    }
}

@Composable
private fun NavRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().tap(onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(title, 17.sp, Modifier.weight(1f).padding(end = 12.dp))
        T(value, 15.sp, color = Mono.soft)
        Spacer(Modifier.width(6.dp))
        T("›", 18.sp, color = Mono.dim)
    }
}

@Composable
private fun SmallIcon(id: Int, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).then(if (enabled) Modifier.tap(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(id, size = 20.dp, color = if (enabled) Mono.fg else Mono.faint, label = label)
    }
}
