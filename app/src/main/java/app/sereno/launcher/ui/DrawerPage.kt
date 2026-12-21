package app.sereno.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.launcher.R
import app.sereno.launcher.SettingsActivity
import app.sereno.launcher.data.AppEntry
import app.sereno.launcher.data.Apps
import app.sereno.launcher.data.Folder
import app.sereno.launcher.data.Store
import app.sereno.launcher.data.Text
import app.sereno.launcher.system.Launch
import app.sereno.launcher.system.Updater
import kotlinx.coroutines.launch

private sealed interface Item {
    val key: String
}

private data class HeaderItem(override val key: String, val text: String) : Item
private data class AppItem(override val key: String, val app: AppEntry, val indent: Boolean = false) : Item
private data class FolderItem(override val key: String, val folder: Folder, val open: Boolean, val count: Int) : Item
private data class DividerItem(override val key: String) : Item
private data class ActionItem(override val key: String, val text: String, val run: () -> Unit) : Item

private const val RECENT_DAYS = 3L
private val EDGE = 14.dp        // margen del texto a la izquierda
private val INDEX_ROOM = 30.dp  // lugar del índice de letras a la derecha

/**
 * Menú de apps: buscador, instaladas recientemente, carpetas y la lista
 * alfabética con su índice de letras a la derecha.
 */
