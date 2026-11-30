package ru.eafedorova.whatifapp.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.eafedorova.whatifapp.data.ThemePreferences

class BootReceiver : BroadcastReceiver() {

    private val tag = "BootReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(tag, "onReceive: action=${intent.action}")

        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pendingResult = goAsync()
            val scope = CoroutineScope(Dispatchers.IO)

            scope.launch {
                try {
                    val prefs = ThemePreferences(context)
                    val notificationsEnabled = prefs.getNotificationsEnabled()
                    Log.d(tag, "notificationsEnabled=$notificationsEnabled")

                    if (notificationsEnabled) {
                        val frequency = prefs.getReminderFrequency()
                        val hour = prefs.getReminderHour()
                        val minute = prefs.getReminderMinute()

                        Log.d(tag, "rescheduling: freq=$frequency, time=$hour:$minute")

                        NotificationScheduler.schedule(
                            context,
                            frequency,
                            hour,
                            minute
                        )
                    } else {
                        Log.d(tag, "SKIP: notifications disabled, not rescheduling")
                    }
                } catch (e: Exception) {
                    Log.e(tag, "error in BootReceiver", e)
                } finally {
                    pendingResult.finish()
                    Log.d(tag, "pendingResult.finish()")
                }
            }
        }
    }
}