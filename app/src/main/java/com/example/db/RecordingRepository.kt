package com.example.db

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Custom model representing all developer customizable parameters for screen recording
data class RecorderSettings(
    val audioSource: String = "MIC", // "MIC", "SYSTEM", "MIX", "MUTE"
    val resolution: String = "1080p", // "720p", "1080p", "4K"
    val format: String = "MP4", // "MP4", "AVI", "MOV"
    val countdownSeconds: Int = 3, // 0, 3, 5, 10
    val frameRate: Int = 60, // 30, 60, 120
    val lowLatency: Boolean = true,
    val isGoogleDriveLinked: Boolean = false,
    val isDropboxLinked: Boolean = false,
    val autoCloudSync: Boolean = false,
    val floatingControlsEnabled: Boolean = true,
    val darkThemeEnabled: Boolean = true, // Configurable light-themed or dark-themed mode
    val bitrateMbps: Int = 12 // Default 12 Mbps (High quality balanced)
)

class RecordingRepository(
    private val context: Context,
    private val recordingDao: RecordingDao
) {
    val allRecordings: Flow<List<Recording>> = recordingDao.getAllRecordings()

    private val prefs: SharedPreferences = context.getSharedPreferences(
        "screen_recorder_preferences",
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<RecorderSettings> = _settings.asStateFlow()

    private fun loadSettings(): RecorderSettings {
        return RecorderSettings(
            audioSource = prefs.getString("audio_source", "MIC") ?: "MIC",
            resolution = prefs.getString("resolution", "1080p") ?: "1080p",
            format = prefs.getString("format", "MP4") ?: "MP4",
            countdownSeconds = prefs.getInt("countdown_seconds", 3),
            frameRate = prefs.getInt("frame_rate", 60),
            lowLatency = prefs.getBoolean("low_latency", true),
            isGoogleDriveLinked = prefs.getBoolean("google_drive_linked", false),
            isDropboxLinked = prefs.getBoolean("dropbox_linked", false),
            autoCloudSync = prefs.getBoolean("auto_cloud_sync", false),
            floatingControlsEnabled = prefs.getBoolean("floating_controls_enabled", true),
            darkThemeEnabled = prefs.getBoolean("dark_theme", false), // Default to false (Light Theme Preferred / Modern Style)
            bitrateMbps = prefs.getInt("bitrate_mbps", 12)
        )
    }

    suspend fun updateSettings(updater: (RecorderSettings) -> RecorderSettings) {
        val current = _settings.value
        val updated = updater(current)
        _settings.value = updated

        prefs.edit().apply {
            putString("audio_source", updated.audioSource)
            putString("resolution", updated.resolution)
            putString("format", updated.format)
            putInt("countdown_seconds", updated.countdownSeconds)
            putInt("frame_rate", updated.frameRate)
            putBoolean("low_latency", updated.lowLatency)
            putBoolean("google_drive_linked", updated.isGoogleDriveLinked)
            putBoolean("dropbox_linked", updated.isDropboxLinked)
            putBoolean("auto_cloud_sync", updated.autoCloudSync)
            putBoolean("floating_controls_enabled", updated.floatingControlsEnabled)
            putBoolean("dark_theme", updated.darkThemeEnabled)
            putInt("bitrate_mbps", updated.bitrateMbps)
            apply()
        }
    }

    suspend fun insert(recording: Recording): Long {
        return recordingDao.insertRecording(recording)
    }

    suspend fun update(recording: Recording) {
        recordingDao.updateRecording(recording)
    }

    suspend fun delete(recording: Recording) {
        recordingDao.deleteRecording(recording)
    }

    suspend fun deleteById(id: Int) {
        recordingDao.deleteRecordingById(id)
    }
}
