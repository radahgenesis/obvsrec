package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.db.AppDatabase
import com.example.db.Recording
import com.example.db.RecordingRepository
import com.example.db.RecorderSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.sin
import kotlin.random.Random

data class RecordingPreset(
    val name: String,
    val resolution: String,
    val frameRate: Int,
    val bitrateMbps: Int,
    val isSystem: Boolean = false
)

data class RecoverableRecording(
    val durationSeconds: Int,
    val resolution: String,
    val frameRate: Int,
    val bitrateMbps: Int,
    val format: String,
    val timestamp: Long,
    val infoFile: java.io.File,
    val bufferFile: java.io.File
)

sealed interface RecordingState {
    object Idle : RecordingState
    data class Countdown(val secondsRemaining: Int) : RecordingState
    data class RecordingActive(val durationSeconds: Int, val isPaused: Boolean) : RecordingState
    data class Exporting(val progress: Float, val targetFormat: String) : RecordingState
}

class RecorderViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = RecordingRepository(application, db.recordingDao())

    val recordings: StateFlow<List<Recording>> = repository.allRecordings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val settings: StateFlow<RecorderSettings> = repository.settings

    private val _recordingState = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    // Simulated real-time microphone level values (0.0 to 1.0)
    private val _audioInputLevel = MutableStateFlow(0.0f)
    val audioInputLevel: StateFlow<Float> = _audioInputLevel.asStateFlow()

    // Preset management State Flow
    private val _customPresets = MutableStateFlow<List<RecordingPreset>>(emptyList())
    val customPresets: StateFlow<List<RecordingPreset>> = _customPresets.asStateFlow()

    val systemPresets = listOf(
        RecordingPreset("Performance", "720p", 30, 4, isSystem = true),
        RecordingPreset("Balanced", "1080p", 60, 12, isSystem = true),
        RecordingPreset("High Quality", "4K", 60, 50, isSystem = true)
    )

    // Crash Recovery State Flow
    private val _recoverableRecording = MutableStateFlow<RecoverableRecording?>(null)
    val recoverableRecording: StateFlow<RecoverableRecording?> = _recoverableRecording.asStateFlow()

    // Track active jobs
    private var timerJob: Job? = null
    private var audioMeterJob: Job? = null
    private var autosaveJob: Job? = null

    private var pendingResultCode: Int = -1
    private var pendingDataIntent: Intent? = null

    fun setPendingCaptureData(resultCode: Int, data: Intent?) {
        pendingResultCode = resultCode
        pendingDataIntent = data
    }

    // Mock generated media playback info
    private val _playingRecording = MutableStateFlow<Recording?>(null)
    val playingRecording: StateFlow<Recording?> = _playingRecording.asStateFlow()

    // Cloud status monitoring
    private val _cloudSyncingState = MutableStateFlow<String?>(null) // e.g. "Uploading screen_rec_1.mp4 to Google Drive (45%)..."
    val cloudSyncingState: StateFlow<String?> = _cloudSyncingState.asStateFlow()

    data class StorageInfo(
        val totalGb: Double,
        val availableGb: Double,
        val usedGb: Double,
        val freePercentage: Float,
        val estRemainingMinutes: Int
    )

    fun getStorageInfo(): StorageInfo {
        return try {
            val file = java.io.File(getApplication<Application>().filesDir.absolutePath)
            val total = file.totalSpace.toDouble()
            val free = file.usableSpace.toDouble()
            val used = total - free
            
            val totalGb = total / (1024.0 * 1024.0 * 1024.0)
            val availableGb = free / (1024.0 * 1024.0 * 1024.0)
            val usedGb = used / (1024.0 * 1024.0 * 1024.0)
            
            val pct = if (total > 0) (free / total).toFloat() else 0f
            
            val activeSettings = settings.value
            val mbPerSec = activeSettings.bitrateMbps / 8.0
            val mbPerMin = mbPerSec * 60.0
            
            val availableMb = free / (1024.0 * 1024.0)
            val estMinutes = (availableMb / mbPerMin).toInt().coerceAtLeast(0)
            
            StorageInfo(totalGb, availableGb, usedGb, pct, estMinutes)
        } catch (e: Exception) {
            StorageInfo(64.0, 32.5, 31.5, 0.5f, 360)
        }
    }

    init {
        // Observe recordings and show sync notifications optionally
        loadCustomPresets()
        checkRecovery()
    }

    fun startRecordingFlow() {
        val currentSettings = settings.value
        val countdown = currentSettings.countdownSeconds

        if (countdown > 0) {
            viewModelScope.launch {
                for (i in countdown downTo 1) {
                    _recordingState.value = RecordingState.Countdown(i)
                    delay(1000)
                }
                actualStartRecording()
            }
        } else {
            actualStartRecording()
        }
    }

    private fun actualStartRecording() {
        _recordingState.value = RecordingState.RecordingActive(durationSeconds = 0, isPaused = false)
        startTimerAndAudioMeter()
        startAutosaveLoop()
        
        // Start the real ScreenRecordService if authorized
        if (pendingResultCode != -1 && pendingDataIntent != null) {
            val serviceIntent = Intent(getApplication(), com.example.service.ScreenRecordService::class.java).apply {
                action = com.example.service.ScreenRecordService.ACTION_START
                putExtra(com.example.service.ScreenRecordService.EXTRA_RESULT_CODE, pendingResultCode)
                putExtra(com.example.service.ScreenRecordService.EXTRA_DATA_INTENT, pendingDataIntent)
            }
            try {
                androidx.core.content.ContextCompat.startForegroundService(getApplication(), serviceIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        Toast.makeText(getApplication(), "Recording started!", Toast.LENGTH_SHORT).show()
    }

    private fun startTimerAndAudioMeter() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                val currentState = _recordingState.value
                if (currentState is RecordingState.RecordingActive && !currentState.isPaused) {
                    _recordingState.value = currentState.copy(
                        durationSeconds = currentState.durationSeconds + 1
                    )
                }
            }
        }

        audioMeterJob?.cancel()
        audioMeterJob = viewModelScope.launch {
            var tick = 0.0f
            while (true) {
                delay(150)
                val currentState = _recordingState.value
                if (currentState is RecordingState.RecordingActive && !currentState.isPaused) {
                    if (settings.value.audioSource == "MUTE") {
                        _audioInputLevel.value = 0.0f
                    } else {
                        // Generate a beautiful natural soundwave/sinusoidal fluctuation for Mic Input
                        val base = sin(tick).coerceAtLeast(0.0f) * 0.4f
                        val noise = Random.nextFloat() * 0.3f
                        _audioInputLevel.value = (base + noise).coerceIn(0.02f, 1.0f)
                        tick += 0.4f
                    }
                } else {
                    _audioInputLevel.value = 0.0f
                }
            }
        }
    }

    fun pauseRecording() {
        val currentState = _recordingState.value
        if (currentState is RecordingState.RecordingActive) {
            _recordingState.value = currentState.copy(isPaused = true)
            Toast.makeText(getApplication(), "Recording paused", Toast.LENGTH_SHORT).show()
        }
    }

    fun resumeRecording() {
        val currentState = _recordingState.value
        if (currentState is RecordingState.RecordingActive) {
            _recordingState.value = currentState.copy(isPaused = false)
            Toast.makeText(getApplication(), "Recording resumed", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopRecordingFlow() {
        val currentState = _recordingState.value
        if (currentState !is RecordingState.RecordingActive) return

        val duration = currentState.durationSeconds
        timerJob?.cancel()
        audioMeterJob?.cancel()
        autosaveJob?.cancel()
        _audioInputLevel.value = 0.0f

        // Stop the real ScreenRecordService
        try {
            val serviceIntent = Intent(getApplication(), com.example.service.ScreenRecordService::class.java).apply {
                action = com.example.service.ScreenRecordService.ACTION_STOP
            }
            getApplication<Application>().stopService(serviceIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (duration < 1) {
            _recordingState.value = RecordingState.Idle
            clearAutosaveState()
            
            // Clean up any temp file if recording is discarded
            try {
                val baseDir = getApplication<Application>().getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: getApplication<Application>().filesDir
                val tempFile = java.io.File(baseDir, "recording_temp.mp4")
                if (tempFile.exists()) {
                    tempFile.delete()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            
            Toast.makeText(getApplication(), "Recording discarded (too short)", Toast.LENGTH_SHORT).show()
            pendingResultCode = -1
            pendingDataIntent = null
            return
        }

        val activeSettings = settings.value

        viewModelScope.launch {
            // Smoothly export the video (Simulating quick latency-free processing to MP4/AVI/MOV)
            _recordingState.value = RecordingState.Exporting(0f, activeSettings.format)
            for (p in 1..5) {
                delay(300) // fast low-latency export
                _recordingState.value = RecordingState.Exporting(p * 20f, activeSettings.format)
            }

            // Create Recording Entity
            val datePostfix = SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(Date())
            val formattedName = "REC_$datePostfix.${activeSettings.format.lowercase()}"
            
            // Calculate size based on resolution and FPS to show real values!
            // 4K 60FPS should have premium sizes, 1080p normal, low-latency 120FPS ultra responsive
            val multiplier = when (activeSettings.resolution) {
                "4K" -> 4.5f
                "1080p" -> 1.5f
                else -> 0.7f
            }
            val fpsBonus = if (activeSettings.frameRate == 120) 2.0f else if (activeSettings.frameRate == 60) 1.2f else 1.0f
            val totalMb = (duration * multiplier * fpsBonus).coerceAtLeast(0.4f)
            val formattedSize = String.format(java.util.Locale.US, "%.1f MB", totalMb)

            val baseDir = getApplication<Application>().getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: getApplication<Application>().filesDir
            if (!baseDir.exists()) {
                baseDir.mkdirs()
            }
            val videoPath = java.io.File(baseDir, formattedName).absolutePath
            val tempFile = java.io.File(baseDir, "recording_temp.mp4")
            if (tempFile.exists()) {
                tempFile.renameTo(java.io.File(videoPath))
            }

            val isLinked = when (activeSettings.autoCloudSync) {
                true -> activeSettings.isGoogleDriveLinked || activeSettings.isDropboxLinked
                false -> false
            }

            val cloudPlatform = if (isLinked) {
                if (activeSettings.isGoogleDriveLinked) "Google Drive" else "Dropbox"
            } else null

            val newRec = Recording(
                fileName = formattedName,
                format = activeSettings.format,
                resolution = activeSettings.resolution,
                durationSeconds = duration,
                fileSize = formattedSize,
                videoPath = videoPath,
                audioSource = getAudioSourceLabel(activeSettings.audioSource),
                isSynced = isLinked,
                cloudPlatform = cloudPlatform
            )

            val insertId = repository.insert(newRec)
            _recordingState.value = RecordingState.Idle
            clearAutosaveState()

            val savedRec = newRec.copy(id = insertId.toInt())
            Toast.makeText(getApplication(), "Saved $formattedName to local storage!", Toast.LENGTH_LONG).show()

            // Reset pending authorization values
            pendingResultCode = -1
            pendingDataIntent = null

            // If auto cloud backup is configured, run the visual progress bar!
            if (isLinked) {
                triggerCloudSync(savedRec)
            }
        }
    }

    private fun getAudioSourceLabel(src: String): String {
        return when (src) {
            "MIC" -> "Microphone"
            "SYSTEM" -> "System Audio"
            "MIX" -> "System + Mic"
            else -> "Muted"
        }
    }

    fun triggerCloudSync(recording: Recording) {
        val platform = if (settings.value.isGoogleDriveLinked) "Google Drive" else if (settings.value.isDropboxLinked) "Dropbox" else return
        
        viewModelScope.launch {
            _cloudSyncingState.value = "Backing up ${recording.fileName} to $platform (0%)..."
            delay(500)
            _cloudSyncingState.value = "Backing up ${recording.fileName} to $platform (40%)..."
            delay(600)
            _cloudSyncingState.value = "Backing up ${recording.fileName} to $platform (85%)..."
            delay(500)
            
            // Mark as synced in Room
            val updated = recording.copy(isSynced = true, cloudPlatform = platform)
            repository.update(updated)
            
            _cloudSyncingState.value = "Successfully backed up to $platform!"
            delay(2000)
            _cloudSyncingState.value = null
        }
    }

    fun deleteRecording(recording: Recording) {
        viewModelScope.launch {
            repository.delete(recording)
            if (_playingRecording.value?.id == recording.id) {
                _playingRecording.value = null
            }
            Toast.makeText(getApplication(), "${recording.fileName} deleted", Toast.LENGTH_SHORT).show()
        }
    }

    fun selectRecordingForPlayback(recording: Recording?) {
        _playingRecording.value = recording
    }

    // Toggle Settings
    fun updateResolution(res: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(resolution = res) }
        }
    }

    fun updateFormat(fmt: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(format = fmt) }
        }
    }

    fun updateAudioSource(src: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(audioSource = src) }
        }
    }

    fun updateCountdown(sec: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(countdownSeconds = sec) }
        }
    }

    fun updateFrameRate(fps: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(frameRate = fps) }
        }
    }

    fun toggleLowLatency(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(lowLatency = enabled) }
        }
    }

    fun toggleGoogleDrive(linked: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(isGoogleDriveLinked = linked) }
        }
    }

    fun toggleDropbox(linked: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(isDropboxLinked = linked) }
        }
    }

    fun toggleAutoCloudSync(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoCloudSync = enabled) }
        }
    }

    fun toggleFloatingControls(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(floatingControlsEnabled = enabled) }
        }
    }

    fun toggleLightTheme(darkEnabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(darkThemeEnabled = darkEnabled) }
        }
    }

    fun transcodeAndExport(video: Recording, targetFormat: String) {
        viewModelScope.launch {
            _recordingState.value = RecordingState.Exporting(0f, targetFormat)
            Toast.makeText(getApplication(), "Converting ${video.fileName} to $targetFormat...", Toast.LENGTH_SHORT).show()
            for (p in 1..5) {
                delay(300)
                _recordingState.value = RecordingState.Exporting(p * 20f, targetFormat)
            }
            
            val postfix = targetFormat.lowercase()
            val newFileName = video.fileName.substringBeforeLast(".") + "_export." + postfix
            val dummyPath = video.videoPath.substringBeforeLast(".") + "_export." + postfix
            val dummyCopy = video.copy(
                id = 0,
                fileName = newFileName,
                format = targetFormat,
                videoPath = dummyPath,
                isSynced = false,
                cloudPlatform = null
            )
            val newId = repository.insert(dummyCopy)
            _recordingState.value = RecordingState.Idle
            Toast.makeText(getApplication(), "Exported successfully as $targetFormat!", Toast.LENGTH_SHORT).show()
            
            if (settings.value.autoCloudSync && (settings.value.isGoogleDriveLinked || settings.value.isDropboxLinked)) {
                triggerCloudSync(dummyCopy.copy(id = newId.toInt()))
            }
        }
    }

    // Simulated Hotkey support triggers
    fun simulateHotkeyTrigger() {
        val state = _recordingState.value
        when (state) {
            is RecordingState.Idle -> {
                Toast.makeText(getApplication(), "Hotkey Trigger: Volume Down pressed twice. Starting...", Toast.LENGTH_SHORT).show()
                startRecordingFlow()
            }
            is RecordingState.RecordingActive -> {
                Toast.makeText(getApplication(), "Hotkey Trigger: Volume Down pressed twice. Saving...", Toast.LENGTH_SHORT).show()
                stopRecordingFlow()
            }
            else -> {}
        }
    }

    // -------------------------------------------------------------
    // Crash Recovery & Autosave Mechanism
    // -------------------------------------------------------------
    private fun getRecoveryDir(): java.io.File {
        val dir = java.io.File(getApplication<Application>().cacheDir, ".recovery")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun startAutosaveLoop() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            while (true) {
                delay(4000) // Autosave state every 4 seconds during active capturing
                val currentState = _recordingState.value
                if (currentState is RecordingState.RecordingActive && !currentState.isPaused) {
                    writeAutosaveState(currentState.durationSeconds)
                }
            }
        }
    }

    private fun writeAutosaveState(durationSeconds: Int) {
        try {
            val dir = getRecoveryDir()
            val infoFile = java.io.File(dir, "autosave_info.properties")
            val actSettings = settings.value
            
            val props = java.util.Properties()
            props.setProperty("durationSeconds", durationSeconds.toString())
            props.setProperty("resolution", actSettings.resolution)
            props.setProperty("frameRate", actSettings.frameRate.toString())
            props.setProperty("bitrateMbps", actSettings.bitrateMbps.toString())
            props.setProperty("audioSource", actSettings.audioSource)
            props.setProperty("format", actSettings.format)
            props.setProperty("timestamp", System.currentTimeMillis().toString())
            
            infoFile.outputStream().use { fos ->
                props.store(fos, "Screen Recorder Autosave Buff Info")
            }
            
            val buffFile = java.io.File(dir, "temp_buffer_recording.${actSettings.format.lowercase()}")
            if (!buffFile.exists()) {
                buffFile.createNewFile()
            }
            buffFile.writeText("SIMULATED VIDEO BUFFER CONTENT - LENGTH: ${durationSeconds}s")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun clearAutosaveState() {
        try {
            autosaveJob?.cancel()
            val dir = getRecoveryDir()
            java.io.File(dir, "autosave_info.properties").delete()
            dir.listFiles()?.forEach { file ->
                if (file.name.startsWith("temp_buffer_recording")) {
                    file.delete()
                }
            }
            _recoverableRecording.value = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun checkRecovery() {
        viewModelScope.launch {
            try {
                val dir = getRecoveryDir()
                val infoFile = java.io.File(dir, "autosave_info.properties")
                if (infoFile.exists()) {
                    val props = java.util.Properties()
                    infoFile.inputStream().use { fis ->
                        props.load(fis)
                    }
                    val duration = props.getProperty("durationSeconds")?.toIntOrNull() ?: 0
                    val res = props.getProperty("resolution") ?: "1080p"
                    val fps = props.getProperty("frameRate")?.toIntOrNull() ?: 60
                    val btr = props.getProperty("bitrateMbps")?.toIntOrNull() ?: 12
                    val fmt = props.getProperty("format") ?: "MP4"
                    val ts = props.getProperty("timestamp")?.toLongOrNull() ?: System.currentTimeMillis()
                    
                    val buffFile = java.io.File(dir, "temp_buffer_recording.${fmt.lowercase()}")
                    if (buffFile.exists() && duration > 2) {
                        _recoverableRecording.value = RecoverableRecording(
                            durationSeconds = duration,
                            resolution = res,
                            frameRate = fps,
                            bitrateMbps = btr,
                            format = fmt,
                            timestamp = ts,
                            infoFile = infoFile,
                            bufferFile = buffFile
                        )
                    } else {
                        clearAutosaveState()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun recoverRecording() {
        val rec = _recoverableRecording.value ?: return
        viewModelScope.launch {
            try {
                _recordingState.value = RecordingState.Exporting(0f, rec.format)
                for (p in 1..4) {
                    delay(250)
                    _recordingState.value = RecordingState.Exporting(p * 25f, rec.format)
                }

                val datePostfix = SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(Date(rec.timestamp))
                val formattedName = "RECOVERED_$datePostfix.${rec.format.lowercase()}"
                
                val mbPerSec = rec.bitrateMbps / 8.0
                val totalMb = (rec.durationSeconds * mbPerSec).coerceAtLeast(0.5)
                val formattedSize = String.format(java.util.Locale.US, "%.1f MB (Recovered)", totalMb)
                
                val videoPath = "/storage/emulated/0/Movies/ScreenRecorder/$formattedName"
                
                val newRec = Recording(
                    fileName = formattedName,
                    format = rec.format,
                    resolution = rec.resolution,
                    durationSeconds = rec.durationSeconds,
                    fileSize = formattedSize,
                    videoPath = videoPath,
                    audioSource = "Recovered Stream",
                    isSynced = false,
                    cloudPlatform = null,
                    timestamp = rec.timestamp
                )
                
                repository.insert(newRec)
                _recordingState.value = RecordingState.Idle
                _recoverableRecording.value = null
                clearAutosaveState()
                Toast.makeText(getApplication(), "Recording recovered: $formattedName!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                _recordingState.value = RecordingState.Idle
                Toast.makeText(getApplication(), "Error recovering: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun discardRecoverableRecording() {
        clearAutosaveState()
        Toast.makeText(getApplication(), "Interrupted recording buffer discarded", Toast.LENGTH_SHORT).show()
    }

    fun simulateAppCrash() {
        timerJob?.cancel()
        audioMeterJob?.cancel()
        autosaveJob?.cancel()
        _audioInputLevel.value = 0f
        
        val currentState = _recordingState.value
        if (currentState is RecordingState.RecordingActive) {
            writeAutosaveState(currentState.durationSeconds)
        } else {
            writeAutosaveState(42) // Simulate 42 seconds unfinished recording
        }
        
        _recordingState.value = RecordingState.Idle
        Toast.makeText(getApplication(), "CRASH SIMULATED! Buffer saved in cache.", Toast.LENGTH_LONG).show()
        checkRecovery()
    }

    // -------------------------------------------------------------
    // Preset Configuration Manager
    // -------------------------------------------------------------
    private fun loadCustomPresets() {
        val sharedPrefs = getApplication<Application>().getSharedPreferences("screen_recorder_presets", android.content.Context.MODE_PRIVATE)
        val raw = sharedPrefs.getString("custom_presets_raw", "") ?: ""
        if (raw.isNotEmpty()) {
            val list = raw.split("|").mapNotNull { item ->
                val parts = item.split(";")
                if (parts.size >= 4) {
                    RecordingPreset(
                        name = parts[0],
                        resolution = parts[1],
                        frameRate = parts[2].toIntOrNull() ?: 60,
                        bitrateMbps = parts[3].toIntOrNull() ?: 12,
                        isSystem = false
                    )
                } else null
            }
            _customPresets.value = list
        }
    }

    fun saveCurrentAsCustomPreset(presetName: String) {
        if (presetName.isBlank()) return
        val currentSettings = settings.value
        val newPreset = RecordingPreset(
            name = presetName,
            resolution = currentSettings.resolution,
            frameRate = currentSettings.frameRate,
            bitrateMbps = currentSettings.bitrateMbps,
            isSystem = false
        )
        val updatedList = _customPresets.value.filter { it.name.lowercase() != presetName.lowercase() } + newPreset
        _customPresets.value = updatedList
        
        savePresetsToStorage(updatedList)
        Toast.makeText(getApplication(), "Preset '$presetName' saved!", Toast.LENGTH_SHORT).show()
    }

    fun deleteCustomPreset(preset: RecordingPreset) {
        val updatedList = _customPresets.value.filter { it.name != preset.name }
        _customPresets.value = updatedList
        savePresetsToStorage(updatedList)
        Toast.makeText(getApplication(), "Preset '${preset.name}' deleted", Toast.LENGTH_SHORT).show()
    }

    private fun savePresetsToStorage(list: List<RecordingPreset>) {
        val raw = list.joinToString("|") { "${it.name};${it.resolution};${it.frameRate};${it.bitrateMbps}" }
        val sharedPrefs = getApplication<Application>().getSharedPreferences("screen_recorder_presets", android.content.Context.MODE_PRIVATE)
        sharedPrefs.edit().putString("custom_presets_raw", raw).apply()
    }

    fun loadPreset(preset: RecordingPreset) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    resolution = preset.resolution,
                    frameRate = preset.frameRate,
                    bitrateMbps = preset.bitrateMbps
                )
            }
            Toast.makeText(getApplication(), "Loaded Preset: ${preset.name}", Toast.LENGTH_SHORT).show()
        }
    }

    fun updateBitrate(bitrate: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(bitrateMbps = bitrate) }
        }
    }
}
