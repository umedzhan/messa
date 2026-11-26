@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package uz.messa.app.ui.media

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import uz.messa.app.MainActivity
import uz.messa.app.R
import uz.messa.app.messa

/** Bildirishnoma, qulf ekrani, quloqchin tugmalari va boshqa tizim boshqaruvlari. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setChannelName(R.string.channel_playback).build().apply { setSmallIcon(R.drawable.ic_music_note) })
        val s = MediaSession.Builder(this, messa.audio.player)
            .setSessionActivity(PendingIntent.getActivity(this, 7, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader.Builder(this).setDataSourceFactory(DefaultDataSource.Factory(this, TdDataSource.Factory())).build()))
            .build()
        session = s
        addSession(s)
    }

    override fun onGetSession(info: MediaSession.ControllerInfo): MediaSession? = session
    override fun onTaskRemoved(rootIntent: Intent?) { if (!messa.audio.player.isPlaying) messa.audio.stop() }
    override fun onDestroy() { session?.run { removeSession(this); release() }; session = null; super.onDestroy() }
}
