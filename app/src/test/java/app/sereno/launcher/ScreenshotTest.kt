package app.sereno.launcher

import android.content.ComponentName
import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.sereno.launcher.data.AppEntry
import app.sereno.launcher.data.Apps
import app.sereno.launcher.data.Store
import app.sereno.launcher.data.WidgetItem
import app.sereno.launcher.ui.DrawerPage
import app.sereno.launcher.ui.HomePage
import app.sereno.launcher.ui.Mono
import app.sereno.launcher.ui.SerenoTheme
import app.sereno.launcher.ui.SettingsScreen
import app.sereno.launcher.ui.WidgetsPage
import app.sereno.launcher.widget.WidgetHost
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dibuja cada pantalla con apps de ejemplo y guarda la imagen en captures/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "es-rAR-w411dp-h914dp-xxhdpi")
class ScreenshotTest {

    private fun app(name: String, installedDaysAgo: Int = 400) = AppEntry(
        key = "demo.$name/.Main#0",
        packageName = "demo.$name",
        component = ComponentName("demo.$name", "demo.$name.Main"),
        user = Process.myUserHandle(),
        systemLabel = name,
        installTime = System.currentTimeMillis() - installedDaysAgo * 86_400_000L,
        isWork = false,
    )

    @Before
    fun setUp() {
        val names = listOf(
            "Calendario", "Claude", "Chrome", "Cuando Llega", "DaTuner", "LaCuerda", "Spotify", "Naranja X", "WhatsApp",
            "2 Player Games", "Adobe Acrobat", "Adobe Scan", "Age of History II", "AgendaPro", "Ajedrez", "Ajustes",
            "Among Us", "Ampere", "Antimatter Dimensions", "AnyDesk", "App YPF", "ARCA", "ARQ", "Asistente",
            "Banco", "Brújula", "Calculadora", "Cámara", "Contactos", "Drive", "Gmail", "Maps", "Mercado Pago",
            "Netflix", "Notas", "Photos", "Play Store", "Reloj", "Teléfono", "Telegram", "YouTube",
        )
        val apps = names.map { app(it) } + app("Hollow Knight Silksong", installedDaysAgo = 1)
        // Que termine la carga real (vacía en Robolectric) antes de poner las apps de ejemplo.
        repeat(40) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (Apps.loaded) return@repeat
            Thread.sleep(50)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Apps.list = apps
        Apps.loaded = true
        Store.favorites.toList().forEach { Store.removeFavorite(it) }
        listOf("Calendario", "Claude", "Chrome", "Cuando Llega", "DaTuner", "LaCuerda", "Spotify", "Naranja X", "WhatsApp")
            .forEach { n -> Store.addFavorite(apps.first { it.systemLabel == n }.key) }
        Store.folders.toList().forEach { Store.deleteFolder(it.id) }
        val f1 = Store.createFolder("Por hoy lo dejo")
        val f2 = Store.createFolder("Todo lo mío es tuyo")
        listOf("Netflix", "YouTube", "Spotify").forEach { n -> Store.moveToFolder(apps.first { it.systemLabel == n }.key, f1.id) }
        listOf("Banco", "Mercado Pago").forEach { n -> Store.moveToFolder(apps.first { it.systemLabel == n }.key, f2.id) }
        Store.expanded.toList().forEach { Store.toggleFolder(it) }
    }

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        SerenoTheme {
            Box(Modifier.fillMaxSize().background(Mono.bg)) { content() }
        }
    }

    private fun battery(level: Int) {
        @Suppress("DEPRECATION")
        RuntimeEnvironment.getApplication().sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, level)
                .putExtra(BatteryManager.EXTRA_SCALE, 100)
        )
    }

    @Test
    fun home() {
        battery(35)
        captureRoboImage("captures/1-inicio.png") { Frame { HomePage(reset = 0, onSwipeUp = {}) } }
    }

    @Test
    fun homeFull() {
        battery(100)
        captureRoboImage("captures/1-inicio-llena.png") { Frame { HomePage(reset = 0, onSwipeUp = {}) } }
    }

    @Test
    fun drawer() = captureRoboImage("captures/2-menu.png") {
        Frame { DrawerPage(visible = true, searchSignal = 0) }
    }

    @Test
    fun widgets() {
        Store.widgets.toList().forEach { Store.removeWidget(it.id) }
        Store.changeNote("Comprar cuerdas para la guitarra")
        Store.tasks.toList().forEach { Store.removeTask(it.id) }
        Store.addTask("Llamar al dentista")
        Store.addTask("Pagar la luz")
        Store.toggleTask(Store.tasks.last().id)
        listOf("calendar", "tasks", "note", "battery").forEach { Store.addWidget(WidgetItem("w-$it", it)) }
        captureRoboImage("captures/3-widgets.png") {
            Frame {
                val activity = LocalContext.current as ComponentActivity
                val host = remember { WidgetHost(activity) }
                WidgetsPage(host, visible = true)
            }
        }
    }

    @Test
    fun settings() = captureRoboImage("captures/4-ajustes.png") {
        Frame { SettingsScreen(start = null, close = {}) }
    }
}
