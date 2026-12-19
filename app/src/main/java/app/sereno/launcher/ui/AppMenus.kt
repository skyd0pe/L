package app.sereno.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.sereno.launcher.data.AppEntry
import app.sereno.launcher.data.Folder
import app.sereno.launcher.data.MAX_FAVORITES
import app.sereno.launcher.data.Store
import app.sereno.launcher.system.Launch

private enum class Sub { Menu, Rename, Folders, NewFolder }

/** Lo que aparece al mantener presionada una app, en el inicio o en el menú. */
@Composable
fun AppOptionsDialog(app: AppEntry, fromHome: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var sub by remember { mutableStateOf(Sub.Menu) }

    when (sub) {
        Sub.Menu -> MonoDialog(onDismiss, title = app.label) {
            val favorite = Store.isFavorite(app.key)
            if (fromHome) {
                val i = Store.favorites.indexOf(app.key)
                if (i > 0) DialogOption("subir") { Store.moveFavorite(app.key, -1) }
                if (i in 0 until Store.favorites.lastIndex) DialogOption("bajar") { Store.moveFavorite(app.key, +1) }
            }
            if (favorite) {
                DialogOption("quitar del inicio") { Store.removeFavorite(app.key); onDismiss() }
            } else {
                DialogOption("agregar al inicio") {
                    if (!Store.addFavorite(app.key)) Launch.toast(context, "El inicio admite hasta $MAX_FAVORITES apps")
                    onDismiss()
                }
            }
            if (!fromHome) {
                val folder = Store.folderOf(app.key)
                DialogOption(if (folder == null) "mover a una carpeta" else "cambiar de carpeta") { sub = Sub.Folders }
                if (folder != null) DialogOption("sacar de “${folder.name}”") { Store.moveToFolder(app.key, null); onDismiss() }
            }
            DialogOption("cambiar nombre") { sub = Sub.Rename }
            if (!fromHome) {
                val hidden = app.key in Store.hidden
                DialogOption(if (hidden) "volver a mostrar" else "ocultar") { Store.setHidden(app.key, !hidden); onDismiss() }
            }
            DialogOption("información de la app") { Launch.appInfo(context, app); onDismiss() }
            DialogOption("desinstalar", color = Mono.dim) { Launch.uninstall(context, app); onDismiss() }
        }

        Sub.Rename -> NameDialog(
            title = "Nombre para ${app.systemLabel}",
            initial = app.label,
            extra = if (app.key in Store.labels) "original" to { Store.setLabel(app.key, null); onDismiss() } else null,
            onDismiss = onDismiss,
            onConfirm = { Store.setLabel(app.key, if (it.trim() == app.systemLabel) null else it); onDismiss() },
        )

        Sub.Folders -> MonoDialog(onDismiss, title = "Mover ${app.label} a…") {
            val current = Store.folderOf(app.key)
            Store.folders.sortedBy { it.name.lowercase() }.forEach { f ->
                DialogOption(f.name, color = if (f.id == current?.id) Mono.dim else Mono.fg) {
                    Store.moveToFolder(app.key, f.id); onDismiss()
                }
            }
            DialogOption("+ carpeta nueva") { sub = Sub.NewFolder }
        }

        Sub.NewFolder -> NameDialog(
            title = "Carpeta nueva",
            initial = "",
            confirm = "crear",
            onDismiss = onDismiss,
            onConfirm = { name ->
                val f = Store.createFolder(name)
                Store.moveToFolder(app.key, f.id)
                onDismiss()
            },
        )
    }
}

private enum class FolderSub { Menu, Rename, Delete }

@Composable
fun FolderOptionsDialog(folder: Folder, onDismiss: () -> Unit) {
    var sub by remember { mutableStateOf(FolderSub.Menu) }
    when (sub) {
        FolderSub.Menu -> MonoDialog(onDismiss, title = folder.name) {
            DialogOption("cambiar nombre") { sub = FolderSub.Rename }
            DialogOption("eliminar carpeta", color = Mono.dim) { sub = FolderSub.Delete }
        }
        FolderSub.Rename -> NameDialog(
            title = "Nombre de la carpeta",
            initial = folder.name,
            onDismiss = onDismiss,
            onConfirm = { Store.renameFolder(folder.id, it); onDismiss() },
        )
        FolderSub.Delete -> MonoDialog(onDismiss, title = "¿Eliminar “${folder.name}”? Las apps vuelven a la lista.") {
            DialogOption("eliminar") { Store.deleteFolder(folder.id); onDismiss() }
            DialogOption("cancelar", color = Mono.dim, onClick = onDismiss)
        }
    }
}
