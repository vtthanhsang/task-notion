package vn.sang.notiontasks

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.GlanceId
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity as startIntent
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The picked color set, as day/night colors the widget can draw with. */
private class Palette(private val theme: WidgetTheme) {
    private fun pair(pick: (ThemeColors) -> Long): ColorProvider = ColorProvider(day = Color(pick(theme.light)), night = Color(pick(theme.dark)))
    val ground = pair { it.ground }
    val card = pair { it.card }
    val ink = pair { it.ink }
    val soft = pair { it.soft }
    val accent = pair { it.accent }
    val divider = pair { it.divider }
    val track = pair { it.track }
    val onAccent: ColorProvider = ColorProvider(day = Color.White, night = Color(theme.dark.ground))
    val late: ColorProvider = ColorProvider(day = Color(Themes.LATE_LIGHT), night = Color(Themes.LATE_DARK))
}

class TaskWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { WidgetBody() }
    }

    /** Keeps the reason, so that the app can show it; the phone still shows its own error box. */
    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        TaskStore(context).widgetError = throwable.javaClass.simpleName + ": " + (throwable.message ?: "").take(300)
        super.onCompositionError(context, glanceId, appWidgetId, throwable)
    }

    companion object {
        /** Bumped on every change, so that each widget reads the store again. */
        val VERSION = longPreferencesKey("version")

        suspend fun refreshAll(context: Context) {
            TaskStore(context).widgetError = null
            val ids = GlanceAppWidgetManager(context).getGlanceIds(TaskWidget::class.java)
            for (id in ids) {
                updateAppWidgetState(context, id) { it[VERSION] = System.nanoTime() }
                TaskWidget().update(context, id)
            }
        }
    }
}

class TaskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TaskWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Sync.schedule(context)
        Sync.now(context)
    }
}

/** One tap: the row goes at once, then Notion is told. If Notion fails, the row comes back with the reason. */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskId] ?: return
        val store = TaskStore(context)
        val before = store.tasks
        if (before.none { it.id == id }) return
        store.tasks = before.filterNot { it.id == id }
        store.error = null
        TaskWidget.refreshAll(context)

        val result = withContext(Dispatchers.IO) { runCatching { NotionApi.markDone(store.token, id) } }
        result.onFailure { e ->
            val keep = store.tasks.map { it.id }.toSet() + id
            store.tasks = before.filter { it.id in keep }
            store.error = "Chưa đánh dấu được: " + (e.message ?: "lỗi mạng")
            TaskWidget.refreshAll(context)
        }
    }

    companion object {
        val TaskId = ActionParameters.Key<String>("taskId")
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Sync.run(context)
    }
}

// THE LIST: today's tasks stand under the date with no heading; late ones, each later day
// and undated ones get a heading of their own. "Hôm nay" shows only when late ones stand above.
// Inside a group a thin line parts the rows.

private sealed interface Entry { val key: Long }

private data class Heading(val title: String, val late: Boolean) : Entry {
    override val key: Long get() = 1_000_000_000L + title.hashCode()
}

private data class Item(val task: Task, val name: String, val end: String?, val late: Boolean, val first: Boolean) : Entry {
    override val key: Long get() = task.id.hashCode().toLong()
}

private data class More(val count: Int) : Entry {
    override val key: Long get() = 2_000_000_000L
}

/** A home screen widget can't take a long list in one update, so it shows the first ones and a "more" row. */
private const val MAX_ROWS = 30

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")
// Android's regex engine (ICU) reads "[:" as the start of a [:property:] set, so ":" never comes first in a set here.
private val TIME_PREFIX = Regex("""^(\d{1,2})[h:](\d{2})\s*[-–:]?\s*""")

private fun weekdayName(d: LocalDate) = when (d.dayOfWeek) {
    DayOfWeek.MONDAY -> "Thứ Hai"
    DayOfWeek.TUESDAY -> "Thứ Ba"
    DayOfWeek.WEDNESDAY -> "Thứ Tư"
    DayOfWeek.THURSDAY -> "Thứ Năm"
    DayOfWeek.FRIDAY -> "Thứ Sáu"
    DayOfWeek.SATURDAY -> "Thứ Bảy"
    else -> "Chủ Nhật"
}

private fun dayTitle(d: LocalDate) = weekdayName(d) + ", " + d.format(DAY_MONTH)

/** "T3, 22/12": for a narrow widget, where the full name would not fit beside the buttons. */
private fun shortDayTitle(d: LocalDate) =
    (if (d.dayOfWeek == DayOfWeek.SUNDAY) "CN" else "T" + (d.dayOfWeek.value + 1)) + ", " + d.format(DAY_MONTH)

