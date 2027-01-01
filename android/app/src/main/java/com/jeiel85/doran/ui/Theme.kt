package com.jeiel85.doran.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.jeiel85.doran.R

/**
 * 달과 가지의 색(DECISIONS.md D-49). 밝은 테마는 낮달이 뜬 이른 아침, 어두운 테마는 깊은 청록 밤입니다.
 * 쓴 돈은 꽃의 붉은색, 들어온 돈은 금빛 열매의 색입니다.
 */
@Immutable
data class Palette(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val line: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val pine: Color,
    /** [pine] 위에 얹는 글자·아이콘. 밤에는 [pine]이 밝아 어두운 글자를 씁니다. */
    val onPine: Color,
    val pineDeep: Color,
    val pineSoft: Color,
    val apricot: Color,
    val apricotSoft: Color,
    val butter: Color,
    val expense: Color,
    val expenseSoft: Color,
    val income: Color,
    val incomeSoft: Color,
    val transfer: Color,
    val danger: Color,
    /** 하늘: 위, 가운데, 지평선. 그 아래는 [bg]로 이어집니다. */
    val skyTop: Color,
    val skyMid: Color,
    val skyGlow: Color,
    /** 하늘 위의 작은 글자. 하늘이 [bg]보다 진해 [inkSoft]로는 흐립니다. */
    val skySoft: Color,
    val bark: Color,
    val dark: Boolean,
)

private val Light = Palette(
    bg = Color(0xFFE7F0ED), surface = Color(0xFFFBFDFC), surface2 = Color(0xFFEFF5F3), line = Color(0xFFCFDEDA),
    ink = Color(0xFF0D3033), inkSoft = Color(0xFF3F6264), inkFaint = Color(0xFF4D6B6D),
    pine = Color(0xFF0E6664), onPine = Color(0xFFFFFFFF), pineDeep = Color(0xFF094547), pineSoft = Color(0xFFCFE6E0),
    apricot = Color(0xFFA4540A), apricotSoft = Color(0xFFFBE6D0), butter = Color(0xFFF3BE4E),
    expense = Color(0xFFC02A44), expenseSoft = Color(0xFFF9DFE2), income = Color(0xFF8A5A00), incomeSoft = Color(0xFFFAEBC6),
    transfer = Color(0xFF506669), danger = Color(0xFFBF2F2A),
    skyTop = Color(0xFF8FC6C4), skyMid = Color(0xFFBCDCD3), skyGlow = Color(0xFFFBDCC2), skySoft = Color(0xFF1D4A4D), bark = Color(0xFF6B4A38), dark = false,
)

private val Dark = Palette(
    bg = Color(0xFF071F23), surface = Color(0xFF0F2E33), surface2 = Color(0xFF16393E), line = Color(0xFF234B50),
    ink = Color(0xFFEAF4EF), inkSoft = Color(0xFFA9C6C1), inkFaint = Color(0xFF82A19E),
    pine = Color(0xFF7BD8C4), onPine = Color(0xFF04282A), pineDeep = Color(0xFFA9EADB), pineSoft = Color(0xFF154347),
    apricot = Color(0xFFFFB877), apricotSoft = Color(0xFF3B3022), butter = Color(0xFFFFD885),
    expense = Color(0xFFFF8E96), expenseSoft = Color(0xFF40252E), income = Color(0xFFFFCF70), incomeSoft = Color(0xFF3A3219),
    transfer = Color(0xFF9DB4B4), danger = Color(0xFFFF8A80),
    skyTop = Color(0xFF021519), skyMid = Color(0xFF06292D), skyGlow = Color(0xFF0E4446), skySoft = Color(0xFFB4CFCA), bark = Color(0xFF9A7A66), dark = true,
)

/** 구성원 색: 0 블루(큰유리새), 1 로즈(양진이), 2 틸(동박새), 3 라벤더(오목눈이), 4 앰버(꾀꼬리), 5 슬레이트(동고비). */
val memberColors = listOf(Color(0xFF3F74E8), Color(0xFFE2557B), Color(0xFF5E9A2E), Color(0xFFA77BC9), Color(0xFFDD9A12), Color(0xFF6C84A3))
fun memberColor(i: Int) = memberColors[((i % memberColors.size) + memberColors.size) % memberColors.size]

