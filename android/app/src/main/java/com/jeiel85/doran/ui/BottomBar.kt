package com.jeiel85.doran.ui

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
import androidx.compose.material3.ripple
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jeiel85.doran.core.Fmt
import java.time.LocalDate

/** 떠 있는 막대와 + 단추가 차지하는 높이(내비게이션 바 위부터). 단추가 막대보다 높이 솟아 그 끝까지 셉니다. */
val DOCK = 92.dp
/** 막대 위에서 내용이 바탕색으로 옅어지는 구간. */
val MIST = 30.dp

/**
 * 막대와 단추 뒤를 바탕색으로 덮습니다. 스크롤을 어디서 멈춰도 금액이 막대나 단추에 반쯤 걸쳐 보이지 않고, 그 위에서 옅어지며 사라집니다.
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

/** 떠 있는 하단 막대: 탭 네 개 사이 가운데에 초록 + 단추. */
@Composable
fun BottomBar(nav: Nav, modifier: Modifier) {
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            // 큰 글꼴에서 탭 글자가 잘리지 않게 높이는 최소값만 둡니다(BENCHMARK.md 7-4).
            Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 70.dp)
                .shadow(if (P.c.dark) 0.dp else 16.dp, rounded(28.dp), ambientColor = P.c.shadow, spotColor = P.c.shadow)
                .clip(rounded(28.dp)).background(if (P.c.dark) P.c.surface2 else P.c.surface).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Tab.HOME, Tab.LEDGER).forEach { TabItem(it, nav, Modifier.weight(1f)) }
            Spacer(Modifier.weight(1f))
            listOf(Tab.STATS, Tab.ASSETS).forEach { TabItem(it, nav, Modifier.weight(1f)) }
        }
        // 내역 달력에서 다른 날을 골라 두었으면 그날로 씁니다. 화면 읽기 프로그램에도 어느 날로 쓰는지 알려 줍니다.
        val day = nav.addDate()?.takeIf { it != LocalDate.now(Fmt.zone) }
        val touch = remember { MutableInteractionSource() }
        val pressed by touch.collectIsPressedAsState()
        Box(
            Modifier.padding(bottom = 14.dp).size(64.dp).scale(if (pressed) 0.94f else 1f)
                .shadow(if (P.c.dark) 0.dp else 12.dp, CircleShape, spotColor = P.c.pine)
                .clip(CircleShape).background(P.c.pine)
                .clickable(interactionSource = touch, indication = ripple(), role = Role.Button) { nav.go(Route.Entry(date = nav.addDate())) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, day?.let { "${it.monthValue}월 ${it.dayOfMonth}일 내역 쓰기" } ?: "내역 쓰기", tint = P.c.onPine, modifier = Modifier.size(34.dp))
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
        modifier.clip(rounded(18.dp)).selectable(selected = selected, role = Role.Tab) {
            if (selected && tab == Tab.LEDGER) nav.ledger.show(LocalDate.now(Fmt.zone)) else nav.tab = tab
        }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon, null, tint = color, modifier = Modifier.size(25.dp))
        Text(tab.label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}
