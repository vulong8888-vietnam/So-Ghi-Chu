package com.example.ghichu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ghichu.R

val LIGHT_NOTE_COLORS = listOf(0xFFFFCDD2, 0xFFFFE0B2, 0xFFFFF9C4, 0xFFC8E6C9, 0xFFBBDEFB, 0xFFE1BEE7, 0xFFF8BBD0)
private val dark = listOf(0xFF5C2B2E, 0xFF5C3D1E, 0xFF5C5A1E, 0xFF2E4B30, 0xFF1E3D5C, 0xFF4A2B5C, 0xFF5C2B45)

const val COLOR_COUNT = 7

/** index 0 (hoặc ngoài khoảng) = màu mặc định [fallback]. */
@Composable
fun noteColor(index: Int, fallback: Color): Color {
    if (index !in 1..COLOR_COUNT) return fallback
    return Color((if (isSystemInDarkTheme()) dark else LIGHT_NOTE_COLORS)[index - 1])
}

/** Hàng chọn màu, tự giãn đều theo bề rộng. */
@Composable
fun ColorRow(selected: Int, onSelect: (Int) -> Unit) {
    val textColor = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        for (i in 0..COLOR_COUNT) {
            val c = noteColor(i, MaterialTheme.colorScheme.surfaceVariant)
            val desc = stringResource(R.string.color_n, i)
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(c)
                    .clickable { onSelect(i) }
                    .semantics { contentDescription = desc },
                contentAlignment = Alignment.Center
            ) {
                if (i == selected) Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = textColor)
            }
        }
    }
}
