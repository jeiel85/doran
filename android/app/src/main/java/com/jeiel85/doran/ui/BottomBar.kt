package com.jeiel85.doran.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jeiel85.doran.R
import com.jeiel85.doran.core.Fmt
import java.time.LocalDate

/** 탭 그림: 둥지 · 잎 달린 가지 · 나이테 · 도토리. 고른 탭은 속을 채웁니다. */
object TabIcons {
    private fun icon(name: String, fill: String, vararg lines: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(PathParser().parsePathString(fill).toNodes(), fill = SolidColor(Color.Black), fillAlpha = 0.20f)
        lines.forEach {
            addPath(PathParser().parsePathString(it).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build()

    val Nest = icon("nest", "M3.4 13.2h17.2c-.6 4-4.1 7-8.6 7s-8-3-8.600-7z",
        "M3.4 13.2h17.2c-.6 4-4.1 7-8.6 7s-8-3-8.600-7z", "M8.200 13c-.3-.8-.4-1.600-.4-2.400 0-2.700 1.700-6.400 4.200-6.400s4.200 3.700 4.200 6.400c0 .8-.1 1.600-.4 2.400", "M6.600 16.600c3.400 1.300 7.400 1.300 10.800 0")
    val Twig = icon("twig", "M9.300 15.700c-3.600.3-5.200-1.500-5.300-4.800 3.400-.2 5.300 1.400 5.300 4.800zM13.700 10.700c-3.300-.5-4.400-2.700-3.700-5.800 3.100.6 4.400 2.600 3.700 5.800zM12.300 12.700c.8 3.300 3.100 4.400 6.200 3.700-.7-3.100-2.800-4.500-6.200-3.700z",
        "M4.500 20.500C9 16.500 13 11 19.500 4", "M9.300 15.700c-3.600.3-5.200-1.500-5.300-4.800 3.400-.2 5.300 1.400 5.300 4.800z", "M13.700 10.700c-3.300-.5-4.400-2.700-3.700-5.800 3.100.6 4.400 2.600 3.700 5.800z", "M12.300 12.700c.8 3.300 3.100 4.400 6.200 3.700-.7-3.100-2.800-4.500-6.200-3.700z")
    val Rings = icon("rings", "M12 3.400a8.600 8.600 0 1 1 0 17.200 8.600 8.600 0 0 1 0-17.200z",
        "M12 3.400a8.600 8.600 0 1 1 0 17.200 8.600 8.600 0 0 1 0-17.200z", "M12 7a5 5 0 1 1 0 10 5 5 0 0 1 0-10z", "M12 10.400a1.600 1.600 0 1 1 0 3.200 1.600 1.600 0 0 1 0-3.200z", "M15.600 8.500l2.500-2.500")
    val Acorn = icon("acorn", "M5.200 10.400c0-3 3-4.800 6.800-4.800s6.800 1.800 6.800 4.800z",
        "M5.200 10.400c0-3 3-4.800 6.800-4.800s6.800 1.800 6.800 4.800z", "M6.500 10.600c.3 4.600 2.300 7.900 5.500 9.900 3.200-2 5.200-5.300 5.500-9.900", "M12 5.400c0-1 .4-1.800 1.300-2.400")
}

/** 떠 있는 막대와 알이 차지하는 높이(내비게이션 바 위부터). 알이 막대보다 높이 솟아 그 끝까지 셉니다. */
val DOCK = 104.dp
/** 막대 위에서 내용이 안개로 사라지는 구간. */
val MIST = 34.dp

/**
 * 막대와 알 뒤를 바탕색으로 덮습니다. 스크롤을 어디서 멈춰도 금액이 막대나 알에 반쯤 걸쳐 보이지 않고, 그 위에서 옅어지며 사라집니다.
 * 덮인 줄이 눌리지 않게 하는 일은 내용 쪽의 [underDock]이 맡습니다.
 */
@Composable
fun DockMist(modifier: Modifier) {
    val bg = P.c.bg
    Spacer(modifier.fillMaxWidth().height(navBarBottom(DOCK + MIST)).drawBehind {
        val end = MIST.toPx() / size.height
        drawRect(Brush.verticalGradient(0f to bg.copy(alpha = 0f), end * 0.4f to bg.copy(alpha = 0.5f), end * 0.72f to bg, 1f to bg))
    })
}

/** [DockMist]에 덮여 보이지 않는 자리에서는 누르기만 막습니다. 거기서 시작한 밀기는 그대로 목록을 움직입니다. */
@Composable
fun Modifier.underDock(): Modifier {
    val covered = with(LocalDensity.current) { navBarBottom(DOCK).toPx() }
    return pointerInput(covered) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.y < size.height - covered) return@awaitEachGesture
            var moved = false
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                if (!c.pressed) { if (!moved) c.consume(); break }
            }
        }
    }
}

