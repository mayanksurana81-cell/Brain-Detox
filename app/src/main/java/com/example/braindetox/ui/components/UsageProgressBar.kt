package com.example.braindetox.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun UsageProgressBar(usedMinutes: Int, limitMinutes: Int, modifier: Modifier = Modifier) {
    val progress = if (limitMinutes > 0) {
        (usedMinutes.toFloat() / limitMinutes).coerceIn(0f, 1f)
    } else 0f
    LinearProgressIndicator(
        progress = { progress },
        modifier = modifier.fillMaxWidth().height(8.dp),
        color = when {
            progress >= 1f -> MaterialTheme.colorScheme.error
            progress >= 0.75f -> com.example.braindetox.ui.theme.WarningOrange
            else -> MaterialTheme.colorScheme.primary
        },
        trackColor = MaterialTheme.colorScheme.surfaceVariant
    )
}
