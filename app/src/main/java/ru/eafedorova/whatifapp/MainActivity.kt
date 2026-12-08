package ru.eafedorova.whatifapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import ru.eafedorova.whatifapp.data.ThemePreferences
import ru.eafedorova.whatifapp.notifications.NotificationScheduler
import ru.eafedorova.whatifapp.presentation.navigation.NavGraph
import ru.eafedorova.whatifapp.presentation.screens.SplashScreen
import ru.eafedorova.whatifapp.presentation.ui.theme.WhatIfAppTheme
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {

    companion object {
        private const val DAILY_QUESTION_NOTIFICATION_ID = 1
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()

        splashScreen.setKeepOnScreenCondition { false }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val themePrefs = ThemePreferences(this)

        lifecycleScope.launch {
            val hour = themePrefs.getReminderHour()
            val minute = themePrefs.getReminderMinute()
            val frequency = themePrefs.getReminderFrequency()
            val enabled = themePrefs.getNotificationsEnabled()

            val currentHash = "$frequency:$hour:$minute"
            val savedHash = themePrefs.getScheduleHash()

            if (enabled && currentHash != savedHash) {
                NotificationScheduler.schedule(this@MainActivity, frequency, hour, minute)
                themePrefs.setScheduleHash(currentHash)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }

        setContent {
            val context = this
            val themePrefs = remember { ThemePreferences(context) }
            val themeMode by themePrefs.themeFlow.collectAsState(initial = "system")

            val darkTheme = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            WhatIfAppTheme(darkTheme = darkTheme) {
                var showSplash by remember { mutableStateOf(true) }
                

                AnimatedContent(
                    targetState = showSplash,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(500)) togetherWith fadeOut(animationSpec = tween(500))
                    },
                    label = "SplashTransition"
                ) { isSplash ->
                    if (isSplash) {
                        SplashScreen(
                            darkTheme = darkTheme,
                            onAnimationFinished = { showSplash = false }
                        )
                    } else {
                        NavGraph()
                    }
                }
            }
        }
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dismissQuestionNotification()
    }

    override fun onResume() {
        super.onResume()
        dismissQuestionNotification()
    }

    private fun dismissQuestionNotification() {
        NotificationScheduler.dismissNotification(this)
    }
}