/** 떠 있는 하단 막대: 탭 네 개 사이 가운데에 금빛 알이 든 둥지. 알을 누르면 새 내역을 씁니다. */
@Composable
fun BottomBar(nav: Nav, modifier: Modifier) {
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            // 큰 글꼴에서 탭 글자가 잘리지 않게 높이는 최소값만 둡니다(BENCHMARK.md 7-4).
            Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 64.dp)
                .shadow(if (P.c.dark) 0.dp else 14.dp, leaf(28.dp), ambientColor = Color(0x22103A3C), spotColor = Color(0x33103A3C))
                .clip(leaf(28.dp)).background(if (P.c.dark) P.c.surface2 else P.c.surface).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Tab.HOME, Tab.LEDGER).forEach { TabItem(it, nav, Modifier.weight(1f)) }
            Spacer(Modifier.weight(1.1f))
            listOf(Tab.STATS, Tab.ASSETS).forEach { TabItem(it, nav, Modifier.weight(1f)) }
        }
        // 내역 달력에서 다른 날을 골라 두었으면 그날로 씁니다. 화면 읽기 프로그램에도 어느 날로 쓰는지 알려 줍니다.
        val day = nav.addDate()?.takeIf { it != LocalDate.now(Fmt.zone) }
        val touch = remember { MutableInteractionSource() }
        val pressed by touch.collectIsPressedAsState()
        Box(
            Modifier.offset(y = (-10).dp).size(84.dp).scale(if (pressed) 0.94f else 1f).clip(CircleShape)
                .clickable(interactionSource = touch, indication = null, role = Role.Button) { nav.go(Route.Entry(date = nav.addDate())) },
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.art_nest), null, Modifier.size(82.dp))
            Icon(Icons.Rounded.Add, day?.let { "${it.monthValue}월 ${it.dayOfMonth}일 내역 쓰기" } ?: "내역 쓰기", tint = Color(0xFF4A2A08),
                modifier = Modifier.offset(y = (-9).dp).size(30.dp))
        }
    }
}

@Composable
private fun TabItem(tab: Tab, nav: Nav, modifier: Modifier) {
    val selected = nav.tab == tab
    val color = if (selected) P.c.pine else P.c.inkFaint
    Column(
        // 내역 탭에 있는데 한 번 더 누르면 오늘로 돌아옵니다(다른 화면을 다녀와도 보던 날에 남아 있으므로).
        // 탭 역할·선택 상태를 화면 읽기에 알리고, 아이콘 설명은 빼서 "내역 내역"으로 두 번 읽히지 않게 합니다.
        modifier.clip(leaf(18.dp)).selectable(selected = selected, role = Role.Tab) {
            if (selected && tab == Tab.LEDGER) nav.ledger.show(LocalDate.now(Fmt.zone)) else nav.tab = tab
        }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon, null, tint = color, modifier = Modifier.size(25.dp))
        Text(tab.label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}
