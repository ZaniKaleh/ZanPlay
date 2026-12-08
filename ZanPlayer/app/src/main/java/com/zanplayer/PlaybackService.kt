package com.zanplayer

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var notificationProvider: DefaultMediaNotificationProvider? = null
    private lateinit var themePreferences: SharedPreferences
    private val themeListener = SharedPreferences.OnSharedPreferenceChangeListener { preferences, key ->
        if (key == "theme") notificationProvider?.setSmallIcon(notificationIcon(preferences.getString(key, "RED")))
    }

    override fun onCreate() {
        super.onCreate()
        val seekSeconds = getSharedPreferences("player", MODE_PRIVATE).getInt("seek_seconds", 10).coerceAtLeast(1)
        val player = ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(seekSeconds * 1000L)
            .setSeekForwardIncrementMs(seekSeconds * 1000L)
            .build()
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val prevButton = CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
            .setDisplayName("Sebelumnya")
            .build()
        val nextButton = CommandButton.Builder(CommandButton.ICON_NEXT)
            .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
            .setDisplayName("Selanjutnya")
            .build()
        val repeatCommand = SessionCommand("TOGGLE_REPEAT", Bundle.EMPTY)
        val shuffleCommand = SessionCommand("TOGGLE_SHUFFLE", Bundle.EMPTY)

        fun buildMediaButtons(): ImmutableList<CommandButton> {
            val repeatIcon = when (player.repeatMode) {
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                else -> CommandButton.ICON_REPEAT_OFF
            }
            val shuffleIcon = if (player.shuffleModeEnabled) {
                CommandButton.ICON_SHUFFLE_ON
            } else {
                CommandButton.ICON_SHUFFLE_OFF
            }
            val repeatButton = CommandButton.Builder(repeatIcon)
                .setSessionCommand(repeatCommand)
                .setDisplayName("Ulangi")
                .build()
            val shuffleButton = CommandButton.Builder(shuffleIcon)
                .setSessionCommand(shuffleCommand)
                .setDisplayName("Acak")
                .build()
            return ImmutableList.of(prevButton, nextButton, repeatButton, shuffleButton)
        }

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                val sessionCommands = base.availableSessionCommands.buildUpon()
                    .add(repeatCommand)
                    .add(shuffleCommand)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(base.availablePlayerCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    "TOGGLE_REPEAT" -> {
                        player.repeatMode = when (player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                            else -> Player.REPEAT_MODE_OFF
                        }
                        session.setMediaButtonPreferences(buildMediaButtons())
                    }
                    "TOGGLE_SHUFFLE" -> {
                        player.shuffleModeEnabled = !player.shuffleModeEnabled
                        session.setMediaButtonPreferences(buildMediaButtons())
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(callback)
            .setMediaButtonPreferences(buildMediaButtons())
            .build()
        themePreferences = getSharedPreferences("settings", MODE_PRIVATE)
        notificationProvider = DefaultMediaNotificationProvider.Builder(this).build().also {
            it.setSmallIcon(notificationIcon(themePreferences.getString("theme", "RED")))
        }
        setMediaNotificationProvider(notificationProvider!!)
        themePreferences.registerOnSharedPreferenceChangeListener(themeListener)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        if (::themePreferences.isInitialized) themePreferences.unregisterOnSharedPreferenceChangeListener(themeListener)
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun notificationIcon(theme: String?): Int = when (theme) {
        "YELLOW" -> R.drawable.media_notification_yellow
        "BLUE" -> R.drawable.media_notification_blue
        else -> R.drawable.media_notification_red
    }
}
