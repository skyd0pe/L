package app.sereno.launcher.widget

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import app.sereno.launcher.data.Store
import app.sereno.launcher.data.WidgetItem
import app.sereno.launcher.system.Launch
import java.util.UUID

/** Una opción de la lista para agregar widgets de otras apps. */
data class ProviderOption(val info: AppWidgetProviderInfo, val label: String, val appLabel: String, val cells: String)

/**
 * Aloja widgets de Android: pedir permiso, configurarlos, crear sus vistas
 * y pintarlos en blanco y negro si así se eligió.
 */
class WidgetHost(private val activity: Activity) {
    private val host = AppWidgetHost(activity.applicationContext, HOST_ID)
    private val manager = AppWidgetManager.getInstance(activity)
    private val views = HashMap<Int, AppWidgetHostView>()

    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null

    fun startListening() = runCatching { host.startListening() }
    fun stopListening() = runCatching { host.stopListening() }

    /** Borra del sistema los widgets que ya no figuran en la lista (por ejemplo, tras un cierre a medias). */
    fun cleanUp() {
        val known = Store.widgets.map { it.appWidgetId }.toSet()
        runCatching { host.appWidgetIds }.getOrNull()?.forEach { id ->
            if (id !in known && id != pendingId) runCatching { host.deleteAppWidgetId(id) }
        }
    }

    fun viewFor(appWidgetId: Int): AppWidgetHostView? {
        views[appWidgetId]?.let { v ->
            (v.parent as? ViewGroup)?.removeView(v)
            return v
        }
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return null
        val v = host.createView(activity, appWidgetId, info)
        views[appWidgetId] = v
        return v
    }

    fun providers(): List<ProviderOption> {
        val users = activity.getSystemService(UserManager::class.java)
        val launcherApps = activity.getSystemService(LauncherApps::class.java)
        val pm = activity.packageManager
        val density = activity.resources.displayMetrics.density
        return users.userProfiles.flatMap { user ->
            runCatching { manager.getInstalledProvidersForProfile(user) }.getOrDefault(emptyList())
        }.map { info ->
            val pkg = info.provider.packageName
            val appLabel = runCatching {
                launcherApps.getApplicationInfo(pkg, 0, info.profile).loadLabel(pm).toString()
            }.getOrDefault(pkg)
            val w = cellsFor(info.minWidth / density)
            val h = cellsFor(info.minHeight / density)
            ProviderOption(info, info.loadLabel(pm)?.toString().orEmpty().ifBlank { appLabel }, appLabel, "$w×$h")
        }
    }

    // ---------- Agregar ----------

    @Suppress("DEPRECATION")
    fun add(info: AppWidgetProviderInfo) {
        cancelPending()
        val id = host.allocateAppWidgetId()
        pendingId = id
        pendingInfo = info
        val allowed = runCatching { manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)
        if (allowed) {
            configureOrFinish()
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            runCatching { activity.startActivityForResult(intent, REQUEST_BIND) }.onFailure { cancelPending() }
        }
    }

    private fun configureOrFinish() {
        val info = pendingInfo ?: return
        val optional = Build.VERSION.SDK_INT >= 31 &&
            (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        if (info.configure != null && !optional) {
            runCatching { host.startAppWidgetConfigureActivityForResult(activity, pendingId, 0, REQUEST_CONFIGURE, null) }
                .onFailure {
                    Launch.toast(activity, "No se pudo configurar el widget")
                    cancelPending()
                }
        } else {
            finishAdd()
        }
    }

    /** Devuelve true si el resultado era nuestro. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        when (requestCode) {
            REQUEST_BIND -> if (resultCode == Activity.RESULT_OK) configureOrFinish() else cancelPending()
            REQUEST_CONFIGURE -> if (resultCode == Activity.RESULT_OK) finishAdd() else cancelPending()
            else -> return false
        }
        return true
    }

    private fun finishAdd() {
        val info = pendingInfo ?: return
        val density = activity.resources.displayMetrics.density
        val height = (info.minHeight / density).toInt().coerceIn(72, 420)
        Store.addWidget(WidgetItem(UUID.randomUUID().toString(), "system", pendingId, height + 16, tint = 1))
        pendingId = -1
        pendingInfo = null
    }

    private fun cancelPending() {
        if (pendingId != -1) runCatching { host.deleteAppWidgetId(pendingId) }
        pendingId = -1
        pendingInfo = null
    }

    fun remove(item: WidgetItem) {
        if (item.appWidgetId != -1) {
            runCatching { host.deleteAppWidgetId(item.appWidgetId) }
            views.remove(item.appWidgetId)
        }
        Store.removeWidget(item.id)
    }

    /** Le avisa al widget cuánto lugar tiene, para que elija su diseño. */
    fun updateSize(view: AppWidgetHostView, widthDp: Float, heightDp: Float) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
            } else {
                @Suppress("DEPRECATION")
                view.updateAppWidgetSize(null, widthDp.toInt(), heightDp.toInt(), widthDp.toInt(), heightDp.toInt())
            }
        }
    }

    companion object {
        private const val HOST_ID = 0x5e7e
        const val REQUEST_BIND = 7101
        const val REQUEST_CONFIGURE = 7102

        private fun cellsFor(dp: Float) = ((dp + 30) / 70).toInt().coerceAtLeast(1)

        /** Aplica el tinte elegido: 0 original, 1 monocromo, 2 monocromo invertido. */
        fun applyTint(view: View, tint: Int) {
            val matrix = when (tint) {
                1 -> ColorMatrix().apply { setSaturation(0f) }
                2 -> ColorMatrix(
                    floatArrayOf(
                        -0.2126f, -0.7152f, -0.0722f, 0f, 255f,
                        -0.2126f, -0.7152f, -0.0722f, 0f, 255f,
                        -0.2126f, -0.7152f, -0.0722f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
                else -> null
            }
            if (matrix == null) {
                view.setLayerType(View.LAYER_TYPE_NONE, null)
            } else {
                view.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
            }
        }
    }
}
