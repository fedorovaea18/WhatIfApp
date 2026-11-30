package ru.eafedorova.whatifapp.notifications

import android.content.Context
import android.util.Log
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Calendar
import java.util.concurrent.TimeUnit

object NotificationScheduler {

    private const val WORK_NAME = "daily_question"
    private const val TAG = "NotificationScheduler"

    const val DAILY_QUESTION_NOTIFICATION_ID = 1

    fun scheduleNext(context: Context, frequency: String, hour: Int, minute: Int) {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_MONTH, 1)
            }

            when (frequency) {
                "weekdays" -> {
                    while (get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                        get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                    ) {
                        add(Calendar.DAY_OF_MONTH, 1)
                    }
                }
                "weekends" -> {
                    while (get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY &&
                        get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY
                    ) {
                        add(Calendar.DAY_OF_MONTH, 1)
                    }
                }
            }
        }

        val delay = (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)

        Log.d(TAG, "scheduleNext(): freq=$frequency, hour=$hour, minute=$minute")
        Log.d(TAG, "now=${now.time}, target=${target.time}, delayMs=$delay")

        val data = Data.Builder()
            .putString("frequency", frequency)
            .putInt("hour", hour)
            .putInt("minute", minute)
            .build()

        val request = OneTimeWorkRequestBuilder<DailyQuestionWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)

        Log.d(TAG, "enqueueUniqueWork(REPLACE) done")
    }

    fun schedule(context: Context, frequency: String, hour: Int, minute: Int) {
        scheduleNext(context, frequency, hour, minute)
    }

    fun cancelDailyQuestion(context: Context) {
        Log.d(TAG, "cancelDailyQuestion() called")
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        dismissNotification(context)
    }

    fun dismissNotification(context: Context) {
        androidx.core.app.NotificationManagerCompat.from(context)
            .cancel(DAILY_QUESTION_NOTIFICATION_ID)
        Log.d(TAG, "notification id=$DAILY_QUESTION_NOTIFICATION_ID cancelled")
    }
}