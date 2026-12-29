package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CodeLanguage
import com.example.data.DiagnosticSeverity
import com.example.ui.theme.CodeMateThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun LanguageBadge(
    language: CodeLanguage,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(language.badgeColor.copy(alpha = 0.16f))
            .border(1.dp, language.badgeColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = language.shortBadge,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            color = language.badgeColor,
        )
    }
}

@Composable
fun SeverityBadge(
    severity: DiagnosticSeverity,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    val (color, bg, label, icon) = when (severity) {
        DiagnosticSeverity.ERROR -> Quad(
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer,
            "ERROR",
            Icons.Rounded.ErrorOutline,
        )
        DiagnosticSeverity.WARNING -> Quad(
            syntax.warning,
            syntax.warningContainer,
            "WARN",
            Icons.Rounded.WarningAmber,
        )
        DiagnosticSeverity.INFO -> Quad(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            "HINT",
            Icons.Rounded.Info,
        )
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = color,
        )
    }
}

@Composable
fun ErrorCountDot(
    count: Int,
    hasError: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val syntax = CodeMateThemeTokens.syntax
    val bg = if (hasError) MaterialTheme.colorScheme.error else syntax.warning
    val fg = if (hasError) MaterialTheme.colorScheme.onError else Color(0xFF1F1600)
    val base = modifier
        .clip(CircleShape)
        .background(bg)
        .padding(horizontal = 6.dp, vertical = 2.dp)
    Box(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = fg,
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
