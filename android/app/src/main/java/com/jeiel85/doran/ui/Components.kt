package com.jeiel85.doran.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jeiel85.doran.R
import com.jeiel85.doran.core.Fmt
import com.jeiel85.doran.model.Kind
import com.jeiel85.doran.model.Member

/** design/art에서 만든 그림 (design/make_art.py). */
object Art {
    private val cats: Map<String, Int> = mapOf(
        "food" to R.drawable.art_cat_food, "cafe" to R.drawable.art_cat_cafe, "drinks" to R.drawable.art_cat_drinks,
        "household" to R.drawable.art_cat_household, "shopping" to R.drawable.art_cat_shopping, "beauty" to R.drawable.art_cat_beauty,
        "transit" to R.drawable.art_cat_transit, "car" to R.drawable.art_cat_car, "housing" to R.drawable.art_cat_housing,
        "telecom" to R.drawable.art_cat_telecom, "medical" to R.drawable.art_cat_medical, "education" to R.drawable.art_cat_education,
        "childcare" to R.drawable.art_cat_childcare, "pets" to R.drawable.art_cat_pets, "leisure" to R.drawable.art_cat_leisure,
        "travel" to R.drawable.art_cat_travel, "gift" to R.drawable.art_cat_gift, "insurance" to R.drawable.art_cat_insurance,
        "tax" to R.drawable.art_cat_tax, "subscription" to R.drawable.art_cat_subscription, "allowance" to R.drawable.art_cat_allowance,
        "etc" to R.drawable.art_cat_etc, "salary" to R.drawable.art_cat_salary, "side" to R.drawable.art_cat_side,
        "interest" to R.drawable.art_cat_interest, "income_etc" to R.drawable.art_cat_income_etc, "transfer" to R.drawable.art_cat_transfer,
        "savings" to R.drawable.art_cat_savings, "cash" to R.drawable.art_cat_cash, "bank" to R.drawable.art_cat_bank,
        "card" to R.drawable.art_cat_card, "invest" to R.drawable.art_cat_invest,
    )
    val names: List<String> get() = cats.keys.toList()
    @DrawableRes fun cat(name: String?): Int = cats[name] ?: R.drawable.art_cat_etc
}

@Composable
fun ArtImage(name: String?, size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(Art.cat(name)), contentDescription = null, modifier = modifier.size(size), contentScale = ContentScale.Fit)
}

/** 카테고리 그림을 부드러운 바탕 타일에 얹습니다. */
@Composable
fun CatTile(icon: String?, size: Dp = 44.dp, tint: Color = P.c.surface2) {
    Box(Modifier.size(size).clip(rounded(size * 0.32f)).background(tint), contentAlignment = Alignment.Center) {
        ArtImage(icon, size * 0.80f)
    }
}

