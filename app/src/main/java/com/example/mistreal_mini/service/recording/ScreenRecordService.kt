package com.example.mistreal_mini.service.recording

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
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
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import com.example.mistreal_mini.MainActivity
import com.example.mistreal_mini.util.NotificationChannels
import timber.log.Timber

/**
 * Real screen capture via MediaProjection + VirtualDisplay + MediaRecorder,
 * writing straight to MediaStore (so finished recordings show up in
 * Player's Local Video tab automatically). Replaces a previous stub that
 * only posted a notification and never actually recorded anything — that
 * version also had no manifest <service> entry at all, so every real call
 * site crashed on the first tap.
 */
class ScreenRecordService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var isPaused = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            // Covers the system "Stop sharing" affordance too, not just our
            // own STOP action — same pattern WatchHostService already uses.
            stopRecording()
        }
    }

    companion object {
        const val EXTRA_RESULT_CODE = "EXTRA_RESULT_CODE"
        const val EXTRA_RESULT_DATA = "EXTRA_RESULT_DATA"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "recording"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "START" -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                if (resultCode == Activity.RESULT_OK && resultData != null) {
                    startRecording(resultCode, resultData)
                } else {
                    Timber.w("ScreenRecordService: START called without a valid screen-capture grant")
                    stopSelf()
                }
            }
            "PAUSE" -> pauseRecording()
            "RESUME" -> resumeRecording()
            "STOP" -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(resultCode: Int, resultData: Intent) {
        createNotificationChannel()
        val notification = buildNotification("Capturing screen...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
            projection.registerCallback(projectionCallback, null)
            mediaProjection = projection

            val metrics = resources.displayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val density = metrics.densityDpi

            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "mistreal_recording_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Mistreal")
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                Timber.e("ScreenRecordService: failed to create MediaStore entry")
                stopRecording()
                return
            }
            val pfd = contentResolver.openFileDescriptor(uri, "w")
            if (pfd == null) {
                Timber.e("ScreenRecordService: failed to open file descriptor for recording")
                stopRecording()
                return
            }
            outputPfd = pfd

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(width, height)
            recorder.setVideoFrameRate(30)
            recorder.setVideoEncodingBitRate(8_000_000)
            recorder.setOutputFile(pfd.fileDescriptor)
            recorder.prepare()

            virtualDisplay = projection.createVirtualDisplay(
                "MistrealScreenRecord", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface, null, null
            )

            recorder.start()
            mediaRecorder = recorder
            isPaused = false
        } catch (e: Exception) {
            Timber.e(e, "ScreenRecordService: failed to start recording")
            stopRecording()
        }
    }

    private fun pauseRecording() {
        try {
            mediaRecorder?.pause()
            isPaused = true
            updateNotification("Recording paused")
        } catch (e: Exception) {
            Timber.e(e, "ScreenRecordService: pause failed")
        }
    }

    private fun resumeRecording() {
        try {
            mediaRecorder?.resume()
            isPaused = false
            updateNotification("Capturing screen...")
        } catch (e: Exception) {
            Timber.e(e, "ScreenRecordService: resume failed")
        }
    }

    private fun stopRecording() {
        try {
            mediaRecorder?.apply {
                stop()
                reset()
                release()
            }
        } catch (e: Exception) {
            Timber.e(e, "ScreenRecordService: recorder stop/release failed")
        }
        try {
            virtualDisplay?.release()
        } catch (e: Exception) {
            Timber.e(e, "ScreenRecordService: virtual display release failed")
        }
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (e: Exception) {
            Timber.e(e, "ScreenRecordService: projection stop failed")
        }
        try {
            outputPfd?.close()
        } catch (e: Exception) {
            Timber.e(e, "ScreenRecordService: output descriptor close failed")
        }
        mediaRecorder = null
        virtualDisplay = null
        mediaProjection = null
        outputPfd = null
        isPaused = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(content: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPendingIntent = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, ScreenRecordService::class.java).apply { action = "STOP" }
        val stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Mistreal Recording")
            .setContentText(content)
            .setSmallIcon(androidx.core.R.drawable.notification_bg)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(content: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(content))
    }

    private fun createNotificationChannel() {
        NotificationChannels.ensure(this, CHANNEL_ID, "Screen Recording", NotificationManager.IMPORTANCE_LOW)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (mediaRecorder != null) stopRecording()
    }
}
