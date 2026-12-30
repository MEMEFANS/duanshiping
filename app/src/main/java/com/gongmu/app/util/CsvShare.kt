package com.gongmu.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.gongmu.app.data.Project
import java.io.File

/**
 * Writes a real CSV file into the app cache and opens the system share sheet
 * with a FileProvider URI. Android 8-14 compatible, no storage permission needed.
 */
fun shareSupportersCsv(context: Context, project: Project): Result<File> = runCatching {
    shareCsv(
        context = context,
        fileName = "supporters_${safeExportFileStem(project.slug)}.csv",
        subject = "《${project.title}》支持者名单",
        chooserTitle = "导出支持者名单 CSV",
        content = buildSupportersCsv(project),
    )
}

/** Exports the local support-detail rows as an order CSV through the same FileProvider flow. */
fun shareOrdersCsv(context: Context, project: Project): Result<File> = runCatching {
    shareCsv(
        context = context,
        fileName = "orders_${safeExportFileStem(project.slug)}.csv",
        subject = "《${project.title}》支持明细 / 订单",
        chooserTitle = "导出支持明细 CSV",
        content = buildOrdersCsv(project),
    )
}

private fun shareCsv(
    context: Context,
    fileName: String,
    subject: String,
    chooserTitle: String,
    content: String,
): File {
    pruneExportCache(context)
    val directory = exportDirectory(context)
    // Both callers build `fileName` from safeExportFileStem(), so it is a flat
    // name inside cache/exports that the FileProvider is allowed to expose.
    val file = File(directory, fileName)
    require(file.canonicalFile.parentFile == directory.canonicalFile) { "Invalid export file name" }
    file.writeText(content, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("支持者名单", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, chooserTitle).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(chooser)
    return file
}