/** 내용을 묶는 판. 그림자와 테두리 없이 크림 바탕 위의 흰 면입니다. */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(20.dp),
    color: Color = P.c.surface,
    radius: Dp = 28.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.clip(rounded(radius)).background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** [action]은 눌러서 가는 곳의 이름입니다. 그 자리에서 끝나는 일이면 [go]를 꺼 화살표를 빼고 초록으로 적습니다. [note]는 누르지 않는 곁글입니다. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, go: Boolean = true, note: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = P.c.ink, modifier = Modifier.weight(1f))
        if (note != null) Text(note, style = MaterialTheme.typography.labelMedium, color = P.c.inkSoft)
        if (action != null && onAction != null) {
            Row(Modifier.clip(rounded(10.dp)).clickable(onClick = onAction).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(action, style = MaterialTheme.typography.labelMedium, color = if (go) P.c.inkSoft else P.c.pine)
                if (go) Icon(Icons.Rounded.ChevronRight, null, tint = P.c.inkFaint, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun MemberAvatar(member: Member?, size: Dp = 28.dp, ring: Boolean = false) = Initial(member?.name ?: "?", member?.color ?: 5, size, ring)

/** 이름 첫 글자를 담은 동그라미. 색은 그 사람의 색 번호입니다. */
@Composable
fun Initial(name: String, tone: Int, size: Dp = 28.dp, ring: Boolean = false) {
    val color = memberColor(tone)
    Box(
        Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.18f))
            .then(if (ring) Modifier.border(2.dp, color, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val letter = with(LocalDensity.current) { (size * 0.42f).toSp() } // 동그라미에 맞춘 크기라 글꼴 배율을 따르지 않습니다.
        Text(name.take(1), color = memberInk(tone), fontWeight = FontWeight.ExtraBold, fontSize = letter, lineHeight = letter * 1.3f)
    }
}

fun kindColor(kind: Kind, p: Palette) = when (kind) { Kind.EXPENSE -> p.expense; Kind.INCOME -> p.income; Kind.TRANSFER -> p.transfer }

@Composable
fun Amount(amount: Long, kind: Kind?, style: TextStyle = MaterialTheme.typography.titleMedium, color: Color? = null, signed: Boolean = true) {
    val c = color ?: when (kind) { Kind.INCOME -> P.c.income; Kind.EXPENSE -> P.c.ink; Kind.TRANSFER -> P.c.transfer; null -> P.c.ink }
    val text = when {
        !signed || kind == null || kind == Kind.TRANSFER -> Fmt.won(amount)
        kind == Kind.INCOME -> "+" + Fmt.won(amount)
        else -> "-" + Fmt.won(amount)
    }
    Text(text, style = style.merge(Money), color = c, maxLines = 1)
}

/**
 * 한 줄에 다 들어가도록 글자 크기를 줄이는 글. 금액이 커져도 옆 칸이나 그림과 겹치지 않게 합니다.
 * [minSize]까지 줄여도 넘치면 말줄임표로 끝냅니다. 크기는 놓인 너비로 미리 재서 정하므로 깜빡이지 않습니다.
 * 안에서 너비를 재므로(SubcomposeLayout) 고유 크기(IntrinsicSize)를 묻는 부모 안에 두지 않습니다.
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    minSize: TextUnit = 11.sp,
    textAlign: TextAlign? = null,
) {
    val measurer = rememberTextMeasurer()
    // 큰 글꼴을 쓰는 폰에서 아래 한도까지 같이 커지면 금액 끝이 잘립니다. 한도는 보통 글꼴일 때의 크기로 둡니다.
    val least = minSize.value / LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(modifier) {
        val maxW = constraints.maxWidth
        val fitted = remember(text, style, maxW, least) {
            val base = style.fontSize
            if (text.isEmpty() || maxW == Constraints.Infinity || !base.isSp || !minSize.isSp) style
            else {
                fun at(size: Float) = style.copy(
                    fontSize = size.sp,
                    lineHeight = if (style.lineHeight.isSp) (style.lineHeight.value * size / base.value).sp else style.lineHeight,
                )
                val size = Fit.size(base.value, least, maxW) { sz -> measurer.measure(text, at(sz), maxLines = 1, softWrap = false).size.width }
                if (size == base.value) style else at(size)
            }
        }
        Text(text, style = fitted, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = textAlign,
            modifier = if (textAlign != null) Modifier.fillMaxWidth() else Modifier)
    }
}

/** [FitText]의 크기 고르기. 너비 재기([width], 그 크기로 잰 px)를 받아 기기 없이 시험합니다. */
object Fit {
    /** [maxWidth] 안에 한 줄로 들어가는 가장 큰 글자 크기(sp). [min]보다 작게는 줄이지 않습니다. */
    fun size(base: Float, min: Float, maxWidth: Int, width: (Float) -> Int): Float {
        if (maxWidth <= 0 || base <= min) return base
        val full = width(base)
        if (full <= maxWidth) return base
        // 너비는 글자 크기에 거의 비례하므로 한 번에 맞추고, 반올림으로 조금 넘치면 0.5sp씩 더 줄입니다.
        var size = (base * maxWidth / full).coerceIn(min, base)
        while (size > min && width(size) > maxWidth) size = (size - 0.5f).coerceAtLeast(min)
        return size
    }
}

/** 숫자 칸 하나: 위에 이름, 아래 값. [StatStrip]에 나란히 놓습니다. */
data class Stat(val label: String, val value: String, val color: Color? = null)

/**
 * 금액 여러 개를 한 줄에 나눠 놓는 띠. 칸 너비를 글 길이에 맞춰 나누고(긴 금액 칸이 넓게, "10일" 같은 칸은 좁게)
 * 칸 사이에 가는 세로줄을 그어, 금액이 길어져도 붙어 보이거나 겹치지 않게 합니다. 다 못 들어가면 값이 [FitText]로 줄어듭니다.
 */
@Composable
fun StatStrip(
    stats: List<Stat>,
    modifier: Modifier = Modifier,
    background: Color = P.c.surface2,
    labelColor: Color = P.c.inkSoft,
    valueColor: Color = P.c.ink,
    divider: Color = P.c.line,
    valueStyle: TextStyle = MaterialTheme.typography.titleSmall,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.bodySmall
    val numberStyle = valueStyle.merge(Money)
    val pad = with(LocalDensity.current) { 24.dp.toPx() }
    val weights = remember(stats, labelStyle, numberStyle, pad) {
        stats.map { st ->
            maxOf(measurer.measure(st.label, labelStyle, maxLines = 1, softWrap = false).size.width,
                measurer.measure(st.value, numberStyle, maxLines = 1, softWrap = false).size.width) + pad
        }
    }
    Row(modifier.fillMaxWidth().clip(rounded(18.dp)).background(background).padding(vertical = 12.dp)) {
        stats.forEachIndexed { i, st ->
            Column(
                Modifier.weight(weights[i].coerceAtLeast(1f))
                    .then(if (i > 0) Modifier.drawBehind {
                        val inset = 2.dp.toPx()
                        drawLine(divider, Offset(0f, inset), Offset(0f, size.height - inset), strokeWidth = 1.dp.toPx())
                    } else Modifier)
                    // 화면 읽기: "지출, 1,234원"처럼 라벨과 금액을 한 번에.
                    .semantics(mergeDescendants = true) {}
                    .padding(horizontal = 12.dp),
            ) {
                // 라벨도 잘리지 않고 줄어듭니다("11/30까지"가 "11/30…"이 되면 무슨 날인지 모름 — 좁은 폰에서 확인).
                FitText(st.label, labelStyle, labelColor, minSize = 9.5.sp)
                Spacer(Modifier.height(2.dp))
                FitText(st.value, valueStyle.merge(Money), st.color ?: valueColor)
            }
        }
    }
}

/** 맨 위 판([HeroCard]·홈의 초록 판) 안의 글자색. 판이 밤낮으로 진해 흰 글자를 씁니다. */
object OnHero {
    val ink = Color.White
    val soft = Color(0xE6FFFFFF)
    val butter = Color(0xFFFFD36B)
    /** 갚을 돈·나간 돈처럼 붉은 뜻의 금액. */
    val warn = Color(0xFFFFC2B8)
}

/**
 * 화면 맨 위의 큰 금액: 진한 판([colors]) 위 흰 글자, 오른쪽에 그림. 그림은 금액 옆 자리를 따로 차지해 금액과 겹치지 않고,
 * 금액이 길면 글자가 줄어듭니다. 아래쪽([content])에 진행 막대·[StatStrip] 등을 둡니다.
 */
@Composable
fun HeroCard(
    @DrawableRes art: Int,
    label: String,
    amount: String,
    modifier: Modifier = Modifier,
    colors: List<Color> = P.c.heroBank,
    artSize: Dp = 72.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().clip(rounded(32.dp)).background(Brush.linearGradient(colors))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = OnHero.soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                FitText(amount, MaterialTheme.typography.displaySmall.merge(Money).copy(fontWeight = FontWeight.ExtraBold), OnHero.ink, minSize = 20.sp)
            }
            // 좁은 화면에서 큰 글꼴을 쓰면 그림을 빼고 금액에 자리를 내줍니다.
            if (roomyRow()) {
                Spacer(Modifier.width(10.dp))
                Image(painterResource(art), null, Modifier.size(artSize), contentScale = ContentScale.Fit)
            }
        }
        content()
    }
}

