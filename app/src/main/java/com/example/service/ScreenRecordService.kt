package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File

class ScreenRecordService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var mediaProjectionManager: MediaProjectionManager? = null
    private var mediaRecorder: MediaRecorder? = null
    private var virtualDisplay: VirtualDisplay? = null

    companion object {
        private const val CHANNEL_ID = "screen_record_channel"
        private const val NOTIFICATION_ID = 2654
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val EXTRA_RESULT_CODE = "EXTRA_RESULT_CODE"
        const val EXTRA_DATA_INTENT = "EXTRA_DATA_INTENT"
    }

    override fun onCreate() {
        super.onCreate()
        mediaProjectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let {
            when (it.action) {
                ACTION_START -> {
                    val resultCode = it.getIntExtra(EXTRA_RESULT_CODE, -1)
                    val dataIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        it.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        it.getParcelableExtra(EXTRA_DATA_INTENT)
                    }

                    if (resultCode != -1 && dataIntent != null) {
                        startForegroundServiceWithNotification()
                        try {
                            mediaProjection = mediaProjectionManager?.getMediaProjection(resultCode, dataIntent)
                            if (mediaProjection != null) {
                                startScreenRecording()
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
                ACTION_STOP -> {
                    stopRecording()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundServiceWithNotification() {
        val notification = createNotification("Recording whole screen audio & video...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startScreenRecording() {
        try {
            val metrics = resources.displayMetrics
            val width = 720
            val height = 1280
            val dpi = metrics.densityDpi

            val baseDir = getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: filesDir
            if (!baseDir.exists()) {
                baseDir.mkdirs()
            }
            val tempFile = File(baseDir, "recording_temp.mp4")
            if (tempFile.exists()) {
                tempFile.delete()
            }

            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                try {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                } catch (e: Exception) {
                    // Audio recording is muted or blocked
                }

                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(tempFile.absolutePath)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                
                try {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                } catch (e: Exception) {
                    // Audio encoder unsupported configurations
                }

                setVideoSize(width, height)
                setVideoFrameRate(30)
                setVideoEncodingBitRate(3 * 1024 * 1024)

                try {
                    prepare()
                    virtualDisplay = mediaProjection?.createVirtualDisplay(
                        "ScreenRecordServiceDisplay",
                        width,
                        height,
                        dpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        surface,
                        null,
                        null
                    )
                    start()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopRecording() {
        try {
            mediaRecorder?.stop()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaRecorder = null

        try {
            virtualDisplay?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        virtualDisplay = null

        try {
            mediaProjection?.stop()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaProjection = null

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(message: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Screen Recorder Active")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.presence_video_busy)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Screen Recording Controls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active recording indicators"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}
