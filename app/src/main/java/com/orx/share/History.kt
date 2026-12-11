package com.orx.share

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One finished transfer, shown in the history list. */
data class HistoryEntry(val name: String, val size: Long, val sent: Boolean, val time: Long, val path: String = "")

/** The last transfers, kept only in this app's private storage (never uploaded anywhere). */
object History {
    private const val KEY = "items"
    private const val MAX = 30

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("orx_history", Context.MODE_PRIVATE)

    @Synchronized
    fun load(ctx: Context): List<HistoryEntry> =
        try {
            val arr = JSONArray(sp(ctx).getString(KEY, "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryEntry(o.getString("n"), o.getLong("s"), o.getBoolean("d"), o.getLong("t"), o.optString("p", ""))
            }
        } catch (e: Exception) {
            emptyList()
        }

    @Synchronized
    fun add(ctx: Context, entry: HistoryEntry) {
        val list = (listOf(entry) + load(ctx)).take(MAX)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("n", it.name).put("s", it.size).put("d", it.sent).put("t", it.time).put("p", it.path))
        }
        sp(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    @Synchronized
    fun clear(ctx: Context) {
        sp(ctx).edit().remove(KEY).apply()
    }
}