/** 짧은 금액을 세 칸으로 나눠도 되는 화면인지. 좁은 화면에서 큰 글꼴을 쓰면 아니고, 그때는 두 칸으로 나누거나 줄을 바꿉니다. */
@Composable
fun roomyRow(): Boolean = LocalConfiguration.current.let { it.screenWidthDp / it.fontScale >= 230f }

/** 맨 위 판 안의 숫자 띠. */
@Composable
fun HeroStats(stats: List<Stat>) {
    StatStrip(stats, background = Color.White.copy(alpha = 0.12f), labelColor = OnHero.soft, valueColor = OnHero.ink, divider = Color.White.copy(alpha = 0.22f))
}

/** 사실 한 칸: 작은 이름, 큰 값, 덧붙임. */
@Immutable
data class Fact(val label: String, val value: String, val sub: String? = null, val color: Color? = null)

/** 사실을 두 칸씩 놓습니다. */
@Composable
fun Facts(facts: List<Fact>, modifier: Modifier = Modifier, columns: Int = 2) {
    facts.chunked(columns).forEachIndexed { i, row ->
        Row(modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            row.forEach { f ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(f.label, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    FitText(f.value, MaterialTheme.typography.titleMedium.merge(Money), f.color ?: P.c.ink, minSize = 13.sp)
                    if (f.sub != null) Text(f.sub, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, leading: (@Composable () -> Unit)? = null, color: Color = P.c.pine) {
    // 보이는 칩은 그대로 두고 누르는 자리만 48dp로(BENCHMARK.md 7-4 — 전에는 높이 약 34dp). 고른 상태도 화면 읽기에 알립니다.
    Row(
        Modifier.minimumInteractiveComponentSize().clip(rounded(16.dp)).background(if (selected) color else P.c.surface)
            .selectable(selected = selected, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leading != null) {
            if (selected) Box(Modifier.clip(CircleShape).background(Color.White).padding(1.dp)) { leading() } else leading()
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) P.c.onPine else P.c.inkSoft, maxLines = 1)
    }
}

/** 옆으로 미는 줄을 화면 끝까지 넓힙니다. 안쪽 여백 [by]만큼 양옆으로 나가므로, 줄에는 같은 크기의 여백을 줍니다. */
fun Modifier.bleed(by: Dp) = layout { m, c ->
    val px = by.roundToPx()
    val w = c.maxWidth + px * 2
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-px, 0) }
}

/** [side]: 화면 끝까지 밀리는 줄의 양옆 여백. 카드 안에 놓는 줄은 0으로 둡니다. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, side: Dp = 0.dp, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** 둥근 끝 진행 막대. 1을 넘으면 넘친 부분을 지출색으로. */
@Composable
fun Progress(ratio: Float, color: Color = P.c.pine, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val anim by animateFloatAsState(ratio.coerceIn(0f, 1.5f), tween(700), label = "progress")
    val track = P.c.line
    val over = P.c.expense
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = size.width * anim.coerceAtMost(1f)
        if (w > 0) drawRoundRect(if (anim > 1f) over else color, size = Size(w.coerceAtLeast(size.height), size.height), cornerRadius = r)
    }
}

/** 도넛 차트. 조각 사이에 작은 틈을 두고 가운데에 합계가 들어갑니다. */
@Composable
fun Donut(values: List<Pair<Color, Long>>, modifier: Modifier = Modifier, thickness: Dp = 30.dp, center: @Composable BoxScope.() -> Unit = {}) {
    val total = values.sumOf { it.second }.coerceAtLeast(1)
    val empty = P.c.line
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val band = thickness.toPx()
            val d = size.minDimension - band
            val at = Offset((size.width - d) / 2, (size.height - d) / 2)
            if (values.isEmpty()) drawArc(empty, 0f, 360f, false, at, Size(d, d), style = Stroke(band))
            var start = -90f
            val gap = if (values.size > 1) 2f else 0f
            for ((color, v) in values) {
                val sweep = 360f * v / total
                // 틈보다 얇은 조각도 사라지지 않게 실처럼 남깁니다.
                drawArc(color, start + gap / 2, (sweep - gap).coerceAtLeast(0.6f), false, at, Size(d, d), style = Stroke(band))
                start += sweep
            }
        }
        center()
    }
}

