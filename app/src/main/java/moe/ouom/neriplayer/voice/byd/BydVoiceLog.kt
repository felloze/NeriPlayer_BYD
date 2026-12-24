package moe.ouom.neriplayer.voice.byd

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import moe.ouom.neriplayer.common.logging.LogRedactor
import moe.ouom.neriplayer.common.logging.NPLogger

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
 * File: moe.ouom.neriplayer.voice.byd/BydVoiceLog
 */

internal enum class BydVoiceLogLevel(val letter: Char) {
    DEBUG('D'),
    INFO('I'),
    WARN('W'),
    ERROR('E');

    val isFailure: Boolean
        get() = this == WARN || this == ERROR
}

internal data class BydVoiceLogEntry(
    val timestampMs: Long,
    val level: BydVoiceLogLevel,
    val message: String,
    val trace: String? = null
) {
    fun render(): String = buildString {
        append(BydVoiceLogCodec.formatTimestamp(timestampMs))
        append(' ').append(level.letter).append('/').append(BydVoiceLogCodec.TAG).append(": ").append(message)
        if (!trace.isNullOrEmpty()) append('\n').append(trace)
    }
}

internal object BydVoiceLogCodec {
    const val TAG = "NERI-BydVoice"
    private const val TIMESTAMP_PATTERN = "MM-dd HH:mm:ss.SSS"
    private const val FULL_PATTERN = "yyyy-MM-dd HH:mm:ss.SSS"
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private val headerRegex = Regex("""^(\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}) ([DIWE])/$TAG: (.*)$""")

    fun formatTimestamp(timestampMs: Long): String =
        SimpleDateFormat(TIMESTAMP_PATTERN, Locale.ROOT).format(Date(timestampMs))

    fun parse(text: String, nowMs: Long = System.currentTimeMillis()): List<BydVoiceLogEntry> {
        if (text.isBlank()) return emptyList()
        val result = ArrayList<BydVoiceLogEntry>()
        var current: BydVoiceLogEntry? = null
        text.lineSequence().forEach { line ->
            val match = headerRegex.matchEntire(line)
            if (match != null) {
                current?.let(result::add)
                current = BydVoiceLogEntry(
                    timestampMs = parseTimestamp(match.groupValues[1], nowMs),
                    level = levelOf(match.groupValues[2][0]),
                    message = match.groupValues[3]
                )
            } else if (line.isNotEmpty() && current != null) {
                val existing = current
                current = existing.copy(trace = existing.trace?.let { "$it\n$line" } ?: line)
            }
        }
        current?.let(result::add)
        return result
    }

    private fun levelOf(letter: Char): BydVoiceLogLevel = when (letter) {
        'D' -> BydVoiceLogLevel.DEBUG
        'W' -> BydVoiceLogLevel.WARN
        'E' -> BydVoiceLogLevel.ERROR
        else -> BydVoiceLogLevel.INFO
    }

    private fun parseTimestamp(text: String, nowMs: Long): Long {
        val year = SimpleDateFormat("yyyy", Locale.ROOT).format(Date(nowMs)).toInt()
        val formatter = SimpleDateFormat(FULL_PATTERN, Locale.ROOT).apply { isLenient = false }
        val parsed = runCatching { formatter.parse("$year-$text")?.time }.getOrNull() ?: return nowMs
        if (parsed <= nowMs + DAY_MS) return parsed
        return runCatching { formatter.parse("${year - 1}-$text")?.time }.getOrNull() ?: parsed
    }
}

internal class BydVoiceLogRing(private val capacity: Int) {
    private val entries = ArrayDeque<BydVoiceLogEntry>(capacity)

    @Synchronized
    fun add(entry: BydVoiceLogEntry) {
        if (entries.size >= capacity) entries.removeFirst()
        entries.addLast(entry)
    }

    @Synchronized
    fun prependHistory(history: List<BydVoiceLogEntry>) {
        if (history.isEmpty()) return
        val merged = (history + entries).takeLast(capacity)
        entries.clear()
        entries.addAll(merged)
    }

    @Synchronized
    fun snapshot(): List<BydVoiceLogEntry> = entries.toList()

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun clear() = entries.clear()
}

