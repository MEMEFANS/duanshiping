package com.gongmu.app.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes the server's JSON export into the app cache and opens the system share
 * sheet with a FileProvider URI (type application/json). Falls back to copying
 * the JSON to the clipboard if no share target can be opened.
 */
fun shareJsonExport(context: Context, json: String): Result<File> = runCatching {
    pruneExportCache(context)
    val directory = exportDirectory(context)
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    val file = File(directory, "gongmu-export-$stamp.json")
    file.writeText(json, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_SUBJECT, "共幕账号数据导出")
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("共幕账号数据导出", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "导出共幕账号数据").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(chooser)
    file
}

fun copyExportToClipboard(context: Context, json: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = ClipData.newPlainText("共幕账号数据导出", json)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // Android 13+ shows a clipboard preview. Mark the full account export as
        // sensitive so the system suppresses that on-screen preview.
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard?.setPrimaryClip(clip)
}
