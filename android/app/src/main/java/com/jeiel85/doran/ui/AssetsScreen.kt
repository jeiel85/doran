package com.jeiel85.doran.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeiel85.doran.core.Fmt
import com.jeiel85.doran.core.Hub
import com.jeiel85.doran.logic.Stats
import com.jeiel85.doran.model.AccountType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 자산 탭: 순자산, 계좌·카드·저축·대출 묶음, 저축 목표. */
@Composable
fun AssetsScreen(nav: Nav) {
    val s by Hub.ledger.state.collectAsStateWithLifecycle()
    val worth = remember(s.version) { Stats.netWorth(s) }
    val groups = remember(s.version) {
        val visible = s.accounts.values.filter { !it.hidden }.sortedBy { it.order }
        // 잔액을 세지 않는 체크카드는 카드 묶음에(이번 달 쓴 돈), 잔액을 적어 통장처럼 쓰는 체크카드는 입출금 묶음에(D-29).
        listOf(
            "현금·입출금" to visible.filter {
                it.type in setOf(AccountType.CASH, AccountType.BANK, AccountType.POINT) || it.type == AccountType.CHECK && Stats.keepsBalance(it)
            },
            "카드" to visible.filter { it.type == AccountType.CARD || it.type == AccountType.CHECK && !Stats.keepsBalance(it) },
            "저축·투자" to visible.filter { it.type in setOf(AccountType.SAVINGS, AccountType.INVEST) },
            "대출" to visible.filter { it.type == AccountType.LOAN },
        ).filter { it.second.isNotEmpty() }
    }
    val goals = s.goals.values.filter { !it.done }.sortedBy { it.order }
    // 나만 보는 통장(공유 범위 밖 은행, D-33): 계좌를 만들지 않으니 이 폰의 알림·기록으로 셉니다(알림 원문을 읽어 IO에서).
    val tick = rememberResumeTick()
    val mineAll by produceState(emptyList<MineBank>(), tick, s.version) {
        value = withContext(Dispatchers.IO) { mineBanks() }
    }
    val settings by Hub.settings.collectAsStateWithLifecycle()
    var showHidden by rememberSaveable { mutableStateOf(false) }
    val privates = mineAll.filter { showHidden || !it.hidden }
    val hiddenCount = mineAll.count { it.hidden }
    // 내 통장 포함(D-46, 이 폰에만): 숨기지 않은 나만 보는 통장의 아는 잔액을 순자산에 더해 봅니다.
    val mineSum = mineAll.filter { !it.hidden }.sumOf { it.p.balance ?: 0L }
    val withMine = settings.assetsWithMine && mineAll.any { !it.hidden }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = pageSide(20.dp), end = pageSide(20.dp), bottom = navBarBottom(DOCK + MIST))) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("자산", style = MaterialTheme.typography.headlineSmall, color = P.c.ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { nav.go(Route.AccountEdit(null)) }) { Icon(Icons.Rounded.Add, "계좌 추가", tint = P.c.ink) }
            }
        }
        item {
            HeroCard(com.jeiel85.doran.R.drawable.art_cat_bank,
                if (withMine) "우리집 순자산 + 내 통장" else "우리집 순자산", Fmt.won(worth.net + if (withMine) mineSum else 0L)) {
                Spacer(Modifier.height(16.dp))
                HeroStats(listOfNotNull(
                    Stat("자산", Fmt.won(worth.assets)),
                    Stat("갚을 돈", Fmt.won(-worth.debts), OnHero.warn),
                    if (withMine) Stat("내 통장", Fmt.won(mineSum)) else null,
                ))
            }
            if (mineAll.any { !it.hidden }) {
                Spacer(Modifier.height(10.dp))
                ChipRow {
                    Chip("가족과 같은 숫자", !settings.assetsWithMine, { Hub.local.update { it.copy(assetsWithMine = false) } })
                    Chip("내 통장 포함 · 이 폰만", settings.assetsWithMine, { Hub.local.update { it.copy(assetsWithMine = true) } }, color = P.c.apricot)
                }
            }
        }
        // 주인이 공유 범위에서 뺀 은행의 가계부 통장(D-48): 새 알림이 오지 않아 잔액이 멈춘 채 순자산에 남습니다.
        val stale = s.accounts.values.filter { com.jeiel85.doran.logic.Banks.outOfScope(s, it) }.sortedBy { it.order }
        if (stale.isNotEmpty()) item(key = "outOfScope") {
            Spacer(Modifier.height(16.dp))
            SoftCard(padding = PaddingValues(16.dp)) {
                Text("알림이 더 오지 않는 통장", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                stale.forEach { a ->
                    val owner = s.member(a.ownerId)?.name ?: "주인"
                    Spacer(Modifier.height(8.dp))
                    Text("${a.name}: ${com.jeiel85.doran.logic.Josa.ui(owner)} 공유 범위 밖 은행이라 새 알림은 나만 보는 통장으로 가요. " +
                        "이 통장의 ${Fmt.won(Stats.balance(s, a))}" + (a.anchorAt?.let { "은 ${Fmt.relative(it)} 잔액 그대로" } ?: "은 멈춘 채") +
                        " 순자산에 들어가 있어요.", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    Spacer(Modifier.height(6.dp))
                    SmallButton("순자산에서 빼기(숨기기)") {
                        Hub.ledger.setAccountHidden(a.id, true)
                        Undo.show("${a.name} 통장을 숨겼어요 · 지난 내역은 그대로예요", restore = { Hub.ledger.setAccountHidden(a.id, a.hidden) })
                    }
                }
            }
        }
        if (groups.isEmpty()) item {
            Spacer(Modifier.height(12.dp))
            EmptyState(com.jeiel85.doran.R.drawable.art_capture, "계좌·카드가 아직 없어요",
                "카드 알림이 오면 자동으로 생기고,\n오른쪽 위 +로 직접 더할 수도 있어요")
        }
        groups.forEach { (title, list) ->
            item(key = title) {
                Spacer(Modifier.height(20.dp))
                SectionTitle(title)
                SoftCard(padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    list.forEach { a ->
                        val bal = Stats.balance(s, a)
                        val owner = s.member(a.ownerId)
                        val checkOnly = a.type == AccountType.CHECK && !Stats.keepsBalance(a)
                        val sub = buildList {
                            if (a.family) add("가족 카드" + (owner?.name?.let { " · 명의 $it" } ?: "")) else owner?.name?.let(::add)
                            add(a.type.label)
                            if (a.type == AccountType.CARD) {
                                val c = Stats.card(s, a)
                                add("이번 달 ${Fmt.compact(c.monthSpent)}")
                                c.dueDate?.let { add("${it.monthValue}/${it.dayOfMonth} 결제 ${Fmt.compact(c.dueAmount)}") }
                            }
                            val links = accountLinks(s, a)
                            if (checkOnly && links.isEmpty()) add("통장에서 바로 나가요")
                            addAll(links)
                            if (a.anchorAt != null) add("잔액 알림 ${Fmt.relative(a.anchorAt)}")
                            if (com.jeiel85.doran.logic.Banks.outOfScope(s, a)) add("공유 범위 밖 · 알림 안 옴")
                        }.joinToString(" · ")
                        ListRow(a.name, sub, leading = { AccountTile(a, 42.dp) }, money = true, onClick = { nav.go(Route.AccountDetail(a.id)) }) {
                            if (checkOnly) Column(horizontalAlignment = Alignment.End) {
                                Text("이번 달", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                                Text(Fmt.won(Stats.card(s, a).monthSpent), style = MaterialTheme.typography.titleSmall.merge(Money), color = P.c.ink)
                            } else Text(Fmt.won(bal), style = MaterialTheme.typography.titleSmall.merge(Money),
                                color = if (bal < 0) P.c.expense else P.c.ink)
                        }
                    }
                }
            }
        }
        if (mineAll.isNotEmpty()) item(key = "private") {
            Spacer(Modifier.height(20.dp))
            SectionTitle("나만 보는 통장", action = if (hiddenCount > 0) (if (showHidden) "숨긴 것 감추기" else "숨긴 통장 $hiddenCount") else null,
                onAction = { showHidden = !showHidden })
            if (privates.isNotEmpty()) SoftCard(padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                privates.forEach { mb ->
                    val pb = mb.p
                    ListRow(mb.name, privateBankSub(mb), leading = { CatTile(mb.icon, 42.dp, accountTint(mb.color)) }, money = true,
                        onClick = { nav.go(Route.PrivateBank(pb.bank)) }) {
                        Text(pb.balance?.let(Fmt::won) ?: "잔액 모름", style = MaterialTheme.typography.titleSmall.merge(Money),
                            color = if (pb.balance == null || mb.hidden) P.c.inkSoft else P.c.ink)
                    }
                }
            }
            Text(if (settings.assetsWithMine) "가족과 나누지 않는 은행이라 이 폰에서만 보여요. 위 순자산은 이 폰에서만 내 통장을 더한 숫자예요."
                else "가족과 나누지 않는 은행이라 이 폰에서만 보이고, 순자산에는 넣지 않아요.", style = MaterialTheme.typography.bodySmall,
                color = P.c.inkSoft, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
        }
        item {
            Spacer(Modifier.height(20.dp))
            SectionTitle("저축 목표", action = if (goals.isEmpty()) "만들기" else "전체", onAction = { nav.go(Route.Goals) })
        }
        if (goals.isEmpty()) item {
            SoftCard(onClick = { nav.go(Route.GoalEdit(null)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatTile("savings", 48.dp, P.c.pineSoft)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("여행·비상금·적금 목표를 세워 보세요", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                        Text("모은 돈과 남은 기간을 한눈에", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    }
                }
            }
        } else item {
            LazyRow(Modifier.bleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(goals, key = { it.id }) { g ->
                    val saved = Stats.goalSaved(s, g)
                    SoftCard(Modifier.width(210.dp), onClick = { nav.go(Route.GoalEdit(g.id)) }) {
                        CatTile(g.icon, 40.dp, P.c.pineSoft)
                        Spacer(Modifier.height(10.dp))
                        Text(g.name, style = MaterialTheme.typography.titleSmall, color = P.c.ink, maxLines = 1)
                        Text("${Fmt.won(saved)} / ${Fmt.compact(g.target)}", style = MaterialTheme.typography.bodySmall.merge(Money), color = P.c.inkSoft)
                        Spacer(Modifier.height(8.dp))
                        Progress(if (g.target > 0) saved.toFloat() / g.target else 0f, P.c.pine, height = 8.dp)
                    }
                }
            }
        }
    }
}
