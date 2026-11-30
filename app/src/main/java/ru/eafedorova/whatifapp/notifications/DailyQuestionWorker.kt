package ru.eafedorova.whatifapp.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.graphics.toColorInt
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ru.eafedorova.whatifapp.MainActivity
import ru.eafedorova.whatifapp.R
import ru.eafedorova.whatifapp.data.AppDatabase
import ru.eafedorova.whatifapp.data.ThemePreferences
import java.util.Calendar

class DailyQuestionWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val tag = "DailyQuestionWorker"

    override suspend fun doWork(): Result {
        Log.d(tag, "doWork() STARTED at ${System.currentTimeMillis()}")

        val prefs = ThemePreferences(applicationContext)

        val enabled = prefs.getNotificationsEnabled()
        Log.d(tag, "notificationsEnabled=$enabled")
        if (!enabled) {
            Log.d(tag, "SKIP: notifications disabled")
            return Result.success()
        }

        val frequency = inputData.getString("frequency")
            ?: prefs.getReminderFrequency()
        val hour = inputData.getInt("hour", prefs.getReminderHour())
        val minute = inputData.getInt("minute", prefs.getReminderMinute())

        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        Log.d(tag, "frequency=$frequency, today(DAY_OF_WEEK)=$today, time=$hour:$minute")

        NotificationScheduler.scheduleNext(applicationContext, frequency, hour, minute)

        if (frequency == "weekdays") {
            if (today == Calendar.SATURDAY || today == Calendar.SUNDAY) {
                Log.d(tag, "SKIP: weekdays filter, today is weekend")
                return Result.success()
            }
        }

        if (frequency == "weekends") {
            if (today != Calendar.SATURDAY && today != Calendar.SUNDAY) {
                Log.d(tag, "SKIP: weekends filter, today is weekday")
                return Result.success()
            }
        }

        val db = AppDatabase.getInstance(applicationContext)
        val question = db.questionDao().getRandom()
        val questionText = question?.text ?: "Что если...?"
        Log.d(tag, "question loaded: ${questionText.take(30)}...")

        showNotification(applicationContext, questionText)

        Log.d(tag, "doWork() FINISHED")
        return Result.success()
    }

    private fun showNotification(context: Context, questionText: String) {
        val channelId = "daily_question"
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Минута для себя",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Тихое напоминание о новом вопросе"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(
                android.graphics.BitmapFactory.decodeResource(
                    context.resources,
                    R.drawable.ic_logo
                )
            )
            .setContentTitle("Пять минут с собой")
            .setContentText("Новый вопрос ждёт тебя.\nЧто если...")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Новый вопрос ждёт тебя.\nЧто если...")
            )
            .setColor("#FFF7F1E7".toColorInt())
            .setContentIntent(pendingIntent)
            .addAction(0, "Открыть", pendingIntent)
            .setAutoCancel(true)
            .build()

        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        Log.d(tag, "POST_NOTIFICATIONS granted=$granted")

        if (granted) {
            notificationManager.notify(
                NotificationScheduler.DAILY_QUESTION_NOTIFICATION_ID,
                notification
            )
            Log.d(tag, "notification notify(${NotificationScheduler.DAILY_QUESTION_NOTIFICATION_ID}) called")
        } else {
            Log.d(tag, "SKIP notify: permission NOT granted")
        }
    }
}