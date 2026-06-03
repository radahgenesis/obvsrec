package com.example.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Entity(tableName = "recordings")
data class Recording(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fileName: String,
    val format: String, // MP4, AVI, MOV
    val resolution: String, // 4K, 1080p, 720p
    val durationSeconds: Int,
    val fileSize: String,
    val videoPath: String,
    val audioSource: String, // MIC, SYSTEM, MIX, MUTE
    val isSynced: Boolean = false,
    val cloudPlatform: String? = null, // "Google Drive" or "Dropbox"
    val timestamp: Long = System.currentTimeMillis()
) {
    val formattedDuration: String
        get() {
            val minutes = durationSeconds / 60
            val seconds = durationSeconds % 60
            return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
        }

    val formattedDate: String
        get() {
            val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }
}
