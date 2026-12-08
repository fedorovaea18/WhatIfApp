package ru.eafedorova.whatifapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class QuestionRepository(
    private val db: AppDatabase,
    private val context: Context
) {

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val savedSeedVersion = prefs.getInt("seed_version", 0)

        if (savedSeedVersion < SEED_VERSION) {
            db.questionDao().deleteAll()
            db.questionDao().insertAll(
                seedQuestions.map { Question(text = it.text, category = it.category) }
            )
            prefs.edit().putInt("seed_version", SEED_VERSION).apply()
        }
    }

    suspend fun randomQuestion(categories: Set<String>? = null): Question? = withContext(Dispatchers.IO) {
        if (categories.isNullOrEmpty() || categories.contains("all")) {
            db.questionDao().getRandom()
        } else {
            db.questionDao().getRandomByCategories(categories.toList())
        }
    }

    suspend fun saveAnswer(answer: Answer) = withContext(Dispatchers.IO) {
        db.answerDao().insert(answer)
    }

    companion object {
        private const val SEED_VERSION = 5

        fun create(context: Context): QuestionRepository {
            return QuestionRepository(
                AppDatabase.getInstance(context),
                context.applicationContext
            )
        }
    }
}