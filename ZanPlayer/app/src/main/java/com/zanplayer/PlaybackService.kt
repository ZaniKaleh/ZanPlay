package com.zanplayer

import android.content.SharedPreferences
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.zanplayer.R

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
        val player = ExoPlayer.Builder(this).build()
        mediaSession = MediaSession.Builder(this, player).build()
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
