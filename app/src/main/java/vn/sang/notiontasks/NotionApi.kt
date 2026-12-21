package vn.sang.notiontasks

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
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
    fun openTasks(token: String, databaseId: String): List<Task> {
        val tasks = mutableListOf<Task>()
        var cursor: String? = null
        var pages = 0
        do {
            val filter = JSONObject().put(
                "and", JSONArray()
                    .put(JSONObject().put("property", "Status").put("checkbox", JSONObject().put("equals", false)))
                    .put(JSONObject().put("property", "Type").put("select", JSONObject().put("equals", "Task")))
            )
            val body = JSONObject()
                .put("page_size", 100)
                .put("filter", filter)
                .put("sorts", JSONArray().put(JSONObject().put("property", "End Date").put("direction", "ascending")))
            if (cursor != null) body.put("start_cursor", cursor)

            val response = call("POST", "$BASE/databases/$databaseId/query", token, body)
            val results = response.optJSONArray("results") ?: throw IOException("Notion trả về dữ liệu lạ")
            for (i in 0 until results.length()) Task.fromPage(results.getJSONObject(i))?.let(tasks::add)
            cursor = if (response.optBoolean("has_more")) response.optString("next_cursor").takeIf { it.isNotEmpty() && it != "null" } else null
            pages++
        } while (cursor != null && pages < 5)
        return tasks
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
