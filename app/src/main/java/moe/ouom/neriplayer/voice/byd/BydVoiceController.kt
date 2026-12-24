package moe.ouom.neriplayer.voice.byd

import android.app.Application
import android.content.Context
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.ouom.neriplayer.NeriPlayerApplication
import moe.ouom.neriplayer.core.di.AppContainer
import moe.ouom.neriplayer.core.player.PlayerManager
import moe.ouom.neriplayer.core.roaming.NeteaseRoaming
import moe.ouom.neriplayer.core.startup.player.PlayerPreloadedInitializer
import moe.ouom.neriplayer.data.local.playlist.system.FavoritesPlaylist
import moe.ouom.neriplayer.data.local.playlist.system.LocalFilesPlaylist
import moe.ouom.neriplayer.data.model.NeteaseArtistSummary
import moe.ouom.neriplayer.data.model.SongItem
import moe.ouom.neriplayer.data.model.music.MusicPlatform
import moe.ouom.neriplayer.data.model.music.SongSearchInfo
import moe.ouom.neriplayer.data.model.playback.PlaybackCommandSource
import moe.ouom.neriplayer.data.model.playlist.LocalPlaylist
import moe.ouom.neriplayer.platform.netease.recommend.NeteaseRoamingModes
import moe.ouom.neriplayer.ui.viewmodel.tab.ApiCodeException
import moe.ouom.neriplayer.ui.viewmodel.tab.ExploreSearchResult
import moe.ouom.neriplayer.ui.viewmodel.tab.NETEASE_PRIVATE_RADAR_PLAYLIST_ID
import moe.ouom.neriplayer.ui.viewmodel.tab.NeteaseDailyRecommendLoader
import moe.ouom.neriplayer.ui.viewmodel.tab.NeteaseExploreSearchType
import moe.ouom.neriplayer.ui.viewmodel.tab.parseNeteaseHomeSongs
import moe.ouom.neriplayer.ui.viewmodel.tab.parseNeteaseSearchResults
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = BydVoiceProtocol.TAG
private const val NETEASE_CODE_REQUIRES_LOGIN = 301
private const val ROAMING_START_WAIT_TIMEOUT_MS = 10_000L

private const val PLAYER_REPEAT_MODE_ONE = 1
private const val PLAYER_REPEAT_MODE_ALL = 2

private const val PLAY_STATUS_PLAYING = 1
private const val PLAY_STATUS_PAUSED = 2

private const val BYD_VOICE_MAX_PLAYLISTS = 20
private const val BYD_VOICE_SONGS_PER_PLAYLIST = 100
private const val BYD_VOICE_QUEUE_LIMIT = 300
private const val LOCAL_PLAYLISTS_READY_TIMEOUT_MS = 3_000L

internal enum class BydVoicePlayTarget { DAILY_RECOMMEND, PRIVATE_ROAMING, PERSONAL_RADAR }

private val DAILY_RECOMMEND_KEYWORDS = listOf(
    "每日推荐",
    "每日歌曲推荐",
    "每日推荐歌曲",
    "每日歌单",
    "日推",
    "今日推荐",
    "今天的推荐",
    "个人推荐",
    "我的推荐",
    "我的每日推荐",
    "dailysong",
    "dailyrecommend"
)

private val PERSONAL_RADAR_KEYWORDS = listOf(
    "私人雷达",
    "个人雷达",
    "我的雷达",
    "privateradar",
    "personalradar",
    "radar"
)

private val PRIVATE_ROAMING_KEYWORDS = listOf(
    "私人漫游",
    "私人fm",
    "私人电台",
    "漫游电台",
    "漫游模式",
    "开始漫游",
    "开启漫游",
    "播放漫游",
    "听漫游",
    "privateroaming",
    "privatefm",
    "roaming"
)

internal fun resolveBydVoicePlayTarget(text: String): BydVoicePlayTarget? {
    if (text.isBlank()) return null
    val normalized = text.lowercase(Locale.ROOT)
        .replace(Regex("[\\s\\p{Punct}_\\-]+"), "")
    return when {
        PRIVATE_ROAMING_KEYWORDS.any(normalized::contains) -> BydVoicePlayTarget.PRIVATE_ROAMING
        PERSONAL_RADAR_KEYWORDS.any(normalized::contains) -> BydVoicePlayTarget.PERSONAL_RADAR
        DAILY_RECOMMEND_KEYWORDS.any(normalized::contains) -> BydVoicePlayTarget.DAILY_RECOMMEND
        else -> null
    }
}

private val FAVORITE_MUSIC_KEYWORDS = listOf(
    "我喜欢的音乐",
    "喜欢的音乐",
    "我的喜欢",
    "我的收藏",
    "收藏的音乐",
    "myliked",
    "myfavorite",
    "myfavorites",
    "favoritesongs",
    "likedsongs"
)

internal fun resolveBydVoiceFavoriteIntent(text: String): Boolean {
    if (text.isBlank()) return false
    val normalized = normalizeBydVoiceText(text)
    return FAVORITE_MUSIC_KEYWORDS.any(normalized::contains)
}

/**
 * 把“播放我的歌单”“歌单 通勤”等说法归一成具体歌单名；
 * 泛称（“我的歌单”“歌单”或空串）返回 null，表示合并播放全部用户歌单。
 */
