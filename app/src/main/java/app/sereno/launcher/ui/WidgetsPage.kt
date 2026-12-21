package app.sereno.launcher.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.sereno.launcher.data.Store
import app.sereno.launcher.data.WidgetItem
import app.sereno.launcher.widget.BUILTIN_WIDGETS
import app.sereno.launcher.widget.BuiltinWidget
import app.sereno.launcher.widget.ProviderOption
import app.sereno.launcher.widget.WidgetHost
import app.sereno.launcher.widget.builtinName
import java.text.Collator
import java.util.UUID

private val TINT_NAMES = listOf("originales", "monocromo", "invertidos")

@Composable
fun WidgetsPage(host: WidgetHost, visible: Boolean) {
    val focusManager = LocalFocusManager.current
    var menuId by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf(false) }
    val widgets = Store.widgets

    LaunchedEffect(visible) {
        if (!visible) {
            focusManager.clearFocus()
            menuId = null
            picker = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(44.dp))
        widgets.forEach { w ->
            key(w.id) {
                Box(Modifier.fillMaxWidth().longPressAnywhere(w.id) { menuId = w.id }) {
                    if (w.type == "system") SystemWidget(host, w) else BuiltinWidget(w.type)
                }
                Spacer(Modifier.height(40.dp))
            }
        }
        if (widgets.isEmpty()) {
            Spacer(Modifier.height(120.dp))
            T("Sin widgets todavía.", 19.sp, color = Mono.soft)
            Spacer(Modifier.height(6.dp))
            T("Mantené presionado un widget para moverlo o quitarlo.", 13.sp, color = Mono.dim, maxLines = 3)
            Spacer(Modifier.height(18.dp))
        }
        T(
            "+ añadir widget", 15.sp,
            Modifier.tap { picker = true }.padding(vertical = 12.dp),
            color = if (widgets.isEmpty()) Mono.fg else Mono.dim,
        )
        Spacer(Modifier.height(40.dp))
    }

    val menuWidget = menuId?.let { id -> Store.widgets.firstOrNull { it.id == id } }
    if (menuWidget != null) WidgetMenu(host, menuWidget) { menuId = null }
    if (picker) WidgetPicker(host) { picker = false }
}

@Composable
private fun SystemWidget(host: WidgetHost, item: WidgetItem) {
    val density = LocalDensity.current
    val view = remember(item.appWidgetId) { host.viewFor(item.appWidgetId) }
    if (view == null) {
        T("Este widget ya no está disponible.", 14.sp, color = Mono.dim, maxLines = 2)
        return
    }
    AndroidView(
        factory = {
            (view.parent as? ViewGroup)?.removeView(view)
            view
        },
        update = { WidgetHost.applyTint(it, item.tint) },
        modifier = Modifier
            .fillMaxWidth()
            .height(item.heightDp.dp)
            .onSizeChanged { size ->
                with(density) { host.updateSize(view, size.width.toDp().value, size.height.toDp().value) }
            },
    )
}

@Composable
private fun WidgetMenu(host: WidgetHost, w: WidgetItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val index = Store.widgets.indexOfFirst { it.id == w.id }
    val title = if (w.type == "system") {
        remember(w.appWidgetId) {
            runCatching {
                android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetInfo(w.appWidgetId)
                    ?.loadLabel(context.packageManager)
            }.getOrNull() ?: "Widget"
        }
    } else builtinName(w.type)

    MonoDialog(onDismiss, title = title) {
        if (index > 0) DialogOption("subir") { Store.moveWidget(w.id, -1) }
        if (index in 0 until Store.widgets.lastIndex) DialogOption("bajar") { Store.moveWidget(w.id, +1) }
        if (w.type == "system") {
            DialogOption("más alto") { Store.updateWidget(w.copy(heightDp = (w.heightDp + 40).coerceAtMost(640))) }
            DialogOption("más bajo") { Store.updateWidget(w.copy(heightDp = (w.heightDp - 40).coerceAtLeast(48))) }
            DialogOption("colores: ${TINT_NAMES[w.tint.coerceIn(0, 2)]}") {
                Store.updateWidget(w.copy(tint = (w.tint + 1) % 3))
            }
        }
        if (w.type == "tasks" && Store.tasks.any { it.done }) {
            DialogOption("borrar las tareas hechas") {
                Store.removeDoneTasks()
                onDismiss()
            }
        }
        DialogOption("quitar", color = Mono.dim) {
            host.remove(w)
            onDismiss()
        }
    }
}

@Composable
private fun WidgetPicker(host: WidgetHost, onDismiss: () -> Unit) {
    val groups = remember {
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        host.providers()
            .groupBy { it.appLabel }
            .toSortedMap { a, b -> collator.compare(a, b) }
            .mapValues { (_, list) -> list.sortedWith { a, b -> collator.compare(a.label, b.label) } }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Mono.bg)) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 40.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T("Añadir widget", 26.sp, Modifier.weight(1f), weight = FontWeight.Light)
                        T("cerrar", 14.sp, Modifier.tap(onClick = onDismiss).padding(10.dp), color = Mono.dim)
                    }
                    Spacer(Modifier.height(22.dp))
                    PickerHeader("Sereno")
                }
                items(BUILTIN_WIDGETS, key = { "b:" + it.first }) { (type, name, desc) ->
                    PickerRow(name, desc) {
                        Store.addWidget(WidgetItem(UUID.randomUUID().toString(), type))
                        onDismiss()
                    }
                }
                groups.forEach { (app, list) ->
                    item(key = "h:$app") { PickerHeader(app) }
                    items(list, key = { o: ProviderOption -> "p:" + o.info.provider.flattenToString() + o.info.profile.hashCode() }) { o ->
                        PickerRow(o.label, o.cells) {
                            host.add(o.info)
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(text: String) {
    T(text, 12.sp, Modifier.padding(top = 22.dp, bottom = 4.dp), color = Mono.dim, letterSpacing = 1.sp)
}

@Composable
private fun PickerRow(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().tap(onClick = onClick).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(title, 17.sp, Modifier.weight(1f))
        T(detail, 12.sp, Modifier.padding(start = 12.dp), color = Mono.dim)
    }
}
