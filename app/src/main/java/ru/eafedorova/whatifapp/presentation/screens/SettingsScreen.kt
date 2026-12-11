package ru.eafedorova.whatifapp.presentation.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.eafedorova.whatifapp.R
import ru.eafedorova.whatifapp.audio.VoicePlayer
import ru.eafedorova.whatifapp.data.AppDatabase
import ru.eafedorova.whatifapp.data.ThemePreferences
import ru.eafedorova.whatifapp.notifications.NotificationScheduler
import ru.eafedorova.whatifapp.presentation.components.Footer
import ru.eafedorova.whatifapp.presentation.ui.theme.customColors
import ru.eafedorova.whatifapp.presentation.ui.theme.labelCapsSmall
import java.io.File


private data class NotificationStatus(
    val permissionGranted: Boolean,
    val channelEnabled: Boolean
) {
    val canShow: Boolean get() = permissionGranted && channelEnabled
}

private fun readNotificationStatus(context: Context): NotificationStatus {
    val permissionGranted =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

    val channelOn =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as android.app.NotificationManager
            val channel = nm.getNotificationChannel("daily_question")
            channel == null ||
                    channel.importance != android.app.NotificationManager.IMPORTANCE_NONE
        } else true

    return NotificationStatus(permissionGranted, channelOn)
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePrefs = remember { ThemePreferences(context) }
    val db = remember { AppDatabase.getInstance(context) }

    var vibrationEnabled by remember { mutableStateOf(true) }
    var notificationsEnabled by remember { mutableStateOf(false) }
    var reminderHour by remember { mutableIntStateOf(19) }
    var reminderMinute by remember { mutableIntStateOf(0) }
    var reminderFrequency by remember { mutableStateOf("daily") }

    val player = remember { VoicePlayer() }

    var notificationsPermissionGranted by remember { mutableStateOf(false) }
    var channelEnabled by remember { mutableStateOf(true) }
    val canShowNotifications = notificationsPermissionGranted && channelEnabled

    var awaitingPermission by remember { mutableStateOf(false) }

    var textAnswersCount by remember { mutableIntStateOf(0) }
    var voiceAnswersCount by remember { mutableIntStateOf(0) }

    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteTextDialog by remember { mutableStateOf(false) }
    var showDeleteVoiceDialog by remember { mutableStateOf(false) }

    val currentTheme by themePrefs.themeFlow.collectAsState(initial = "system")

    val currentNotificationsEnabled by rememberUpdatedState(notificationsEnabled)
    val currentFrequency by rememberUpdatedState(reminderFrequency)
    val currentHour by rememberUpdatedState(reminderHour)
    val currentMinute by rememberUpdatedState(reminderMinute)

    fun refreshNotificationStatus(): NotificationStatus {
        val status = readNotificationStatus(context)
        notificationsPermissionGranted = status.permissionGranted
        channelEnabled = status.channelEnabled
        return status
    }

    fun applyNotificationsEnabled(enabled: Boolean) {
        notificationsEnabled = enabled
        scope.launch {
            themePrefs.setNotificationsEnabled(enabled)
            val status = readNotificationStatus(context)
            notificationsPermissionGranted = status.permissionGranted
            channelEnabled = status.channelEnabled
            if (enabled && status.canShow) {
                NotificationScheduler.schedule(
                    context,
                    currentFrequency,
                    currentHour,
                    currentMinute
                )
            } else {
                NotificationScheduler.cancelDailyQuestion(context)
            }
        }
    }

    fun rescheduleIfPossible() {
        scope.launch {
            val status = readNotificationStatus(context)
            notificationsPermissionGranted = status.permissionGranted
            channelEnabled = status.channelEnabled
            if (currentNotificationsEnabled && status.canShow) {
                NotificationScheduler.schedule(
                    context,
                    currentFrequency,
                    currentHour,
                    currentMinute
                )
            }
        }
    }

    fun openNotificationSettings() {
        runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }
            }
            context.startActivity(intent)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        awaitingPermission = false
        val status = refreshNotificationStatus()
        if (status.canShow) {
            applyNotificationsEnabled(true)
        } else {
            applyNotificationsEnabled(false)
        }
    }

    LaunchedEffect(Unit) {
        vibrationEnabled = themePrefs.getVibrationEnabled()
        notificationsEnabled = themePrefs.getNotificationsEnabled()
        reminderHour = themePrefs.getReminderHour()
        reminderMinute = themePrefs.getReminderMinute()
        reminderFrequency = themePrefs.getReminderFrequency()

        val allAnswers = db.answerDao().getAll().first()
        textAnswersCount = allAnswers.count { it.answerText.isNotBlank() }
        voiceAnswersCount = allAnswers.count { !it.voicePath.isNullOrBlank() }

        val status = refreshNotificationStatus()
        if (notificationsEnabled && !status.canShow) {
            applyNotificationsEnabled(false)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val status = refreshNotificationStatus()
                when {
                    awaitingPermission && status.canShow -> {
                        awaitingPermission = false
                        applyNotificationsEnabled(true)
                    }
                    currentNotificationsEnabled && !status.canShow -> {
                        awaitingPermission = false
                        applyNotificationsEnabled(false)
                    }
                    currentNotificationsEnabled && status.canShow -> {
                        rescheduleIfPossible()
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_settings),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Настройки",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Сделай это место своим",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))

                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    SettingsSection(title = "Атмосфера") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeButton(
                                label = "Светлая",
                                value = "light",
                                currentTheme = currentTheme,
                                modifier = Modifier.weight(1f)
                            ) { scope.launch { themePrefs.setTheme("light") } }

                            ThemeButton(
                                label = "Тёмная",
                                value = "dark",
                                currentTheme = currentTheme,
                                modifier = Modifier.weight(1f)
                            ) { scope.launch { themePrefs.setTheme("dark") } }

                            ThemeButton(
                                label = "Системная",
                                value = "system",
                                currentTheme = currentTheme,
                                modifier = Modifier.weight(1f)
                            ) { scope.launch { themePrefs.setTheme("system") } }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    SettingsSection(title = "Прикосновения") {
                        SettingsSwitchRow(
                            title = "Виброотклик",
                            subtitle = "Лёгкая вибрация при нажатии",
                            checked = vibrationEnabled,
                            onCheckedChange = { isEnabled ->
                                vibrationEnabled = isEnabled
                                scope.launch { themePrefs.setVibrationEnabled(isEnabled) }
                            },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    SettingsSection(title = "Ритм") {
                        SettingsSwitchRow(
                            title = "Минута для себя",
                            subtitle = "Тихое напоминание о новом вопросе",
                            checked = notificationsEnabled,
                            onCheckedChange = { isEnabled ->
                                if (!isEnabled) {
                                    awaitingPermission = false
                                    applyNotificationsEnabled(false)
                                } else {
                                    notificationsEnabled = true
                                    val status = refreshNotificationStatus()
                                    when {
                                        status.canShow -> {
                                            applyNotificationsEnabled(true)
                                        }

                                        !status.channelEnabled -> {
                                            applyNotificationsEnabled(false)
                                        }

                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                !status.permissionGranted -> {
                                            awaitingPermission = true
                                            permissionLauncher.launch(
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        }

                                        else -> applyNotificationsEnabled(true)
                                    }
                                }
                            }
                        )

                        if (notificationsEnabled) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            )
                            Spacer(Modifier.height(12.dp))

                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    text = "Как часто напоминать?",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "daily" to "Каждый день",
                                        "weekdays" to "По будням",
                                        "weekends" to "По выходным"
                                    ).forEach { (key, label) ->
                                        val isSelected = reminderFrequency == key

                                        Button(
                                            onClick = {
                                                reminderFrequency = key
                                                scope.launch {
                                                    themePrefs.setReminderFrequency(key)
                                                    if (currentNotificationsEnabled) {
                                                        val s = readNotificationStatus(context)
                                                        notificationsPermissionGranted =
                                                            s.permissionGranted
                                                        channelEnabled = s.channelEnabled
                                                        if (s.canShow) {
                                                            NotificationScheduler.schedule(
                                                                context,
                                                                key,
                                                                currentHour,
                                                                currentMinute
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSelected)
                                                    MaterialTheme.colorScheme.primary
                                                else
                                                    MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = if (isSelected)
                                                    MaterialTheme.colorScheme.onPrimary
                                                else
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 13.sp
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { showTimePicker = true }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Когда напомнить?",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatTime(reminderHour, reminderMinute),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = androidx.compose.material.icons.Icons.Default.KeyboardArrowRight,
                                        contentDescription = "Изменить время",
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }


                        if (!canShowNotifications) {
                            Spacer(Modifier.height(12.dp))
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Default.NotificationsOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Уведомления отключены",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }

                                    Spacer(Modifier.height(4.dp))

                                    Text(
                                        text = "Разреши доступ в настройках, чтобы они заработали.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                awaitingPermission = true
                                                openNotificationSettings()
                                            }
                                            .padding(vertical = 4.dp, horizontal = 0.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Разрешить",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Default.KeyboardArrowRight,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    SettingsSection(title = "Следы") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Мысли текстом",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (textAnswersCount > 0) {
                                        "$textAnswersCount ${pluralizeAnswers(textAnswersCount)}"
                                    } else {
                                        "Пока нет записей"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { showDeleteTextDialog = true }) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_trash),
                                    contentDescription = "Удалить текстовые мысли",
                                    tint = MaterialTheme.customColors.attention
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Мысли голосом",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (voiceAnswersCount > 0) {
                                        "$voiceAnswersCount ${pluralizeVoices(voiceAnswersCount)}"
                                    } else {
                                        "Пока нет записей"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { showDeleteVoiceDialog = true }) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_trash),
                                    contentDescription = "Удалить голосовые мысли",
                                    tint = MaterialTheme.customColors.attention
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Footer {
                Text(
                    text = "Что если?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Версия 1.0.0",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showTimePicker) {
        CustomTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                reminderHour = h
                reminderMinute = m
                showTimePicker = false
                scope.launch {
                    themePrefs.setReminderTime(reminderHour, reminderMinute)
                    if (currentNotificationsEnabled) {
                        val s = readNotificationStatus(context)
                        notificationsPermissionGranted = s.permissionGranted
                        channelEnabled = s.channelEnabled
                        if (s.canShow) {
                            NotificationScheduler.schedule(
                                context,
                                currentFrequency,
                                h,
                                m
                            )
                        }
                    }
                }
            }
        )
    }

    if (showDeleteTextDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteTextDialog = false },
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Убрать все текстовые мысли?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Они исчезнут навсегда. Освободится место для новых",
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
                        onClick = { showDeleteTextDialog = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            "Оставить",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                player.stop()
                                val textAnswers = db.answerDao().getAllOnce()
                                    .filter { it.answerText.isNotBlank() }
                                textAnswers.forEach { answer ->
                                    answer.voicePath?.let { path ->
                                        runCatching { File(path).delete() }
                                    }
                                }
                                db.answerDao().deleteTextAnswers()
                                textAnswersCount = 0
                                showDeleteTextDialog = false
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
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

    if (showDeleteVoiceDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteVoiceDialog = false },
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 400.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Убрать все голосовые мысли?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Они исчезнут навсегда. Освободится место для новых",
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
                        onClick = { showDeleteVoiceDialog = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            "Оставить",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                player.stop()
                                val voiceAnswers = db.answerDao().getVoiceAnswers()
                                voiceAnswers.forEach { answer ->
                                    answer.voicePath?.let { path ->
                                        runCatching { File(path).delete() }
                                    }
                                }
                                db.answerDao().deleteVoiceAnswers()
                                voiceAnswersCount = 0
                                showDeleteVoiceDialog = false
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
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


private fun pluralizeAnswers(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    return when {
        mod100 in 11..19 -> "ответов"
        mod10 == 1 -> "ответ"
        mod10 in 2..4 -> "ответа"
        else -> "ответов"
    }
}

private fun pluralizeVoices(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    return when {
        mod100 in 11..19 -> "записей"
        mod10 == 1 -> "запись"
        mod10 in 2..4 -> "записи"
        else -> "записей"
    }
}

private fun formatTime(hour: Int, minute: Int): String {
    return String.format("%02d:%02d", hour, minute)
}

@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(16.dp))

            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))

        CompactSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ThemeButton(
    label: String,
    value: String,
    currentTheme: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isSelected = value == currentTheme
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSecondaryContainer
        ),
        border = null,
        contentPadding = PaddingValues(0.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}


@Composable
fun CompactSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val trackWidth = 44.dp
    val trackHeight = 26.dp
    val thumbSize = 20.dp
    val padding = 3.dp

    val onTrackColor = MaterialTheme.colorScheme.primary
    val onThumbColor = MaterialTheme.colorScheme.onPrimary

    val offTrackColor = MaterialTheme.colorScheme.secondaryContainer
    val offThumbColor = MaterialTheme.colorScheme.onSurfaceVariant

    val borderColor = if (checked) Color.Transparent else MaterialTheme.colorScheme.onSurfaceVariant

    val thumbOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - thumbSize - padding else padding,
        animationSpec = tween(durationMillis = 200),
        label = "thumbOffset"
    )

    val currentTrackColor by animateColorAsState(
        targetValue = if (checked) onTrackColor else offTrackColor,
        animationSpec = tween(durationMillis = 200),
        label = "trackColor"
    )

    val currentThumbColor by animateColorAsState(
        targetValue = if (checked) onThumbColor else offThumbColor,
        animationSpec = tween(durationMillis = 200),
        label = "thumbColor"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp),
                onClick = { onCheckedChange?.invoke(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(currentTrackColor)
                .border(
                    width = 1.dp,
                    color = borderColor,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(currentThumbColor)
            )
        }
    }
}

@Composable
fun CustomTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var hourText by remember { mutableStateOf("") }
    var minuteText by remember { mutableStateOf("") }

    val hourFocusRequester = remember { FocusRequester() }
    val minuteFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        hourFocusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 400.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Выбери удобное время",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = hourText,
                    onValueChange = { newText ->
                        if (newText.length <= 2 && newText.all { it.isDigit() }) {
                            val num = newText.toIntOrNull()
                            if (num == null || num <= 23) {
                                hourText = newText
                                if (newText.length == 2) {
                                    minuteFocusRequester.requestFocus()
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .width(72.dp)
                        .focusRequester(hourFocusRequester),
                    textStyle = LocalTextStyle.current.copy(
                        textAlign = TextAlign.Center,
                        fontSize = 24.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    placeholder = {
                        Text(
                            String.format("%02d", initialHour),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            style = LocalTextStyle.current.copy(
                                fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    )
                )

                Text(
                    " : ",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = minuteText,
                    onValueChange = { newText ->
                        if (newText.length <= 2 && newText.all { it.isDigit() }) {
                            val num = newText.toIntOrNull()
                            if (num == null || num <= 59) {
                                minuteText = newText
                            }
                        }
                    },
                    modifier = Modifier
                        .width(72.dp)
                        .focusRequester(minuteFocusRequester),
                    textStyle = LocalTextStyle.current.copy(
                        textAlign = TextAlign.Center,
                        fontSize = 24.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    placeholder = {
                        Text(
                            String.format("%02d", initialMinute),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            style = LocalTextStyle.current.copy(
                                fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    )
                )
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text(
                        "Отмена",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                Button(
                    onClick = {
                        val h = hourText.toIntOrNull() ?: initialHour
                        val m = minuteText.toIntOrNull() ?: initialMinute
                        onConfirm(h, m)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        "Готово",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp)
                    )
                }
            }
        },
        dismissButton = {}
    )
}