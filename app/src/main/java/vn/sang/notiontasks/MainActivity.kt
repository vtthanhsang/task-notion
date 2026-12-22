package vn.sang.notiontasks

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Sync.schedule(this)
        setContent { SetupScreen() }
    }
}

/** The app takes the colors of the set picked for the widget. */
@Composable
internal fun AppTheme(theme: WidgetTheme, content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        val c = theme.dark
        darkColorScheme(
            primary = Color(c.accent), onPrimary = Color(c.ground),
            background = Color(c.ground), onBackground = Color(c.ink),
            surface = Color(c.ground), onSurface = Color(c.ink),
            surfaceVariant = Color(c.card), onSurfaceVariant = Color(c.soft),
            outline = Color(c.soft),
        )
    } else {
        val c = theme.light
        lightColorScheme(
            primary = Color(c.accent), onPrimary = Color.White,
            background = Color(c.card), onBackground = Color(c.ink),
            surface = Color(c.card), onSurface = Color(c.ink),
            surfaceVariant = Color(c.ground), onSurfaceVariant = Color(c.soft),
            outline = Color(c.soft),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
private fun SetupScreen() {
    val context = LocalContext.current
    val store = remember { TaskStore(context) }
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(store.token) }
    var database by remember { mutableStateOf(store.databaseId) }
    var themeId by remember { mutableStateOf(store.themeId) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(initialStatus(store)) }
    val theme = Themes.of(themeId)

    AppTheme(theme) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Task Notion", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Widget hiện các việc chưa xong trong bảng Schedule. Chạm ô vuông trước việc là việc được đánh xong trên Notion ngay.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kết nối lần đầu", style = MaterialTheme.typography.titleMedium)
                        Text("1. Vào notion.so/profile/integrations, tạo một connection dùng API token, chép mã token.")
                        Text("2. Mở trang có bảng Schedule, bấm ••• → Connections → chọn connection vừa tạo.")
                        Text("3. Dán mã vào ô dưới rồi bấm Lưu và tải việc.")
                    }
                }
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Mã kết nối Notion") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = database,
                    onValueChange = { database = it },
                    label = { Text("ID hoặc link bảng Schedule") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Màu widget: ${theme.name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Themes.all.forEach { t ->
                            val picked = t.id == themeId
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .border(2.dp, if (picked) MaterialTheme.colorScheme.onBackground else Color.Transparent, CircleShape)
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(Color(t.light.ground))
                                    .border(4.dp, Color(t.light.accent), CircleShape)
                                    .clickable {
                                        themeId = t.id
                                        store.themeId = t.id
                                        scope.launch { TaskWidget.refreshAll(context) }
                                    }
                                    .semantics {
                                        contentDescription = "Màu ${t.name}"
                                        role = Role.RadioButton
                                        selected = picked
                                    },
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        busy = true
                        store.token = token
                        store.databaseId = database
                        database = store.databaseId
                        scope.launch {
                            val result = Sync.run(context)
                            status = result.fold({ "Đã tải ${TaskStore(context).shown.size} việc chưa xong." }, { "Lỗi: ${it.message}" })
                            busy = false
                        }
                    },
                    enabled = !busy && token.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Đang tải…" else "Lưu và tải việc") }
                status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                store.widgetError?.let {
                    Text("Lỗi widget: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }

                val manager = AppWidgetManager.getInstance(context)
                if (manager.isRequestPinAppWidgetSupported) {
                    OutlinedButton(
                        onClick = { manager.requestPinAppWidget(ComponentName(context, TaskWidgetReceiver::class.java), null, null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Thêm widget ra màn hình chính") }
                }
                Text(
                    "Widget tự làm mới khoảng 30 phút một lần, hoặc khi bấm nút làm mới trên widget. Mã kết nối chỉ lưu trong app trên máy này.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun initialStatus(store: TaskStore): String? = when {
    store.error != null -> "Lỗi: ${store.error}"
    store.lastSync > 0 -> "Lần tải gần nhất: " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(store.lastSync)) + ", ${store.tasks.size} việc."
    else -> null
}
