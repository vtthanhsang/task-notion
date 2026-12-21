package vn.sang.notiontasks

import android.content.Context
import org.json.JSONArray

/** Settings and the last loaded tasks, kept in the app's private storage on the phone. */
class TaskStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("notion_tasks", Context.MODE_PRIVATE)

    var token: String
        get() = prefs.getString(KEY_TOKEN, "").orEmpty()
        set(value) { prefs.edit().putString(KEY_TOKEN, value.trim()).commit() }

    var databaseId: String
        get() = prefs.getString(KEY_DATABASE, null).orEmpty().ifEmpty { DEFAULT_DATABASE }
        set(value) { prefs.edit().putString(KEY_DATABASE, cleanId(value)).commit() }

    var tasks: List<Task>
        get() = runCatching {
            val array = JSONArray(prefs.getString(KEY_TASKS, "[]"))
            List(array.length()) { Task.fromJson(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        set(value) { prefs.edit().putString(KEY_TASKS, JSONArray(value.map { it.toJson() }).toString()).commit() }

    var lastSync: Long
        get() = prefs.getLong(KEY_SYNC, 0L)
        set(value) { prefs.edit().putLong(KEY_SYNC, value).commit() }

    var error: String?
        get() = prefs.getString(KEY_ERROR, null)
        set(value) { prefs.edit().putString(KEY_ERROR, value).commit() }

    /** The color set picked in the app (see [Themes]). */
    var themeId: String
        get() = prefs.getString(KEY_THEME, null) ?: Themes.all.first().id
        set(value) { prefs.edit().putString(KEY_THEME, value).commit() }

    /** The last reason the widget could not be drawn, if any. */
    var widgetError: String?
        get() = prefs.getString(KEY_WIDGET_ERROR, null)
        set(value) { prefs.edit().putString(KEY_WIDGET_ERROR, value).commit() }

    val hasToken: Boolean get() = token.isNotBlank()

    companion object {
        /** The Schedule database (Personal / TASK). Can be changed in the app. */
        const val DEFAULT_DATABASE = "37eff208c34d4663a8aed7c1ef4132ef"

        private const val KEY_TOKEN = "token"
        private const val KEY_DATABASE = "database"
        private const val KEY_TASKS = "tasks"
        private const val KEY_SYNC = "last_sync"
        private const val KEY_ERROR = "error"
        private const val KEY_WIDGET_ERROR = "widget_error"
        private const val KEY_THEME = "theme"

        /** Takes a database ID or a Notion link and returns the 32-character ID. */
        fun cleanId(input: String): String {
            val path = input.substringBefore("?").substringBefore("#").trim().trimEnd('/')
            Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").find(path)?.let {
                return it.value.replace("-", "")
            }
            return Regex("[0-9a-fA-F]{32}$").find(path)?.value ?: path
        }
    }
}
