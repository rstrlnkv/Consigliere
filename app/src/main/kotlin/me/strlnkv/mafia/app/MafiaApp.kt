package me.strlnkv.mafia.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import me.strlnkv.mafia.data.MafiaData

/**
 * Корень Compose-дерева. Настоящих экранов ещё нет — они приходят с Task 4 (`AppState`,
 * `Screen`, ширма). Пока это пустая тёмная поверхность: первое доказательство, что тулчейн
 * от Gradle до кадра на эмуляторе работает целиком.
 */
@Composable
fun MafiaApp(data: MafiaData) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // Экраны появляются начиная с Task 4.
    }
}
