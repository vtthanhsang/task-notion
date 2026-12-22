package vn.sang.notiontasks

import android.app.Activity
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * The small menu that drops down under the widget's "Task ▾" button.
 * The launcher tells where the button was tapped (sourceBounds), so the menu sits right under it.
 */
class FilterMenuActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        noAnimation(open = true)
        val anchor = intent.sourceBounds
        setContent { FilterMenu(anchor, onClose = { close() }) }
    }

    private fun close() {
        finish()
        noAnimation(open = false)
    }

    @Suppress("DEPRECATION")
    private fun noAnimation(open: Boolean) {
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(if (open) Activity.OVERRIDE_TRANSITION_OPEN else Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }
}

private val MENU_WIDTH = 216.dp

@Composable
private fun FilterMenu(anchor: Rect?, onClose: () -> Unit) {
    val context = LocalView.current.context
    val view = LocalView.current
    val density = LocalDensity.current
    val store = remember { TaskStore(context) }
    val scope = rememberCoroutineScope()
    val theme = Themes.of(store.themeId)
    val c = if (isSystemInDarkTheme()) theme.dark else theme.light
    var current by remember { mutableStateOf(store.filter) }
    var origin by remember { mutableStateOf<IntOffset?>(null) }
    var room by remember { mutableStateOf(IntSize.Zero) }
    var menu by remember { mutableStateOf(IntSize.Zero) }
    var busy by remember { mutableStateOf(false) }

    fun pick(filter: String) {
        if (busy) return
        busy = true
        current = filter
        store.filter = filter
        scope.launch {
            TaskWidget.refreshAll(context)
            if (filter == TaskStore.FILTER_ALL && !store.allLoaded) Sync.now(context)
            onClose()
        }
    }

    // Where the menu goes, in this window's pixels: under the button, its right edge on the button's.
    val gap = with(density) { 6.dp.roundToPx() }
    val edge = with(density) { 8.dp.roundToPx() }
    val place: IntOffset? = origin?.let { o ->
        if (room == IntSize.Zero || menu == IntSize.Zero) return@let null
        if (anchor == null) return@let IntOffset((room.width - menu.width) / 2, (room.height - menu.height) / 2)
        val x = (anchor.right - o.x - menu.width).coerceIn(edge, maxOf(edge, room.width - menu.width - edge))
        val below = anchor.bottom - o.y + gap
        val y = if (below + menu.height <= room.height - edge) below else maxOf(edge, anchor.top - o.y - gap - menu.height)
        IntOffset(x, y)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val at = IntArray(2)
                view.getLocationOnScreen(at)
                origin = IntOffset(at[0], at[1])
                room = it.size
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!busy) onClose() }
    ) {
        Surface(
            modifier = Modifier
                .width(MENU_WIDTH)
                .offset { place ?: IntOffset.Zero }
                .alpha(if (place == null) 0f else 1f)
                .onSizeChanged { menu = it },
            shape = RoundedCornerShape(12.dp),
            color = Color(c.card),
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                Option(c, "Chỉ Task", null, current == TaskStore.FILTER_TASK) { pick(TaskStore.FILTER_TASK) }
                Option(c, "Tất cả", "Task và Habit", current == TaskStore.FILTER_ALL) { pick(TaskStore.FILTER_ALL) }
            }
        }
    }
}

@Composable
private fun Option(c: ThemeColors, label: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (selected) Color(c.divider) else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color(c.accent), modifier = Modifier.size(20.dp))
        }
        Column {
            Text(label, color = Color(c.ink), fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            if (detail != null) {
                Spacer(Modifier.size(2.dp))
                Text(detail, color = Color(c.soft), fontSize = 12.sp)
            }
        }
    }
}