internal fun extractBydVoicePlaylistName(text: String): String? {
    var body = text.trim().trim('"', '“', '”').trim()
    if (body.isEmpty()) return null
    repeat(4) {
        val stripped = body.replace(BYD_VOICE_ARTIST_PREFIX, "").trim()
        if (stripped == body) return@repeat
        body = stripped
    }
    body = body.replace(BYD_VOICE_ARTIST_POLITE_SUFFIX, "").trim()
    val leadingWords = listOf(
        "我的歌单列表",
        "我的所有歌单",
        "全部歌单",
        "所有歌单",
        "歌单列表",
        "我的歌单",
        "歌单",
        "myplaylists",
        "myplaylist",
        "mysonglist",
        "playlist"
    )
    var changed = true
    while (changed) {
        changed = false
        val lower = body.lowercase(Locale.ROOT)
        for (word in leadingWords) {
            if (lower.startsWith(word)) {
                body = body.substring(word.length).trim().trimStart('-', ':', '：', '的').trim()
                changed = true
                break
            }
        }
    }
    if (body.isBlank()) return null
    val normalized = normalizeBydVoiceText(body)
    if (normalized in setOf("我的", "歌单", "全部", "所有", "列表", "playlist")) return null
    return body
}

private fun normalizeBydVoiceText(text: String): String =
    text.lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}_\\-]+"), "")

private val BYD_VOICE_ARTIST_PREFIX = Regex(
    "^(?:请|帮我|麻烦|我想|我要|想听|要听|听一下|听听|听|来点|来一首|来首|放一下|播放|放)\\s*"
)
private val BYD_VOICE_ARTIST_SUFFIXES = listOf(
    "的全部歌曲",
    "的所有歌曲",
    "的歌曲列表",
    "的热门歌曲",
    "的热门歌单",
    "唱的歌曲",
    "唱的歌",
    "的歌单",
    "的歌曲",
    "的作品",
    "的歌",
    "歌曲"
)
private val BYD_VOICE_ARTIST_POLITE_SUFFIX = Regex("[吧呀啊呗]+$")
private val BYD_VOICE_ARTIST_GENERIC_NAMES = setOf(
    "我", "你", "他", "她", "它", "我们", "你们", "他们", "大家", "自己",
    "好听", "好听的", "热门", "最新", "流行", "经典", "伤感", "快乐", "开心",
    "安静", "放松", "华语", "欧美", "日语", "韩语", "粤语", "抖音", "网络",
    "一些", "一点", "全部", "所有", "随便", "推荐", "电台", "歌单", "歌曲"
)

/**
 * 把“播放周杰伦的歌 / 周杰伦的歌曲 / 歌手周杰伦”识别为歌手意图。
 * 只认明确的歌手说法，避免把普通单曲名误判成歌手名。
 */
internal fun resolveBydVoiceArtistQuery(text: String): String? {
    var body = text.trim().trim('"', '“', '”').trim()
    if (body.isEmpty()) return null
    repeat(4) {
        val stripped = body.replace(BYD_VOICE_ARTIST_PREFIX, "").trim()
        if (stripped == body) return@repeat
        body = stripped
    }
    body = body.replace(BYD_VOICE_ARTIST_POLITE_SUFFIX, "").trim()
    if (body.isEmpty()) return null

    BYD_VOICE_ARTIST_SUFFIXES.forEach { suffix ->
        if (body.endsWith(suffix)) {
            val candidate = body.dropLast(suffix.length).trim().trimEnd('的').trim()
            if (isValidBydVoiceArtistName(candidate)) return candidate
        }
    }

    val singerPrefix = Regex("^(?:男歌手|女歌手|歌手|艺人|组合|乐队)\\s*(.+)$").find(body)
    if (singerPrefix != null) {
        val candidate = singerPrefix.groupValues[1].trim().trimEnd('的').trim()
        if (isValidBydVoiceArtistName(candidate)) return candidate
    }
    return null
}

private fun isValidBydVoiceArtistName(name: String): Boolean {
    val trimmed = name.trim()
    if (trimmed.length < 2 || trimmed.length > 32) return false
    if (trimmed in BYD_VOICE_ARTIST_GENERIC_NAMES) return false
    if (trimmed.lowercase(Locale.ROOT) in BYD_VOICE_ARTIST_GENERIC_NAMES) return false
    return true
}

/**
 * 语音点歌队列：目标单曲排第一，随后是该歌手的热门歌曲，最后补搜索里的其他网易云结果。
 * 任何一步缺失都不影响前面的歌曲，队列至少保留目标单曲。
 */
internal fun buildBydVoiceSongQueue(
    selected: SongItem,
    artistSongs: List<SongItem> = emptyList(),
    otherCandidates: List<SongItem> = emptyList(),
    limit: Int = 100
): List<SongItem> {
    val queue = ArrayList<SongItem>()
    val seen = HashSet<String>()
    fun add(song: SongItem) {
        if (queue.size >= limit) return
        val key = song.audioId?.takeIf { it.isNotBlank() } ?: "${song.channelId}:${song.id}:${song.name}"
        if (seen.add(key)) queue.add(song)
    }
    add(selected)
    artistSongs.forEach(::add)
    otherCandidates.forEach(::add)
    return queue
}

