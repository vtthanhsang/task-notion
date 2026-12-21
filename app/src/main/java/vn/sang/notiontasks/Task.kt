package vn.sang.notiontasks

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** One open task of the Schedule table. [time] is set only when End Date has a time. */
data class Task(
    val id: String,
    val name: String,
    val url: String,
    val date: LocalDate?,
    val time: LocalTime?,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("url", url)
        put("date", date?.toString() ?: "")
        put("time", time?.toString() ?: "")
    }

    companion object {
        fun fromJson(o: JSONObject) = Task(
            id = o.getString("id"),
            name = o.optString("name"),
            url = o.optString("url"),
            date = o.optString("date").takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            time = o.optString("time").takeIf { it.isNotEmpty() }?.let(LocalTime::parse),
        )

        /** A page from the Notion query: title "Name", date "End Date". */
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
            return Task(id, name, page.optString("url"), date, time)
        }
    }
}
