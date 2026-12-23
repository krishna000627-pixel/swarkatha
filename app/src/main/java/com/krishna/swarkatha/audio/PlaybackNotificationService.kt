package com.krishna.swarkatha.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.krishna.swarkatha.MainActivity
import com.krishna.swarkatha.R
import java.io.File

class PlaybackNotificationService : Service() {

    private var mediaSession: MediaSessionCompat? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isCurrentlyPlaying: Boolean = false
    private var cachedCoverPath: String? = null
    private var cachedCoverBitmap: Bitmap? = null
    private var lastMetaCoverPath: String? = null
    private var lastMetaTitle: String? = null
    private var lastMetaArtist: String? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        ensureChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SwarKatha::ServicePlaybackLock").apply {
            setReferenceCounted(false)
        }
        mediaSession = MediaSessionCompat(this, "SwarKathaMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = dispatchAction(ACTION_PLAY)
                override fun onPause() = dispatchAction(ACTION_PAUSE)
                override fun onSkipToPrevious() = dispatchAction(ACTION_PREV)
                override fun onSkipToNext() = dispatchAction(ACTION_NEXT)
                override fun onStop() = dispatchAction(ACTION_PAUSE)
            })
            isActive = true
        }
    }

    private fun updateWakeLock(playing: Boolean) {
        runCatching {
            val wl = wakeLock ?: return
            if (playing) {
                if (!wl.isHeld) wl.acquire(2 * 60 * 60 * 1000L)
            } else if (wl.isHeld) {
                wl.release()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                isCurrentlyPlaying = false
                updateWakeLock(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PREV -> {
                dispatchAction(ACTION_PREV)
                return START_STICKY
            }
            ACTION_TOGGLE_PLAY -> {
                dispatchAction(ACTION_TOGGLE_PLAY)
                return START_STICKY
            }
            ACTION_PLAY -> {
                dispatchAction(ACTION_PLAY)
                return START_STICKY
            }
            ACTION_PAUSE -> {
                dispatchAction(ACTION_PAUSE)
                return START_STICKY
            }
            ACTION_NEXT -> {
                dispatchAction(ACTION_NEXT)
                return START_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "SwarKatha"
                val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE) ?: "Ready"
                val artist = intent?.getStringExtra(EXTRA_ARTIST) ?: "SwarKatha"
                val coverPath = intent?.getStringExtra(EXTRA_COVER_PATH)
                val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, false) ?: false
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0) ?: 0
                val maxProgress = intent?.getIntExtra(EXTRA_MAX_PROGRESS, 0) ?: 0
                promoteAndNotify(title, subtitle, artist, coverPath, isPlaying, progress, maxProgress, isStartForeground = true)
            }
        }
        return START_STICKY
    }

    private fun promoteAndNotify(
        title: String,
        subtitle: String,
        artist: String,
        coverPath: String?,
        isPlaying: Boolean,
        progress: Int,
        maxProgress: Int,
        isStartForeground: Boolean
    ) {
        isCurrentlyPlaying = isPlaying
        updateWakeLock(isPlaying)
        val notification = buildNotification(title, subtitle, artist, coverPath, isPlaying, progress, maxProgress)
        if (isStartForeground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundActive = true
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!isCurrentlyPlaying) {
            updateWakeLock(false)
            isForegroundActive = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun loadCoverBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) {
            cachedCoverPath = null
            cachedCoverBitmap = null
            return null
        }
        if (path == cachedCoverPath && cachedCoverBitmap != null) return cachedCoverBitmap
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(path, opts)
            cachedCoverPath = path
            cachedCoverBitmap = bmp
            bmp
        }.getOrNull()
    }

    private fun buildNotification(
        title: String,
        subtitle: String,
        artist: String,
        coverPath: String?,
        isPlaying: Boolean,
        progress: Int,
        maxProgress: Int
    ): Notification {
        val art = loadCoverBitmap(coverPath)
        val session = mediaSession
        if (session != null) {
            // Only rebuild heavy MediaMetadata (including bitmap) when title/artist/cover changes!
            if (title != lastMetaTitle || artist != lastMetaArtist || coverPath != lastMetaCoverPath) {
                val metaBuilder = MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                    .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, subtitle)
                if (art != null) {
                    metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art)
                }
                session.setMetadata(metaBuilder.build())
                lastMetaTitle = title
                lastMetaArtist = artist
                lastMetaCoverPath = coverPath
            }
            val pbState = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
            session.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(
                        PlaybackStateCompat.ACTION_PLAY or
                            PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_PLAY_PAUSE or
                            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                            PlaybackStateCompat.ACTION_STOP
                    )
                    .setState(pbState, progress.toLong(), if (isPlaying) 1.0f else 0f)
                    .build()
            )
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = servicePendingIntent(ACTION_PREV, 1)
        val playPauseAction = if (isPlaying) ACTION_PAUSE else ACTION_PLAY
        val playPauseIntent = servicePendingIntent(playPauseAction, 2)
        val nextIntent = servicePendingIntent(ACTION_NEXT, 3)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseLabel = if (isPlaying) "Pause" else "Play"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_swarkatha)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText(artist)
            .setContentIntent(openAppIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_media_previous, "Prev", prevIntent)
            .addAction(playPauseIcon, playPauseLabel, playPauseIntent)
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(session?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        if (maxProgress > 0) {
            builder.setProgress(maxProgress, progress.coerceIn(0, maxProgress), false)
        }
        if (art != null) builder.setLargeIcon(art)
        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, PlaybackNotificationService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun dispatchAction(action: String) {
        val direct = onActionListener
        if (direct != null) {
            direct(action)
        } else {
            sendBroadcast(Intent(action).setPackage(packageName))
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Audiobook Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lock-screen and background controls for SwarKatha"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        instance = null
        isForegroundActive = false
        super.onDestroy()
        updateWakeLock(false)
        wakeLock = null
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        cachedCoverBitmap = null
        cachedCoverPath = null
    }

    companion object {
        const val CHANNEL_ID = "swarkatha_playback"
        const val NOTIFICATION_ID = 24201

        const val ACTION_TOGGLE_PLAY = "com.krishna.swarkatha.ACTION_TOGGLE_PLAY"
        const val ACTION_PLAY = "com.krishna.swarkatha.ACTION_PLAY"
        const val ACTION_PAUSE = "com.krishna.swarkatha.ACTION_PAUSE"
        const val ACTION_PREV = "com.krishna.swarkatha.ACTION_PREV"
        const val ACTION_NEXT = "com.krishna.swarkatha.ACTION_NEXT"
        const val ACTION_STOP = "com.krishna.swarkatha.ACTION_STOP"
        const val ACTION_STOP_SERVICE = "com.krishna.swarkatha.ACTION_STOP_SERVICE"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_COVER_PATH = "extra_cover_path"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_PROGRESS = "extra_progress"
        const val EXTRA_MAX_PROGRESS = "extra_max_progress"

        @Volatile private var instance: PlaybackNotificationService? = null
        @Volatile private var isForegroundActive: Boolean = false
        @Volatile var onActionListener: ((String) -> Unit)? = null

        fun update(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            artist: String = "SwarKatha",
            coverPath: String? = null,
            progress: Int = 0,
            maxProgress: Int = 0
        ) {
            val svc = instance
            if (svc != null && isForegroundActive) {
                // Fast in-process notification update — NEVER triggers ForegroundServiceStartNotAllowedException!
                runCatching {
                    svc.promoteAndNotify(title, subtitle, artist, coverPath, isPlaying, progress, maxProgress, isStartForeground = false)
                }
                return
            }
            val intent = Intent(context, PlaybackNotificationService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_ARTIST, artist)
                putExtra(EXTRA_COVER_PATH, coverPath)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_PROGRESS, progress)
                putExtra(EXTRA_MAX_PROGRESS, maxProgress)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun trimMemory() {
            instance?.let { svc ->
                svc.cachedCoverBitmap = null
                svc.cachedCoverPath = null
                svc.lastMetaCoverPath = null
            }
        }

        fun stop(context: Context) {
            isForegroundActive = false
            val intent = Intent(context, PlaybackNotificationService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            runCatching { context.startService(intent) }
        }
    }
}
