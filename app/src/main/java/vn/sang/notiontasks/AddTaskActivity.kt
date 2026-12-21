package vn.sang.notiontasks

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The sheet that the widget's + button opens over the Home screen. */
class AddTaskActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AddTaskSheet(onClose = { finish() }) }
    }
}

private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")

private fun shortDay(d: LocalDate): String {
    val day = if (d.dayOfWeek == DayOfWeek.SUNDAY) "CN" else "T" + (d.dayOfWeek.value + 1)
    return day + ", " + d.format(DAY_MONTH)
}

/** Keeps the list in the order Notion gives it: by date (none last), untimed before timed. */
private val TASK_ORDER = compareBy<Task, LocalDate?>(nullsLast()) { it.date }.thenBy(nullsFirst()) { it.time }

@Composable
private fun AddTaskSheet(onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember { TaskStore(context) }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    var time by remember { mutableStateOf<LocalTime?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(if (store.hasToken) null else "Chưa kết nối Notion. Mở app Task Notion để kết nối trước.") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun save() {
        if (busy || name.isBlank() || !store.hasToken) return
        busy = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { NotionApi.createTask(store.token, store.databaseId, name.trim(), date, time) }
            }
            result
                .onSuccess { task ->
                    store.tasks = (store.tasks + task).sortedWith(TASK_ORDER)
                    TaskWidget.refreshAll(context)
                    onClose()
                }
                .onFailure {
                    error = it.message ?: "Không thêm được việc"
                    busy = false
                }
        }
    }

    AppTheme(Themes.of(store.themeId)) {
        Column(Modifier.fillMaxSize().background(Color(0x730B2A44))) {
            // Tapping the dimmed Home screen closes the sheet.
            Spacer(
                Modifier.weight(1f).fillMaxWidth().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { if (!busy) onClose() }
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    Modifier.navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp)
                            .clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Text("Thêm việc", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Tên việc") },
                        maxLines = 3,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ngày", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val tomorrow = today.plusDays(1)
                            val custom = date != today && date != tomorrow
                            FilterChip(selected = date == today, onClick = { date = today }, label = { Text("Hôm nay") })
                            FilterChip(selected = date == tomorrow, onClick = { date = tomorrow }, label = { Text("Ngày mai") })
                            FilterChip(
                                selected = custom,
                                onClick = {
                                    DatePickerDialog(context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                                },
                                label = { Text(if (custom) shortDay(date) else "Chọn ngày") },
                                leadingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Giờ (không bắt buộc)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = time != null,
                                onClick = {
                                    TimePickerDialog(context, { _, h, m -> time = LocalTime.of(h, m) }, time?.hour ?: 9, time?.minute ?: 0, true).show()
                                },
                                label = { Text(time?.format(HOUR_MINUTE) ?: "Thêm giờ") },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_clock), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                            if (time != null) {
                                FilterChip(
                                    selected = false,
                                    onClick = { time = null },
                                    label = { Text("Bỏ giờ") },
                                    leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                )
                            }
                        }
                    }

                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = onClose, enabled = !busy, modifier = Modifier.weight(1f).height(48.dp)) { Text("Huỷ") }
                        Button(
                            onClick = { save() },
                            enabled = !busy && name.isNotBlank() && store.hasToken,
                            modifier = Modifier.weight(2f).height(48.dp),
                        ) { Text(if (busy) "Đang thêm…" else "Thêm việc") }
                    }
                }
            }
        }
    }
}
