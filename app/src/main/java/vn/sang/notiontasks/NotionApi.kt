package vn.sang.notiontasks

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** The two Notion API calls the app needs. Call them off the main thread. */
object NotionApi {
    private const val BASE = "https://api.notion.com/v1"
    private const val VERSION = "2022-06-28"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** All open tasks (Status not ticked, Type = Task), by End Date. At most 500. */
    /**
     * All open items: the tasks, and apart from them everything else (Habit, or no type).
     * Two queries, so that a pile of open habits can never push tasks out of the first pages.
     */
    fun openTasks(token: String, databaseId: String): List<Task> {
        val tasks = query(token, databaseId, JSONObject().put("equals", Task.TYPE_TASK))
        val others = query(token, databaseId, JSONObject().put("does_not_equal", Task.TYPE_TASK))
        return (tasks + others).distinctBy { it.id }.sortedWith(Task.ORDER)
    }

    private fun query(token: String, databaseId: String, typeCondition: JSONObject): List<Task> {
        val found = mutableListOf<Task>()
        var cursor: String? = null
        var pages = 0
        do {
            val filter = JSONObject().put(
                "and", JSONArray()
                    .put(JSONObject().put("property", "Status").put("checkbox", JSONObject().put("equals", false)))
                    .put(JSONObject().put("property", "Type").put("select", typeCondition))
            )
            val body = JSONObject()
                .put("page_size", 100)
                .put("filter", filter)
                .put("sorts", JSONArray().put(JSONObject().put("property", "End Date").put("direction", "ascending")))
            if (cursor != null) body.put("start_cursor", cursor)

            val response = call("POST", "$BASE/databases/$databaseId/query", token, body)
            val results = response.optJSONArray("results") ?: throw IOException("Notion trả về dữ liệu lạ")
            for (i in 0 until results.length()) Task.fromPage(results.getJSONObject(i))?.let(found::add)
            cursor = if (response.optBoolean("has_more")) response.optString("next_cursor").takeIf { it.isNotEmpty() && it != "null" } else null
            pages++
        } while (cursor != null && pages < 5)
        return found
    }

    /** Makes a new open task (Type = Task) in the database and returns it as Notion saved it. */
    fun createTask(token: String, databaseId: String, name: String, date: LocalDate, time: LocalTime?): Task {
        val start = if (time == null) date.toString()
        else ZonedDateTime.of(date, time, ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX"))
        val properties = JSONObject()
            .put("Name", JSONObject().put("title", JSONArray().put(JSONObject().put("text", JSONObject().put("content", name)))))
            .put("End Date", JSONObject().put("date", JSONObject().put("start", start)))
            .put("Type", JSONObject().put("select", JSONObject().put("name", "Task")))
            .put("Status", JSONObject().put("checkbox", false))
        val body = JSONObject()
            .put("parent", JSONObject().put("database_id", databaseId))
            .put("properties", properties)
        val page = call("POST", "$BASE/pages", token, body)
        return Task.fromPage(page) ?: throw IOException("Notion trả về dữ liệu lạ")
    }

    /** Ticks the Status checkbox of one task. */
    fun markDone(token: String, pageId: String) {
        val body = JSONObject().put("properties", JSONObject().put("Status", JSONObject().put("checkbox", true)))
        call("PATCH", "$BASE/pages/$pageId", token, body)
    }

    private fun call(method: String, url: String, token: String, body: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Notion-Version", VERSION)
            .method(method, body.toString().toRequestBody(JSON_TYPE))
            .build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw IOException("Không kết nối được Notion, kiểm tra mạng")
        }
        response.use {
            val text = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val detail = runCatching { JSONObject(text).optString("message") }.getOrDefault("")
                throw IOException(
                    when (it.code) {
                        401 -> "Mã kết nối Notion không đúng"
                        403, 404 -> "Chưa thêm kết nối vào bảng Schedule"
                        429 -> "Notion đang bận, thử lại sau"
                        else -> "Notion báo lỗi ${it.code}" + if (detail.isNotEmpty()) ": $detail" else ""
                    }
                )
            }
            return JSONObject(text)
        }
    }
}
