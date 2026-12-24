package moe.ouom.neriplayer.voice.byd

import java.io.File
import java.nio.file.Files
import moe.ouom.neriplayer.ui.byd.logs.voiceLogFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BydVoiceLogTest {
    private fun entry(second: Int, level: BydVoiceLogLevel = BydVoiceLogLevel.INFO, message: String = "message-$second") =
        BydVoiceLogEntry(timestampMs = 1_700_000_000_000L + second * 1_000L, level = level, message = message)

    @Test
    fun ringKeepsNewestEntriesWhenOverCapacity() {
        val ring = BydVoiceLogRing(capacity = 3)
        (1..5).forEach { ring.add(entry(it)) }

        assertEquals(listOf("message-3", "message-4", "message-5"), ring.snapshot().map { it.message })
        assertEquals(3, ring.size())
    }

    @Test
    fun ringPrependsHistoryBeforeEntriesRecordedDuringLoad() {
        val ring = BydVoiceLogRing(capacity = 4)
        ring.add(entry(4))
        ring.add(entry(5))

        ring.prependHistory(listOf(entry(1), entry(2), entry(3)))

        assertEquals(listOf("message-2", "message-3", "message-4", "message-5"), ring.snapshot().map { it.message })
    }

    @Test
    fun codecRoundTripKeepsMessageLevelAndTrace() {
        val original = listOf(
            entry(1, BydVoiceLogLevel.WARN, "play queue failed: playlist=每日推荐").copy(trace = "java.io.IOException: boom\n\tat foo.Bar(Bar.kt:1)"),
            entry(2, BydVoiceLogLevel.INFO, "request kind=CONTROL method=playMusic")
        )
        val text = original.joinToString("\n") { it.render() }

        val parsed = BydVoiceLogCodec.parse(text, nowMs = 1_700_000_100_000L)

        assertEquals(original.size, parsed.size)
        assertEquals(BydVoiceLogLevel.WARN, parsed[0].level)
        assertEquals("play queue failed: playlist=每日推荐", parsed[0].message)
        assertEquals("java.io.IOException: boom\n\tat foo.Bar(Bar.kt:1)", parsed[0].trace)
        assertEquals(BydVoiceLogLevel.INFO, parsed[1].level)
        assertEquals("request kind=CONTROL method=playMusic", parsed[1].message)
        assertEquals(null, parsed[1].trace)
    }

    @Test
    fun codecHandlesEmptyText() {
        assertTrue(BydVoiceLogCodec.parse("").isEmpty())
        assertTrue(BydVoiceLogCodec.parse("   \n  ").isEmpty())
    }

    @Test
    fun fileStoreRotatesAtLimitAndKeepsTwoFiles() {
        val directory = Files.createTempDirectory("byd-voice-log").toFile()
        try {
            val store = BydVoiceLogFileStore(directory, maxBytes = 120L)
            (1..12).forEach { store.append("entry-$it-${"x".repeat(12)}") }

            val files = directory.listFiles().orEmpty().map { it.name }.sorted()
            assertEquals(listOf("voice_current.txt", "voice_prev.txt"), files)
            assertTrue(store.totalBytes() <= 240L)
            val text = store.readText()
            assertTrue(text.contains("entry-12"))
            assertFalse(text.contains("entry-1-"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun fileStoreClearRemovesLogFiles() {
        val directory = Files.createTempDirectory("byd-voice-log-clear").toFile()
        try {
            val store = BydVoiceLogFileStore(directory)
            store.append("one")
            store.append("two")
            assertTrue(store.totalBytes() > 0L)

            store.clear()

            assertEquals(0L, store.totalBytes())
            assertEquals("", store.readText())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun exportFileNameUsesTimestamp() {
        assertTrue(Regex("""voice_\d{8}_\d{6}\.txt""").matches(voiceLogFileName()))
    }
}
