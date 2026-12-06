package com.localhf.chat.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class PocketColors(
    val isDark: Boolean,
    val primary: Color,
    val secondary: Color,
    val background: Color,
    val surface: Color,
    val card: Color,
    val onBackground: Color,
    val textSecondary: Color,
    val userBubble: Color,
    val thinkingBg: Color,
    val codeBg: Color,
    val codeText: Color,
    val border: Color,
    val fill: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    val accentAlt: Color,
    val syntaxKeyword: Color,
    val syntaxString: Color,
    val syntaxNumber: Color,
    val syntaxComment: Color,
    val syntaxFunction: Color
) {
    val accent: Color get() = primary
    val onAccent: Color get() = Color.White
    val textPrimary: Color get() = onBackground
    val textMuted: Color get() = textSecondary
    val surfaceVariant: Color get() = card
    val codeBackground: Color get() = codeBg
}

@Immutable
data class PocketThemeSpec(
    val id: String,
    val name: String,
    val about: String,
    val dark: Boolean,
    val colors: PocketColors,
    val colorScheme: ColorScheme
)

object BuiltInPocketThemes {

    private fun makeDarkTheme(
        id: String,
        name: String,
        about: String,
        primary: Long,
        secondary: Long,
        tertiary: Long,
        background: Long,
        surface: Long,
        card: Long,
        surfaceVariant: Long,
        userBubble: Long,
        thinkingBg: Long,
        codeBg: Long,
        border: Long,
        success: Long = 0xFF23A55A,
        warning: Long = 0xFFF0B232,
        danger: Long = 0xFFF23F43,
        info: Long = 0xFF00A8FC,
        accentAlt: Long = 0xFFA78BFA
    ): PocketThemeSpec {
        val pc = PocketColors(
            isDark = true,
            primary = Color(primary),
            secondary = Color(secondary),
            background = Color(background),
            surface = Color(surface),
            card = Color(card),
            onBackground = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFA8AAB4),
            userBubble = Color(userBubble),
            thinkingBg = Color(thinkingBg),
            codeBg = Color(codeBg),
            codeText = Color(0xFFF3F4F6),
            border = Color(border),
            fill = Color(surfaceVariant),
            success = Color(success),
            warning = Color(warning),
            danger = Color(danger),
            info = Color(info),
            accentAlt = Color(accentAlt),
            syntaxKeyword = Color(0xFFC678DD),
            syntaxString = Color(0xFF98C379),
            syntaxNumber = Color(0xFFD19A66),
            syntaxComment = Color(0xFF7F848E),
            syntaxFunction = Color(0xFF61AFEF)
        )
        val scheme = darkColorScheme(
            primary = Color(primary),
            onPrimary = Color.White,
            primaryContainer = Color(primary).copy(alpha = 0.22f),
            onPrimaryContainer = Color(0xFFF5F5F7),
            secondary = Color(secondary),
            onSecondary = Color.White,
            secondaryContainer = Color(secondary).copy(alpha = 0.20f),
            onSecondaryContainer = Color(0xFFE2E8F0),
            tertiary = Color(tertiary),
            onTertiary = Color(0xFF031914),
            background = Color(background),
            onBackground = Color(0xFFF5F5F7),
            surface = Color(surface),
            onSurface = Color(0xFFF5F5F7),
            surfaceVariant = Color(surfaceVariant),
            onSurfaceVariant = Color(0xFFA8AAB4),
            outline = Color(border),
            error = Color(danger),
            errorContainer = Color(danger).copy(alpha = 0.18f),
            onErrorContainer = Color(0xFFFFB4AB)
        )
        return PocketThemeSpec(id, name, about, true, pc, scheme)
    }

    private fun makeLightTheme(
        id: String,
        name: String,
        about: String,
        primary: Long,
        secondary: Long,
        tertiary: Long,
        background: Long,
        card: Long,
        userBubble: Long,
        thinkingBg: Long,
        border: Long
    ): PocketThemeSpec {
        val pc = PocketColors(
            isDark = false,
            primary = Color(primary),
            secondary = Color(secondary),
            background = Color(background),
            surface = Color(background),
            card = Color(card),
            onBackground = Color(0xFF1C1917),
            textSecondary = Color(0xFF78716C),
            userBubble = Color(userBubble),
            thinkingBg = Color(thinkingBg),
            codeBg = Color(0xFF1E1E1C),
            codeText = Color(0xFFF5F5F4),
            border = Color(border),
            fill = Color(0xFFF3F4F6),
            success = Color(0xFF16A34A),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626),
            info = Color(0xFF3B82F6),
            accentAlt = Color(0xFF8B5CF6),
            syntaxKeyword = Color(0xFFC678DD),
            syntaxString = Color(0xFF98C379),
            syntaxNumber = Color(0xFFD19A66),
            syntaxComment = Color(0xFF7F848E),
            syntaxFunction = Color(0xFF61AFEF)
        )
        val scheme = lightColorScheme(
            primary = Color(primary),
            onPrimary = Color.White,
            primaryContainer = Color(primary).copy(alpha = 0.14f),
            onPrimaryContainer = Color(0xFF1C1917),
            secondary = Color(secondary),
            onSecondary = Color.White,
            secondaryContainer = Color(secondary).copy(alpha = 0.14f),
            onSecondaryContainer = Color(0xFF0F172A),
            tertiary = Color(tertiary),
            onTertiary = Color.White,
            background = Color(background),
            onBackground = Color(0xFF1C1917),
            surface = Color(card),
            onSurface = Color(0xFF1C1917),
            surfaceVariant = Color(userBubble),
            onSurfaceVariant = Color(0xFF57534E),
            outline = Color(border)
        )
        return PocketThemeSpec(id, name, about, false, pc, scheme)
    }

    val all: List<PocketThemeSpec> = listOf(
        // Dark themes (AntiGem defaults)
        makeDarkTheme(
            id = "discord",
            name = "Discord Slate",
            about = "AntiGem's default deep greys with crisp indigo & teal",
            primary = 0xFF5865F2,
            secondary = 0xFF00A8FC,
            tertiary = 0xFF1ABC9C,
            background = 0xFF121214,
            surface = 0xFF1A1A1E,
            card = 0xFF222327,
            surfaceVariant = 0xFF2E2F35,
            userBubble = 0xFF2E2F35,
            thinkingBg = 0xFF17181C,
            codeBg = 0xFF0F0F11,
            border = 0xFF2E2F35
        ),
        makeDarkTheme(
            id = "antigem_dark",
            name = "Amber Night",
            about = "AntiGem's warm charcoal look with glowing amber",
            primary = 0xFFD97706,
            secondary = 0xFFB45309,
            tertiary = 0xFF16A34A,
            background = 0xFF181816,
            surface = 0xFF181816,
            card = 0xFF232320,
            surfaceVariant = 0xFF32312D,
            userBubble = 0xFF32312D,
            thinkingBg = 0xFF282724,
            codeBg = 0xFF1E1E1C,
            border = 0xFF34332F
        ),
        makeDarkTheme(
            id = "midnight_aurora",
            name = "Midnight Aurora",
            about = "Deep ink-blue midnight with luminous violet & mint",
            primary = 0xFFA78BFA,
            secondary = 0xFF7C6AE6,
            tertiary = 0xFF5EEAD4,
            background = 0xFF0A0B14,
            surface = 0xFF0F111C,
            card = 0xFF151826,
            surfaceVariant = 0xFF1F2231,
            userBubble = 0xFF1F2231,
            thinkingBg = 0xFF121524,
            codeBg = 0xFF06070E,
            border = 0xFF23283F
        ),
        makeDarkTheme(
            id = "emerald_obsidian",
            name = "Emerald Night",
            about = "True dark slate accented with offline-first emerald",
            primary = 0xFF10B981,
            secondary = 0xFF38BDF8,
            tertiary = 0xFFF59E0B,
            background = 0xFF090F0D,
            surface = 0xFF0E1714,
            card = 0xFF14211D,
            surfaceVariant = 0xFF1B2B26,
            userBubble = 0xFF1B2B26,
            thinkingBg = 0xFF111C18,
            codeBg = 0xFF070B0A,
            border = 0xFF223630
        ),
        // Light themes
        makeLightTheme(
            id = "porcelain",
            name = "Porcelain",
            about = "AntiGem's clean warm light look with amber accent",
            primary = 0xFFD97706,
            secondary = 0xFF0284C7,
            tertiary = 0xFF059669,
            background = 0xFFF9F9FB,
            card = 0xFFFFFFFF,
            userBubble = 0xFFE8EAED,
            thinkingBg = 0xFFF1F3F5,
            border = 0xFFE5E7EB
        ),
        makeLightTheme(
            id = "breeze",
            name = "Breeze Sky",
            about = "Airy cool white with crisp electric blue accent",
            primary = 0xFF2563EB,
            secondary = 0xFF0D9488,
            tertiary = 0xFF7C3AED,
            background = 0xFFF4F7FC,
            card = 0xFFFFFFFF,
            userBubble = 0xFFE2E8F0,
            thinkingBg = 0xFFEEF2F8,
            border = 0xFFCBD5E1
        )
    )

    fun findById(id: String, dark: Boolean): PocketThemeSpec {
        return all.firstOrNull { it.id == id && it.dark == dark }
            ?: all.first { it.dark == dark }
    }
}

val LocalPocketColors = staticCompositionLocalOf {
    BuiltInPocketThemes.findById("discord", true).colors
}

@Composable
fun PocketHfTheme(
    themeMode: String = "DARK",
    lightThemeId: String = "porcelain",
    darkThemeId: String = "discord",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        "LIGHT" -> false
        "DARK" -> true
        else -> systemDark
    }
    val spec = BuiltInPocketThemes.findById(
        id = if (useDark) darkThemeId else lightThemeId,
        dark = useDark
    )

    CompositionLocalProvider(LocalPocketColors provides spec.colors) {
        MaterialTheme(
            colorScheme = spec.colorScheme,
            content = content
        )
    }
}