/** 两个小文件轮转：current 超过上限就把旧文件挤到 prev，整体体积封顶。 */
internal class BydVoiceLogFileStore(
    private val directory: File,
    private val maxBytes: Long = 256L * 1024
) {
    @Synchronized
    fun append(entryText: String) {
        ensureDirectory()
        val payload = (entryText + "\n").toByteArray(Charsets.UTF_8)
        val current = currentFile()
        if (current.exists() && current.length() + payload.size > maxBytes) rotate()
        FileOutputStream(current, true).use { it.write(payload) }
    }

    @Synchronized
    fun readText(): String = buildString {
        val prev = File(directory, PREV_NAME)
        val current = currentFile()
        if (prev.exists()) append(runCatching { prev.readText() }.getOrDefault(""))
        if (current.exists()) append(runCatching { current.readText() }.getOrDefault(""))
    }

    @Synchronized
    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    @Synchronized
    fun totalBytes(): Long =
        directory.listFiles()?.filter { it.isFile && it.name.startsWith("voice_") }?.sumOf { it.length() } ?: 0L

    private fun ensureDirectory() {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Failed to create voice log directory")
        }
    }

    private fun rotate() {
        val current = currentFile()
        val prev = File(directory, PREV_NAME)
        if (prev.exists()) prev.delete()
        if (current.exists()) current.renameTo(prev)
    }

    private fun currentFile(): File = File(directory, CURRENT_NAME)

    private companion object {
        const val CURRENT_NAME = "voice_current.txt"
        const val PREV_NAME = "voice_prev.txt"
    }
}

/**
 * 语音控制专用日志：不依赖全局「始终记录日志」开关，内存保留最近 500 条，
 * 同时写入应用私有目录的小文件（2 × 256KB 轮转），重启后仍可回看。
 * 原有 NPLogger 调用照常转发，全局日志行为不变。
 */
internal object BydVoiceLog {
    private const val RING_CAPACITY = 500
    private const val MAX_FILE_BYTES = 256L * 1024

    private val ring = BydVoiceLogRing(RING_CAPACITY)
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "byd-voice-log").apply { isDaemon = true }
    }
    private val storeRef = AtomicReference<BydVoiceLogFileStore?>()
    private val attached = AtomicBoolean(false)

    fun attach(context: Context) {
        if (!attached.compareAndSet(false, true)) return
        val directory = File(context.applicationContext.filesDir, "voice_logs")
        val store = BydVoiceLogFileStore(directory, MAX_FILE_BYTES)
        storeRef.set(store)
        runCatching {
            executor.execute {
                runCatching {
                    val history = BydVoiceLogCodec.parse(store.readText()).takeLast(RING_CAPACITY)
                    ring.prependHistory(history)
                }
            }
        }
    }

    fun d(tag: String, message: Any?, tr: Throwable? = null) = record(BydVoiceLogLevel.DEBUG, tag, message, tr)

    fun i(tag: String, message: Any?, tr: Throwable? = null) = record(BydVoiceLogLevel.INFO, tag, message, tr)

    fun w(tag: String, message: Any?, tr: Throwable? = null) = record(BydVoiceLogLevel.WARN, tag, message, tr)

    fun e(tag: String, message: Any?, tr: Throwable? = null) = record(BydVoiceLogLevel.ERROR, tag, message, tr)

    fun snapshot(): List<BydVoiceLogEntry> = ring.snapshot()

    fun count(): Int = ring.size()

    fun storageBytes(): Long = storeRef.get()?.totalBytes() ?: 0L

    fun clear() {
        ring.clear()
        val store = storeRef.get() ?: return
        runCatching { executor.execute { runCatching { store.clear() } } }
    }

    private fun record(level: BydVoiceLogLevel, tag: String, message: Any?, tr: Throwable?) {
        when (level) {
            BydVoiceLogLevel.DEBUG -> NPLogger.d(tag, message, tr)
            BydVoiceLogLevel.INFO -> NPLogger.i(tag, message, tr)
            BydVoiceLogLevel.WARN -> NPLogger.w(tag, message, tr)
            BydVoiceLogLevel.ERROR -> NPLogger.e(tag, message, tr)
        }
        val entry = BydVoiceLogEntry(
            timestampMs = System.currentTimeMillis(),
            level = level,
            message = LogRedactor.redact(message?.toString() ?: "null"),
            trace = tr?.let { LogRedactor.redact(Log.getStackTraceString(it).trimEnd()) }?.takeIf { it.isNotEmpty() }
        )
        ring.add(entry)
        val store = storeRef.get() ?: return
        val rendered = entry.render()
        runCatching { executor.execute { runCatching { store.append(rendered) } } }
    }
}
