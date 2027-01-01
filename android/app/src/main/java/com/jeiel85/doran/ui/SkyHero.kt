package com.jeiel85.doran.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeiel85.doran.core.Fmt
import com.jeiel85.doran.ui.scene.MoonScene
import com.jeiel85.doran.ui.scene.SceneArt
import com.jeiel85.doran.ui.scene.SceneGeo
import com.jeiel85.doran.ui.scene.SceneModel
import com.jeiel85.doran.ui.scene.SceneTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 하늘의 색. 홈 맨 위에서 시작해 장면 아래쪽에서 바탕색으로 이어집니다. */
@Composable
fun skyBrush(): Brush {
    val c = P.c
    return if (c.dark) Brush.verticalGradient(0f to c.skyTop, 0.34f to c.skyMid, 0.66f to c.skyGlow, 0.84f to c.skyMid, 1f to c.bg)
    else Brush.verticalGradient(0f to c.skyTop, 0.34f to c.skyMid, 0.64f to c.skyGlow, 0.80f to c.skyGlow.copy(alpha = 0.6f).over(c.bg), 1f to c.bg)
}

private fun Color.over(b: Color): Color = Color(red * alpha + b.red * (1 - alpha), green * alpha + b.green * (1 - alpha), blue * alpha + b.blue * (1 - alpha))

/** 가지에서 고른 하루. 달 위에 적습니다. */
@Immutable
data class DayNote(val title: String, val amount: String, val sub: String)

/** 이 프로세스에서 장면이 한 번 피었는지. 탭을 오갈 때마다 다시 피우지 않습니다. */
private object Bloomed { var key: String? = null }

private sealed interface ArtState { data object Loading : ArtState; data object Failed : ArtState; class Ready(val art: SceneArt) : ArtState }

/**
 * 달과 가지 장면. 가지를 누르면 그날이 달 위에 뜨고, 누른 채 움직이면 날짜를 훑습니다. 달을 다시 누르면 [onOpen]이 그날을 엽니다.
 * [note]가 없으면 보기만 하는 그림입니다(처음 화면).
 * 그림을 읽지 못하면 [fallback]을 대신 보여 줍니다(장부를 읽고 쓰는 데는 지장이 없습니다).
 */
