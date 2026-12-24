package moe.ouom.neriplayer.ui.byd.logs

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.ouom.neriplayer.BuildConfig
import moe.ouom.neriplayer.ui.feedback.startActivityOrShowUnavailable
import moe.ouom.neriplayer.voice.byd.BydVoiceLogCodec
import moe.ouom.neriplayer.voice.byd.BydVoiceLogEntry

/*
 * NeriPlayer - A unified Android player for streaming music and videos from multiple online platforms.
 * Copyright (C) 2025-2025 NeriPlayer developers
 * https://github.com/cwuom/NeriPlayer
 *
 * This software is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this software.
 * If not, see <https://www.gnu.org/licenses/>.
 *
 * File: moe.ouom.neriplayer.ui.byd.logs/BydVoiceLogExport
 */

private const val DOWNLOAD_RELATIVE_DIR = "NeriPlayer/logs"
private const val SHARE_CACHE_KEEP = 5

internal fun voiceLogFileName(nowMs: Long = System.currentTimeMillis()): String =
    "voice_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date(nowMs))}.txt"

internal fun buildVoiceLogExportText(
    entries: List<BydVoiceLogEntry>,
    nowMs: Long = System.currentTimeMillis()
): String {
    val exportedAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date(nowMs))
    val header = buildString {
        appendLine("=== NeriPlayer Voice Control Log ===")
        appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE}) build=${BuildConfig.BUILD_UUID}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}/${Build.PRODUCT})")
        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("Tag: ${BydVoiceLogCodec.TAG}")
        appendLine("Exported: $exportedAt")
        appendLine("Entries: ${entries.size}")
        appendLine("====================================")
    }
    return header + entries.joinToString("\n") { it.render() }
}

internal suspend fun saveVoiceLogToDownloads(
    context: Context,
    text: String,
    fileName: String
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(context, text, fileName)
        } else {
            saveToLegacyDownloads(text, fileName)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun saveWithMediaStore(context: Context, text: String, fileName: String): String {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_RELATIVE_DIR")
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = resolver.insert(collection, values) ?: throw IOException("failed to create download record")
    try {
        resolver.openOutputStream(uri)?.use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
        } ?: throw IOException("failed to open download stream")
        resolver.update(
            uri,
            ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
            null,
            null
        )
    } catch (error: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw error
    }
    return "Download/$DOWNLOAD_RELATIVE_DIR/$fileName"
}

@Suppress("DEPRECATION")
private fun saveToLegacyDownloads(text: String, fileName: String): String {
    val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val targetDir = File(baseDir, DOWNLOAD_RELATIVE_DIR).apply {
        if (!exists() && !mkdirs()) throw IOException("failed to create download directory")
    }
    val targetFile = File(targetDir, fileName)
    targetFile.writeText(text, Charsets.UTF_8)
    return "Download/$DOWNLOAD_RELATIVE_DIR/${targetFile.name}"
}

internal suspend fun shareVoiceLog(context: Context, text: String, fileName: String): Boolean {
    val intent = withContext(Dispatchers.IO) { buildVoiceLogShareIntent(context, text, fileName) }
    return withContext(Dispatchers.Main) {
        context.startActivityOrShowUnavailable(Intent.createChooser(intent, null))
    }
}

private fun buildVoiceLogShareIntent(context: Context, text: String, fileName: String): Intent {
    val shareDir = File(File(context.cacheDir, "shared_media_exports"), "logs").apply {
        if (!exists()) mkdirs()
    }
    pruneShareCache(shareDir)
    val file = File(shareDir, fileName)
    file.writeText(text, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    return Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        putExtra(Intent.EXTRA_TITLE, fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newUri(context.contentResolver, fileName, uri)
    }
}

internal fun pruneShareCache(directory: File, keep: Int = SHARE_CACHE_KEEP) {
    val files = directory.listFiles { file -> file.isFile }?.sortedByDescending { it.lastModified() } ?: return
    files.drop(keep).forEach { it.delete() }
}
