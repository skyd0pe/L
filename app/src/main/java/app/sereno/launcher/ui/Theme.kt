package app.sereno.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sereno.launcher.R
import app.sereno.launcher.data.Store

/** Paleta: negro puro, blanco y grises. Nada más. */
object Mono {
    val bg = Color(0xFF000000)
    val fg = Color(0xFFFFFFFF)
    val soft = Color(0xFFBDBDBD)
    val dim = Color(0xFF8A8A8A)
    val faint = Color(0xFF2A2A2A)
    /** Líneas y separadores: oscuras, separan sin cortar la pantalla. */
    val line = Color(0xFF3A3A3A)
}

@Immutable
data class Sizes(
    val item: TextUnit,
    val row: Dp,
    val clock: TextUnit,
    val date: TextUnit,
    val small: TextUnit,
)

private val Montserrat = FontFamily(
    Font(R.font.montserrat_light, FontWeight.Light),
    Font(R.font.montserrat_regular, FontWeight.Normal),
    Font(R.font.montserrat_medium, FontWeight.Medium),
)

val LocalFont = staticCompositionLocalOf<FontFamily> { Montserrat }
val LocalSizes = staticCompositionLocalOf { sizesFor(1) }

fun sizesFor(level: Int): Sizes = when (level) {
    // row: alto de cada app en las listas, que es también su zona de toque.
    // clock: la hora es lo más grande de la pantalla y va en trazo fino (Light).
    0 -> Sizes(item = 17.sp, row = 50.dp, clock = 46.sp, date = 11.sp, small = 11.sp)
    2 -> Sizes(item = 22.sp, row = 60.dp, clock = 60.sp, date = 13.sp, small = 13.sp)
    else -> Sizes(item = 19.sp, row = 54.dp, clock = 52.sp, date = 12.sp, small = 12.sp)
}

@Composable
fun SerenoTheme(content: @Composable () -> Unit) {
    val font = if (Store.systemFont) FontFamily.Default else Montserrat
    val sizes = remember(Store.textSize) { sizesFor(Store.textSize) }
    CompositionLocalProvider(LocalFont provides font, LocalSizes provides sizes, content = content)
}
