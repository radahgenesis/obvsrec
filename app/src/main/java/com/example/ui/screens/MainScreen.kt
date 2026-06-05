package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.db.Recording
import com.example.viewmodel.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import kotlin.math.sin
import kotlin.math.abs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.media.projection.MediaProjectionManager
import android.content.Context
import android.app.Activity
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.VideoView
import android.widget.MediaController
import android.app.Application
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: RecorderViewModel,
    modifier: Modifier = Modifier
) {
    val recordingState by viewModel.recordingState.collectAsState()
    val recordings by viewModel.recordings.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val audioLevel by viewModel.audioInputLevel.collectAsState()
    val playingRecording by viewModel.playingRecording.collectAsState()
    val cloudSyncState by viewModel.cloudSyncingState.collectAsState()

    var selectedTab by remember { mutableStateOf(0) }
    var exportFormatDialogItem by remember { mutableStateOf<Recording?>(null) }

    val context = androidx.compose.ui.platform.LocalContext.current

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                viewModel.setPendingCaptureData(result.resultCode, result.data)
                viewModel.startRecordingFlow()
            } else {
                Toast.makeText(context, "Screen capture permission was declined.", Toast.LENGTH_SHORT).show()
            }
        }
    )

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (isGranted) {
                try {
                    val mediaProjectionManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    val intent = mediaProjectionManager.createScreenCaptureIntent()
                    screenCaptureLauncher.launch(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "Failed to initiate screen capture request: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(context, "Audio permission is required for mic recording.", Toast.LENGTH_SHORT).show()
            }
        }
    )

    val onStartCaptureClick = {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        
        val needsAudio = settings.audioSource != "MUTE"
        
        if (needsAudio && !hasAudioPermission) {
            audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        } else {
            try {
                val mediaProjectionManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val intent = mediaProjectionManager.createScreenCaptureIntent()
                screenCaptureLauncher.launch(intent)
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to start capture: ${e.message}", Toast.LENGTH_LONG).show()
                e.printStackTrace()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Bar
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp)
                    ) {
                        // Custom rounded brand icon container with modern slate shadow
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    color = if (settings.darkThemeEnabled) Color(0xFF3B82F6) else Color(0xFF2563EB),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .shadow(
                                    elevation = if (settings.darkThemeEnabled) 0.dp else 6.dp,
                                    shape = RoundedCornerShape(12.dp),
                                    ambientColor = Color(0xFFBFDBFE),
                                    spotColor = Color(0xFFBFDBFE)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = "OBVS REC Icon",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        
                        Column {
                            Text(
                                text = "OBVS REC",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.5).sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                            Text(
                                text = "PROFESSIONAL GRADE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.2.sp,
                                    color = if (settings.darkThemeEnabled) Color(0xFF94A3B8) else Color(0xFF64748B)
                                )
                            )
                        }
                    }
                },
                actions = {
                    // Light/Dark Theme Quick Switcher
                    IconButton(
                        onClick = { viewModel.toggleLightTheme(!settings.darkThemeEnabled) },
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (settings.darkThemeEnabled) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle color scheme",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )

            // Dynamic Backup Sync Warning Bar
            cloudSyncState?.let { syncText ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = syncText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            // Tabs Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                    0 -> RecorderControlsTab(
                        viewModel = viewModel,
                        recordingState = recordingState,
                        audioLevel = audioLevel,
                        onNavigateToLibrary = { selectedTab = 1 },
                        onStartCaptureClick = onStartCaptureClick
                    )
                    1 -> RecordingsHistoryTab(
                        recordings = recordings,
                        playingRecording = playingRecording,
                        onPlay = { viewModel.selectRecordingForPlayback(it) },
                        onShareExport = { exportFormatDialogItem = it },
                        onCloudBackup = { viewModel.triggerCloudSync(it) },
                        onDelete = { viewModel.deleteRecording(it) }
                    )
                    2 -> SettingsTab(viewModel = viewModel)
                }
            }

            // Bottom Navigation Tabs
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
                windowInsets = WindowInsets.navigationBars
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Videocam, contentDescription = "Recorder") },
                    label = { Text("Recorder") },
                    modifier = Modifier.testTag("nav_tab_recorder")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(badge = {
                            if (recordings.isNotEmpty()) {
                                Badge { Text("${recordings.size}") }
                            }
                        }) {
                            Icon(Icons.Default.VideoLibrary, contentDescription = "Library")
                        }
                    },
                    label = { Text("Recordings") },
                    modifier = Modifier.testTag("nav_tab_library")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                    modifier = Modifier.testTag("nav_tab_settings")
                )
            }
        }

        // Live Floating Overlay for active screen recording control
        if (recordingState is RecordingState.RecordingActive && settings.floatingControlsEnabled) {
            FloatingControlOverlay(
                recordingState = recordingState as RecordingState.RecordingActive,
                audioLevel = audioLevel,
                onPause = { viewModel.pauseRecording() },
                onResume = { viewModel.resumeRecording() },
                onStop = { viewModel.stopRecordingFlow() }
            )
        }

        // Animated Screen Countdown overlay overlaying entire screen
        if (recordingState is RecordingState.Countdown) {
            CountdownOverlay(countdown = (recordingState as RecordingState.Countdown).secondsRemaining)
        }

        // Active file export simulator popup
        if (recordingState is RecordingState.Exporting) {
            ExportingOverlay(exportingState = recordingState as RecordingState.Exporting)
        }

        // Custom High Fidelity Local Video Playback View
        playingRecording?.let { video ->
            PlaybackDialog(
                recording = video,
                onDismiss = { viewModel.selectRecordingForPlayback(null) }
            )
        }

        // Rapid format conversion export dialog
        exportFormatDialogItem?.let { video ->
            ExportFormatDialog(
                recording = video,
                onDismiss = { exportFormatDialogItem = null },
                onExportFormat = { targetFmt ->
                    exportFormatDialogItem = null
                    viewModel.transcodeAndExport(video, targetFmt)
                }
            )
        }
    }
}

