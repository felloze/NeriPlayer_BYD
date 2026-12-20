package moe.ouom.neriplayer.voice.byd

import android.app.Application
import android.content.Context
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import moe.ouom.neriplayer.NeriPlayerApplication
import moe.ouom.neriplayer.common.logging.NPLogger
import moe.ouom.neriplayer.core.di.AppContainer
import moe.ouom.neriplayer.core.player.PlayerManager
import moe.ouom.neriplayer.core.startup.player.PlayerPreloadedInitializer
import moe.ouom.neriplayer.data.model.SongItem
import moe.ouom.neriplayer.data.model.music.MusicPlatform
import moe.ouom.neriplayer.data.model.music.SongSearchInfo
import moe.ouom.neriplayer.data.model.playback.PlaybackCommandSource
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = BydVoiceProtocol.TAG

private const val PLAYER_REPEAT_MODE_ONE = 1
private const val PLAYER_REPEAT_MODE_ALL = 2

private const val PLAY_STATUS_PLAYING = 1
private const val PLAY_STATUS_PAUSED = 2

internal object BydVoiceController {

    suspend fun handle(
        context: Context,
        kind: BydVoiceKind,
        method: String,
        param: String
    ): String {
        ensureAppReady(context)
        return when (kind) {
            BydVoiceKind.CONTROL -> handleControl(context, method, param)
            BydVoiceKind.OPERATION -> handleOperation(context, method, param)
            BydVoiceKind.QUERY -> handleQuery(context, method, param)
        }
    }

    private fun ensureAppReady(context: Context) {
        if (AppContainer.isInitialized()) return
        val app = context.applicationContext as? NeriPlayerApplication ?: return
        runCatching { app.initializeNormalComponents() }
            .onFailure { NPLogger.w(TAG, "initialize app components failed", it) }
    }

    private suspend fun ensurePlayerReady(context: Context) {
        if (PlayerManager.isPlayerInitialized()) return
        val app = context.applicationContext as? Application ?: return
        runCatching { PlayerPreloadedInitializer(app).initialize() }
            .onFailure { NPLogger.w(TAG, "player initialization failed", it) }
        var waitedMs = 0
        while (!PlayerManager.isPlayerInitialized() && waitedMs < 5_000) {
            delay(50)
            waitedMs += 50
        }
        if (!PlayerManager.isPlayerInitialized()) {
            NPLogger.w(TAG, "player still not initialized after wait=${waitedMs}ms")
        }
    }

