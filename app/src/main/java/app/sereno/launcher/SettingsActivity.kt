package app.sereno.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.sereno.launcher.ui.SerenoTheme
import app.sereno.launcher.ui.SettingsScreen

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val start = intent.getStringExtra(EXTRA_SCREEN)
        setContent {
            SerenoTheme {
                SettingsScreen(start = start, close = { finish() })
            }
        }
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
        const val FAVORITES = "favorites"

        fun open(context: Context, screen: String?) {
            val intent = Intent(context, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (screen != null) intent.putExtra(EXTRA_SCREEN, screen)
            context.startActivity(intent)
        }
    }
}
