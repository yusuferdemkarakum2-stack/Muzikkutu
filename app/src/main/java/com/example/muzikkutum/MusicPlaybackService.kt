package com.example.muzikkutum

import android.app.*
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class MusicPlaybackService : Service() {
    companion object {
        const val ACTION_PLAY = "music.PLAY"
        const val ACTION_TOGGLE = "music.TOGGLE"
        const val ACTION_STOP = "music.STOP"
        const val ACTION_NEXT = "music.NEXT"
        const val ACTION_PREVIOUS = "music.PREVIOUS"
        const val ACTION_SEEK = "music.SEEK"
        const val ACTION_REWIND = "music.REWIND"
        const val ACTION_FORWARD = "music.FORWARD"
        const val ACTION_DISMISS = ACTION_STOP
        const val EXTRA_URIS = "uris"
        const val EXTRA_TITLES = "titles"
        const val EXTRA_INDEX = "index"
        const val EXTRA_POSITION = "position"
        private const val CHANNEL_ID = "music_playback"
        private const val NOTIFICATION_ID = 41
    }

    private var player: MediaPlayer? = null
    private var session: MediaSession? = null
    private var uris = arrayListOf<String>()
    private var titles = arrayListOf<String>()
    private var index = -1
    private var title = "Müzik Kutum"
    private var prepared = false
    private val handler = Handler(Looper.getMainLooper())
    private val progress = object : Runnable {
        override fun run() {
            publishState()
            if (player?.isPlaying == true) handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        session = MediaSession(this, "MuzikKutumSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onSkipToNext() = playIndex(index + 1)
                override fun onSkipToPrevious() = playIndex(index - 1)
                override fun onSeekTo(pos: Long) {
                    try { if (prepared) player?.seekTo(pos.coerceAtLeast(0).coerceAtMost(player?.duration?.toLong() ?: 0L).toInt()) } catch (_: Exception) {}
                    publishState()
                }
                override fun onFastForward() = seekBy(10000)
                override fun onRewind() = seekBy(-10000)
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                uris = intent.getStringArrayListExtra(EXTRA_URIS) ?: arrayListOf()
                titles = intent.getStringArrayListExtra(EXTRA_TITLES) ?: arrayListOf()
                playIndex(intent.getIntExtra(EXTRA_INDEX, 0))
            }
            ACTION_TOGGLE -> if (player?.isPlaying == true) pause() else resume()
            ACTION_STOP -> stopPlayback()
            ACTION_NEXT -> playIndex(index + 1)
            ACTION_PREVIOUS -> playIndex(index - 1)
            ACTION_SEEK -> {
                try { if (prepared) player?.seekTo(intent.getIntExtra(EXTRA_POSITION, 0).coerceAtLeast(0)) } catch (_: Exception) {}
                publishState()
            }
            ACTION_REWIND -> seekBy(-10000)
            ACTION_FORWARD -> seekBy(10000)
        }
        return START_NOT_STICKY
    }

    private fun playIndex(requested: Int) {
        if (uris.isEmpty()) return
        index = ((requested % uris.size) + uris.size) % uris.size
        title = titles.getOrNull(index)?.takeIf { it.isNotBlank() } ?: "Bilinmeyen şarkı"
        prepared = false
        player?.release()
        player = null
        val notification = buildNotification()
        startForeground(NOTIFICATION_ID, notification)
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(this@MusicPlaybackService, Uri.parse(uris[index]))
                setOnPreparedListener {
                    prepared = true
                    it.start()
                    publishState()
                    handler.removeCallbacks(progress)
                    handler.post(progress)
                }
                setOnCompletionListener { playIndex(index + 1) }
                setOnErrorListener { _, _, _ -> prepared = false; stopPlayback(); true }
                prepareAsync()
            }
        } catch (_: Exception) {
            stopPlayback()
        }
        publishState()
    }

    private fun resume() {
        try {
            if (player == null && uris.isNotEmpty()) playIndex(if (index >= 0) index else 0)
            else if (prepared) { player?.start(); publishState(); handler.removeCallbacks(progress); handler.post(progress) }
        } catch (_: Exception) {}
    }

    private fun pause() {
        try { if (player?.isPlaying == true) player?.pause() } catch (_: Exception) {}
        handler.removeCallbacks(progress)
        publishState()
    }

    private fun seekBy(delta: Int) {
        try {
            val p = player
            if (prepared && p != null) p.seekTo((p.currentPosition + delta).coerceIn(0, p.duration))
        } catch (_: Exception) {}
        publishState()
    }

    private fun publishState() {
        val p = player
        val playing = try { p?.isPlaying == true } catch (_: Exception) { false }
        val position = try { if (prepared) p?.currentPosition?.toLong() ?: 0L else 0L } catch (_: Exception) { 0L }
        val duration = try { if (prepared) p?.duration?.toLong() ?: 0L else 0L } catch (_: Exception) { 0L }
        session?.setMetadata(android.media.MediaMetadata.Builder()
            .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "Müzik Kutum")
            .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, duration).build())
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND
        session?.setPlaybackState(PlaybackState.Builder().setActions(actions)
            .setState(if (playing) PlaybackState.STATE_PLAYING else if (player != null) PlaybackState.STATE_PAUSED else PlaybackState.STATE_STOPPED,
                position, if (playing) 1f else 0f).build())
        if (player != null) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        val content = PendingIntent.getActivity(this, 0, launch ?: Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun action(label: String, action: String, request: Int): Notification.Action {
            val i = Intent(this, MusicPlaybackService::class.java).setAction(action)
            val pi = PendingIntent.getService(this, request, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val icon = when (action) {
                ACTION_PREVIOUS -> android.R.drawable.ic_media_previous
                ACTION_NEXT -> android.R.drawable.ic_media_next
                ACTION_TOGGLE -> if (player?.isPlaying == true) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                ACTION_STOP -> android.R.drawable.ic_menu_close_clear_cancel
                ACTION_REWIND -> android.R.drawable.ic_media_rew
                else -> android.R.drawable.ic_media_ff
            }
            return Notification.Action.Builder(icon, label, pi).build()
        }
        val builder = Notification.Builder(this)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText("Müzik Kutum")
            .setContentIntent(content)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .addAction(action("Önceki", ACTION_PREVIOUS, 1))
            .addAction(action("10 sn geri", ACTION_REWIND, 2))
            .addAction(action(if (player?.isPlaying == true) "Duraklat" else "Oynat", ACTION_TOGGLE, 3))
            .addAction(action("10 sn ileri", ACTION_FORWARD, 4))
            .addAction(action("Sonraki", ACTION_NEXT, 5))
            .addAction(action("Kapat", ACTION_DISMISS, 6))
        if (Build.VERSION.SDK_INT >= 21) {
            if (Build.VERSION.SDK_INT >= 26) builder.setChannelId(CHANNEL_ID)
            builder.setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken)
                .setShowActionsInCompactView(0, 2, 4))
        }
        return builder.build()
    }

    private fun stopPlayback() {
        handler.removeCallbacks(progress)
        prepared = false
        player?.release()
        player = null
        session?.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0, 0f).build())
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Müzik oynatımı", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Şu anda çalan şarkı ve oynatma kontrolleri"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        handler.removeCallbacks(progress)
        player?.release()
        session?.release()
        super.onDestroy()
    }
}
