package ru.eafedorova.whatifapp.presentation.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.eafedorova.whatifapp.R
import ru.eafedorova.whatifapp.audio.VoicePlayer
import ru.eafedorova.whatifapp.audio.VoiceRecorder
import ru.eafedorova.whatifapp.data.Answer
import ru.eafedorova.whatifapp.data.Question
import ru.eafedorova.whatifapp.data.QuestionRepository
import ru.eafedorova.whatifapp.data.ThemePreferences
import ru.eafedorova.whatifapp.data.categories
import ru.eafedorova.whatifapp.presentation.components.SimpleSnackbar
import ru.eafedorova.whatifapp.presentation.ui.theme.customColors
import ru.eafedorova.whatifapp.presentation.ui.theme.labelCapsSmall
import java.io.File
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

private const val WAVE_BAR_COUNT = 20

private fun buildWaveTemplate(count: Int): List<Float> {
    require(count % 2 == 0) { "count должен быть чётным" }
    val half = count / 2
    val left = List(half) { i ->
        val t = i / (half - 1f)
        val envelope = sin(t * PI.toFloat() / 2f).pow(1.6f)
        val bumps = 0.22f * sin(t * PI.toFloat() * 6f)
        (0.08f + 0.85f * envelope + bumps).coerceIn(0.08f, 1f)
    }
    return left + left.reversed()
}