internal object BydVoiceController {

    suspend fun handle(
        context: Context,
        kind: BydVoiceKind,
        method: String,
        param: String
    ): String {
        BydVoiceLog.i(TAG, "request kind=$kind method=$method param=${param.take(500)}")
        ensureAppReady(context)
        val result = when (kind) {
            BydVoiceKind.CONTROL -> handleControl(context, method, param)
            BydVoiceKind.OPERATION -> handleOperation(context, method, param)
            BydVoiceKind.QUERY -> handleQuery(context, method, param)
        }
        logResult(method, result)
        return result
    }

    private fun logResult(method: String, resultJson: String) {
        val json = runCatching { JSONObject(resultJson) }.getOrNull()
        val code = json?.optInt("code", -1) ?: -1
        val msg = json?.optString("msg").orEmpty()
        if (code == BydVoiceProtocol.CODE_SUCCESS) {
            BydVoiceLog.i(TAG, "result method=$method code=$code msg=${msg.take(120)}")
        } else {
            BydVoiceLog.w(TAG, "result method=$method code=$code msg=${msg.take(200)}")
        }
    }

    private fun ensureAppReady(context: Context) {
        if (AppContainer.isInitialized()) return
        val app = context.applicationContext as? NeriPlayerApplication ?: return
        runCatching { app.initializeNormalComponents() }
            .onFailure { BydVoiceLog.w(TAG, "initialize app components failed", it) }
    }

    private suspend fun ensurePlayerReady(context: Context) {
        if (PlayerManager.isPlayerInitialized()) return
        val app = context.applicationContext as? Application ?: return
        runCatching { PlayerPreloadedInitializer(app).initialize() }
            .onFailure { BydVoiceLog.w(TAG, "player initialization failed", it) }
        var waitedMs = 0
        while (!PlayerManager.isPlayerInitialized() && waitedMs < 5_000) {
            delay(50)
            waitedMs += 50
        }
        if (!PlayerManager.isPlayerInitialized()) {
            BydVoiceLog.w(TAG, "player still not initialized after wait=${waitedMs}ms")
        }
    }