    private suspend fun handleControl(context: Context, method: String, param: String): String =
        when (method) {
            "play" -> withPlayer(context, method) { PlayerManager.play() }
            "pause" -> withPlayer(context, method) { PlayerManager.pause() }
            "previous" -> withPlayer(context, method) { PlayerManager.previous() }
            "next" -> withPlayer(context, method) { PlayerManager.next() }
            "jumpToPlay" -> {
                val timeMs = paramTimeMs(param)
                if (timeMs == null) {
                    BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, "invalid time")
                } else {
                    withPlayer(context, method) { PlayerManager.seekTo(timeMs) }
                }
            }
            "forward", "rewind" -> {
                val delta = paramTimeMs(param) ?: 30_000L
                withPlayer(context, method) {
                    val current = PlayerManager.playbackPositionFlow.value.coerceAtLeast(0L)
                    val target = if (method == "forward") current + delta else (current - delta).coerceAtLeast(0L)
                    PlayerManager.seekTo(target)
                }
            }
            "setPlayPattern" -> withPlayer(context, method) { applyPlayPattern(param) }
            else -> BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_SUPPORTED)
        }

    private suspend fun handleOperation(context: Context, method: String, param: String): String =
        when (method) {
            "collect" -> withPlayer(context, method) { PlayerManager.addCurrentToFavorites() }
            "unCollect" -> withPlayer(context, method) { PlayerManager.removeCurrentFromFavorites() }
            "playRandom", "playRecommend" -> handlePlayRandom(context, method)
            "searchMusic" -> handleSearchOperation(context, method, param)
            "playFavorite", "playLately", "playMySongList",
            "openLately", "openFavorite", "openCollect" ->
                BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_SUPPORTED)
            else -> BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_SUPPORTED)
        }

    private suspend fun handleQuery(context: Context, method: String, param: String): String {
        return when (method) {
            "getPlayStatus" -> {
                ensurePlayerReady(context)
                BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS, playStatusJson())
            }
            "getPlayContent" -> {
                ensurePlayerReady(context)
                val song = PlayerManager.currentSongFlow.value
                BydVoiceProtocol.resultJson(
                    method,
                    BydVoiceProtocol.CODE_SUCCESS,
                    JSONObject()
                        .put("name", song?.name.orEmpty())
                        .put("artist", song?.artist.orEmpty())
                        .put("album", song?.album.orEmpty())
                )
            }
            "getPlayTime" -> {
                ensurePlayerReady(context)
                BydVoiceProtocol.resultJson(
                    method,
                    BydVoiceProtocol.CODE_SUCCESS,
                    JSONObject().put("time", (PlayerManager.playbackPositionFlow.value / 1000L).coerceAtLeast(0L))
                )
            }
            "getSupportMediaTypes" -> BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_SUCCESS,
                JSONArray().put(BydVoiceProtocol.MEDIA_TYPE)
            )
            "getSupportMediaSource" -> BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_SUCCESS,
                JSONArray().put(BydVoiceProtocol.MEDIA_SOURCE)
            )
            "getSupportPatterns" -> BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_SUCCESS,
                JSONArray().put("CYCLE").put("LOOP").put("RANDOM")
            )
            "getCurPattern" -> {
                ensurePlayerReady(context)
                BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS, currentPattern())
            }
            "getPlayState" -> {
                ensurePlayerReady(context)
                BydVoiceProtocol.resultJson(
                    method,
                    BydVoiceProtocol.CODE_SUCCESS,
                    JSONObject()
                        .put("playStatus", currentPlayStatus())
                        .put("mediaType", BydVoiceProtocol.MEDIA_TYPE)
                        .put("mediaSource", BydVoiceProtocol.MEDIA_SOURCE)
                )
            }
            "searchMusic" -> handleSearchQuery(context, method, param)
            else -> BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_SUPPORTED)
        }
    }

    private suspend fun withPlayer(context: Context, method: String, action: () -> Unit): String {
        return try {
            withContext(Dispatchers.Main.immediate) {
                ensurePlayerReady(context)
                action()
            }
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            NPLogger.w(TAG, "control failed: method=$method", error)
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, error.message)
        }
    }

    private suspend fun handlePlayRandom(context: Context, method: String): String {
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        val queue = PlayerManager.currentQueueFlow.value
        if (queue.isEmpty()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA)
        }
        return withPlayer(context, method) {
            if (!PlayerManager.shuffleModeFlow.value) {
                PlayerManager.setShuffle(true)
            }
            val currentIndex = queue.indexOfFirst { it == PlayerManager.currentSongFlow.value }
            var targetIndex = Random.nextInt(queue.size)
            if (queue.size > 1 && targetIndex == currentIndex) {
                targetIndex = (targetIndex + 1) % queue.size
            }
            PlayerManager.playFromQueue(targetIndex)
        }
    }

    private suspend fun handleSearchOperation(context: Context, method: String, param: String): String {
        val request = parseSearchParam(param)
            ?: return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, "missing search param")
        val candidates = searchAny(request.keyword)
        if (candidates.isEmpty()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA)
        }
        val selected = chooseBestCandidate(candidates, request.song, request.artist)
        var playableCandidates = candidates.filter { it.source == MusicPlatform.CLOUD_MUSIC }
        var playable = selected.takeIf { it.source == MusicPlatform.CLOUD_MUSIC }
        if (playable == null) {
            val followUpQuery = listOf(selected.songName, selected.singer).filter { it.isNotBlank() }.joinToString(" ")
            val retried = searchCloud(followUpQuery)
            if (retried.isNotEmpty()) {
                playableCandidates = retried
                playable = chooseBestCandidate(retried, selected.songName, selected.singer)
                    .takeIf { it.source == MusicPlatform.CLOUD_MUSIC }
            }
        }
        val chosen = playable ?: playableCandidates.firstOrNull()
            ?: return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA, "no playable cloud music result")
        val song = chosen.toNeteaseSongItem()
        return try {
            withContext(Dispatchers.Main.immediate) {
                ensurePlayerReady(context)
                PlayerManager.playPlaylist(listOf(song), 0, PlaybackCommandSource.LOCAL)
            }
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            NPLogger.w(TAG, "search play failed: query=${request.keyword}, song=${chosen.songName}", error)
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, error.message)
        }
    }

    private suspend fun handleSearchQuery(context: Context, method: String, param: String): String {
        val request = parseSearchParam(param)
            ?: return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, "missing search param")
        val results = searchAny(request.keyword)
        if (results.isEmpty()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA)
        }
        val array = JSONArray()
        results.forEach { info ->
            array.put(
                JSONObject()
                    .put("id", info.id)
                    .put("name", info.songName)
                    .put("artist", info.singer)
                    .put("album", info.albumName.orEmpty())
                    .put("source", info.source.name)
            )
        }
        return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS, array)
    }

    private suspend fun searchAny(keyword: String): List<SongSearchInfo> {
        val cloud = searchCloud(keyword)
        if (cloud.isNotEmpty()) return cloud
        return runCatching { AppContainer.searchManager.search(keyword, MusicPlatform.QQ_MUSIC) }
            .onFailure { NPLogger.w(TAG, "QQ search failed: $keyword", it) }
            .getOrDefault(emptyList())
    }

    private suspend fun searchCloud(keyword: String): List<SongSearchInfo> {
        if (keyword.isBlank()) return emptyList()
        return runCatching { AppContainer.searchManager.search(keyword, MusicPlatform.CLOUD_MUSIC) }
            .onFailure { NPLogger.w(TAG, "cloud search failed: $keyword", it) }
            .getOrDefault(emptyList())
    }

    private fun playStatusJson(): JSONObject =
        JSONObject().put("playStatus", currentPlayStatus())

    private fun currentPlayStatus(): Int =
        if (PlayerManager.isPlayingFlow.value) PLAY_STATUS_PLAYING else PLAY_STATUS_PAUSED

    private fun currentPattern(): String = when {
        PlayerManager.shuffleModeFlow.value -> "RANDOM"
        PlayerManager.repeatModeFlow.value == PLAYER_REPEAT_MODE_ONE -> "LOOP"
        else -> "CYCLE"
    }

    private fun applyPlayPattern(param: String) {
        val mode = extractPatternMode(param).uppercase(Locale.ROOT)
        val repeatMode: Int
        val shuffle: Boolean
        when (mode) {
            "RANDOM", "SHUFFLE", "1", "随机", "随机播放" -> {
                repeatMode = PLAYER_REPEAT_MODE_ALL
                shuffle = true
            }
            "LOOP", "SINGLE", "SINGLE_LOOP", "单曲", "单曲循环" -> {
                repeatMode = PLAYER_REPEAT_MODE_ONE
                shuffle = false
            }
            "CYCLE", "LIST", "LIST_LOOP", "SEQUENTIAL", "0", "循环", "列表循环" -> {
                repeatMode = PLAYER_REPEAT_MODE_ALL
                shuffle = false
            }
            else -> return
        }
        PlayerManager.applyListenTogetherPlaybackMode(repeatMode, shuffle)
    }

    private fun extractPatternMode(param: String): String {
        val trimmed = param.trim()
        if (trimmed.isEmpty()) return ""
        val json = runCatching { JSONObject(trimmed) }.getOrNull()
        if (json != null) {
            return firstNonBlank(
                json.optString("mode"),
                json.optString("playPattern"),
                json.optString("pattern")
            )
        }
        return trimmed.trim('"')
    }

    private fun paramTimeMs(param: String): Long? {
        val trimmed = param.trim()
        if (trimmed.isEmpty()) return null
        val json = runCatching { JSONObject(trimmed) }.getOrNull()
        val raw = if (json != null && json.has("time")) {
            json.opt("time")?.toString()
        } else {
            trimmed.trim('"')
        } ?: return null
        val value = raw.toDoubleOrNull()?.toLong() ?: return null
        if (value <= 0L) return null
        // 兼容秒与毫秒两种下发：短视频/歌曲位置通常以秒上报，超过 10 秒量级的直接按毫秒处理
        return if (value > 10_000L) value else value * 1000L
    }

    private data class SearchRequest(val song: String, val artist: String, val keyword: String)

    private fun parseSearchParam(param: String): SearchRequest? {
        val trimmed = param.trim()
        if (trimmed.isEmpty()) return null
        val json = runCatching { JSONObject(trimmed) }.getOrNull()
        if (json != null) {
            val song = firstNonBlank(
                json.optString("song"),
                json.optString("name"),
                json.optString("songName"),
                json.optString("title")
            )
            val artist = firstNonBlank(
                json.optString("artist"),
                json.optString("singer"),
                json.optString("artistName")
            )
            val keyword = firstNonBlank(
                json.optString("keyword"),
                json.optString("query"),
                json.optString("key")
            ).ifBlank {
                listOf(song, artist).filter { it.isNotBlank() }.joinToString(" ")
            }
            if (keyword.isBlank()) return null
            return SearchRequest(song = song, artist = artist, keyword = keyword)
        }
        val plain = trimmed.trim('"')
        if (plain.isBlank()) return null
        return SearchRequest(song = plain, artist = "", keyword = plain)
    }

    private fun chooseBestCandidate(
        candidates: List<SongSearchInfo>,
        song: String,
        artist: String
    ): SongSearchInfo {
        if (candidates.size == 1) return candidates.first()
        val songKey = normalize(song)
        val artistKey = normalize(artist)
        return candidates.maxByOrNull { candidate ->
            var score = 0
            val nameKey = normalize(candidate.songName)
            if (songKey.isNotBlank()) {
                score += when {
                    nameKey == songKey -> 4
                    nameKey.contains(songKey) || songKey.contains(nameKey) -> 2
                    else -> 0
                }
            }
            if (artistKey.isNotBlank()) {
                val singerKey = normalize(candidate.singer)
                score += if (singerKey.contains(artistKey) || artistKey.contains(singerKey)) 3 else 0
            }
            score
        } ?: candidates.first()
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}，。！？、·]+"), "")

    private fun SongSearchInfo.toNeteaseSongItem(): SongItem {
        val numericId = id.toLongOrNull() ?: (id.hashCode().toLong() and 0x7fffffffL)
        val title = songName.trim().ifBlank { songName }
        val singerName = singer.trim().ifBlank { singer }
        return SongItem(
            id = numericId,
            name = title,
            artist = singerName,
            album = albumName.orEmpty(),
            albumId = 0L,
            durationMs = parseDurationMs(duration),
            coverUrl = coverUrl,
            channelId = "netease",
            audioId = id,
            originalName = songName,
            originalArtist = singerName,
            originalCoverUrl = coverUrl
        )
    }

    private fun parseDurationMs(text: String): Long {
        val parts = text.trim().split(':')
        val seconds = when (parts.size) {
            2 -> (parts[0].toLongOrNull() ?: 0L) * 60 + (parts[1].toLongOrNull() ?: 0L)
            3 -> (parts[0].toLongOrNull() ?: 0L) * 3600 +
                (parts[1].toLongOrNull() ?: 0L) * 60 +
                (parts[2].toLongOrNull() ?: 0L)
            1 -> parts[0].toLongOrNull() ?: 0L
            else -> 0L
        }
        return seconds * 1000L
    }

    private fun firstNonBlank(vararg values: String): String =
        values.firstOrNull { it.isNotBlank() }.orEmpty().trim()
}