@RequiresApi(Build.VERSION_CODES.R)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnswerScreen(
    question: Question,
    onBack: () -> Unit,
    onStatsClick: () -> Unit,
    onSaveSuccess: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { QuestionRepository.create(context) }
    val scope = rememberCoroutineScope()

    val haptic = LocalHapticFeedback.current
    val themePrefs = remember { ThemePreferences(context) }
    var vibrationEnabled by remember { mutableStateOf(true) }

    var isSaving by remember { mutableStateOf(false) }
    var isPreparingToRecord by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }

    val recorder = remember { VoiceRecorder(context) }
    val player = remember { VoicePlayer() }

    var text by remember { mutableStateOf("") }
    var voiceFile by remember { mutableStateOf<File?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var hasRecordedAudio by remember { mutableStateOf(false) }

    var stoppedPosition by remember { mutableIntStateOf(-1) }

    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    var recordingTime by remember { mutableIntStateOf(0) }
    var amplitude by remember { mutableStateOf(List(WAVE_BAR_COUNT) { 0f }) }
    var finalAmplitude by remember { mutableStateOf(List(WAVE_BAR_COUNT) { 0.1f }) }

    var recordedFrames by remember { mutableStateOf<List<List<Float>>>(emptyList()) }

    var playingAmplitude by remember { mutableStateOf(List(WAVE_BAR_COUNT) { 0.1f }) }

    val waveTemplate = remember { buildWaveTemplate(WAVE_BAR_COUNT) }

    val snackbarHostState = remember { SnackbarHostState() }

    var snackbarIcon by remember { mutableStateOf<Painter?>(null) }
    val micIcon = painterResource(id = R.drawable.ic_microphone)
    val checkIcon = painterResource(id = R.drawable.ic_check)

    val playbackPosition by player.position.collectAsState()

    LaunchedEffect(Unit) {
        vibrationEnabled = themePrefs.getVibrationEnabled()
    }

    LaunchedEffect(isPlaying, playbackPosition) {
        if (isPlaying) {
            val frames = recordedFrames
            if (frames.isNotEmpty()) {
                val frameIndex = (playbackPosition / 100).coerceIn(0, frames.lastIndex)
                playingAmplitude = frames[frameIndex]
            } else {
                playingAmplitude = finalAmplitude
            }
        } else {
            playingAmplitude = finalAmplitude
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceFile = recorder.start()
            isRecording = true
            isPreparingToRecord = false
            hasRecordedAudio = false
        } else {
            isPreparingToRecord = false
            scope.launch {
                snackbarIcon = micIcon
                val job = launch {
                    snackbarHostState.showSnackbar("Разреши запись и говори")
                }
                delay(3000)
                job.cancel()
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
    }

    fun startRecording() {
        if (isRecording) return

        val hasPermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            try {
                voiceFile = recorder.start()
                isRecording = true
                isPreparingToRecord = false
                isPaused = false
                recordingTime = 0
                hasRecordedAudio = false
                recordedFrames = emptyList()
                amplitude = List(WAVE_BAR_COUNT) { 0f }
                stoppedPosition = -1
            } catch (e: Exception) {
                e.printStackTrace()
                scope.launch {
                    snackbarIcon = micIcon
                    val job = launch {
                        snackbarHostState.showSnackbar("Ошибка записи: ${e.message}")
                    }
                    delay(2000)
                    job.cancel()
                    snackbarHostState.currentSnackbarData?.dismiss()
                }
            }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun stopRecording() {
        finalAmplitude = amplitude
        val file = recorder.stop()
        voiceFile = file
        isRecording = false
        isPaused = false

        if (file != null && file.exists() && file.length() > 0L) {
            hasRecordedAudio = true
            stoppedPosition = -1
            isPreparingToRecord = false
        } else {
            voiceFile = null
            hasRecordedAudio = false
            recordingTime = 0
            amplitude = List(WAVE_BAR_COUNT) { 0f }
            recordedFrames = emptyList()
            isPreparingToRecord = true
        }
    }

    LaunchedEffect(isRecording, isPaused) {
        if (isRecording && !isPaused) {
            launch {
                while (isRecording && !isPaused) {
                    kotlinx.coroutines.delay(1000)
                    if (isRecording && !isPaused) recordingTime++
                }
            }

            launch {
                while (isRecording && !isPaused) {
                    kotlinx.coroutines.delay(100)
                    if (isRecording && !isPaused) {
                        val rawAmplitude = recorder.getAmplitude().toFloat()

                        val logAmp = if (rawAmplitude > 0f) {
                            (Math.log10(rawAmplitude.toDouble() + 1.0) / 2.8).toFloat()
                        } else {
                            0f
                        }
                        val normalized = logAmp.coerceIn(0f, 1.0f)

                        val noiseFloor = 0.08f
                        val gated = ((normalized - noiseFloor) / (1f - noiseFloor)).coerceIn(0f, 1f)

                        val baseWave: List<Float> = waveTemplate.map { shape ->
                            (shape * gated).coerceIn(0.08f, 1f)
                        }

                        val newAmplitude: List<Float> = amplitude.zip(baseWave) { old, new ->
                            old * 0.55f + new * 0.45f
                        }
                        amplitude = newAmplitude

                        if (recordedFrames.size < 3000) {
                            recordedFrames = recordedFrames + listOf(newAmplitude)
                        }
                    }
                }
            }
        }
    }

    val categoryLabel =
        categories.find { it.first == question.category }?.second ?: question.category
    val iconRes = when (question.category) {
        "philosophy" -> R.drawable.ic_cat_philosophy
        "incredible" -> R.drawable.ic_cat_incredible
        "superpower" -> R.drawable.ic_cat_superpower
        "money" -> R.drawable.ic_cat_money
        "funny" -> R.drawable.ic_cat_funny
        "relationships" -> R.drawable.ic_cat_relationships
        "dark" -> R.drawable.ic_cat_dark
        else -> R.drawable.ic_cat_all
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "ЧТО ЕСЛИ?",
                        style = MaterialTheme.typography.labelCapsSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        player.stop()
                        onBack()
                    }) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_back),
                            contentDescription = "Назад"
                        )
                    }
                },
                actions = {
                    Surface(
                        onClick = onStatsClick,
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .width(116.dp)
                            .height(44.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_stats),
                                contentDescription = "Статистика",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Статистика",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        snackbarHost = {
            SimpleSnackbar(
                snackbarHostState = snackbarHostState,
                icon = snackbarIcon
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_answer),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Твоя мысль",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Запиши или скажи",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = categoryLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 132.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = question.text,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(16.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (text.isNotBlank() || isRecording || isFocused) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                )
            ) {
                if (isRecording || isPreparingToRecord) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        IconButton(
                            onClick = {
                                if (isRecording) recorder.cancel()
                                isRecording = false
                                isPaused = false
                                isPreparingToRecord = false
                                hasRecordedAudio = false
                                voiceFile = null
                                finalAmplitude = List(WAVE_BAR_COUNT) { 0.1f }
                                recordedFrames = emptyList()
                                amplitude = List(WAVE_BAR_COUNT) { 0f }
                                stoppedPosition = -1
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Закрыть",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 24.dp, end = 24.dp, top = 44.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.weight(1f))

                            Box(
                                modifier = Modifier.height(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isRecording && !isPaused) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.customColors.attention)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "ИДЁТ ЗАПИСЬ",
                                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                            color = MaterialTheme.customColors.attention
                                        )
                                    }
                                } else if (isPaused) {
                                    Text(
                                        text = "ПАУЗА",
                                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = "ГОТОВ К ЗАПИСИ",
                                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Box(
                                modifier = Modifier.height(96.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = String.format("%02d:%02d", recordingTime / 60, recordingTime % 60),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isPaused) "Твоя мысль на паузе" else "Говори в своём ритме",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(Modifier.height(12.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                amplitude.forEach { amp ->
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight(if (isRecording) amp.coerceAtLeast(0.08f) else 0.15f)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }

                            Spacer(Modifier.weight(0.8f))

                            if (!isRecording && !isPaused && !hasRecordedAudio) {
                                Button(
                                    onClick = {
                                        if (vibrationEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        startRecording()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(
                                        painterResource(id = R.drawable.ic_microphone),
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Начать запись",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            } else if (isRecording || isPaused) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (isPaused) {
                                                recorder.resume()
                                                isPaused = false
                                            } else {
                                                recorder.pause()
                                                isPaused = true
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(56.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    ) {
                                        if (isPaused) {
                                            Text(
                                                "Продолжить",
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        } else {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Box(
                                                    Modifier
                                                        .size(4.dp, 16.dp)
                                                        .background(MaterialTheme.colorScheme.onSurface)
                                                )
                                                Box(
                                                    Modifier
                                                        .size(4.dp, 16.dp)
                                                        .background(MaterialTheme.colorScheme.onSurface)
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "Пауза",
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            stopRecording()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(56.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.onPrimary)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Стоп",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.weight(0.2f))
                        }
                    }
                } else if (voiceFile != null) {
                    val isStopped = !isPlaying && stoppedPosition >= 0

                    val displaySeconds = when {
                        isPlaying -> playbackPosition / 1000
                        isStopped -> stoppedPosition / 1000
                        else -> recordingTime
                    }

                    val headerText = when {
                        isPlaying -> "ПРОСЛУШИВАНИЕ"
                        isStopped -> "ЗАПИСЬ ОСТАНОВЛЕНА"
                        else -> "ЗАПИСЬ ЗАВЕРШЕНА"
                    }

                    val subtitleText = when {
                        isPlaying -> "Твоя мысль звучит"
                        isStopped -> "Мысль можно услышать снова"
                        else -> "Послушай, что получилось"
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        IconButton(
                            onClick = {
                                player.stop()
                                isPlaying = false
                                voiceFile?.delete()
                                voiceFile = null
                                hasRecordedAudio = false
                                finalAmplitude = List(WAVE_BAR_COUNT) { 0.1f }
                                recordedFrames = emptyList()
                                amplitude = List(WAVE_BAR_COUNT) { 0f }
                                stoppedPosition = -1
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Закрыть",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 24.dp, end = 24.dp, top = 44.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.weight(1f))

                            Box(
                                modifier = Modifier.height(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = headerText,
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            Box(
                                modifier = Modifier.height(96.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isPlaying || isStopped) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = String.format("%02d:%02d", displaySeconds / 60, displaySeconds % 60),
                                            style = MaterialTheme.typography.displayLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = String.format("%02d:%02d", recordingTime / 60, recordingTime % 60),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Text(
                                        text = String.format("%02d:%02d", recordingTime / 60, recordingTime % 60),
                                        style = MaterialTheme.typography.displayLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(Modifier.height(12.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val wave = if (isPlaying) playingAmplitude else finalAmplitude
                                wave.forEach { amp ->
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight(amp.coerceAtLeast(0.08f))
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }

                            Spacer(Modifier.weight(0.8f))

                            Button(
                                onClick = {
                                    if (isPlaying) {
                                        stoppedPosition = playbackPosition
                                        player.stop()
                                        isPlaying = false
                                    } else {
                                        val file = voiceFile
                                        if (file == null || !file.exists() || file.length() == 0L) {
                                            scope.launch {
                                                snackbarIcon = micIcon
                                                val job = launch {
                                                    snackbarHostState.showSnackbar("Запись не сохранилась, попробуй ещё раз")
                                                }
                                                delay(2500)
                                                job.cancel()
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                            }
                                        } else {
                                            stoppedPosition = -1
                                            isPlaying = true
                                            player.play(file.absolutePath) {
                                                stoppedPosition = -1
                                                isPlaying = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isPlaying) "Остановить" else "Прослушать",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Spacer(Modifier.weight(0.2f))
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Мои мысли",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Icon(
                                    painterResource(id = R.drawable.ic_pen),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            Box(modifier = Modifier.fillMaxSize()) {
                                if (text.isEmpty() && !isFocused) {
                                    Text(
                                        text = "Какая мысль приходит первой?\nНачни с неё ...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                androidx.compose.foundation.text.BasicTextField(
                                    value = text,
                                    onValueChange = { text = it },
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                    modifier = Modifier.fillMaxSize(),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(
                                        MaterialTheme.colorScheme.primary
                                    ),
                                    interactionSource = interactionSource
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isPreparingToRecord = true }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painterResource(id = R.drawable.ic_microphone),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Можно ответить голосом",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Нажми, чтобы начать",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (iconResHint, phrase) = when {
                    voiceFile != null -> R.drawable.ic_hint_voice to "Иногда проще сказать, чем написать"
                    text.isNotBlank() -> R.drawable.ic_hint_crystal to "Слово на экране — это застывшая мысль"
                    else -> R.drawable.ic_hint_free_circle to "Здесь не бывает правильных ответов"
                }

                Icon(
                    painter = painterResource(id = iconResHint),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.width(6.dp))

                Text(
                    text = phrase,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { showClearDialog = true },
                    enabled = (text.isNotBlank() || voiceFile != null) && !isRecording && !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
                    )
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_trash),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Очистить", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Button(
                    onClick = {
                        if (vibrationEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        scope.launch {
                            isSaving = true
                            repository.saveAnswer(
                                Answer(
                                    questionId = question.id,
                                    questionText = question.text,
                                    answerText = text.trim(),
                                    voicePath = voiceFile?.absolutePath,
                                    category = question.category
                                )
                            )

                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                snackbarIcon = checkIcon
                                val job = launch {
                                    snackbarHostState.showSnackbar("Твоя мысль сохранена")
                                }
                                delay(2000)
                                job.cancel()
                                snackbarHostState.currentSnackbarData?.dismiss()
                                onSaveSuccess()
                            }
                        }
                    },
                    enabled = (text.isNotBlank() || voiceFile != null) && !isRecording && !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
                    )
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Сохранить", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showClearDialog) {
        val isClearingVoice = isPreparingToRecord || isRecording || voiceFile != null

        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = if (isClearingVoice) "Убрать голос?" else "Убрать текст?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = if (isClearingVoice) {
                        "Останется только текст (если он есть). Голосовая мысль пропадёт"
                    } else {
                        "Останется только голос (если он есть). Текст пропадёт"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = { showClearDialog = false },
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text(
                            "Оставить",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }


                    Button(
                        onClick = {
                            if (isClearingVoice) {
                                if (isRecording) {
                                    recorder.cancel()
                                    isRecording = false
                                }
                                isPreparingToRecord = true
                                isPaused = false
                                recordingTime = 0
                                player.stop()
                                isPlaying = false
                                voiceFile?.delete()
                                voiceFile = null
                                hasRecordedAudio = false
                                finalAmplitude = List(WAVE_BAR_COUNT) { 0.1f }
                                recordedFrames = emptyList()
                                amplitude = List(WAVE_BAR_COUNT) { 0f }
                                stoppedPosition = -1
                            } else {
                                text = ""
                            }
                            showClearDialog = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.weight(1f).height(44.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            "Убрать",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp)
                        )
                    }
                }
            },
            dismissButton = {}
        )
    }
}