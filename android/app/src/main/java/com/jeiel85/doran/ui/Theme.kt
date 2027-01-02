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
import androidx.compose.ui.graphics.lerp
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
 * 크림 바탕에 소나무 초록(DECISIONS.md D-14·D-51). 초록 판은 화면에 하나만 두고 나머지는 흰 판입니다.
 * 글자에 쓰는 색(ink*, pine, apricot, expense, income, transfer, danger)은 바탕과 판 위에서 4.5:1을 넘습니다.
 * 채우기에만 쓰는 밝은 색은 [peach]와 [butter]입니다.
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
    /** 채우는 살구색: 달력의 쓴 만큼 진한 칸, 진행 막대. 글자에는 [apricot]을 씁니다. */
    val peach: Color,
    val butter: Color,
    val expense: Color,
    val expenseSoft: Color,
    val income: Color,
    val incomeSoft: Color,
    val transfer: Color,
    val danger: Color,
    /** 떠 있는 것(하단 막대·맨 위 판)의 그림자. 밤에는 없습니다. */
    val shadow: Color,
    /** 맨 위 초록 판의 위아래 색. 흰 글자를 얹습니다. */
    val hero: List<Color>,
    /** 자산·통장의 맨 위 남색 판. */
    val heroBank: List<Color>,
    val dark: Boolean,
)

private val Light = Palette(
    bg = Color(0xFFF6F2EA), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFFBF8F2), line = Color(0xFFECE5D9),
    ink = Color(0xFF1E1C27), inkSoft = Color(0xFF645F6E), inkFaint = Color(0xFF716C79),
    pine = Color(0xFF2A7159), onPine = Color(0xFFFFFFFF), pineDeep = Color(0xFF1B4D3E), pineSoft = Color(0xFFE2F0E9),
    apricot = Color(0xFFA9510C), apricotSoft = Color(0xFFFFEEDF), peach = Color(0xFFFF9F5A), butter = Color(0xFFFFD36B),
    expense = Color(0xFFCA3527), expenseSoft = Color(0xFFFDE9E6), income = Color(0xFF2A63DB), incomeSoft = Color(0xFFE6EEFD),
    transfer = Color(0xFF6A6577), danger = Color(0xFFC93A2E), shadow = Color(0x24402A10),
    hero = listOf(Color(0xFF2F7D64), Color(0xFF1C5545)), heroBank = listOf(Color(0xFF34457A), Color(0xFF1E2747)), dark = false,
)

private val Dark = Palette(
    bg = Color(0xFF121414), surface = Color(0xFF1B1E1D), surface2 = Color(0xFF222625), line = Color(0xFF2D3231),
    ink = Color(0xFFF3F0EA), inkSoft = Color(0xFFB6B2BB), inkFaint = Color(0xFF928E99),
    pine = Color(0xFF5CC39F), onPine = Color(0xFF0E1F19), pineDeep = Color(0xFF8FDCC0), pineSoft = Color(0xFF1E3A31),
    apricot = Color(0xFFFFAD72), apricotSoft = Color(0xFF3A2A1E), peach = Color(0xFFFF9F5A), butter = Color(0xFFFFD36B),
    expense = Color(0xFFFF8A7E), expenseSoft = Color(0xFF3A2321), income = Color(0xFF8AB1FF), incomeSoft = Color(0xFF1F2A40),
    transfer = Color(0xFFABA7B6), danger = Color(0xFFFF7B6E), shadow = Color(0x00000000),
    hero = listOf(Color(0xFF276953), Color(0xFF17443A)), heroBank = listOf(Color(0xFF2C3A66), Color(0xFF1A2240)), dark = true,
)

/** 구성원 색: 0 블루, 1 로즈, 2 틸, 3 라벤더, 4 앰버, 5 슬레이트. */
val memberColors = listOf(Color(0xFF4D7CFE), Color(0xFFFF6F91), Color(0xFF22B3A0), Color(0xFFA47CFF), Color(0xFFF5A524), Color(0xFF7C8B9C))
/** 같은 색의 글자용(흰 판·크림 바탕에서 4.5:1). */
private val memberInks = listOf(Color(0xFF2F5FE0), Color(0xFFCB2D57), Color(0xFF12786A), Color(0xFF7A4FD0), Color(0xFF946000), Color(0xFF5A6878))
fun memberColor(i: Int) = memberColors[Math.floorMod(i, memberColors.size)]
/** 이름을 그 사람 색으로 적을 때. 밤에는 밝게 풀어 씁니다. */
@Composable
@ReadOnlyComposable
fun memberInk(i: Int): Color = if (P.c.dark) lerp(memberColor(i), Color.White, 0.35f) else memberInks[Math.floorMod(i, memberInks.size)]

/** 카드 판처럼 흰 글자를 얹는 그 사람 색의 위아래. */
fun memberCard(i: Int): List<Color> = memberInks[Math.floorMod(i, memberInks.size)].let { listOf(it, lerp(it, Color.Black, 0.28f)) }

/** 차트 조각 색(카테고리 순위대로). */
val chartColors = listOf(
    Color(0xFF2E7A62), Color(0xFFFF9F5A), Color(0xFF3577EE), Color(0xFFFF6F91), Color(0xFFA47CFF),
    Color(0xFF22B3A0), Color(0xFFF5A524), Color(0xFF7C8B9C), Color(0xFFD7A8F0), Color(0xFF9CCB6A),
)

val LocalPalette = staticCompositionLocalOf { Light }

object P {
    val c: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
}

/** 판·단추·칩이 모두 쓰는 둥근 모서리. */
fun rounded(r: Dp) = RoundedCornerShape(r)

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
