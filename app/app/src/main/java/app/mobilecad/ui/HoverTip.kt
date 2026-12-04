package app.mobilecad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** The desktop's tooltip: shown when a mouse rests on [content] (touch never shows it); [text]'s first line is bold-ish. */
@Composable
fun HoverTip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var hover by remember { mutableStateOf(false) }; var show by remember { mutableStateOf(false) }
    var h by remember { mutableIntStateOf(0) }
    LaunchedEffect(hover) { show = false; if (hover) { kotlinx.coroutines.delay(600); show = true } }
    Box(modifier.onSizeChanged { h = it.height }.pointerInput(Unit) { awaitPointerEventScope { while (true) {
        val e = awaitPointerEvent(PointerEventPass.Initial)
        if (e.changes.any { it.type == PointerType.Mouse }) when (e.type) {
            PointerEventType.Enter, PointerEventType.Move -> if (!hover && e.buttons.let { !it.isPrimaryPressed && !it.isSecondaryPressed }) hover = true
            PointerEventType.Exit, PointerEventType.Press -> hover = false
        }
    } } }) {
        content()
        if (show && text.isNotBlank()) Popup(offset = IntOffset(0, h + 4), properties = PopupProperties(focusable = false), onDismissRequest = { hover = false }) {
            Text(text, Modifier.widthIn(max = 300.dp).border(1.dp, OS.Metal4, RoundedCornerShape(4.dp)).background(OS.Surface, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp), color = OS.Navy, fontSize = 12.sp, lineHeight = 15.sp)
        }
    }
}

/** A drop-down menu that also closes with Esc, as desktop menus do (Compose's popups only react to Back). */
@Composable
fun Menu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.material3.DropdownMenu(expanded, onDismissRequest, modifier.focusRequester(fr).focusable().onPreviewKeyEvent { e ->
        if (e.key == Key.Escape) { if (e.type == KeyEventType.KeyUp) onDismissRequest(); true } else false }, content = content)
    if (expanded) LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
}

