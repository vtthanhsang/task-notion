package vn.sang.notiontasks

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * One open item of the Schedule table. [time] is set only when End Date has a time.
 * [type] is the Type column ("Task", "Habit", or "" when empty).
 */
data class Task(
    val id: String,
    val name: String,
    val url: String,
    val date: LocalDate?,
    val time: LocalTime?,
    val type: String = TYPE_TASK,
) {
    val isTask: Boolean get() = type == TYPE_TASK
    val isHabit: Boolean get() = type == TYPE_HABIT

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("url", url)
        put("date", date?.toString() ?: "")
        put("time", time?.toString() ?: "")
        put("type", type)
    }

    companion object {
        const val TYPE_TASK = "Task"
        const val TYPE_HABIT = "Habit"

        /** By date (none last), and on one day the ones with no time first. */
        val ORDER: Comparator<Task> = compareBy<Task, LocalDate?>(nullsLast()) { it.date }.thenBy(nullsFirst()) { it.time }

        fun fromJson(o: JSONObject) = Task(
            id = o.getString("id"),
            name = o.optString("name"),
            url = o.optString("url"),
            date = o.optString("date").takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            time = o.optString("time").takeIf { it.isNotEmpty() }?.let(LocalTime::parse),
            // Lists saved by older versions held tasks only and had no type.
            type = if (o.has("type")) o.getString("type") else TYPE_TASK,
        )

        /** A page from the Notion query: title "Name", date "End Date", select "Type". */
        fun fromPage(page: JSONObject): Task? {
            val id = page.optString("id").ifEmpty { return null }
            val props = page.optJSONObject("properties") ?: return null
            val title = props.optJSONObject("Name")?.optJSONArray("title") ?: JSONArray()
            val name = buildString {
                for (i in 0 until title.length()) append(title.getJSONObject(i).optString("plain_text"))
            }.trim().ifEmpty { "Không tên" }
            val start = props.optJSONObject("End Date")?.optJSONObject("date")?.optString("start").orEmpty()
            var date: LocalDate? = null
            var time: LocalTime? = null
            if (start.length == 10) {
                date = LocalDate.parse(start)
            } else if (start.isNotEmpty()) {
                val local = OffsetDateTime.parse(start).atZoneSameInstant(ZoneId.systemDefault())
                date = local.toLocalDate()
                time = local.toLocalTime().withSecond(0).withNano(0)
            }
            val type = props.optJSONObject("Type")?.optJSONObject("select")?.optString("name").orEmpty()
            return Task(id, name, page.optString("url"), date, time, type)
        }
    }
}