@Composable
fun DrawerPage(visible: Boolean, searchSignal: Int) {
    val context = LocalContext.current
    val sizes = LocalSizes.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focus = remember { FocusRequester() }

    var query by remember { mutableStateOf("") }
    var menuApp by remember { mutableStateOf<AppEntry?>(null) }
    var menuFolder by remember { mutableStateOf<Folder?>(null) }
    var scrubLetter by remember { mutableStateOf<String?>(null) }

    fun reset() {
        query = ""
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun open(app: AppEntry) {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        Launch.app(context, app)
        reset()
    }

    LaunchedEffect(visible) {
        if (visible) {
            if (Store.autoKeyboard) {
                runCatching { focus.requestFocus() }
                keyboard?.show()
            }
        } else {
            reset()
            menuApp = null
            menuFolder = null
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(searchSignal) {
        if (searchSignal > 0) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    // Filas e índice de letras. Se recalcula solo si algo cambió.
    val apps = Apps.list
    val labels = Store.labels
    val hidden = Store.hidden
    val folders = Store.folders
    val expanded = Store.expanded
    val showRecent = Store.showRecent
    val searching = query.isNotBlank()

    val sorted = remember(apps, labels) { Text.sort(apps) }
    val (items, index) = remember(sorted, hidden, folders, expanded, showRecent, query) {
        if (searching) searchItems(sorted, query, context) to emptyList<Pair<String, Int>>()
        else listItems(sorted, hidden, folders, expanded, showRecent)
    }

    Box(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UnderlineField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    placeholder = "buscar apps",
                    size = sizes.item,
                    imeAction = ImeAction.Go,
                    capitalize = false,
                    focusRequester = focus,
                    onAction = {
                        val first = items.firstOrNull { it is AppItem } as? AppItem
                        when {
                            first != null -> open(first.app)
                            query.isNotBlank() -> { Launch.webSearch(context, query); reset() }
                        }
                    },
                )
                // Ajustes arriba, junto a la lupa: se abren poco y así no tapan la lista.
                if (!searching) {
                    val update = Updater.state is Updater.State.Available
                    Box(
                        Modifier.size(48.dp).tap { SettingsActivity.open(context, null) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(R.drawable.ic_settings, size = 25.dp, label = if (update) "Ajustes, hay una versión nueva" else "Ajustes")
                        // Un punto sobre el engranaje: hay una versión nueva de Sereno para instalar desde ajustes.
                        if (update) {
                            Box(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 9.dp).size(6.dp).background(Mono.fg, CircleShape))
                        }
                    }
                }
                Box(
                    Modifier.size(48.dp).tap {
                        if (searching) query = "" else {
                            runCatching { focus.requestFocus() }
                            keyboard?.show()
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (searching) R.drawable.ic_close else R.drawable.ic_search, size = 25.dp,
                        label = if (searching) "Borrar la búsqueda" else "Buscar",
                    )
                }
            }

            // Cada fila se toca en todo el ancho, de borde a borde; el texto guarda sus márgenes
            // (a la derecha deja lugar para el índice de letras, que queda por encima).
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
            ) {
                items(items, key = { it.key }, contentType = { it::class }) { item ->
                    when (item) {
                        // Mismo estilo que los títulos de ajustes y widgets: chico, gris y en minúscula.
                        is HeaderItem -> T(
                            item.text, 12.sp,
                            Modifier.padding(start = EDGE, end = INDEX_ROOM, top = 18.dp, bottom = 6.dp),
                            color = Mono.dim, letterSpacing = 1.sp,
                        )

                        is AppItem -> Row(
                            Modifier
                                .fillMaxWidth()
                                .height(sizes.row)
                                .tap(onLongClick = { menuApp = item.app }) { open(item.app) }
                                .padding(start = if (item.indent) EDGE + 22.dp else EDGE, end = INDEX_ROOM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val dim = searching && item.app.key in hidden
                            T(item.app.label, sizes.item, Modifier.weight(1f, fill = false), color = if (dim) Mono.dim else Mono.fg)
                            if (item.app.isWork) {
                                Spacer(Modifier.width(10.dp))
                                T("trabajo", sizes.small, color = Mono.dim)
                            }
                        }

                        is FolderItem -> Row(
                            Modifier
                                .fillMaxWidth()
                                .height(sizes.row)
                                .semantics { stateDescription = if (item.open) "carpeta abierta" else "carpeta cerrada" }
                                .tap(onLongClick = { menuFolder = item.folder }) { Store.toggleFolder(item.folder.id) }
                                .padding(start = EDGE, end = INDEX_ROOM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            T(item.folder.name, sizes.item, Modifier.weight(1f))
                            // Cuántas apps tiene, en gris, al lado de la flecha.
                            T(
                                if (item.count == 0) "vacía" else item.count.toString(),
                                (sizes.item.value - 3).sp, Modifier.padding(start = 8.dp, end = 6.dp), color = Mono.dim,
                            )
                            Icon(if (item.open) R.drawable.ic_expand_less else R.drawable.ic_expand_more, size = 24.dp)
                        }

                        is DividerItem -> Line(Modifier.padding(start = EDGE, end = INDEX_ROOM, top = 8.dp, bottom = 8.dp))

                        is ActionItem -> Box(
                            Modifier.fillMaxWidth().height(sizes.row).tap { item.run(); reset() }.padding(start = EDGE, end = INDEX_ROOM),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            T(item.text, sizes.date, color = Mono.dim)
                        }
                    }
                }
            }
        }

        if (!searching && index.size > 1) {
            AlphabetIndex(
                letters = index.map { it.first },
                modifier = Modifier.align(Alignment.CenterEnd),
                onScrub = { i ->
                    scrubLetter = i?.let { index[it].first }
                    if (i != null) scope.launch { listState.scrollToItem(index[i].second) }
                },
            )
        }

        scrubLetter?.let {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(96.dp)
                    .background(Mono.bg, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                T(it, 56.sp, weight = FontWeight.Light)
            }
        }
    }

    menuApp?.let { AppOptionsDialog(it, fromHome = false) { menuApp = null } }
    menuFolder?.let { f -> FolderOptionsDialog(f) { menuFolder = null } }
}

private fun listItems(
    sorted: List<AppEntry>,
    hidden: Set<String>,
    folders: List<Folder>,
    expanded: Set<String>,
    showRecent: Boolean,
): Pair<List<Item>, List<Pair<String, Int>>> {
    val items = ArrayList<Item>()
    val index = ArrayList<Pair<String, Int>>()
    fun mark(letter: String) {
        if (index.lastOrNull()?.first != letter) index += letter to items.size
    }
    // Índice: un punto para lo de arriba (recientes y carpetas), # para números y signos, después el abecedario.
    val top = "•"
    fun letterOf(label: String) = Text.initial(label).let { if (it[0].isDigit()) "#" else it }

    val visible = sorted.filter { it.key !in hidden }
    val byKey = visible.associateBy { it.key }

    if (showRecent) {
        val cutoff = System.currentTimeMillis() - RECENT_DAYS * 24 * 60 * 60 * 1000
        val recent = visible.filter { it.installTime > cutoff }.sortedByDescending { it.installTime }.take(3)
        if (recent.isNotEmpty()) {
            mark(top)
            items += HeaderItem("header-recent", "instaladas recientemente")
            recent.forEach { items += AppItem("recent:${it.key}", it) }
            items += DividerItem("divider-recent")
        }
    }

    val inFolders = HashSet<String>()
    val collator = java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
    folders.sortedWith { a, b -> collator.compare(a.name, b.name) }.forEach { f ->
        val children = Text.sort(f.apps.mapNotNull { byKey[it] })
        inFolders += f.apps
        mark(top)
        val open = f.id in expanded
        items += FolderItem("folder:${f.id}", f, open, children.size)
        if (open) children.forEach { items += AppItem("in:${f.id}:${it.key}", it, indent = true) }
    }

    visible.filter { it.key !in inFolders }.forEach { app ->
        mark(letterOf(app.label))
        items += AppItem("app:${app.key}", app)
    }
    return items to index
}

private fun searchItems(sorted: List<AppEntry>, query: String, context: android.content.Context): List<Item> {
    val q = query.trim()
    val matches = sorted
        .map { it to Text.score(it.label, q) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second } // estable: dentro del mismo puntaje queda el orden alfabético
        .map { AppItem("found:${it.first.key}", it.first) }
    return matches + listOf(
        ActionItem("web", "buscar “$q” en la web") { Launch.webSearch(context, q) },
        ActionItem("store", "buscar “$q” en Play Store") { Launch.playStore(context, q) },
    )
}

/** Índice de letras: tocar o arrastrar salta a esa parte de la lista. */
@Composable
private fun AlphabetIndex(letters: List<String>, modifier: Modifier, onScrub: (Int?) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val scrub by rememberUpdatedState(onScrub)
    var active by remember { mutableIntStateOf(-1) }
    val rowHeight = 17.dp
    Column(
        modifier
            .width(30.dp)
            .pointerInput(letters) {
                val h = rowHeight.toPx()
                fun pick(y: Float) {
                    val i = (y / h).toInt().coerceIn(0, letters.lastIndex)
                    if (i != active) {
                        active = i
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scrub(i)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pick(down.position.y)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        pick(change.position.y)
                    }
                    active = -1
                    scrub(null)
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEachIndexed { i, letter ->
            Box(Modifier.height(rowHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                T(
                    letter, if (i == active) 13.sp else 10.sp,
                    color = if (active == -1 || i == active) Mono.fg else Mono.dim,
                    weight = if (i == active) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}