/** 막대 그래프(월별 추이). 마지막 막대를 강조합니다. */
@Composable
fun Bars(values: List<Long>, labels: List<String>, modifier: Modifier = Modifier, color: Color = P.c.pine, highlightLast: Boolean = true) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val dim = color.copy(alpha = 0.32f)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(128.dp)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = (slot * 0.52f).coerceAtMost(32.dp.toPx())
            values.forEachIndexed { i, v ->
                val h = (size.height * v / max).coerceAtLeast(if (v > 0) 6.dp.toPx() else 2.dp.toPx())
                val x = slot * i + (slot - bw) / 2
                val r = minOf(bw / 3, h / 2)
                drawRoundRect(if (highlightLast && i == n - 1) color else dim, Offset(x, size.height - h), Size(bw, h), CornerRadius(r, r))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            labels.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = P.c.inkFaint, maxLines = 1) }
        }
    }
}

@Composable
fun ListRow(
    title: String,
    sub: String? = null,
    icon: ImageVector? = null,
    tint: Color = P.c.pine,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    /** 끝에 오는 것이 금액 글자일 때. 좁은 화면에서 큰 글꼴이면 이름이 한 글자씩 꺾이지 않게 금액을 이름 아래로 내립니다. */
    money: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val under = money && !roomyRow()
    Row(
        Modifier.fillMaxWidth().clip(rounded(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> leading()
            icon != null -> Box(Modifier.size(40.dp).clip(rounded(13.dp)).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        if (leading != null || icon != null) Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = P.c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (under) trailing?.invoke()
        }
        if (trailing != null && !under) { Spacer(Modifier.width(8.dp)); trailing() }
        else if (onClick != null && trailing == null) Icon(Icons.Rounded.ChevronRight, null, tint = P.c.inkFaint)
    }
}

@Composable
fun ToggleRow(title: String, sub: String?, icon: ImageVector, tint: Color = P.c.pine, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListRow(title, sub, icon, tint, onClick = if (enabled) ({ onChange(!checked) }) else null) {
        Switch(checked, onChange, enabled = enabled, colors = SwitchDefaults.colors(
            checkedTrackColor = P.c.pine, checkedThumbColor = P.c.onPine, uncheckedTrackColor = P.c.line, uncheckedBorderColor = P.c.line,
            uncheckedThumbColor = P.c.surface))
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = P.c.pine,
                  textColor: Color = P.c.onPine, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(rounded(18.dp))
            .background(if (enabled) color else P.c.line).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) textColor else P.c.inkFaint, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, color: Color = P.c.inkSoft, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(rounded(16.dp)).background(P.c.surface2).clickable(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
fun SmallButton(text: String, enabled: Boolean = true, color: Color = P.c.pine, onClick: () -> Unit) {
    // 보이는 크기는 작게 두되, 누르는 자리는 안드로이드 권장 최소 48dp를 채웁니다(전에는 36dp쯤이라 '이날 쓰기'가 잘 안 눌렸어요).
    Box(
        Modifier.minimumInteractiveComponentSize().clip(rounded(12.dp)).background(if (enabled) color.copy(alpha = 0.12f) else P.c.line)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (enabled) color else P.c.inkFaint)
    }
}

@Composable
fun EmptyState(@DrawableRes art: Int, title: String, sub: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(art), null, Modifier.height(150.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = P.c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, textAlign = TextAlign.Center)
    }
}

/** 넓은 화면(태블릿)에서 글 줄이 너무 길어지지 않게 가운데로 모읍니다. */
fun Modifier.readable(max: Dp = 720.dp): Modifier = this.fillMaxWidth().then(Modifier.widthIn(max = max))

/** 스크롤 목록의 옆 여백. 넓은 화면에서는 본문이 [max]보다 넓어지지 않게 옆을 비워, 이름과 금액이 멀리 떨어지지 않습니다. */
@Composable
fun pageSide(base: Dp, max: Dp = 720.dp): Dp = maxOf(base, (LocalConfiguration.current.screenWidthDp.dp - max) / 2)

/** 폰 하단 내비게이션 바(3버튼·제스처 막대) 높이에 [extra]를 더한 값. 스크롤 목록의 아래 여백에 씁니다. */
@Composable
fun navBarBottom(extra: Dp): Dp = extra + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** 하위 화면 틀: 뒤로 가기 + 제목 + 스크롤 목록. */
@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(P.c.bg)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "뒤로", tint = P.c.ink) }
            Text(title, style = MaterialTheme.typography.titleLarge, color = P.c.ink, modifier = Modifier.weight(1f))
            actions()
        }
        // 아래 버튼 칸이 없으면 목록 끝이 폰의 뒤로·홈·최근 앱 버튼 뒤로 숨지 않게 그 높이만큼 더 띄웁니다.
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = pageSide(20.dp), end = pageSide(20.dp),
            bottom = if (bottom == null) navBarBottom(32.dp) else 32.dp), content = content)
        if (bottom != null) Box(Modifier.fillMaxWidth().background(P.c.bg).navigationBarsPadding().padding(horizontal = pageSide(20.dp), vertical = 12.dp)) { bottom() }
    }
}

/** 설정 화면 등에서 권한을 다시 확인하려고 화면에 돌아올 때마다 바뀌는 값. */
@Composable
fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

