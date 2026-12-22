package moe.ouom.neriplayer.voice.byd

import moe.ouom.neriplayer.data.model.SongItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BydVoicePlayTargetTest {

    @Test
    fun `daily recommendation phrases resolve to daily target`() {
        assertEquals(BydVoicePlayTarget.DAILY_RECOMMEND, resolveBydVoicePlayTarget("每日推荐"))
        assertEquals(BydVoicePlayTarget.DAILY_RECOMMEND, resolveBydVoicePlayTarget("播放我的每日推荐"))
        assertEquals(BydVoicePlayTarget.DAILY_RECOMMEND, resolveBydVoicePlayTarget("个人推荐"))
        assertEquals(BydVoicePlayTarget.DAILY_RECOMMEND, resolveBydVoicePlayTarget("播放我的个人推荐"))
        assertEquals(BydVoicePlayTarget.DAILY_RECOMMEND, resolveBydVoicePlayTarget("{\"playList\":\"每日推荐\"}"))
        assertEquals(BydVoicePlayTarget.DAILY_RECOMMEND, resolveBydVoicePlayTarget("daily_recommend"))
    }

    @Test
    fun `personal radar phrases resolve to radar target`() {
        assertEquals(BydVoicePlayTarget.PERSONAL_RADAR, resolveBydVoicePlayTarget("私人雷达"))
        assertEquals(BydVoicePlayTarget.PERSONAL_RADAR, resolveBydVoicePlayTarget("播放我的私人雷达"))
        assertEquals(BydVoicePlayTarget.PERSONAL_RADAR, resolveBydVoicePlayTarget("个人雷达"))
        assertEquals(BydVoicePlayTarget.PERSONAL_RADAR, resolveBydVoicePlayTarget("personal_radar"))
    }

    @Test
    fun `favorite and playlist intents are recognized`() {
        assertEquals(true, resolveBydVoiceFavoriteIntent("我喜欢的音乐"))
        assertEquals(true, resolveBydVoiceFavoriteIntent("播放我喜欢的音乐"))
        assertEquals(false, resolveBydVoiceFavoriteIntent("播放我的歌单"))
        assertEquals(null, extractBydVoicePlaylistName("我的歌单"))
        assertEquals(null, extractBydVoicePlaylistName("播放我的歌单"))
        assertEquals(null, extractBydVoicePlaylistName("播放歌单"))
        assertEquals("通勤", extractBydVoicePlaylistName("播放我的歌单 通勤"))
        assertEquals("通勤", extractBydVoicePlaylistName("歌单 通勤"))
    }

    @Test
    fun `private roaming phrases resolve to roaming target`() {
        assertEquals(BydVoicePlayTarget.PRIVATE_ROAMING, resolveBydVoicePlayTarget("私人漫游"))
        assertEquals(BydVoicePlayTarget.PRIVATE_ROAMING, resolveBydVoicePlayTarget("播放私人FM"))
        assertEquals(BydVoicePlayTarget.PRIVATE_ROAMING, resolveBydVoicePlayTarget("私人电台"))
        assertEquals(BydVoicePlayTarget.PRIVATE_ROAMING, resolveBydVoicePlayTarget("private_roaming"))
    }

    @Test
    fun `ordinary song keywords are not treated as recommendation targets`() {
        assertNull(resolveBydVoicePlayTarget("漫游"))
        assertNull(resolveBydVoicePlayTarget("周杰伦 晴天"))
        assertNull(resolveBydVoicePlayTarget(""))
    }

    @Test
    fun `artist phrases resolve to artist name`() {
        assertEquals("周杰伦", resolveBydVoiceArtistQuery("播放周杰伦的歌"))
        assertEquals("周杰伦", resolveBydVoiceArtistQuery("周杰伦的歌曲"))
        assertEquals("周杰伦", resolveBydVoiceArtistQuery("播放周杰伦的热门歌曲"))
        assertEquals("周杰伦", resolveBydVoiceArtistQuery("周杰伦唱的歌"))
        assertEquals("林俊杰", resolveBydVoiceArtistQuery("播放歌手林俊杰"))
        assertEquals("Taylor Swift", resolveBydVoiceArtistQuery("我想听Taylor Swift的歌"))
    }

    @Test
    fun `song titles and generic phrases are not treated as artist queries`() {
        assertNull(resolveBydVoiceArtistQuery("晴天"))
        assertNull(resolveBydVoiceArtistQuery("播放我的歌"))
        assertNull(resolveBydVoiceArtistQuery("播放好听的歌"))
        assertNull(resolveBydVoiceArtistQuery("周杰伦 晴天"))
        assertNull(resolveBydVoiceArtistQuery(""))
    }

    @Test
    fun `voice queue starts with selected song then artist songs and remaining candidates without duplicates`() {
        val selected = song("1", "晴天")
        val artistSong = song("2", "七里香")
        val duplicate = song("1", "晴天")
        val other = song("3", "稻香")

        val queue = buildBydVoiceSongQueue(
            selected = selected,
            artistSongs = listOf(duplicate, artistSong),
            otherCandidates = listOf(other, artistSong)
        )

        assertEquals(listOf("晴天", "七里香", "稻香"), queue.map { it.name })
    }

    private fun song(audioId: String, name: String) = SongItem(
        id = audioId.toLong(),
        name = name,
        artist = "周杰伦",
        album = "专辑",
        albumId = 0L,
        durationMs = 0L,
        coverUrl = null,
        channelId = "netease",
        audioId = audioId
    )
}
