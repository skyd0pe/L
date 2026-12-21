package app.sereno.launcher

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.sereno.launcher.data.Apps
import app.sereno.launcher.data.Store
import app.sereno.launcher.system.Updater
import app.sereno.launcher.ui.DrawerPage
import app.sereno.launcher.ui.HomePage
import app.sereno.launcher.ui.Mono
import app.sereno.launcher.ui.SerenoTheme
import app.sereno.launcher.ui.WidgetsPage
import app.sereno.launcher.widget.WidgetHost
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

class SerenoApp : Application() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate() {
        super.onCreate()
        // Sin autocompletado de Android: al tocar un campo de texto mostraba su propio cartel claro.
        ComposeUiFlags.isSemanticAutofillEnabled = false
        Store.init(this)
        Apps.init(this)
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var widgets: WidgetHost
    private val homePresses = mutableIntStateOf(0)
    private var animateHome = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        widgets = WidgetHost(this)
        widgets.cleanUp()
        setContent {
            SerenoTheme {
                LauncherRoot(widgets, homePresses.intValue) { animateHome }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            // Si ya estábamos en pantalla, se anima; si volvemos desde otra app, se salta directo.
            animateHome = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            homePresses.intValue++
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.startListening()
        Updater.checkIfDue(this)
    }

    override fun onStop() {
        super.onStop()
        widgets.stopListening()
    }

    @Deprecated("Los widgets de Android todavía usan este mecanismo")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!widgets.onActivityResult(requestCode, resultCode)) super.onActivityResult(requestCode, resultCode, data)
    }
}

/**
 * Tres páginas en fila. Por defecto: widgets a la izquierda (deslizar →),
 * inicio en el medio y menú de apps a la derecha (deslizar ←). Se puede invertir en ajustes.
 */
@Composable
private fun LauncherRoot(host: WidgetHost, homePresses: Int, animate: () -> Boolean) {
    val pager = rememberPagerState(initialPage = 1) { 3 }
    val scope = rememberCoroutineScope()
    val drawerIndex = if (Store.drawerRight) 2 else 0
    val widgetsIndex = 2 - drawerIndex
    var searchSignal by remember { mutableIntStateOf(0) }

    val view = LocalView.current
    LaunchedEffect(Store.hideStatusBar) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (Store.hideStatusBar) controller.hide(WindowInsetsCompat.Type.statusBars())
        else controller.show(WindowInsetsCompat.Type.statusBars())
    }

    LaunchedEffect(homePresses) {
        if (homePresses > 0 && pager.currentPage != 1) {
            if (animate()) pager.animateScrollToPage(1) else pager.scrollToPage(1)
        }
    }

    BackHandler {
        if (pager.currentPage != 1) scope.launch { pager.animateScrollToPage(1) }
    }

    // Al volver al launcher se repinta todo: Android pudo haber tirado lo dibujado mientras estaba en segundo plano.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { view.invalidate() }

    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize().background(Mono.bg),
        beyondViewportPageCount = 2,
    ) { page ->
        Box(
            Modifier
                .fillMaxSize()
                // La página que se va se apaga con un velo negro (sin capa gráfica aparte).
                .drawWithContent {
                    drawContent()
                    val distance = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue
                    val veil = distance.coerceIn(0f, 1f) * 0.85f
                    if (veil > 0f) drawRect(Mono.bg.copy(alpha = veil))
                }
        ) {
            when (page) {
                1 -> HomePage(
                    reset = homePresses,
                    onSwipeUp = {
                        searchSignal++
                        scope.launch { pager.animateScrollToPage(drawerIndex) }
                    },
                )
                drawerIndex -> DrawerPage(visible = pager.settledPage == drawerIndex, searchSignal = searchSignal)
                else -> WidgetsPage(host, visible = pager.settledPage == widgetsIndex)
            }
        }
    }
}
