package com.orx.share

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Favorite(val url: String, val title: String)

/** Saved websites of the in-app browser. Kept only in this app's private storage. */
object Favorites {
    private const val MAX = 100

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("orx_favorites", Context.MODE_PRIVATE)

    @Synchronized
    fun load(ctx: Context): List<Favorite> =
        try {
            val arr = JSONArray(sp(ctx).getString("items", "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Favorite(o.getString("u"), o.optString("t", ""))
            }
        } catch (e: Exception) {
            emptyList()
        }

    @Synchronized
    private fun save(ctx: Context, list: List<Favorite>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("u", it.url).put("t", it.title)) }
        sp(ctx).edit().putString("items", arr.toString()).apply()
    }

    /** Adds the page if it is not saved yet, removes it if it is. Returns the new list. */
    @Synchronized
    fun toggle(ctx: Context, url: String, title: String): List<Favorite> {
        val now = load(ctx)
        val next = if (now.any { it.url == url }) {
            now.filter { it.url != url }
        } else {
            (listOf(Favorite(url, title.ifBlank { url })) + now).take(MAX)
        }
        save(ctx, next)
        return next
    }

    @Synchronized
    fun remove(ctx: Context, url: String): List<Favorite> {
        val next = load(ctx).filter { it.url != url }
        save(ctx, next)
        return next
    }
}
