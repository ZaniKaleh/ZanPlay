package com.zanplayer

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.collect.ImmutableList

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
        val seekBackButton = CommandButton.Builder(CommandButton.ICON_REWIND)
            .setPlayerCommand(Player.COMMAND_SEEK_BACK)
            .setDisplayName("Mundur ${seekSeconds}d")
            .build()
        val seekForwardButton = CommandButton.Builder(CommandButton.ICON_FAST_FORWARD)
            .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
            .setDisplayName("Maju ${seekSeconds}d")
            .build()
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setMediaButtonPreferences(ImmutableList.of(seekBackButton, seekForwardButton))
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