@Composable
fun SceneView(
    model: SceneModel,
    key: String,
    summary: String,
    note: ((Int) -> DayNote)?,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val dark = P.c.dark
    val loaded by produceState<ArtState>(ArtState.Loading, model.month, model.birds.map { it.color }) {
        value = withContext(Dispatchers.Default) { SceneArt.load(context, model) }?.let { ArtState.Ready(it) } ?: ArtState.Failed
    }
    if (loaded is ArtState.Failed) { fallback(); return }
    val scene = remember(loaded, dark) { (loaded as? ArtState.Ready)?.let { MoonScene(it.art, SceneTone.of(dark)) } }
    val grow = remember { Animatable(if (Bloomed.key == key) 1f else 0f) }
    LaunchedEffect(scene != null) {
        if (scene != null && grow.value < 1f) { Bloomed.key = key; grow.animateTo(1f, tween(1700, easing = LinearEasing)) }
    }
    var pick by remember(key) { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val s = minOf(w / SceneGeo.FIT, if (constraints.hasBoundedHeight) h / (SceneGeo.BOTTOM - SceneGeo.TOP) else Float.MAX_VALUE)
        // 굵은 가지가 늘 화면 오른쪽 끝까지 닿게 둡니다.
        val x0 = maxOf(w / 2 + with(density) { 13.dp.toPx() } - SceneGeo.CX * s, w - SceneGeo.W * s)
        val y0 = -SceneGeo.TOP * s
        val tall = (SceneGeo.BOTTOM - SceneGeo.TOP) * s
        val n = model.days.size
        val open by rememberUpdatedState(onOpen)
        Canvas(
            Modifier.fillMaxWidth().height(with(density) { tall.toDp() })
                .semantics { contentDescription = summary }
                .then(if (note == null) Modifier else Modifier.pointerInput(n, s, x0) {
                    fun at(p: Offset) = (p.x - x0) / s to (p.y - y0) / s
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val (x, y) = at(down.position)
                        val i = SceneGeo.dayAt(x, y, n)
                        if (i < 0) {
                            if (waitForUpOrCancellation() != null) { if (pick >= 0 && SceneGeo.onMoon(x, y)) open(pick); pick = -1 }
                            return@awaitEachGesture
                        }
                        var canceled = false
                        val up = withTimeoutOrNull(170) { waitForUpOrCancellation().also { if (it == null) canceled = true } }
                        if (canceled) return@awaitEachGesture
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (up != null) { pick = if (pick == i) -1 else i; return@awaitEachGesture }
                        pick = i
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            val (cx, cy) = at(c.position)
                            val j = SceneGeo.dayAt(cx, cy, n)
                            if (j >= 0 && j != pick) { pick = j; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            c.consume()
                            if (!c.pressed) break
                        }
                    }
                }),
        ) {
            val p = grow.value
            val at = pick
            if (scene != null) drawIntoCanvas {
                val c = it.nativeCanvas
                val saved = c.save()
                c.translate(x0, y0); c.scale(s, s)
                scene.draw(c, model, p, at)
                c.restoreToCount(saved)
            }
        }
        if (scene != null) {
            // '오늘'은 가지 안쪽에 적습니다. 고른 날이 있으면 달 위 글에 자리를 내줍니다.
            if (note != null && model.today in 0 until n && grow.value >= 1f) {
                val (tx, ty) = SceneGeo.point(model.today, n)
                val k = (SceneGeo.R - 56) / SceneGeo.R
                val lx = x0 + (SceneGeo.CX + (tx - SceneGeo.CX) * k) * s
                val ly = y0 + (SceneGeo.CY + (ty - SceneGeo.CY) * k) * s
                Text("오늘", style = MaterialTheme.typography.labelMedium.let { it.copy(fontWeight = FontWeight.ExtraBold, fontSize = it.fontSize * minOf(1f, 1.3f / density.fontScale)) }, color = P.c.ink, textAlign = TextAlign.Center,
                    modifier = Modifier.offset(with(density) { lx.toDp() } - 24.dp, with(density) { ly.toDp() } - 9.dp).width(48.dp))
            }
            if (note != null && pick in 0 until n) {
                val d = note(pick)
                val r = with(density) { (SceneGeo.MOON_R * s).toDp() }
                Column(
                    Modifier.offset(with(density) { (x0 + SceneGeo.MOON_X * s).toDp() } - r * 0.86f, with(density) { (y0 + SceneGeo.MOON_Y * s).toDp() } - r * 0.86f)
                        .size(r * 1.72f).clip(CircleShape).background(P.c.bg.copy(alpha = 0.90f)).padding(horizontal = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(d.title, style = MaterialTheme.typography.titleSmall, color = P.c.inkSoft)
                    FitText(d.amount, MaterialTheme.typography.headlineSmall.merge(Money), P.c.ink, Modifier.fillMaxWidth(), minSize = 14.sp, textAlign = TextAlign.Center)
                    Text(d.sub, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** 하늘에 놓인 마디들의 자리. 처음 열었을 때 [fold](막대 위)에 걸치는 마디가 있으면 통째로 아래로 내립니다. */
object SkyFold {
    /**
     * [heights]를 위에서 아래로 쌓은 윗자리들. 장면([scene]번째) 뒤에서 [fold]에 걸치는 첫 마디를 [fold]까지 내리고,
     * 생긴 틈은 장면 위아래로 나눕니다. 그래서 첫 화면의 마지막 줄은 막대 바로 위에 온전히 놓입니다.
     */
    fun tops(heights: List<Int>, scene: Int, fold: Int): List<Int> {
        val y = heights.runningFold(0) { a, h -> a + h }
        val cut = heights.indices.firstOrNull { it > scene && y[it] < fold && y[it + 1] > fold } ?: return y.dropLast(1)
        val room = fold - y[cut]
        return heights.indices.map { y[it] + if (it < scene) 0 else if (it == scene) room / 2 else room }
    }
}

private const val SCENE = "scene"
/** [SkyColumn] 안에서 장면 자리를 나타냅니다. */
fun Modifier.skyScene(): Modifier = layoutId(SCENE)

/** 하늘의 마디를 위에서 아래로 놓습니다. 장면은 [fold]를 넘지 않는 높이까지만 커지고, 그 뒤의 줄은 [fold]에 걸치지 않습니다([SkyFold]). */
@Composable
fun SkyColumn(fold: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { list, c ->
        val at = fold.roundToPx()
        val scene = list.indexOfFirst { it.layoutId == SCENE }
        var y = 0
        val placed = list.mapIndexed { i, m ->
            val max = if (i == scene) (at - y).coerceAtLeast(220.dp.roundToPx()) else Constraints.Infinity
            m.measure(Constraints(maxWidth = c.maxWidth, maxHeight = max)).also { y += it.height }
        }
        val tops = SkyFold.tops(placed.map { it.height }, scene, at)
        layout(c.maxWidth, if (placed.isEmpty()) 0 else tops.last() + placed.last().height) { placed.forEachIndexed { i, p -> p.placeRelative(0, tops[i]) } }
    }
}

/** 달의 세 몫을 읽는 법: 밝은 쪽·흐린 쪽·어두운 쪽이 각각 얼마인지. 줄마다 따로 내놓습니다([SkyColumn]). */
@Composable
fun MoonShares(free: Long, reserved: Long, spent: Long, modifier: Modifier = Modifier) {
    val c = P.c
    val lit = if (c.dark) Color(0xFFFFF3D6) else Color(0xFFFFFBEF)
    val rows = buildList {
        add(Triple(lit, "쓸 수 있는 돈", free.coerceAtLeast(0)))
        if (reserved > 0) add(Triple(if (c.dark) Color(0xFF6D8F92) else Color(0xFFC3CDB8), "나갈 고정지출", reserved))
        add(Triple(if (c.dark) Color(0xFF0C2F36) else Color(0xFF86B3B4), "쓴 돈", spent))
    }
    val lines = rows.chunked(skyColumns())
    lines.forEachIndexed { i, line ->
        Row(modifier.fillMaxWidth().padding(bottom = if (i == lines.lastIndex) 20.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            line.forEach { (color, label, v) -> Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(11.dp)) {
                        drawCircle(color)
                        drawCircle(c.ink.copy(alpha = 0.35f), size.minDimension / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
                    }
                    Spacer(Modifier.width(5.dp))
                    FitText(label, MaterialTheme.typography.bodySmall, c.inkSoft, minSize = 9.5.sp)
                }
                FitText(Fmt.won(v), MaterialTheme.typography.titleMedium.merge(Money), c.ink, minSize = 11.sp)
            } }
            if (i > 0) repeat(lines[0].size - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** 하늘의 짧은 금액을 한 줄에 몇 칸 놓을지. 좁은 화면에서 큰 글꼴을 쓰면 두 칸으로 나눠 금액을 크게 둡니다. */
@Composable
fun skyColumns(): Int = LocalConfiguration.current.let { if (it.screenWidthDp / it.fontScale < 230f) 2 else 3 }

/** 사실 한 칸: 작은 이름, 큰 값, 덧붙임. 판 없이 바탕 위에 바로 놓습니다. */
@Immutable
data class Fact(val label: String, val value: String, val sub: String? = null, val color: Color? = null)

/** 사실을 두 칸씩 놓습니다. 줄마다 따로 내놓아 [SkyColumn]이 줄 사이에서 접을 수 있습니다. */
@Composable
fun Facts(facts: List<Fact>, modifier: Modifier = Modifier, columns: Int = 2) {
    facts.chunked(columns).forEachIndexed { i, row ->
        Row(modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            row.forEach { f ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(f.label, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    FitText(f.value, MaterialTheme.typography.titleLarge.merge(Money), f.color ?: P.c.ink, minSize = 13.sp)
                    if (f.sub != null) Text(f.sub, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** 하늘에 뜬 큰 금액. 홈에서 가장 먼저 읽히는 글입니다. */
@Composable
fun SkyNumber(label: String, amount: String, line: String, modifier: Modifier = Modifier, warn: Boolean = false, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().clip(leaf(20.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = P.c.skySoft)
        Row(Modifier.semantics(mergeDescendants = true) {}) {
            FitText(amount.removeSuffix("원"), MaterialTheme.typography.displayLarge.merge(Money).copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.8).sp), P.c.ink,
                Modifier.weight(1f, fill = false).alignByBaseline(), minSize = 26.sp)
            Text("원", Modifier.padding(start = 3.dp).alignByBaseline(), style = MaterialTheme.typography.headlineSmall, color = P.c.ink)
        }
        Text(line, style = MaterialTheme.typography.titleSmall.merge(Money).copy(fontWeight = FontWeight.SemiBold), color = if (warn) P.c.expense else P.c.skySoft)
    }
}

/** 목록의 좌우 여백([pad])을 넘어 화면 끝까지 펼칩니다. */
fun Modifier.bleed(pad: Dp): Modifier = layout { m, c ->
    val extra = pad.roundToPx() * 2
    val placed = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, placed.height) { placed.place(-extra / 2, 0) }
}
