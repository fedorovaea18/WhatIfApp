package ru.eafedorova.whatifapp.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.eafedorova.whatifapp.R
import ru.eafedorova.whatifapp.data.AppDatabase
import ru.eafedorova.whatifapp.data.StatsRepository
import ru.eafedorova.whatifapp.data.ThemePreferences
import ru.eafedorova.whatifapp.presentation.ui.theme.labelCapsSmall
import kotlin.math.min

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val iconRes: Int,
    val isUnlocked: Boolean,
    val progress: Int,
    val target: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementsScreen(onBack: () -> Unit ) {
    val context = LocalContext.current
    val repository = remember { StatsRepository.create(context) }
    val db = remember { AppDatabase.getInstance(context) }
    val themePrefs = remember { ThemePreferences(context) }

    var achievements by remember { mutableStateOf<List<Achievement>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val totalAnswers = repository.totalAnswers()
        val streak = repository.streak()
        val voiceAnswers = db.answerDao().getAllOnce().count { !it.voicePath.isNullOrBlank() }

        val unlocked = themePrefs.getUnlockedAchievements().toMutableSet()

        if (totalAnswers >= 1) unlocked.add("first_step")
        if (totalAnswers >= 10) unlocked.add("chapter_10")
        if (totalAnswers >= 50) unlocked.add("volume_50")
        if (streak >= 3) unlocked.add("streak_3")
        if (streak >= 7) unlocked.add("streak_7")
        if (voiceAnswers >= 1) unlocked.add("voice_1")

        unlocked.forEach { themePrefs.markAchievementUnlocked(it) }

        val list = listOf(
            Achievement(
                id = "first_step",
                title = "Тихий старт",
                description = "Напиши или скажи свою первую мысль",
                iconRes = R.drawable.ic_ach_start,
                isUnlocked = "first_step" in unlocked,
                progress = if ("first_step" in unlocked) 1 else min(totalAnswers, 1),
                target = 1
            ),
            Achievement(
                id = "chapter_10",
                title = "Первая глава",
                description = "Сохрани 10 мыслей в дневнике",
                iconRes = R.drawable.ic_ach_chapter,
                isUnlocked = "chapter_10" in unlocked,
                progress = if ("chapter_10" in unlocked) 10 else min(totalAnswers, 10),
                target = 10
            ),
            Achievement(
                id = "volume_50",
                title = "Том",
                description = "Ответь на 50 вопросов",
                iconRes = R.drawable.ic_ach_volume,
                isUnlocked = "volume_50" in unlocked,
                progress = if ("volume_50" in unlocked) 50 else min(totalAnswers, 50),
                target = 50
            ),
            Achievement(
                id = "streak_3",
                title = "Три шага",
                description = "Заходи и отвечай 3 дня подряд",
                iconRes = R.drawable.ic_ach_steps,
                isUnlocked = "streak_3" in unlocked,
                progress = if ("streak_3" in unlocked) 3 else min(streak, 3),
                target = 3
            ),
            Achievement(
                id = "streak_7",
                title = "Тихая неделя",
                description = "7 дней подряд с собой",
                iconRes = R.drawable.ic_ach_week,
                isUnlocked = "streak_7" in unlocked,
                progress = if ("streak_7" in unlocked) 7 else min(streak, 7),
                target = 7
            ),
            Achievement(
                id = "voice_1",
                title = "Сказано вслух",
                description = "Запиши свой первый голосовой ответ",
                iconRes = R.drawable.ic_ach_voice,
                isUnlocked = "voice_1" in unlocked,
                progress = if ("voice_1" in unlocked) 1 else min(voiceAnswers, 1),
                target = 1
            )
        )
        achievements = list
        loading = false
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
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_back),
                            contentDescription = "Назад"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        if (loading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_achievements),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Твои победы",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Маленькие шаги к большим мыслям",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(achievements) { achievement ->
                        AchievementCard(achievement)
                    }
                }
            }
        }
    }
}

@Composable
private fun AchievementCard(achievement: Achievement) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (achievement.isUnlocked) MaterialTheme.colorScheme.surfaceContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (achievement.isUnlocked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        )
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (achievement.isUnlocked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                contentAlignment = Alignment.Center
            ) {

                if (achievement.iconRes != 0) {
                    Icon(
                        painter = painterResource(id = achievement.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (achievement.isUnlocked) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "🏆",
                        fontSize = 24.sp
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = achievement.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (achievement.isUnlocked) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = achievement.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(achievement.progress.toFloat() / achievement.target.toFloat())
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (achievement.isUnlocked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.secondary
                                )
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "${achievement.progress}/${achievement.target}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}