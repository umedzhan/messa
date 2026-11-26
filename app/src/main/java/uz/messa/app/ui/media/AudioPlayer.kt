@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package uz.messa.app.ui.media

import uz.messa.app.i18n.t
import uz.messa.app.R
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

fun mediaSources(context: Context) = DefaultMediaSourceFactory(context).setDataSourceFactory(DefaultDataSource.Factory(context, TdDataSource.Factory()))

data class Track(val voice: Boolean, val key: String, val fileId: Int, val title: String, val artist: String, val coverId: Int, val duration: Int, val mime: String, val file: TdApi.File, val mini: TdApi.Minithumbnail?, val cover: TdApi.File?) {
    companion object {
        fun of(a: TdApi.Audio, key: String): Track {
            val cover = (listOfNotNull(a.albumCoverThumbnail) + a.externalAlbumCovers.orEmpty()).maxByOrNull { it.width * it.height }?.file
            return Track(false, "$key${a.audio.id}", a.audio.id, a.title.ifEmpty { a.fileName.substringBeforeLast('.').ifEmpty { t(R.string.audio) } }, a.performer, cover?.id ?: 0, a.duration, a.mimeType, a.audio, a.albumCoverMinithumbnail, cover)
        }
        fun of(v: TdApi.VoiceNote, key: String, title: String) = Track(true, key, v.voice.id, title, t(R.string.voice_message_2), 0, v.duration, v.mimeType, v.voice, null, null)
    }
}

data class AudioState(
    val key: String = "", val playing: Boolean = false, val position: Float = 0f, val positionSec: Int = 0, val speed: Float = 1f, val title: String = "", val artist: String = "", val buffering: Boolean = false,
    val track: Track? = null, val index: Int = 0, val count: Int = 0, val durationSec: Int = 0, val shuffle: Boolean = false, val repeat: Int = Player.REPEAT_MODE_OFF,
)

/** Ovozli xabar va musiqa uchun yagona pleyer; tizim boshqaruvi [PlaybackService] orqali. */
class AudioPlayer(private val context: Context) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(AudioState())
    val state = _state.asStateFlow()

    val player: ExoPlayer by lazy {
        ExoPlayer.Builder(context, mediaSources(context)).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build().also { p ->
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            p.setHandleAudioBecomingNoisy(true)
            p.setWakeMode(C.WAKE_MODE_NETWORK)
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { _state.value = _state.value.copy(playing = isPlaying); if (isPlaying) tick() }
                override fun onMediaItemTransition(i: MediaItem?, reason: Int) {
                    if (i == null) return
                    val t = tracks.find { it.key == i.mediaId }
                    if (t != null && !t.voice) artworkFor(t, p.currentMediaItemIndex)
                    _state.value = _state.value.copy(key = i.mediaId, playing = p.isPlaying, position = 0f, positionSec = 0, title = t?.title.orEmpty(), artist = t?.artist.orEmpty(), track = t, index = p.currentMediaItemIndex, count = p.mediaItemCount, durationSec = t?.duration ?: 0)
                }
                override fun onShuffleModeEnabledChanged(on: Boolean) { _state.value = _state.value.copy(shuffle = on) }
                override fun onRepeatModeChanged(m: Int) { _state.value = _state.value.copy(repeat = m) }
                override fun onPlaybackStateChanged(s: Int) { _state.value = _state.value.copy(buffering = s == Player.STATE_BUFFERING); if (s == Player.STATE_ENDED) stop() }
                override fun onPlayerError(e: PlaybackException) { if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare() } else stop() }
                override fun onPlaybackParametersChanged(x: PlaybackParameters) { _state.value = _state.value.copy(speed = x.speed) }
            })
        }
    }

    private var tracks: List<Track> = emptyList()
    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue = _queue.asStateFlow()

    private var artJob: kotlinx.coroutines.Job? = null

    /** Fayl yuklanib borgan sari ichidagi muqova olinadi va sessiya metadata'siga qo'yiladi. */
    private fun artworkFor(t: Track, index: Int) {
        artJob?.cancel()
        artJob = scope.launch {
            val store = uz.messa.app.MessaApp.instance.store
            store.file(t.file).collect { f ->
                if (!Artwork.usable(f)) return@collect
                val art = Artwork.load(f) ?: return@collect
                val item = player.currentMediaItem?.takeIf { it.mediaId == t.key && player.currentMediaItemIndex == index } ?: return@collect
                player.replaceMediaItem(index, item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkData(art.second, MediaMetadata.PICTURE_TYPE_FRONT_COVER).setArtworkUri(null).build()).build())
                artJob?.cancel()
            }
        }
    }

    private var ticking = false
    private fun tick() {
        if (ticking) return
        ticking = true
        scope.launch {
            while (player.isPlaying) {
                val d = player.duration.coerceAtLeast(1)
                _state.value = _state.value.copy(position = (player.currentPosition.toFloat() / d).coerceIn(0f, 1f), positionSec = (player.currentPosition / 1000).toInt(), durationSec = if (player.duration > 0) (player.duration / 1000).toInt() else _state.value.durationSec)
                delay(60)
            }
            ticking = false
        }
    }

    private fun item(t: Track) = MediaItem.Builder().setMediaId(t.key).setUri(tdUri(t.fileId)).setMediaMetadata(
        MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist.ifEmpty { "Messa" }).setIsPlayable(true).setIsBrowsable(false).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).setDurationMs(t.duration * 1000L)
            .apply { if (t.coverId != 0) setArtworkUri(tdUri(t.coverId)) }.build(),
    ).build()

    fun toggle(t: Track, queue: List<Track> = listOf(t)) {
        if (_state.value.key == t.key && player.mediaItemCount > 0) { playPause(); return }
        val q = if (queue.any { it.key == t.key }) queue else listOf(t)
        tracks = q
        _queue.value = q
        _state.value = AudioState(t.key, speed = _state.value.speed, title = t.title, artist = t.artist, track = t, durationSec = t.duration, shuffle = player.shuffleModeEnabled, repeat = player.repeatMode)
        // Xizmat fon rejimida qolishi uchun ilova ko'rinib turganda ishga tushiriladi
        runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
        player.setMediaItems(q.map(::item), q.indexOfFirst { it.key == t.key }, 0)
        player.prepare(); player.play()
    }

    fun toggleShuffle() { player.shuffleModeEnabled = !player.shuffleModeEnabled }
    fun cycleRepeat() { player.repeatMode = when (player.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF } }
    fun playAt(i: Int) { if (i in 0 until player.mediaItemCount) { player.seekTo(i, 0); player.play() } }
    fun playPause() { if (player.isPlaying) player.pause() else player.play() }
    fun next() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() }
    fun previous() = player.seekToPrevious()
    val hasNext get() = player.hasNextMediaItem()
    fun seek(f: Float) { player.seekTo((player.duration.coerceAtLeast(0) * f).toLong()); _state.value = _state.value.copy(position = f) }
    fun cycleSpeed() { player.setPlaybackSpeed(when (_state.value.speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }) }
    fun pause() { if (_state.value.key.isNotEmpty()) player.pause() }
    fun stop() {
        player.stop(); player.clearMediaItems()
        tracks = emptyList(); _queue.value = emptyList()
        _state.value = AudioState(speed = _state.value.speed)
        context.stopService(Intent(context, PlaybackService::class.java))
    }
}
