@file:OptIn(ExperimentalFoundationApi::class)

package app.sereno.launcher.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Texto con la tipografía del launcher. */
@Composable
fun T(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = Mono.fg,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    strike: Boolean = false,
    underline: Boolean = false,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            fontFamily = LocalFont.current,
            letterSpacing = letterSpacing,
            textDecoration = when {
                strike -> TextDecoration.LineThrough
                underline -> TextDecoration.Underline
                else -> null
            },
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** label: lo que dice TalkBack. Sin label, el ícono es decorativo (lo explica el texto de al lado). */
@Composable
fun Icon(@DrawableRes id: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, color: Color = Mono.fg, label: String? = null) {
    Image(
        painter = painterResource(id),
        contentDescription = label,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

/**
 * Toque sin ondas de Material: el elemento se apaga un instante, nada más.
 * Se pinta un velo negro encima en vez de usar transparencia: así cada fila
 * no necesita una capa gráfica propia, que el sistema puede tirar al pasar
 * el launcher a segundo plano y dejar la fila en blanco hasta el próximo gesto.
 */
fun Modifier.tap(
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val veil by animateFloatAsState(if (pressed) 0.55f else 0f, tween(if (pressed) 60 else 220), label = "tap")
    Modifier
        .drawWithContent {
            drawContent()
            if (veil > 0f) drawRect(Mono.bg.copy(alpha = veil))
        }
        .combinedClickable(interactionSource = source, indication = null, onLongClick = onLongClick, onClick = onClick)
}

/**
 * Mantener presionado en cualquier parte del bloque, aunque adentro haya botones.
 * Se mira antes que los hijos, como hace Android con los widgets.
 */
fun Modifier.longPressAnywhere(key: Any?, onLongPress: () -> Unit): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        var cancelled = false
        val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (!cancelled) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed || (change.position - down.position).getDistance() > slop) {
                    cancelled = true
                }
            }
            true
        }
        if (finished == null) {
            onLongPress()
            // Lo que sigue del gesto ya no es de los hijos.
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

@Composable
fun Line(modifier: Modifier = Modifier, color: Color = Mono.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/**
 * Interruptor de trazo fino: una píldora de contorno. Encendido, la perilla es blanca y va a la derecha;
 * apagado, gris y a la izquierda. El estado no depende solo del color.
 */
@Composable
fun Toggle(on: Boolean, modifier: Modifier = Modifier) {
    val x by animateFloatAsState(if (on) 1f else 0f, label = "toggle")
    Box(
        modifier
            .size(width = 36.dp, height = 20.dp)
            .border(1.2.dp, if (on) Mono.soft else Mono.dim, RoundedCornerShape(10.dp))
    ) {
        Box(
            Modifier
                .padding(start = (3 + 16 * x).dp, top = 3.dp)
                .size(14.dp)
                .background(if (on) Mono.fg else Mono.dim, RoundedCornerShape(7.dp))
        )
    }
}

/** Ventana flotante en negro con un borde fino. */
@Composable
fun MonoDialog(onDismiss: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .background(Mono.bg, RoundedCornerShape(4.dp))
                .border(1.dp, Color(0xFF333333), RoundedCornerShape(4.dp))
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp)
        ) {
            if (title != null) {
                T(title, 13.sp, Modifier.padding(horizontal = 22.dp, vertical = 10.dp), color = Mono.dim, maxLines = 3)
            }
            content()
        }
    }
}

@Composable
fun DialogOption(text: String, color: Color = Mono.fg, onClick: () -> Unit) {
    T(
        text, 17.sp,
        Modifier
            .fillMaxWidth()
            .tap(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 13.dp),
        color = color,
    )
}

/** Campo de texto con una línea debajo, como el buscador. */
@Composable
fun UnderlineField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    size: TextUnit = 18.sp,
    imeAction: ImeAction = ImeAction.Done,
    capitalize: Boolean = true,
    focusRequester: FocusRequester? = null,
    autoFocus: Boolean = false,
    onAction: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
) {
    val fr = focusRequester ?: remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.focusRequester(fr),
        singleLine = true,
        textStyle = TextStyle(color = Mono.fg, fontSize = size, fontFamily = LocalFont.current),
        cursorBrush = SolidColor(Mono.fg),
        keyboardOptions = KeyboardOptions(
            capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(onAny = { onAction() }),
        decorationBox = { inner ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) T(placeholder, size, color = Mono.dim)
                        inner()
                    }
                    if (trailing != null) {
                        Spacer(Modifier.width(8.dp))
                        trailing()
                    }
                }
                Line()
            }
        },
    )
}

/** Diálogo para escribir un nombre (renombrar app, carpeta nueva…). */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirm: String = "guardar",
    extra: Pair<String, () -> Unit>? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    MonoDialog(onDismiss, title) {
        UnderlineField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.padding(horizontal = 22.dp).fillMaxWidth(),
            autoFocus = true,
            onAction = { if (text.isNotBlank()) onConfirm(text) },
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
            if (extra != null) {
                T(extra.first, 15.sp, Modifier.tap(onClick = extra.second).padding(14.dp), color = Mono.dim)
                Spacer(Modifier.weight(1f))
            }
            T("cancelar", 15.sp, Modifier.tap(onClick = onDismiss).padding(14.dp), color = Mono.dim)
            T(confirm, 15.sp, Modifier.tap(onClick = { if (text.isNotBlank()) onConfirm(text) }).padding(14.dp), weight = FontWeight.Medium)
        }
    }
}
