package ru.eafedorova.whatifapp.presentation.components

import androidx.compose.material3.SnackbarHostState
import ru.eafedorova.whatifapp.data.ThemePreferences

suspend fun showNewAchievements(
    snackbarHostState: SnackbarHostState,
    themePrefs: ThemePreferences,
    achievements: List<Triple<String, String, Boolean>>
) {
    val shown = themePrefs.getShownAchievements()
    for ((id, message, isUnlocked) in achievements) {
        if (isUnlocked && id !in shown) {
            snackbarHostState.showSnackbar(message)
            themePrefs.markAchievementShown(id)
            //break
        }
    }
}