/** A late task ends with its due date; any other with its time, taken off the front of its name. */
private fun itemOf(task: Task, today: LocalDate, first: Boolean): Item {
    val d = task.date
    if (d != null && d < today) return Item(task, task.name, d.format(DAY_MONTH), late = true, first = first)
    val prefix = TIME_PREFIX.find(task.name)
    val time = task.time?.format(TIME) ?: prefix?.let { "%02d:%s".format(it.groupValues[1].toInt(), it.groupValues[2]) }
    val name = if (time != null && prefix != null && task.name.length > prefix.value.length) task.name.substring(prefix.value.length) else task.name
    return Item(task, name, time, late = false, first = first)
}

private fun entriesOf(tasks: List<Task>, today: LocalDate): List<Entry> {
    val late = tasks.filter { it.date != null && it.date < today }
    val now = tasks.filter { it.date == today }
    val later = tasks.filter { it.date != null && it.date > today }.groupBy { it.date!! }.toSortedMap()
    val undated = tasks.filter { it.date == null }
    val out = mutableListOf<Entry>()
    var shown = 0
    fun add(title: String?, group: List<Task>, isLate: Boolean = false) {
        if (group.isEmpty() || shown >= MAX_ROWS) return
        if (title != null) out += Heading(title, isLate)
        var first = true
        for (task in group) {
            if (shown >= MAX_ROWS) break
            out += itemOf(task, today, first)
            first = false
            shown++
        }
    }
    add("Trễ hạn", late, isLate = true)
    add(if (late.isNotEmpty()) "Hôm nay" else null, now)
    later.forEach { (d, group) -> add(if (d == today.plusDays(1)) "Ngày mai" else dayTitle(d), group) }
    add("Chưa hẹn ngày", undated)
    if (tasks.size > shown) out += More(tasks.size - shown)
    return out
}

