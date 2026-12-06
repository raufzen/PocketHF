package com.localhf.chat.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localhf.chat.ui.theme.BuiltInPocketThemes
import com.localhf.chat.ui.theme.PocketThemeSpec

@Composable
fun ThemeGallery(
    cardBg: Color,
    themeMode: String,
    lightThemeId: String,
    darkThemeId: String,
    onSetThemeMode: (String) -> Unit,
    onSelectTheme: (id: String, isDark: Boolean) -> Unit
) {
    val lightThemes = BuiltInPocketThemes.all.filter { !it.dark }
    val darkThemes = BuiltInPocketThemes.all.filter { it.dark }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Color Mode",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ModeCard("LIGHT", "Light", Icons.Default.LightMode, themeMode == "LIGHT", cardBg, Modifier.weight(1f)) {
                onSetThemeMode("LIGHT")
            }
            ModeCard("DARK", "Dark", Icons.Default.DarkMode, themeMode == "DARK", cardBg, Modifier.weight(1f)) {
                onSetThemeMode("DARK")
            }
            ModeCard("SYSTEM", "Auto", Icons.Default.BrightnessAuto, themeMode == "SYSTEM", cardBg, Modifier.weight(1f)) {
                onSetThemeMode("SYSTEM")
            }
        }

        Spacer(Modifier.height(4.dp))
        GalleryHeader("Dark Themes", "Used in Dark Mode and when system is dark")
        ThemeGrid(darkThemes, darkThemeId, cardBg) { spec ->
            onSelectTheme(spec.id, true)
            if (themeMode == "LIGHT") onSetThemeMode("DARK")
        }

        Spacer(Modifier.height(4.dp))
        GalleryHeader("Light Themes", "Used in Light Mode and when system is light")
        ThemeGrid(lightThemes, lightThemeId, cardBg) { spec ->
            onSelectTheme(spec.id, false)
            if (themeMode == "DARK") onSetThemeMode("LIGHT")
        }
    }
}

@Composable
private fun ModeCard(
    mode: String,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    cardBg: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.14f) else cardBg)
            .border(
                width = if (selected) 1.8.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                shape = shape
            )
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = mode,
            tint = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun GalleryHeader(title: String, hint: String) {
    Column {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(hint, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}

@Composable
private fun ThemeGrid(
    themes: List<PocketThemeSpec>,
    selectedId: String,
    cardBg: Color,
    onPick: (PocketThemeSpec) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        themes.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { t ->
                    ThemePreviewCard(t, t.id == selectedId, cardBg, Modifier.weight(1f)) { onPick(t) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    spec: PocketThemeSpec,
    selected: Boolean,
    cardBg: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val c = spec.colors
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(cardBg)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                shape = shape
            )
            .clickable { onClick() }
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(84.dp)
                .background(c.background)
                .padding(8.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth(0.72f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.card)
                    .padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(RoundedCornerShape(50)).background(c.onBackground))
                Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(RoundedCornerShape(50)).background(c.textSecondary))
                Box(Modifier.width(30.dp).height(10.dp).clip(RoundedCornerShape(50)).background(c.primary))
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .width(34.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(c.userBubble)
            )
            Row(Modifier.align(Alignment.BottomStart), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(c.codeBg)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(c.syntaxKeyword, c.syntaxString, c.syntaxFunction).forEach { col ->
                        Box(Modifier.width(9.dp).height(3.dp).clip(RoundedCornerShape(50)).background(col))
                    }
                }
                Spacer(Modifier.width(6.dp))
                listOf(c.success, c.warning, c.danger, c.info).forEach { col ->
                    Box(Modifier.padding(end = 3.dp).size(7.dp).clip(CircleShape).background(col))
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = spec.about,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
