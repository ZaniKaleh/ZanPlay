package com.zanplayer

import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.app.Notification
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.CommandButton
import com.google.common.collect.ImmutableList
import com.zanplayer.R

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var notificationProvider: ThemeBannerNotificationProvider? = null
    private lateinit var themePreferences: SharedPreferences
    private val themeListener = SharedPreferences.OnSharedPreferenceChangeListener { preferences, key ->
        if (key == "theme") notificationProvider?.setSmallIcon(notificationIcon(preferences.getString(key, "RED")))
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build()
        mediaSession = MediaSession.Builder(this, player).build()
        themePreferences = getSharedPreferences("settings", MODE_PRIVATE)
        notificationProvider = ThemeBannerNotificationProvider(this).also {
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

/** Keeps Media3's media actions while showing the active theme artwork across the expanded banner. */
@OptIn(UnstableApi::class)
private class ThemeBannerNotificationProvider(private val context: PlaybackService) : MediaNotification.Provider {
    private val baseProvider = DefaultMediaNotificationProvider.Builder(context).build()
    private val artworkCache = mutableListOf<Pair<ByteArray, android.graphics.Bitmap>>()

    fun setSmallIcon(resourceId: Int) = baseProvider.setSmallIcon(resourceId)

    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback
    ): MediaNotification {
        val base = baseProvider.createNotification(
            mediaSession, mediaButtonPreferences, actionFactory, onNotificationChangedCallback
        )
        val artworkData = mediaSession.player.mediaMetadata.artworkData ?: return base
        val artwork = artworkCache.firstOrNull { it.first.contentEquals(artworkData) }?.second
            ?: BitmapFactory.decodeByteArray(artworkData, 0, artworkData.size)?.also {
                // Only three small theme illustrations are used, so cache them instead of
                // decoding a new bitmap on every playback notification update.
                artworkCache.add(Pair(artworkData.copyOf(), it))
            }
            ?: return base
        // API 26+ supports copying the Media3 notification, including its media actions,
        // before applying the expanded, full-width artwork style.
        val bannerNotification = Notification.Builder.recoverBuilder(context, base.notification)
            .setLargeIcon(artwork)
            .setStyle(
                Notification.BigPictureStyle()
                    .bigPicture(artwork)
                    .setSummaryText(mediaSession.player.mediaMetadata.title?.toString().orEmpty())
            )
            .build()
        return MediaNotification(base.notificationId, bannerNotification)
    }

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        baseProvider.notificationChannelInfo

    override fun handleCustomCommand(session: MediaSession, action: String, extras: android.os.Bundle): Boolean =
        baseProvider.handleCustomCommand(session, action, extras)
}
