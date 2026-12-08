package com.orx.share

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

data class InstalledApp(
    val packageName: String,
    val label: String,
    val apkPaths: List<String>,
    val size: Long,
    val isGame: Boolean = false,
) {
    /** Lower-cased once, so searching a long list stays fast. */
    val labelLower: String = label.lowercase()
}

object AppListing {
    /** Apps the user installed (and updated system apps like Chrome), without system-only apps. */
    @Suppress("DEPRECATION")
    fun load(ctx: Context): List<InstalledApp> {
        val pm = ctx.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { ai ->
                (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                    (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            }
            .mapNotNull { ai ->
                val paths = buildList<String> {
                    add(ai.sourceDir)
                    ai.splitSourceDirs?.forEach { add(it) }
                }
                val files = paths.map { File(it) }
                if (files.none { it.canRead() }) return@mapNotNull null
                InstalledApp(
                    packageName = ai.packageName,
                    label = ai.loadLabel(pm).toString(),
                    apkPaths = paths,
                    size = files.sumOf { it.length() },
                    isGame = ai.category == ApplicationInfo.CATEGORY_GAME ||
                        (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0,
                )
            }
            .sortedBy { it.labelLower }
    }
}

/** A file the user chose to send, with its name and size already read so the list can show them. */
data class PickedFile(val uri: Uri, val name: String, val size: Long)

object PickedFiles {
    /** Blocking: reads the display name and size of a picked file. Call it from a background thread. */
    fun describe(ctx: Context, uri: Uri): PickedFile {
        var name: String? = null
        var size = 0L
        try {
            val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            ctx.contentResolver.query(uri, columns, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = c.getColumnIndex(OpenableColumns.SIZE)
                    if (n >= 0 && !c.isNull(n)) name = c.getString(n)
                    if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
                }
            }
        } catch (e: Exception) {
            // Some providers refuse the query; the file can still be sent with a fallback name.
        }
        return PickedFile(uri, name ?: uri.lastPathSegment ?: "file", size.coerceAtLeast(0L))
    }
}