/** 차트 조각 색(카테고리 순위대로). */
val chartColors = listOf(
    Color(0xFF1E8581), Color(0xFFE2703A), Color(0xFF4E7FD0), Color(0xFFD2476A), Color(0xFF9A78C8),
    Color(0xFF7FA63B), Color(0xFFE2A82B), Color(0xFF7A8E9E), Color(0xFFD993B5), Color(0xFFA9784F),
)

val LocalPalette = staticCompositionLocalOf { Light }

object P {
    val c: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
}

/** 나뭇잎 꼴 모서리: 마주 보는 두 귀는 둥글고 두 귀는 뾰족합니다. 판·단추·칩이 모두 이 모양입니다. */
fun leaf(r: Dp) = RoundedCornerShape(topStart = r, topEnd = r * 0.34f, bottomEnd = r, bottomStart = r * 0.34f)

@OptIn(ExperimentalTextApi::class)
private fun face(w: Int) = Font(R.font.pretendard, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** 자체 글꼴 하나(가변)로 모든 굵기를 냅니다. 없는 글자는 폰 글꼴이 대신합니다(design/make_font.py). */
val DoongjiFont = FontFamily(face(400), face(500), face(600), face(700), face(800))

/** 금액은 고정폭 숫자로 줄을 맞춥니다. */
val Money = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)

/** 앱의 글은 늘 한국어입니다. 기기 언어가 달라도 낱말 중간에서 줄을 바꾸지 않게 글의 언어를 못 박습니다. */
private val Korean = androidx.compose.ui.text.intl.LocaleList("ko-KR")
/** 한글이 낱말 가운데에서 잘리지 않게 어절 단위로 줄을 바꿉니다(안드로이드 13부터, 그 아래는 그대로). */
private val Words = androidx.compose.ui.text.style.LineBreak(
    strategy = androidx.compose.ui.text.style.LineBreak.Strategy.HighQuality,
    strictness = androidx.compose.ui.text.style.LineBreak.Strictness.Normal,
    wordBreak = androidx.compose.ui.text.style.LineBreak.WordBreak.Phrase,
)

@Composable
fun DoranTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val p = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(
        primary = p.pine, onPrimary = p.onPine, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, surfaceVariant = p.surface2, outline = p.line, secondary = p.apricot, error = p.danger,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface2, surfaceContainerLow = p.surface,
    ) else lightColorScheme(
        primary = p.pine, onPrimary = p.onPine, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, surfaceVariant = p.surface2, outline = p.line, secondary = p.apricot, error = p.danger,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface2, surfaceContainerLow = p.surface,
    )
    val base = Typography()
    val f = DoongjiFont
    val type = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.8).sp, fontSize = 52.sp, lineHeight = 58.sp),
        displayMedium = base.displayMedium.copy(fontFamily = f),
        displaySmall = base.displaySmall.copy(fontFamily = f, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.0).sp, fontSize = 36.sp),
        headlineLarge = base.headlineLarge.copy(fontFamily = f, lineBreak = Words, localeList = Korean), headlineMedium = base.headlineMedium.copy(fontFamily = f, lineBreak = Words, localeList = Korean),
        headlineSmall = base.headlineSmall.copy(fontFamily = f, lineBreak = Words, localeList = Korean, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, fontSize = 24.sp),
        titleLarge = base.titleLarge.copy(fontFamily = f, lineBreak = Words, localeList = Korean, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, fontSize = 21.sp),
        titleMedium = base.titleMedium.copy(fontFamily = f, lineBreak = Words, localeList = Korean, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, fontSize = 17.sp),
        titleSmall = base.titleSmall.copy(fontFamily = f, lineBreak = Words, localeList = Korean, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp, fontSize = 15.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = f, lineBreak = Words, localeList = Korean, letterSpacing = 0.sp, fontSize = 16.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = f, lineBreak = Words, localeList = Korean, letterSpacing = 0.sp, fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = base.bodySmall.copy(fontFamily = f, lineBreak = Words, localeList = Korean, letterSpacing = 0.sp, fontSize = 12.5.sp, lineHeight = 18.sp),
        labelLarge = base.labelLarge.copy(fontFamily = f, fontWeight = FontWeight.Bold, letterSpacing = 0.sp, fontSize = 15.sp),
        labelMedium = base.labelMedium.copy(fontFamily = f, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, fontSize = 12.5.sp),
        labelSmall = base.labelSmall.copy(fontFamily = f, letterSpacing = 0.sp, fontSize = 11.sp),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