@Composable
fun CountdownOverlay(countdown: Int) {
    val scale = remember { Animatable(0.5f) }
    LaunchedEffect(countdown) {
        scale.snapTo(0.4f)
        scale.animateTo(
            targetValue = 1.3f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "GET READY",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp
                )
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .border(4.dp, MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$countdown",
                    fontSize = 80.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.scale(scale.value)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Recording entire screen and audio output streams...",
                color = Color.LightGray,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
}

@Composable
fun ExportingOverlay(exportingState: RecordingState.Exporting) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Transform,
                    contentDescription = "Exporting icon",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Encoding Output Stream",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Formatting video timeline directly into high-fidelity ${exportingState.targetFormat} container...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                LinearProgressIndicator(
                    progress = { exportingState.progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${exportingState.progress.roundToInt()}% COMPLETE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun RecorderControlsTab(
    viewModel: RecorderViewModel,
    recordingState: RecordingState,
    audioLevel: Float,
    onNavigateToLibrary: () -> Unit,
    onStartCaptureClick: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val recordings by viewModel.recordings.collectAsState()
    val recoverableRecording by viewModel.recoverableRecording.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (recoverableRecording != null) {
            item {
                CrashRecoveryCard(
                    recording = recoverableRecording!!,
                    onRecover = { viewModel.recoverRecording() },
                    onDiscard = { viewModel.discardRecoverableRecording() }
                )
            }
        }

        // 1. Sleek Video Preview Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0F172A)) // Slate 900
            ) {
                // Background radial gradient look using Canvas
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF2563EB).copy(alpha = 0.15f),
                                Color.Transparent
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = size.width / 1.5f
                        )
                    )
                }

                // Top-left status badge
                Box(
                    modifier = Modifier
                        .padding(14.dp)
                        .align(Alignment.TopStart)
                ) {
                    Row(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(99.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val infiniteTransition = rememberInfiniteTransition(label = "pulse_dot")
                        val dotAlpha by infiniteTransition.animateFloat(
                            initialValue = 0.4f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1000, easing = LinearEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "pulse_alpha"
                        )
                        
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    color = if (recordingState is RecordingState.RecordingActive) Color(0xFFEF4444) else Color(0xFF10B981),
                                    shape = CircleShape
                                )
                                .scale(if (recordingState is RecordingState.RecordingActive) dotAlpha else 1f)
                        )
                        Text(
                            text = if (recordingState is RecordingState.RecordingActive) "RECORDING" else "READY",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 1.sp
                            )
                        )
                    }
                }

                // Center view placeholder (If inactive show monitor logo; if active show stunning sound waves)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (recordingState is RecordingState.RecordingActive) {
                        // Stunning live neon audio visualizer waves
                        Text(
                            text = if (recordingState.isPaused) "STREAM PAUSED" else "LIVE CAPTURING SCREEN",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .padding(horizontal = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val count = 28
                                val spacing = size.width / count
                                for (i in 0 until count) {
                                    val factor = sin((i * 0.25f) + (System.currentTimeMillis() * 0.015f))
                                    val heightVal = if (recordingState.isPaused) 4f else (audioLevel * 30f * abs(factor)).coerceAtLeast(3f)
                                    val x = i * spacing + (spacing / 2)
                                    drawLine(
                                        color = Color(0xFF2563EB),
                                        start = Offset(x, (40f - heightVal) / 2f),
                                        end = Offset(x, (40f + heightVal) / 2f),
                                        strokeWidth = 4f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    } else {
                        // Sleek center icons and text
                        Icon(
                            imageVector = Icons.Default.Monitor,
                            contentDescription = "Center Monitor icon",
                            tint = Color.White.copy(alpha = 0.15f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap Record to start capture",
                            color = Color.White.copy(alpha = 0.4f),
                            fontSize = 12.sp,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Bottom Left specifications
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("RESOLUTION:", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (settings.resolution == "4K") "3840x2160 (4K)" else if (settings.resolution == "1080p") "1920x1080 (1080p)" else "1280x720 (720p)", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("FPS TARGET:", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text("${settings.frameRate}.00", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("BITRATE:", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text("${settings.bitrateMbps} Mbps (AUTO)", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("LATENCY:", color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        Text("1.2ms (LOW LATENCY)", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Bottom Right timestamp timer
                Text(
                    text = if (recordingState is RecordingState.RecordingActive) {
                        String.format(
                            java.util.Locale.getDefault(),
                            "%02d:%02d:%02d:00",
                            recordingState.durationSeconds / 3600,
                            (recordingState.durationSeconds % 3600) / 60,
                            recordingState.durationSeconds % 60
                        )
                    } else {
                        "00:00:00:00"
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp),
                    color = Color.White.copy(alpha = 0.5f),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                )
            }
        }

        // 1b. Premium Storage Capacity Gauge Card
        item {
            val storageInfo = remember(settings) { viewModel.getStorageInfo() }
            val usedFraction = 1f - storageInfo.freePercentage
            
            // Storage warning health mapping 
            val barColor = when {
                storageInfo.availableGb < 2.0 -> Color(0xFFEF4444)
                storageInfo.availableGb < 8.0 -> Color(0xFFF2994A)
                else -> Color(0xFF10B981)
            }
            
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("storage_gauge_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(
                                        color = barColor.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storage,
                                    contentDescription = "Disk space indicator",
                                    tint = barColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "DEVICE STORAGE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (settings.darkThemeEnabled) Color(0xFF94A3B8) else Color(0xFF64748B),
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp
                                    )
                                )
                                Text(
                                    text = String.format(java.util.Locale.getDefault(), "%.1f GB available", storageInfo.availableGb),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                        
                        val estHours = storageInfo.estRemainingMinutes / 60
                        val estMins = storageInfo.estRemainingMinutes % 60
                        val estTimeText = if (estHours > 0) "${estHours}h ${estMins}m" else "${estMins}m"
                        
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (settings.darkThemeEnabled) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(99.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Est. ~$estTimeText left",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (settings.darkThemeEnabled) Color(0xFF3388FF) else Color(0xFF2563EB)
                                )
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(14.dp))
                    
                    LinearProgressIndicator(
                        progress = usedFraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = barColor,
                        trackColor = if (settings.darkThemeEnabled) Color(0xFF334155) else Color(0xFFE2E8F0)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(java.util.Locale.getDefault(), "%.1f GB used", storageInfo.usedGb),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (settings.darkThemeEnabled) Color(0xFF64748B) else Color(0xFF94A3B8)
                            )
                        )
                        Text(
                            text = String.format(java.util.Locale.getDefault(), "Total %.1f GB", storageInfo.totalGb),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (settings.darkThemeEnabled) Color(0xFF64748B) else Color(0xFF94A3B8)
                            )
                        )
                    }
                }
            }
        }

        // 2. Beautiful Config Grid (2x2)
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Row 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Item 1: Audio Source Select Card
                    ConfigGridCard(
                        modifier = Modifier.weight(1f).testTag("grid_card_audio"),
                        icon = if (settings.audioSource == "MUTE") Icons.Default.MicOff else Icons.Default.Mic,
                        iconColor = Color(0xFF2563EB), // Blue-600
                        title = "AUDIO SOURCE",
                        value = when (settings.audioSource) {
                            "MIC" -> "Mic (Yeti Capture)"
                            "SYSTEM" -> "System Audio"
                            "MIX" -> "System + Mic"
                            else -> "Muted Stream"
                        },
                        onClick = {
                            val nextSource = when (settings.audioSource) {
                                "MIC" -> "SYSTEM"
                                "SYSTEM" -> "MIX"
                                "MIX" -> "MUTE"
                                "MUTE" -> "MIC"
                                else -> "MIC"
                            }
                            viewModel.updateAudioSource(nextSource)
                            Toast.makeText(viewModel.getApplication(), "Audio Source: $nextSource", Toast.LENGTH_SHORT).show()
                        }
                    )

                    // Item 2: Countdown Timer Card
                    ConfigGridCard(
                        modifier = Modifier.weight(1f).testTag("grid_card_countdown"),
                        icon = Icons.Default.Timer,
                        iconColor = Color(0xFFF59E0B), // Amber-500
                        title = "COUNTDOWN",
                        value = if (settings.countdownSeconds == 0) "Immediate" else "${settings.countdownSeconds} Seconds",
                        onClick = {
                            val nextSec = when (settings.countdownSeconds) {
                                0 -> 3
                                3 -> 5
                                5 -> 10
                                10 -> 0
                                else -> 3
                            }
                            viewModel.updateCountdown(nextSec)
                            Toast.makeText(viewModel.getApplication(), "Pre-Timer Delay: ${if (nextSec == 0) "Immediate" else "$nextSec seconds"}", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                // Row 2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Item 3: Export Format Card
                    ConfigGridCard(
                        modifier = Modifier.weight(1f).testTag("grid_card_format"),
                        icon = Icons.Default.Extension,
                        iconColor = Color(0xFF9333EA), // Purple-600
                        title = "EXPORT FORMAT",
                        value = when (settings.format) {
                            "MP4" -> "MP4 (H.264)"
                            "AVI" -> "AVI (RAW)"
                            "MOV" -> "MOV (ProRes)"
                            else -> settings.format
                        },
                        onClick = {
                            val nextFmt = when (settings.format) {
                                "MP4" -> "AVI"
                                "AVI" -> "MOV"
                                "MOV" -> "MP4"
                                else -> "MP4"
                            }
                            viewModel.updateFormat(nextFmt)
                            Toast.makeText(viewModel.getApplication(), "Default Format: $nextFmt", Toast.LENGTH_SHORT).show()
                        }
                    )

                    // Item 4: Cloud Sync Card
                    val hasSync = settings.isGoogleDriveLinked || settings.isDropboxLinked
                    ConfigGridCard(
                        modifier = Modifier.weight(1f).testTag("grid_card_cloud"),
                        icon = Icons.Default.Backup,
                        iconColor = Color(0xFF059669), // Emerald-600
                        title = "CLOUD SYNC",
                        value = if (hasSync) {
                            if (settings.isGoogleDriveLinked) "Google Drive" else "Dropbox Storage"
                        } else "Setup Storage",
                        onClick = {
                            if (hasSync) {
                                viewModel.toggleAutoCloudSync(!settings.autoCloudSync)
                                Toast.makeText(viewModel.getApplication(), "Auto Sync: " + if (!settings.autoCloudSync) "ENABLED" else "DISABLED", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(viewModel.getApplication(), "Link your accounts in the Settings tab first", Toast.LENGTH_LONG).show()
                                onNavigateToLibrary() // Redirection trigger
                            }
                        }
                    )
                }
            }
        }

        // 2.5 Presets Manager Configuration Panel
        item {
            PresetManagerCard(
                viewModel = viewModel,
                settings = settings
            )
        }

        // 3. Bottom Controls Row Panel
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(32.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Small grip slider indicator handle
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(5.dp)
                            .background(
                                color = if (settings.darkThemeEnabled) Color(0xFF334155) else Color(0xFFE2E8F0),
                                shape = CircleShape
                            )
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Library Tab switch Button
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onNavigateToLibrary() }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(
                                        color = if (settings.darkThemeEnabled) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = "Library Shortcut",
                                    tint = if (settings.darkThemeEnabled) Color(0xFF94A3B8) else Color(0xFF64748B)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "LIBRARY",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (settings.darkThemeEnabled) Color(0xFF94A3B8) else Color(0xFF64748B)
                            )
                        }

                        // Massive central record button dome/controls console
                        if (recordingState is RecordingState.RecordingActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                // Pause/Resume Button Column
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .background(
                                                color = if ((recordingState as RecordingState.RecordingActive).isPaused) Color(0xFFF59E0B) else Color(0xFF3B82F6),
                                                shape = CircleShape
                                            )
                                            .border(BorderStroke(2.dp, Color.White), CircleShape)
                                            .clickable {
                                                if ((recordingState as RecordingState.RecordingActive).isPaused) {
                                                    viewModel.resumeRecording()
                                                } else {
                                                    viewModel.pauseRecording()
                                                }
                                            }
                                            .shadow(elevation = 6.dp, shape = CircleShape)
                                            .testTag("action_pause_resume_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if ((recordingState as RecordingState.RecordingActive).isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                            contentDescription = if ((recordingState as RecordingState.RecordingActive).isPaused) "Resume Screen Recording" else "Pause Screen Recording",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if ((recordingState as RecordingState.RecordingActive).isPaused) "RESUME" else "PAUSE",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if ((recordingState as RecordingState.RecordingActive).isPaused) Color(0xFFF59E0B) else Color(0xFF3B82F6)
                                    )
                                }

                                // Stop Button Column
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .background(Color(0xFFEF4444), CircleShape)
                                            .border(BorderStroke(3.dp, Color.White), CircleShape)
                                            .clickable {
                                                viewModel.stopRecordingFlow()
                                            }
                                            .shadow(elevation = 6.dp, shape = CircleShape)
                                            .testTag("action_capture_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .background(Color.White, RoundedCornerShape(3.dp))
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "STOP",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFEF4444)
                                    )
                                }
                            }
                        } else {
                            // Massive central record button dome (Standard inactive)
                            Box(
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .background(Color(0xFFEF4444), CircleShape)
                                        .border(BorderStroke(4.dp, Color.White), CircleShape)
                                        .clickable {
                                            onStartCaptureClick()
                                        }
                                        .shadow(elevation = 8.dp, shape = CircleShape)
                                        .testTag("action_capture_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Record start symbol (white circle)
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .background(Color.White, CircleShape)
                                    )
                                }
                            }
                        }

                        // Share shortcut button
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                if (recordings.isNotEmpty()) {
                                    Toast.makeText(viewModel.getApplication(), "Sharing last recorded capture...", Toast.LENGTH_SHORT).show()
                                    onNavigateToLibrary()
                                } else {
                                    Toast.makeText(viewModel.getApplication(), "No recordings available to share yet!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(
                                        color = if (settings.darkThemeEnabled) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share last recording",
                                    tint = if (settings.darkThemeEnabled) Color(0xFF94A3B8) else Color(0xFF64748B)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "SHARE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (settings.darkThemeEnabled) Color(0xFF94A3B8) else Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }

        // 4. Physical / Simulation Hotkey Capsule Info Indicator
        item {
            Box(
                modifier = Modifier
                    .background(
                        color = if (settings.darkThemeEnabled) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(99.dp)
                    )
                    .border(
                        1.dp,
                        if (settings.darkThemeEnabled) Color(0xFF334155) else Color(0xFFE2E8F0),
                        RoundedCornerShape(99.dp)
                    )
                    .clickable { viewModel.simulateHotkeyTrigger() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color.White, RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("VOL DOWN", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                    }
                    Text("+", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .background(Color.White, RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text("VOL DOWN", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                    }
                    Text(
                        text = "Double-click trigger simulator",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (settings.darkThemeEnabled) Color(0xFF94A3B8) else Color(0xFF64748B)
                    )
                }
            }
        }
    }
}

// ConfigGridCard helper class (Material 3 style)
@Composable
fun ConfigGridCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .height(104.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = title,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B), // Slate-500
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun RecordingsHistoryTab(
    recordings: List<Recording>,
    playingRecording: Recording?,
    onPlay: (Recording) -> Unit,
    onShareExport: (Recording) -> Unit,
    onCloudBackup: (Recording) -> Unit,
    onDelete: (Recording) -> Unit
) {
    if (recordings.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Outlined.VideoLibrary,
                    contentDescription = "Empty recordings indicator",
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No Recorded Videos Yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Any completed captures of your screen timeline will reside here securely, ready for local playing, dynamic container formatting, or cloud backup syncs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(recordings, key = { it.id }) { video ->
                RecordingCardItem(
                    video = video,
                    onPlay = { onPlay(video) },
                    onShareExport = { onShareExport(video) },
                    onCloudBackup = { onCloudBackup(video) },
                    onDelete = { onDelete(video) }
                )
            }
        }
    }
}

@Composable
fun RecordingCardItem(
    video: Recording,
    onPlay: () -> Unit,
    onShareExport: () -> Unit,
    onCloudBackup: () -> Unit,
    onDelete: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Video visual thumbnail simulation
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Simulated Thumbnail Icon",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Metadata Column
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = video.fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Tag for format
                        Box(
                            modifier = Modifier
                                .background(Color.Gray.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = video.format,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Tag for resolution
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (video.resolution == "4K") {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = video.resolution,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (video.resolution == "4K") {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }

                        // Duration text
                        Text(
                            text = video.formattedDuration,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // File size tag
                        Text(
                            text = video.fileSize,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${video.formattedDate} | Audio: ${video.audioSource}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }

                // Expand settings button
                IconButton(onClick = { isExpanded = !isExpanded }) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expand options"
                    )
                }
            }

            // Expanded action commands
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Play Button
                        TextButton(onClick = onPlay) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Play locally", fontSize = 12.sp)
                            }
                        }

                        // Cloud Sync Button
                        val syncSuccess = video.isSynced
                        TextButton(
                            onClick = onCloudBackup,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (syncSuccess) Color.Green else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (syncSuccess) Icons.Default.CheckCircle else Icons.Default.CloudUpload,
                                    contentDescription = "Sync",
                                    modifier = Modifier.size(16.dp),
                                    tint = if (syncSuccess) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (syncSuccess) {
                                        "Backed up (${video.cloudPlatform})"
                                    } else {
                                        "Back up to Cloud"
                                    },
                                    fontSize = 12.sp,
                                    color = if (syncSuccess) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Format Transcode Button
                        IconButton(onClick = onShareExport) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Transcode & Export Format",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Deletion Button
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// Draggable Floating Overlay Simulation in Compose
@Composable
fun FloatingControlOverlay(
    recordingState: RecordingState.RecordingActive,
    audioLevel: Float,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val screenHeight = configuration.screenHeightDp.dp

    var offsetX by remember { mutableStateOf(16f) }
    var offsetY by remember { mutableStateOf(180f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {} // lock parent clicks
    ) {
        val transition = rememberInfiniteTransition(label = "pulse_glowing")
        val alphaVal by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_opacity"
        )

        Card(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .shadow(elevation = 12.dp, shape = RoundedCornerShape(16.dp))
                .width(220.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX += dragAmount.x
                        offsetY += dragAmount.y
                    }
                },
            colors = CardDefaults.cardColors(
                containerColor = Color.Black.copy(alpha = 0.88f)
            ),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.LightGray.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Overlay drag-handle indicator
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(3.dp)
                        .background(Color.Gray.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // pulsing rec dot
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    color = if (recordingState.isPaused) Color.Yellow else Color.Red.copy(alpha = alphaVal),
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (recordingState.isPaused) "PAUSED" else "LIVE SCREEN",
                            color = if (recordingState.isPaused) Color.Yellow else Color.Red,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                    }

                    // live timer
                    Text(
                        text = String.format(
                            java.util.Locale.getDefault(),
                            "%02d:%02d:%02d",
                            recordingState.durationSeconds / 3600,
                            (recordingState.durationSeconds % 3600) / 60,
                            recordingState.durationSeconds % 60
                        ),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }

                // Audio level waveform visualizer line bar
                if (!recordingState.isPaused) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val count = 20
                            val spacing = size.width / count
                            for (i in 0 until count) {
                                val amplitudeFactor = sin((i * 0.3f) + (System.currentTimeMillis() * 0.012f))
                                val heightVal = (audioLevel * 14 * abs(amplitudeFactor)).coerceAtLeast(3f)
                                val x = i * spacing + (spacing / 2)
                                drawLine(
                                    color = Color.Green,
                                    start = Offset(x, (14f - heightVal.toFloat()) / 2f),
                                    end = Offset(x, (14f + heightVal.toFloat()) / 2f),
                                    strokeWidth = 3f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Playback controls bubble row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    if (recordingState.isPaused) {
                        // Resume button
                        FilledIconButton(
                            onClick = onResume,
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.DarkGray),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Resume", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        // Pause button
                        FilledIconButton(
                            onClick = onPause,
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.DarkGray),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = "Pause", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }

                    // Terminate recording and save video
                    FilledIconButton(
                        onClick = onStop,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Red),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop & Save", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTab(viewModel: RecorderViewModel) {
    val settings by viewModel.settings.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // High Frame Rate / Low Latency Acceleration Setting
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Low Latency High Frame Rate Engine",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Enables hardware-accelerated MediaProjection encoders. This optimizes processing pipeline latency to handle seamless 4K capture and high-frame-rate streaming operations without dropped frames.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(text = "Engine HW Acceleration", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(text = "Currently configured for ${settings.frameRate} FPS", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                        Switch(
                            checked = settings.lowLatency,
                            onCheckedChange = { viewModel.toggleLowLatency(it) }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Video Frame Rate selection
                    Text(text = "Streaming Frame Rate", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30 to "30 FPS", 60 to "60 FPS Pro", 120 to "120 FPS Ultra").forEach { (fps, lbl) ->
                            OutlinedButton(
                                onClick = { viewModel.updateFrameRate(fps) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (settings.frameRate == fps) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                )
                            ) {
                                Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Video Bitrate selection
                    Text(text = "Video Encoding Bitrate", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4 to "4 Mbps", 12 to "12 Mbps", 24 to "24 Mbps", 50 to "50 Mbps").forEach { (btr, label) ->
                            OutlinedButton(
                                onClick = { viewModel.updateBitrate(btr) },
                                modifier = Modifier.weight(1f).testTag("settings_bitrate_$btr"),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (settings.bitrateMbps == btr) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                )
                            ) {
                                Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Floating dynamic Bubble setting
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Enable Drag Control Bubble Overlay", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Renders a movable control window in the background during active recordings to easily handle Pause, Resume and Save triggers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Switch(
                        checked = settings.floatingControlsEnabled,
                        onCheckedChange = { viewModel.toggleFloatingControls(it) }
                    )
                }
            }
        }

        // Automatic Cloud backup sync
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Cloud Auto-Sync Integration",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Automatically back up your screen captures immediately after stopping a recording. Connect your credentials below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Enable Auto Cloud Backups", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Switch(
                            checked = settings.autoCloudSync,
                            enabled = settings.isGoogleDriveLinked || settings.isDropboxLinked,
                            onCheckedChange = { viewModel.toggleAutoCloudSync(it) }
                        )
                    }

                    if (!settings.isGoogleDriveLinked && !settings.isDropboxLinked) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Yellow.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "⚠️ Notice: Link either Google Drive or Dropbox credentials below to enable automatic background syncing.",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // Google Drive integration connection UI
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Cloud, contentDescription = "Drive", tint = Color(0xFF34A853), modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Google Drive", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (settings.isGoogleDriveLinked) "Connected: pctest210@gmail.com" else "Vault disconnected",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                        Button(
                            onClick = { viewModel.toggleGoogleDrive(!settings.isGoogleDriveLinked) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (settings.isGoogleDriveLinked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(
                                text = if (settings.isGoogleDriveLinked) "Disconnect" else "Link Drive",
                                color = if (settings.isGoogleDriveLinked) MaterialTheme.colorScheme.onErrorContainer else Color.White,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Dropbox integration connection UI
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Backup, contentDescription = "Dropbox", tint = Color(0xFF0061FE), modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Dropbox Storage Box", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (settings.isDropboxLinked) "Connected: pctest_dropbox" else "Vault disconnected",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                        Button(
                            onClick = { viewModel.toggleDropbox(!settings.isDropboxLinked) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (settings.isDropboxLinked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(
                                text = if (settings.isDropboxLinked) "Disconnect" else "Link Dropbox",
                                color = if (settings.isDropboxLinked) MaterialTheme.colorScheme.onErrorContainer else Color.White,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        // 4. Verification and Simulation Diagnostics
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("diagnostics_card"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Diagnostics & Simulation Toolset",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Simulate hardware faults or abrupt crashes during processing. This stores the active buffer in the cache folder so you can test recovery on next load.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    
                    Button(
                        onClick = { viewModel.simulateAppCrash() },
                        modifier = Modifier.fillMaxWidth().testTag("simulate_crash_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simulate Unexpected App Crash", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Custom Player Dialog
@Composable
fun PlaybackDialog(
    recording: Recording,
    onDismiss: () -> Unit
) {
    var isPlayingState by remember { mutableStateOf(true) }
    var mockPlayDuration by remember { mutableIntStateOf(0) }

    LaunchedEffect(isPlayingState) {
        if (isPlayingState) {
            while (mockPlayDuration < recording.durationSeconds) {
                delay(1000)
                mockPlayDuration++
            }
            isPlayingState = false
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = recording.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${recording.resolution} | ${recording.fileSize} | ${recording.format} stream container",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss Play")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Check if a real movie file exists
                val context = androidx.compose.ui.platform.LocalContext.current
                val baseDir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: context.filesDir
                val realFile = File(baseDir, recording.fileName)
                val hasRealFile = realFile.exists() && realFile.length() > 0

                // High fidelity player screen viewport
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(Color.Black, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasRealFile) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoPath(realFile.absolutePath)
                                    val mc = MediaController(ctx)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        // Pulsing dynamic canvas visual simulation representing a playing recording stream
                        val pulseScale = rememberInfiniteTransition(label = "").animateFloat(
                            initialValue = 0.95f,
                            targetValue = 1.05f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1500, easing = LinearEasing),
                                repeatMode = RepeatMode.Reverse
                            ), label = ""
                        )

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .scale(pulseScale.value)
                        ) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.Blue.copy(alpha = 0.25f), Color.Transparent),
                                    center = Offset(size.width / 2, size.height / 2),
                                    radius = size.width * 0.45f
                                )
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (isPlayingState) Icons.Default.RadioButtonChecked else Icons.Default.PlayArrow,
                                contentDescription = "Playing Indicator",
                                tint = if (isPlayingState) Color.Red else Color.White,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isPlayingState) "PLAYBACK IN PROGRESS..." else "REPLAY STILL TIMELINE",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Duration timeline sliding progress bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(java.util.Locale.getDefault(), "%02d:%02d", mockPlayDuration / 60, mockPlayDuration % 60),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = if (recording.durationSeconds > 0) mockPlayDuration.toFloat() / recording.durationSeconds.toFloat() else 0f,
                        onValueChange = { percent ->
                            mockPlayDuration = (percent * recording.durationSeconds).toInt()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = recording.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action playback triggers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { mockPlayDuration = (mockPlayDuration - 5).coerceAtLeast(0) }) {
                        Icon(Icons.Default.Replay5, contentDescription = "Rewind 5s", modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    FloatingActionButton(
                        onClick = { isPlayingState = !isPlayingState },
                        containerColor = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlayingState) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    IconButton(onClick = { mockPlayDuration = (mockPlayDuration + 5).coerceAtMost(recording.durationSeconds) }) {
                        Icon(Icons.Default.Forward5, contentDescription = "Skip 5s", modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

// Rapid transcode exporter dialog format selector
@Composable
fun ExportFormatDialog(
    recording: Recording,
    onDismiss: () -> Unit,
    onExportFormat: (String) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Transform,
                    contentDescription = "Export Format Option",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Quick Scale & Export Format",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Convert ${recording.fileName} into social-media direct sharing optimized wrappers. Select target container:",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Exporter row option selection
                listOf("MP4", "AVI", "MOV").forEach { target ->
                    Button(
                        onClick = { onExportFormat(target) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (recording.format == target) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            contentColor = if (recording.format == target) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondary
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Transcode into $target wrapper", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            if (recording.format == target) {
                                Text("(Preset)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Dismiss conversion settings")
                }
            }
        }
    }
}

@Composable
fun PresetManagerCard(
    viewModel: RecorderViewModel,
    settings: com.example.db.RecorderSettings
) {
    val customPresets by viewModel.customPresets.collectAsState()
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preset_manager_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Presets Manager",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "CONFIGURATION PRESETS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                }
                
                IconButton(
                    onClick = { showSaveDialog = true },
                    modifier = Modifier.size(32.dp).testTag("action_save_preset_trigger")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = "Save Current Config",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // System Presets
            Text(
                text = "System Profiles",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = Color.Gray),
                modifier = Modifier.padding(bottom = 6.dp)
            )
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                viewModel.systemPresets.forEach { preset ->
                    val isSelected = settings.resolution == preset.resolution && 
                                     settings.frameRate == preset.frameRate && 
                                     settings.bitrateMbps == preset.bitrateMbps
                    
                    OutlinedButton(
                        onClick = { viewModel.loadPreset(preset) },
                        modifier = Modifier.weight(1f).testTag("system_preset_${preset.name.lowercase().replace(" ", "_")}"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = preset.name,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${preset.resolution} • ${preset.frameRate}fps",
                                fontSize = 9.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }
            }
            
            // Custom Presets
            if (customPresets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "My Custom Presets",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = Color.Gray),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(customPresets) { preset ->
                        val isSelected = settings.resolution == preset.resolution && 
                                         settings.frameRate == preset.frameRate && 
                                         settings.bitrateMbps == preset.bitrateMbps
                        
                        Surface(
                            modifier = Modifier
                                .testTag("custom_preset_${preset.name.lowercase().replace(" ", "_")}")
                                .clickable { viewModel.loadPreset(preset) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column {
                                    Text(
                                        text = preset.name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${preset.resolution} • ${preset.bitrateMbps} Mbps",
                                        fontSize = 9.sp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f) else Color.Gray
                                    )
                                }
                                
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Delete preset",
                                    tint = Color.Gray,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { viewModel.deleteCustomPreset(preset) }
                                        .testTag("delete_preset_${preset.name.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    
    // Save Preset Dialog
    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (presetNameInput.isNotBlank()) {
                            viewModel.saveCurrentAsCustomPreset(presetNameInput)
                            presetNameInput = ""
                            showSaveDialog = false
                        }
                    },
                    modifier = Modifier.testTag("dialog_confirm_save")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSaveDialog = false }
                ) {
                    Text("Cancel")
                }
            },
            title = {
                Text("Save Current Configuration")
            },
            text = {
                Column {
                    Text("Enter a unique profile name for this preset (${settings.resolution}, ${settings.frameRate} FPS, ${settings.bitrateMbps} Mbps):", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = presetNameInput,
                        onValueChange = { presetNameInput = it },
                        placeholder = { Text("e.g. Cinema 4K") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("dialog_preset_name_input")
                    )
                }
            }
        )
    }
}

@Composable
fun CrashRecoveryCard(
    recording: RecoverableRecording,
    onRecover: () -> Unit,
    onDiscard: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("crash_recovery_card"),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFEF2F2)
        ),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, Color(0xFFFCA5A5))
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0xFFFEE2E2), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Interrupted capture warning",
                        tint = Color(0xFFEF4444)
                    )
                }
                Column {
                    Text(
                        text = "UNEXPECTED CRASH RECOVERY",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF991B1B)
                    )
                    val minutes = recording.durationSeconds / 60
                    val seconds = recording.durationSeconds % 60
                    val timeText = if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
                    Text(
                        text = "Recoverable recording found ($timeText, ${recording.resolution}, ${recording.bitrateMbps} Mbps)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF7F1D1D),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDiscard,
                    modifier = Modifier.testTag("recovery_discard_button"),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF991B1B))
                ) {
                    Text("Discard Buffer", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onRecover,
                    modifier = Modifier.testTag("recovery_action_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Recover Recording", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
