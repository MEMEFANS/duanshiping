package com.gongmu.app.util

import android.content.Context
import java.io.File

/**
 * Shared cache-directory helpers for user initiated exports (account JSON and
 * supporter/order CSV). Everything lives in the app-private cache directory
 * which is the only location exposed by the FileProvider.
 */

internal const val EXPORTS_DIRECTORY = "exports"
internal const val EXPORT_RETENTION_MS: Long = 24L * 60 * 60 * 1000
internal const val MAX_CACHED_EXPORTS: Int = 8

internal fun exportDirectory(context: Context): File =
    File(context.cacheDir, EXPORTS_DIRECTORY).apply { mkdirs() }

/**
 * Turns a server supplied slug into a single safe filename fragment.
 *
 * Slugs are validated by the current server, but the client must not rely on
 * that: `../`, path separators or absolute-looking values would let an export
 * escape the FileProvider's `exports/` directory (or simply fail to share).
 * Only ASCII letters, digits, `-` and `_` survive; everything else is mapped to
 * `_`. Normal slugs such as `wu-yin-chang-an` are unchanged.
 */
internal fun safeExportFileStem(raw: String, fallback: String = "project"): String {
    val cleaned = buildString {
        raw.trim().forEach { char ->
            val safe = char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char == '-' || char == '_'
            append(if (safe) char else '_')
        }
    }.take(48).trim('_', '-')
    return cleaned.ifEmpty { fallback }
}

/**
 * Drops export artifacts older than [EXPORT_RETENTION_MS] and keeps at most
 * [MAX_CACHED_EXPORTS] newest files. Called before each new export so the
 * shared cache directory never accumulates account JSON / supporter CSVs
 * indefinitely. Files that have just been handed to a share target are kept.
 */
internal fun pruneExportCache(context: Context, now: Long = System.currentTimeMillis()) {
    val directory = File(context.cacheDir, EXPORTS_DIRECTORY)
    val files = directory.listFiles() ?: return
    files.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
        .forEachIndexed { index, file ->
            val expired = now - file.lastModified() > EXPORT_RETENTION_MS
            if (expired || index >= MAX_CACHED_EXPORTS) file.delete()
        }
}

/** Removes every personal-data export from the app cache (logout / account deletion). */
fun clearExportCache(context: Context) {
    val directory = File(context.cacheDir, EXPORTS_DIRECTORY)
    directory.listFiles()?.forEach { file -> runCatching { file.delete() } }
}