@Composable
private fun WidgetBody() {
    val context = LocalContext.current
    currentState(TaskWidget.VERSION)
    val store = TaskStore(context)
    val theme = Themes.of(store.themeId)
    val pal = Palette(theme)
    val today = LocalDate.now()
    val showAll = store.filter == TaskStore.FILTER_ALL
    val tasks = store.shown
    val narrow = LocalSize.current.width < 300.dp
    val entries = entriesOf(tasks, today)
    val todayCount = tasks.count { it.date == today }
    val lateCount = tasks.count { it.date != null && it.date < today }
    val error = store.error
    val openApp = actionStartActivity<MainActivity>()

    val title = when {
        !store.hasToken -> "Task Notion"
        narrow -> shortDayTitle(today)
        else -> dayTitle(today)
    }
    val subtitle = when {
        !store.hasToken -> "Chạm để kết nối Notion"
        todayCount > 0 -> "$todayCount việc chưa xong" + if (lateCount > 0) " · $lateCount trễ" else ""
        lateCount > 0 -> "$lateCount việc trễ hạn"
        else -> "Xong hết việc hôm nay"
    }

    Column(GlanceModifier.fillMaxSize().background(pal.ground).padding(12.dp)) {
        Row(GlanceModifier.fillMaxWidth().padding(start = 4.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(openApp)) {
                Text(title, style = TextStyle(color = pal.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Text(subtitle, style = TextStyle(color = pal.soft, fontSize = 13.sp), maxLines = 1)
            }
            if (store.hasToken) {
                Spacer(GlanceModifier.width(8.dp))
                FilterButton(context, theme, showAll)
                Spacer(GlanceModifier.width(8.dp))
                CircleIconButton(
                    imageProvider = ImageProvider(R.drawable.ic_add),
                    contentDescription = "Thêm việc",
                    onClick = actionStartActivity<AddTaskActivity>(),
                    modifier = GlanceModifier.size(36.dp),
                    backgroundColor = pal.accent,
                    contentColor = pal.onAccent,
                )
                Spacer(GlanceModifier.width(8.dp))
            }
            CircleIconButton(
                imageProvider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = "Làm mới",
                onClick = actionRunCallback<RefreshAction>(),
                modifier = GlanceModifier.size(36.dp),
                backgroundColor = pal.track,
                contentColor = pal.ink,
            )
        }
        if (error != null) {
            Spacer(GlanceModifier.height(4.dp))
            Text(error, GlanceModifier.padding(horizontal = 4.dp), style = TextStyle(color = pal.late, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 2)
        }
        Spacer(GlanceModifier.height(10.dp))
        when {
            !store.hasToken -> Note(pal, "Chưa kết nối Notion", "Chạm để mở app", openApp)
            tasks.isEmpty() && store.lastSync == 0L -> Note(pal, "Đang tải việc", "Từ bảng Schedule", openApp)
            tasks.isEmpty() -> Note(pal, "Hết việc rồi", "Không còn việc chưa xong", openApp)
            else -> Box(GlanceModifier.fillMaxSize().cornerRadius(16.dp).background(pal.card).padding(horizontal = 12.dp, vertical = 4.dp)) {
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(entries, itemId = { it.key }) { entry ->
                        when (entry) {
                            is Heading -> HeadingRow(pal, entry)
                            is Item -> TaskRow(pal, entry)
                            is More -> MoreRow(pal, entry, store.databaseId)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The "Task ▾" / "Tất cả ▾" button. Built from plain RemoteViews with a mutable PendingIntent, because
 * only then does the launcher pass the button's place on screen, which the drop-down menu needs.
 */
@Composable
private fun FilterButton(context: Context, theme: WidgetTheme, showAll: Boolean) {
    val views = RemoteViews(context.packageName, R.layout.widget_filter_chip)
    views.setTextViewText(R.id.filter_chip_label, if (showAll) "Tất cả" else "Task")
    views.setContentDescription(R.id.filter_chip, "Hiển thị " + (if (showAll) "tất cả" else "chỉ Task") + ", chạm để đổi")
    if (Build.VERSION.SDK_INT >= 31) {
        views.setColorInt(R.id.filter_chip_bg, "setColorFilter", theme.light.track.toInt(), theme.dark.track.toInt())
        views.setColorInt(R.id.filter_chip_label, "setTextColor", theme.light.ink.toInt(), theme.dark.ink.toInt())
        views.setColorInt(R.id.filter_chip_caret, "setColorFilter", theme.light.ink.toInt(), theme.dark.ink.toInt())
    } else {
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val c = if (night) theme.dark else theme.light
        views.setInt(R.id.filter_chip_bg, "setColorFilter", c.track.toInt())
        views.setTextColor(R.id.filter_chip_label, c.ink.toInt())
        views.setInt(R.id.filter_chip_caret, "setColorFilter", c.ink.toInt())
    }
    val intent = Intent(context, FilterMenuActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
    views.setOnClickPendingIntent(R.id.filter_chip, PendingIntent.getActivity(context, 17, intent, flags))
    // A fixed width: left to size itself, the button took the whole header and hid the date and the other buttons.
    val label = if (showAll) "Tất cả" else "Task"
    val width = (48 + label.length * 8 * context.resources.configuration.fontScale).toInt()
    AndroidRemoteViews(views, GlanceModifier.width(width.dp).height(36.dp))
}

@Composable
private fun Note(pal: Palette, title: String, detail: String, onClick: Action) {
    Box(
        GlanceModifier.fillMaxSize().cornerRadius(16.dp).background(pal.card).clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = TextStyle(color = pal.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 2)
            Text(detail, style = TextStyle(color = pal.soft, fontSize = 13.sp, textAlign = TextAlign.Center), maxLines = 2)
        }
    }
}

@Composable
private fun HeadingRow(pal: Palette, heading: Heading) {
    Text(
        heading.title,
        GlanceModifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        style = TextStyle(color = if (heading.late) pal.late else pal.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
    )
}

@Composable
private fun Divider(pal: Palette) {
    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(pal.divider)) {}
}

@Composable
private fun MoreRow(pal: Palette, more: More, databaseId: String) {
    val open = startIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.notion.so/$databaseId")))
    Column(GlanceModifier.fillMaxWidth()) {
        Divider(pal)
        Box(GlanceModifier.fillMaxWidth().padding(vertical = 10.dp).clickable(open)) {
            Text("Còn ${more.count} việc nữa · mở Notion", style = TextStyle(color = pal.soft, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
    }
}

@Composable
private fun TaskRow(pal: Palette, item: Item) {
    val task = item.task
    val url = task.url.ifEmpty { "https://www.notion.so/" + task.id.replace("-", "") }
    val open = startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    val done = actionRunCallback<CompleteTaskAction>(actionParametersOf(CompleteTaskAction.TaskId to task.id))

    Column(GlanceModifier.fillMaxWidth()) {
        if (!item.first) Divider(pal)
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // A real CheckBox: on Android 12+ the launcher ticks it the moment it is tapped,
            // before the app has even woken up, so the tap feels instant. The row then goes away.
            Box(GlanceModifier.size(36.dp), contentAlignment = Alignment.Center) {
                CheckBox(
                    checked = false,
                    onCheckedChange = done,
                    modifier = GlanceModifier.semantics { contentDescription = "Đánh dấu xong: " + item.name },
                    colors = CheckboxDefaults.colors(checkedColor = pal.accent, uncheckedColor = pal.accent),
                )
            }
            Spacer(GlanceModifier.width(6.dp))
            Box(GlanceModifier.defaultWeight().padding(vertical = 9.dp).clickable(open)) {
                Text(item.name, style = TextStyle(color = pal.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 2)
            }
            if (task.isHabit) {
                Spacer(GlanceModifier.width(6.dp))
                Image(
                    provider = ImageProvider(R.drawable.ic_repeat),
                    contentDescription = "Habit",
                    modifier = GlanceModifier.size(16.dp),
                    colorFilter = ColorFilter.tint(pal.soft),
                )
            }
            if (item.end != null) {
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    item.end,
                    style = TextStyle(color = if (item.late) pal.late else pal.soft, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
    }
}