    private suspend fun handleControl(context: Context, method: String, param: String): String =
        when (method) {
            "play" -> handlePlay(context, method)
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
            "playRandom" -> handlePlayRandom(context, method, param)
            "playRecommend" -> handleRecommend(context, method, param)
            "playGuessYouLike" -> handleGuessYouLike(context, method, param)
            "searchMusic" -> handleSearchOperation(context, method, param)
            "playMySongList" -> handleMySongList(context, method, param)
            "playSongSheet" -> handleSongSheet(context, method, param)
            "playCollect", "playFavorite" -> handleFavorites(context, method)
            "playLately",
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
            BydVoiceLog.w(TAG, "control failed: method=$method", error)
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, error.message)
        }
    }

    private suspend fun handlePlay(context: Context, method: String): String {
        val queueEmpty = withContext(Dispatchers.Main.immediate) {
            ensurePlayerReady(context)
            !PlayerManager.hasItems()
        }
        if (queueEmpty) {
            return handleDailyRecommend(context, method)
        }
        return withPlayer(context, method) { PlayerManager.play() }
    }

    private suspend fun handlePlayRandom(context: Context, method: String, param: String): String {
        resolveBydVoicePlayTarget(param)?.let { target ->
            return playRecommendationTarget(context, method, target)
        }
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        val queue = PlayerManager.currentQueueFlow.value
        if (queue.isEmpty()) {
            return handleDailyRecommend(context, method)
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

    private suspend fun handleRecommend(context: Context, method: String, param: String): String {
        val target = resolveBydVoicePlayTarget(param) ?: BydVoicePlayTarget.DAILY_RECOMMEND
        return playRecommendationTarget(context, method, target)
    }

    private suspend fun handleGuessYouLike(context: Context, method: String, param: String): String {
        val target = resolveBydVoicePlayTarget(param) ?: BydVoicePlayTarget.PRIVATE_ROAMING
        return playRecommendationTarget(context, method, target)
    }

    private suspend fun handleMySongList(context: Context, method: String, param: String): String {
        val playListName = extractPlayListName(param)
        val targetText = playListName.ifBlank { param }
        resolveBydVoicePlayTarget(targetText)?.let { target ->
            return playRecommendationTarget(context, method, target)
        }
        if (resolveBydVoiceFavoriteIntent(targetText)) {
            return handleFavorites(context, method)
        }
        resolveBydVoiceArtistQuery(targetText)?.let { artistName ->
            return playArtistByName(context, method, artistName)
        }
        val playlistName = extractBydVoicePlaylistName(targetText)
        if (playlistName == null) {
            return handleMyPlaylists(context, method)
        }
        return handleNamedPlaylist(context, method, playlistName)
    }

    private suspend fun handleSongSheet(context: Context, method: String, param: String): String {
        if (extractPlayListName(param).isNotBlank()) {
            return handleMySongList(context, method, param)
        }
        val playListType = normalizeBydVoiceText(extractPlayListType(param))
        return when {
            playListType.contains("收藏") || playListType.contains("喜欢") ->
                handleFavorites(context, method)
            else -> handleMyPlaylists(context, method)
        }
    }

    private fun extractPlayListType(param: String): String {
        val trimmed = param.trim()
        if (trimmed.isEmpty()) return ""
        val json = runCatching { JSONObject(trimmed) }.getOrNull() ?: return trimmed.trim('"')
        return firstNonBlank(
            json.optString("playListType"),
            json.optString("playlistType"),
            json.optString("listType"),
            json.optString("type")
        )
    }

    private fun extractPlayListName(param: String): String {
        val trimmed = param.trim()
        if (trimmed.isEmpty()) return ""
        val json = runCatching { JSONObject(trimmed) }.getOrNull() ?: return trimmed.trim('"')
        return firstNonBlank(
            json.optString("playList"),
            json.optString("playlist"),
            json.optString("mySongList"),
            json.optString("name"),
            json.optString("keyword"),
            json.optString("query")
        )
    }

    private suspend fun playRecommendationTarget(
        context: Context,
        method: String,
        target: BydVoicePlayTarget
    ): String = when (target) {
        BydVoicePlayTarget.DAILY_RECOMMEND -> handleDailyRecommend(context, method)
        BydVoicePlayTarget.PRIVATE_ROAMING -> handlePrivateRoaming(context, method)
        BydVoicePlayTarget.PERSONAL_RADAR -> handlePersonalRadar(context, method)
    }

    private suspend fun handleDailyRecommend(context: Context, method: String): String {
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        val client = AppContainer.neteaseClient
        if (!client.hasLogin()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_LOGGED_IN)
        }
        val songs = try {
            NeteaseDailyRecommendLoader(client).loadToday().songs
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiCodeException) {
            if (error.code == NETEASE_CODE_REQUIRES_LOGIN) {
                return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_LOGGED_IN)
            }
            BydVoiceLog.w(TAG, "daily recommend load failed: code=${error.code}", error)
            return BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_EXECUTION_FAILED,
                error.message
            )
        } catch (error: Throwable) {
            BydVoiceLog.w(TAG, "daily recommend load failed", error)
            return BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_NETWORK_UNAVAILABLE,
                error.message
            )
        }
        if (songs.isEmpty()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA)
        }
        BydVoiceLog.i(TAG, "daily recommend play songs=${songs.size}")
        return try {
            withContext(Dispatchers.Main.immediate) {
                ensurePlayerReady(context)
                PlayerManager.playPlaylist(songs, 0, PlaybackCommandSource.LOCAL)
            }
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            BydVoiceLog.w(TAG, "daily recommend play failed", error)
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, error.message)
        }
    }

    private suspend fun handlePrivateRoaming(context: Context, method: String): String {
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        if (!AppContainer.neteaseClient.hasLogin()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_LOGGED_IN)
        }
        val station = NeteaseRoaming.station
        return try {
            station.start(NeteaseRoamingModes.DEFAULT)
            val settled = withTimeoutOrNull(ROAMING_START_WAIT_TIMEOUT_MS) {
                station.state.first { !it.starting }
            }
            val state = settled ?: station.state.value
            if (state.mode != null || state.starting) {
                BydVoiceLog.i(TAG, "private roaming started mode=${state.mode?.id}")
                BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS)
            } else {
                BydVoiceProtocol.resultJson(
                    method,
                    BydVoiceProtocol.CODE_NO_DATA,
                    "roaming start failed"
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            BydVoiceLog.w(TAG, "private roaming failed", error)
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, error.message)
        }
    }

    private suspend fun handlePersonalRadar(context: Context, method: String): String {
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        val songs = try {
            withContext(Dispatchers.IO) {
                val raw = AppContainer.neteaseClient.getPlaylistDetailCancellable(
                    playlistId = NETEASE_PRIVATE_RADAR_PLAYLIST_ID,
                    n = BYD_VOICE_SONGS_PER_PLAYLIST,
                    s = 0
                )
                parseNeteaseHomeSongs(raw, BYD_VOICE_SONGS_PER_PLAYLIST)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiCodeException) {
            if (error.code == NETEASE_CODE_REQUIRES_LOGIN) {
                return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NOT_LOGGED_IN)
            }
            BydVoiceLog.w(TAG, "personal radar load failed: code=${error.code}", error)
            return BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_EXECUTION_FAILED,
                error.message
            )
        } catch (error: Throwable) {
            BydVoiceLog.w(TAG, "personal radar load failed", error)
            return BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_NETWORK_UNAVAILABLE,
                error.message
            )
        }
        if (songs.isEmpty()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA)
        }
        return playSongsWithResult(context, method, songs, "personalRadar")
    }

    private suspend fun handleFavorites(context: Context, method: String): String {
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        val loggedIn = AppContainer.neteaseClient.hasLogin()
        if (loggedIn) {
            val neteaseSongs = loadNeteaseLikedSongs()
            if (neteaseSongs.isNotEmpty()) {
                return playSongsWithResult(context, method, neteaseSongs, "neteaseLiked")
            }
        }
        val localSongs = loadLocalFavoriteSongs(context)
        if (localSongs.isNotEmpty()) {
            return playSongsWithResult(context, method, localSongs, "localFavorites")
        }
        return BydVoiceProtocol.resultJson(
            method,
            if (!loggedIn) BydVoiceProtocol.CODE_NOT_LOGGED_IN else BydVoiceProtocol.CODE_NO_DATA
        )
    }

    private suspend fun loadNeteaseLikedSongs(): List<SongItem> {
        val client = AppContainer.neteaseClient
        if (!client.hasLogin()) return emptyList()
        return runCatchingVoice("netease liked songs") {
            withContext(Dispatchers.IO) {
                val rawId = client.getLikedPlaylistId(0L)
                val playlistId = parseBydVoiceLikedPlaylistId(rawId)
                    ?: return@withContext emptyList<SongItem>()
                val detail = client.getPlaylistDetailCancellable(
                    playlistId = playlistId,
                    n = BYD_VOICE_QUEUE_LIMIT,
                    s = 0
                )
                parseNeteaseHomeSongs(detail, BYD_VOICE_QUEUE_LIMIT)
            }
        }.orEmpty()
    }

    private suspend fun handleMyPlaylists(context: Context, method: String): String {
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        val loggedIn = AppContainer.neteaseClient.hasLogin()
        if (loggedIn) {
            val neteaseSongs = loadNeteaseMyPlaylistSongs()
            if (neteaseSongs.isNotEmpty()) {
                return playSongsWithResult(context, method, neteaseSongs, "neteaseMyPlaylists")
            }
        }
        val localSongs = loadLocalMyPlaylistSongs(context)
        if (localSongs.isNotEmpty()) {
            return playSongsWithResult(context, method, localSongs, "localMyPlaylists")
        }
        return BydVoiceProtocol.resultJson(
            method,
            if (!loggedIn) BydVoiceProtocol.CODE_NOT_LOGGED_IN else BydVoiceProtocol.CODE_NO_DATA
        )
    }

    private suspend fun loadNeteaseMyPlaylistSongs(): List<SongItem> {
        val client = AppContainer.neteaseClient
        if (!client.hasLogin()) return emptyList()
        return runCatchingVoice("netease my playlists") {
            withContext(Dispatchers.IO) {
                val uid = client.getCurrentUserId()
                val raw = client.getUserPlaylists(uid, 0, 1000)
                val playlists = parseBydVoiceOwnedPlaylists(raw, uid)
                val queue = ArrayList<SongItem>()
                val seen = HashSet<String>()
                for (playlist in playlists.take(BYD_VOICE_MAX_PLAYLISTS)) {
                    if (queue.size >= BYD_VOICE_QUEUE_LIMIT) break
                    val detail = runCatchingVoice("netease playlist detail ${playlist.id}") {
                        client.getPlaylistDetailCancellable(
                            playlistId = playlist.id,
                            n = BYD_VOICE_SONGS_PER_PLAYLIST,
                            s = 0
                        )
                    } ?: continue
                    val songs = runCatchingVoice("parse netease playlist ${playlist.id}") {
                        parseNeteaseHomeSongs(detail, BYD_VOICE_SONGS_PER_PLAYLIST)
                    }.orEmpty()
                    appendBydVoiceSongs(
                        target = queue,
                        seen = seen,
                        songs = songs,
                        limit = BYD_VOICE_QUEUE_LIMIT
                    )
                }
                queue
            }
        }.orEmpty()
    }

    private suspend fun handleNamedPlaylist(
        context: Context,
        method: String,
        playlistName: String
    ): String {
        withContext(Dispatchers.Main.immediate) { ensurePlayerReady(context) }
        val loggedIn = AppContainer.neteaseClient.hasLogin()
        if (loggedIn) {
            val neteaseSongs = loadNeteasePlaylistByName(playlistName)
            if (neteaseSongs.isNotEmpty()) {
                return playSongsWithResult(context, method, neteaseSongs, "neteasePlaylist=$playlistName")
            }
        }
        val localSongs = loadLocalPlaylistByName(context, playlistName)
        if (localSongs.isNotEmpty()) {
            return playSongsWithResult(context, method, localSongs, "localPlaylist=$playlistName")
        }
        return BydVoiceProtocol.resultJson(
            method,
            if (!loggedIn) BydVoiceProtocol.CODE_NOT_LOGGED_IN else BydVoiceProtocol.CODE_NO_DATA
        )
    }

    private suspend fun loadNeteasePlaylistByName(playlistName: String): List<SongItem> {
        val client = AppContainer.neteaseClient
        if (!client.hasLogin()) return emptyList()
        return runCatchingVoice("netease playlist by name: $playlistName") {
            withContext(Dispatchers.IO) {
                val uid = client.getCurrentUserId()
                val raw = client.getUserPlaylists(uid, 0, 1000)
                val playlists = parseBydVoiceOwnedPlaylists(raw, uid)
                val target = matchBydVoicePlaylist(playlists, playlistName)
                    ?: return@withContext emptyList<SongItem>()
                val detail = client.getPlaylistDetailCancellable(
                    playlistId = target.id,
                    n = BYD_VOICE_QUEUE_LIMIT,
                    s = 0
                )
                parseNeteaseHomeSongs(detail, BYD_VOICE_QUEUE_LIMIT)
            }
        }.orEmpty()
    }

    private suspend fun loadLocalFavoriteSongs(context: Context): List<SongItem> {
        awaitLocalPlaylistsReady()
        val appContext = context.applicationContext
        return FavoritesPlaylist.firstOrNull(PlayerManager.playlistsFlow.value, appContext)
            ?.songs
            .orEmpty()
            .take(BYD_VOICE_QUEUE_LIMIT)
    }

    private suspend fun loadLocalMyPlaylistSongs(context: Context): List<SongItem> {
        awaitLocalPlaylistsReady()
        val playlists = localUserPlaylists(context).take(BYD_VOICE_MAX_PLAYLISTS)
        val queue = ArrayList<SongItem>()
        val seen = HashSet<String>()
        for (playlist in playlists) {
            if (queue.size >= BYD_VOICE_QUEUE_LIMIT) break
            appendBydVoiceSongs(
                target = queue,
                seen = seen,
                songs = playlist.songs.take(BYD_VOICE_SONGS_PER_PLAYLIST),
                limit = BYD_VOICE_QUEUE_LIMIT
            )
        }
        return queue
    }

    private suspend fun loadLocalPlaylistByName(
        context: Context,
        playlistName: String
    ): List<SongItem> {
        awaitLocalPlaylistsReady()
        val playlists = localUserPlaylists(context)
        val refs = playlists.map { BydVoicePlaylistRef(id = it.id, name = it.name) }
        val targetId = matchBydVoicePlaylist(refs, playlistName)?.id ?: return emptyList()
        return playlists.firstOrNull { it.id == targetId }
            ?.songs
            .orEmpty()
            .take(BYD_VOICE_QUEUE_LIMIT)
    }

    private fun localUserPlaylists(context: Context): List<LocalPlaylist> {
        val appContext = context.applicationContext
        return PlayerManager.playlistsFlow.value.filter { playlist ->
            playlist.id > 0 &&
                !FavoritesPlaylist.isSystemPlaylist(playlist, appContext) &&
                !LocalFilesPlaylist.isSystemPlaylist(playlist, appContext)
        }
    }

    private suspend fun awaitLocalPlaylistsReady() {
        withTimeoutOrNull(LOCAL_PLAYLISTS_READY_TIMEOUT_MS) {
            PlayerManager.localPlaylistsReadyFlow.first { it }
        }
    }

    private suspend fun handleSearchOperation(context: Context, method: String, param: String): String {
        resolveBydVoicePlayTarget(param)?.let { target ->
            return playRecommendationTarget(context, method, target)
        }
        val request = parseSearchParam(param)
            ?: return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, "missing search param")
        resolveBydVoicePlayTarget(
            listOf(request.song, request.artist, request.keyword)
                .filter { it.isNotBlank() }
                .joinToString(" ")
        )?.let { target ->
            return playRecommendationTarget(context, method, target)
        }
        resolveArtistRequestName(request)?.let { artistName ->
            BydVoiceLog.i(TAG, "resolved artist request: name=$artistName")
            return playArtistByName(context, method, artistName)
        }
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
        if (shouldProbeNeteaseArtistByKeyword(request, chosen)) {
            resolveNeteaseArtist(request.keyword.trim(), exactOnly = true)?.let { artist ->
                val songs = loadNeteaseArtistSongs(artist.id)
                if (songs.isNotEmpty()) {
                    BydVoiceLog.i(TAG, "keyword matched artist: name=${artist.name}, songs=${songs.size}")
                    return playSongsWithResult(context, method, songs, "artist=${artist.name}/${artist.id}")
                }
            }
        }
        val selectedSong = chosen.toNeteaseSongItem()
        val artistSongs = loadArtistSongsForSelected(chosen)
        val otherSongs = playableCandidates
            .filter { it.source == MusicPlatform.CLOUD_MUSIC && it.id != chosen.id }
            .map { it.toNeteaseSongItem() }
        val queue = buildBydVoiceSongQueue(selectedSong, artistSongs, otherSongs)
        BydVoiceLog.i(
            TAG,
            "search play queue: query=${request.keyword}, selected=${chosen.songName}/${chosen.singer}, " +
                "artistSongs=${artistSongs.size}, total=${queue.size}"
        )
        return playSongsWithResult(context, method, queue, "search=${request.keyword}")
    }

    private fun resolveArtistRequestName(request: SearchRequest): String? {
        val artist = request.artist.trim()
        if (artist.isNotBlank() && request.song.isBlank() &&
            (request.keyword.isBlank() || normalize(request.keyword) == normalize(artist))
        ) {
            return artist
        }
        resolveBydVoiceArtistQuery(request.keyword)?.let { return it }
        return resolveBydVoiceArtistQuery(request.song)
    }

    private fun shouldProbeNeteaseArtistByKeyword(request: SearchRequest, chosen: SongSearchInfo): Boolean {
        val query = normalize(request.keyword)
        if (query.length !in 2..16) return false
        val title = normalize(chosen.songName)
        if (title.isNotBlank() && (title.contains(query) || query.contains(title))) return false
        val singer = normalize(chosen.singer)
        if (singer.isNotBlank() && (singer.contains(query) || query.contains(singer))) return false
        return true
    }

    private suspend fun playArtistByName(context: Context, method: String, artistName: String): String {
        val artist = resolveNeteaseArtist(artistName, exactOnly = false)
        if (artist != null) {
            val songs = loadNeteaseArtistSongs(artist.id)
            if (songs.isNotEmpty()) {
                BydVoiceLog.i(TAG, "artist play: request=$artistName, resolved=${artist.name}/${artist.id}, songs=${songs.size}")
                return playSongsWithResult(context, method, songs, "artist=${artist.name}/${artist.id}")
            }
        }
        val fallback = searchCloud(artistName)
            .filter { it.source == MusicPlatform.CLOUD_MUSIC }
        if (fallback.isEmpty()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA, "no artist result")
        }
        val selected = chooseBestCandidate(fallback, "", artistName)
        val ordered = listOf(selected) + fallback.filter { it.id != selected.id }
        val queue = buildBydVoiceSongQueue(
            selected = ordered.first().toNeteaseSongItem(),
            otherCandidates = ordered.drop(1).map { it.toNeteaseSongItem() }
        )
        BydVoiceLog.i(TAG, "artist fallback search: request=$artistName, total=${queue.size}")
        return playSongsWithResult(context, method, queue, "artistFallback=$artistName")
    }

    private suspend fun resolveNeteaseArtist(
        artistName: String,
        exactOnly: Boolean
    ): NeteaseArtistSummary? {
        if (artistName.isBlank()) return null
        val raw = runCatchingVoice("artist search: $artistName") {
            withContext(Dispatchers.IO) {
                AppContainer.neteaseClient.searchSongs(
                    keyword = artistName,
                    limit = 10,
                    offset = 0,
                    type = 100,
                    usePersistedCookies = true
                )
            }
        } ?: return null
        val parsed = runCatchingVoice("parse artist search: $artistName") {
            parseNeteaseSearchResults(raw, NeteaseExploreSearchType.ARTIST).items
                .mapNotNull { (it as? ExploreSearchResult.Artist)?.result?.artist }
        }.orEmpty()
        if (parsed.isEmpty()) return null
        val key = normalize(artistName)
        val exact = parsed.firstOrNull { normalize(it.name) == key }
        if (exact != null || exactOnly) return exact
        return parsed.firstOrNull { candidate ->
            val candidateKey = normalize(candidate.name)
            candidateKey.isNotBlank() && (candidateKey.contains(key) || key.contains(candidateKey))
        } ?: parsed.firstOrNull()
    }

    private suspend fun loadNeteaseArtistSongs(artistId: Long, limit: Int = 50): List<SongItem> {
        if (artistId <= 0L) return emptyList()
        val raw = runCatchingVoice("artist songs: $artistId") {
            withContext(Dispatchers.IO) {
                AppContainer.neteaseClient.getArtistSongs(
                    artistId = artistId,
                    order = "hot",
                    offset = 0,
                    limit = limit
                )
            }
        } ?: return emptyList()
        return runCatchingVoice("parse artist songs: $artistId") {
            parseNeteaseHomeSongs(raw, limit)
        }.orEmpty()
    }

    private suspend fun loadArtistSongsForSelected(selected: SongSearchInfo): List<SongItem> {
        val songId = selected.id.toLongOrNull()
        if (songId != null && songId > 0L) {
            val detailRaw = runCatchingVoice("song detail: $songId") {
                withContext(Dispatchers.IO) {
                    AppContainer.neteaseClient.getSongDetail(listOf(songId))
                }
            }
            val detailArtistId = detailRaw?.let { raw ->
                runCatchingVoice("parse song detail: $songId") {
                    parseNeteaseHomeSongs(raw).firstOrNull()
                }
            }?.neteaseArtists?.firstOrNull()?.id ?: 0L
            if (detailArtistId > 0L) {
                val songs = loadNeteaseArtistSongs(detailArtistId)
                if (songs.isNotEmpty()) return songs
            }
        }
        val primarySinger = selected.singer
            .split("/", "&", "、", ",", "，")
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            ?: return emptyList()
        val artist = resolveNeteaseArtist(primarySinger, exactOnly = false) ?: return emptyList()
        return loadNeteaseArtistSongs(artist.id)
    }

    private suspend fun playSongsWithResult(
        context: Context,
        method: String,
        songs: List<SongItem>,
        label: String
    ): String {
        if (songs.isEmpty()) {
            return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_NO_DATA)
        }
        return try {
            withContext(Dispatchers.Main.immediate) {
                ensurePlayerReady(context)
                PlayerManager.playPlaylist(songs, 0, PlaybackCommandSource.LOCAL)
            }
            BydVoiceLog.i(TAG, "play queue success: songs=${songs.size}, $label")
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_SUCCESS)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            BydVoiceLog.w(TAG, "play queue failed: $label", error)
            BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, error.message)
        }
    }

    private inline fun <T> runCatchingVoice(label: String, block: () -> T): T? =
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            BydVoiceLog.w(TAG, "$label failed", error)
            null
        }

    private suspend fun handleSearchQuery(context: Context, method: String, param: String): String {
        resolveBydVoicePlayTarget(param)?.let { target ->
            return BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_SUCCESS,
                syntheticSpecialSearchResult(target)
            )
        }
        val request = parseSearchParam(param)
            ?: return BydVoiceProtocol.resultJson(method, BydVoiceProtocol.CODE_EXECUTION_FAILED, "missing search param")
        resolveBydVoicePlayTarget(
            listOf(request.song, request.artist, request.keyword)
                .filter { it.isNotBlank() }
                .joinToString(" ")
        )?.let { target ->
            return BydVoiceProtocol.resultJson(
                method,
                BydVoiceProtocol.CODE_SUCCESS,
                syntheticSpecialSearchResult(target)
            )
        }
        resolveArtistRequestName(request)?.let { artistName ->
            val artist = resolveNeteaseArtist(artistName, exactOnly = false)
            val songs = artist?.let { loadNeteaseArtistSongs(it.id) }.orEmpty()
            if (songs.isNotEmpty()) {
                return BydVoiceProtocol.resultJson(
                    method,
                    BydVoiceProtocol.CODE_SUCCESS,
                    songItemsToSearchJson(songs)
                )
            }
        }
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

    private fun songItemsToSearchJson(songs: List<SongItem>): JSONArray {
        val array = JSONArray()
        songs.forEach { song ->
            array.put(
                JSONObject()
                    .put("id", song.audioId ?: song.id.toString())
                    .put("name", song.name)
                    .put("artist", song.artist)
                    .put("album", song.album)
                    .put("source", MusicPlatform.CLOUD_MUSIC.name)
            )
        }
        return array
    }

    private fun syntheticSpecialSearchResult(target: BydVoicePlayTarget): JSONArray {
        val (id, name) = when (target) {
            BydVoicePlayTarget.DAILY_RECOMMEND -> "daily_recommend" to "每日推荐"
            BydVoicePlayTarget.PRIVATE_ROAMING -> "private_roaming" to "私人漫游"
            BydVoicePlayTarget.PERSONAL_RADAR -> "personal_radar" to "私人雷达"
        }
        return JSONArray().put(
            JSONObject()
                .put("id", id)
                .put("name", name)
                .put("artist", "网易云音乐")
                .put("album", "")
                .put("source", MusicPlatform.CLOUD_MUSIC.name)
        )
    }

    private suspend fun searchAny(keyword: String): List<SongSearchInfo> {
        val cloud = searchCloud(keyword)
        if (cloud.isNotEmpty()) return cloud
        return runCatching { AppContainer.searchManager.search(keyword, MusicPlatform.QQ_MUSIC) }
            .onFailure { BydVoiceLog.w(TAG, "QQ search failed: $keyword", it) }
            .getOrDefault(emptyList())
    }

    private suspend fun searchCloud(keyword: String): List<SongSearchInfo> {
        if (keyword.isBlank()) return emptyList()
        return runCatching { AppContainer.searchManager.search(keyword, MusicPlatform.CLOUD_MUSIC) }
            .onFailure { BydVoiceLog.w(TAG, "cloud search failed: $keyword", it) }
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

private data class BydVoicePlaylistRef(val id: Long, val name: String)

private fun parseBydVoiceOwnedPlaylists(raw: String, uid: Long): List<BydVoicePlaylistRef> {
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
    if (root.optInt("code", -1) != 200) return emptyList()
    val array = root.optJSONArray("playlist") ?: return emptyList()
    val result = ArrayList<BydVoicePlaylistRef>()
    val seen = HashSet<Long>()
    for (index in 0 until array.length()) {
        val playlist = array.optJSONObject(index) ?: continue
        val id = playlist.optLong("id", 0L)
        val name = playlist.optString("name", "").trim()
        if (id <= 0L || name.isBlank()) continue
        val creatorId = playlist.optJSONObject("creator")?.optLong("userId", 0L) ?: 0L
        if (creatorId != uid) continue
        if (playlist.optBoolean("subscribed", false)) continue
        if (playlist.optInt("specialType", 0) == 5) continue
        if (seen.add(id)) result += BydVoicePlaylistRef(id = id, name = name)
    }
    return result
}

private fun parseBydVoiceLikedPlaylistId(raw: String): Long? {
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    if (root.optInt("code", -1) != 200) return null
    return root.optLong("playlistId", 0L).takeIf { it > 0L }
}

private fun matchBydVoicePlaylist(
    playlists: List<BydVoicePlaylistRef>,
    query: String
): BydVoicePlaylistRef? {
    val key = normalizeBydVoiceText(query)
    if (key.isBlank()) return null
    return playlists.firstOrNull { normalizeBydVoiceText(it.name) == key }
        ?: playlists.firstOrNull { playlist ->
            val nameKey = normalizeBydVoiceText(playlist.name)
            nameKey.isNotBlank() && (nameKey.contains(key) || key.contains(nameKey))
        }
}

private fun appendBydVoiceSongs(
    target: MutableList<SongItem>,
    seen: MutableSet<String>,
    songs: List<SongItem>,
    limit: Int
) {
    for (song in songs) {
        if (target.size >= limit) return
        val key = song.audioId?.takeIf { it.isNotBlank() }
            ?: "${song.channelId}:${song.id}:${song.name}"
        if (seen.add(key)) target.add(song)
    }
}
