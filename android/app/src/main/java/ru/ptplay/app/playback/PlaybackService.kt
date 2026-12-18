package ru.ptplay.app.playback

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import ru.ptplay.app.playback.PlayOrder
import ru.ptplay.app.playback.PlayRepeat
import ru.ptplay.app.eq.EqLayout
import ru.ptplay.app.eq.EqualizerHub
import ru.ptplay.app.eq.parseGains
import ru.ptplay.app.settings.SettingsStore
import ru.ptplay.app.nfs.NfsSessions
import ru.ptplay.app.smb.RemoteConfig
import ru.ptplay.app.smb.SmbSessions
import ru.ptplay.app.webdav.WebDavClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private val smbSessions = SmbSessions()
    private val webdav = WebDavClient()
    private val nfsSessions = NfsSessions()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            SettingsStore(this@PlaybackService).flow.collect { settings ->
                RemoteConfig.settings = settings
                val layout = EqLayout.fromBands(settings.eqBands)
                EqualizerHub.apply(settings.eqEnabled, layout, parseGains(settings.eqGains, layout), settings.eqPreampDb)
                player?.applyPlayMode(PlayOrder.from(settings.playOrder), PlayRepeat.from(settings.playRepeat))
            }
        }
        val renderers = PtPlayRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 120_000, 2_500, 8_000)
            .setTargetBufferBytes(8 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val exo = ExoPlayer.Builder(this, renderers)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(PtPlayDataSourceFactory(this, smbSessions, webdav, nfsSessions)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply { repeatMode = Player.REPEAT_MODE_OFF }
        player = exo
        session = MediaSession.Builder(this, exo).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val current = session?.player
        if (current == null || !current.playWhenReady || current.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        player = null
        smbSessions.close()
        nfsSessions.close()
        scope.cancel()
        super.onDestroy()
    }
}
