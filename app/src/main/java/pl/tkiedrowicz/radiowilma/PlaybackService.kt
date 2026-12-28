// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Plays the stream in the background. Media3 shows the notification / lock screen tile with previous, pause, next
 * (the favourites are the playlist) and our own "close" button, which stops the radio and the service.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val closeCommand = SessionCommand(ACTION_CLOSE, Bundle.EMPTY)

    override fun onCreate() {
        super.onCreate()
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(RadioBrowserApi.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setTransferListener(object : TransferListener {
                override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
                override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
                override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
                    if (isNetwork) loadedBytes += bytesTransferred
                }
                override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            })
        // the analyser of the sound for the equaliser on the main screen: it passes the audio through unchanged
        val spectrum = SpectrumProcessor()
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf<AudioProcessor>(spectrum))
                .build()
        }
        val player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        sharedPlayer = player
        val closeButton = CommandButton.Builder()
            .setDisplayName(getString(R.string.btn_close))
            .setIconResId(R.drawable.ic_close)
            .setSessionCommand(closeCommand)
            .build()
        mediaSession = MediaSession.Builder(this, RecoveringPlayer(player))
            .setCallback(SessionCallback(closeButton))
            .setCustomLayout(ImmutableList.of(closeButton))
            .build()
        val provider = DefaultMediaNotificationProvider.Builder(this).build()
        provider.setSmallIcon(R.drawable.ic_stat_radio)
        setMediaNotificationProvider(provider)
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(Lang.localized(newBase))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Closing the app from the recent-apps list also stops the radio.
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        sharedPlayer = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    /**
     * After a stream error ExoPlayer stays idle: play and next / previous (notification, lock screen) would then do
     * nothing or only change the title. This wrapper prepares the player again first, so a dead station never blocks the radio.
     */
    private class RecoveringPlayer(p: Player) : ForwardingPlayer(p) {
        private fun wake() {
            if (playbackState == Player.STATE_IDLE && mediaItemCount > 0) {
                prepare()
                playWhenReady = true
            }
        }
        override fun play() { wake(); super.play() }
        override fun seekToNext() { super.seekToNext(); wake() }
        override fun seekToPrevious() { super.seekToPrevious(); wake() }
        override fun seekToNextMediaItem() { super.seekToNextMediaItem(); wake() }
        override fun seekToPreviousMediaItem() { super.seekToPreviousMediaItem(); wake() }
        override fun seekToDefaultPosition(mediaItemIndex: Int) { super.seekToDefaultPosition(mediaItemIndex); wake() }
    }

    private inner class SessionCallback(private val closeButton: CommandButton) : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(closeCommand)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setCustomLayout(ImmutableList.of(closeButton))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_CLOSE) {
                session.player.stop()
                session.player.clearMediaItems()
                stopSelf()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    companion object {
        /** The service player, shared with the UI in the same process so that stream metadata can be read directly. */
        @Volatile
        var sharedPlayer: ExoPlayer? = null

        /** Bytes received from the network since the app last reset it: used to estimate the bitrate of a stream that does not tell it. */
        @Volatile
        var loadedBytes: Long = 0L

        const val ACTION_CLOSE = "pl.tkiedrowicz.radiowilma.CLOSE"
    }
}
