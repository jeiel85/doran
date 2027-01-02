package com.jeiel85.doran.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeiel85.doran.R
import com.jeiel85.doran.capture.CaptureService
import com.jeiel85.doran.core.Fmt
import com.jeiel85.doran.core.Hub
import com.jeiel85.doran.logic.Stats
import com.jeiel85.doran.model.AccountType
import com.jeiel85.doran.model.Kind
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import androidx.compose.ui.unit.Dp

@Composable
fun HomeScreen(nav: Nav) {
    val s by Hub.ledger.state.collectAsStateWithLifecycle()
    val id by Hub.identity.state.collectAsStateWithLifecycle()
    val unseen by Hub.local.unseen.collectAsStateWithLifecycle()
    val sync by Hub.sync.status.collectAsStateWithLifecycle()
    val settings by Hub.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val captureOn = remember(tick) { CaptureService.isEnabled(context) }

    val today = LocalDate.now(Fmt.zone)
    val start = Stats.viewStart(s, settings.monthStartDay)
    val p = remember(start, today) { Stats.current(s, today, start) }
    val entries = remember(s.version, p, id.myMemberId, settings.showSenders) { Stats.entries(s, p, id.myMemberId, settings.showSenders) }
    val spent = Stats.expense(entries)
    val income = Stats.income(entries)
    val (totalBudget, budgetLines) = remember(s.version, entries) { Stats.budgets(s, entries, Stats.carryIn(s, p, id.myMemberId, settings.showSenders)) }
    val fresh = remember(s.version, unseen) {
        s.txns.values.filter { it.id in unseen }.sortedByDescending { it.at }.take(5)
    }
    val members = Stats.byMember(entries, s = s)
    val cards = remember(s.version) {
        s.accounts.values.filter { !it.hidden && (it.type == AccountType.CARD || it.type == AccountType.CHECK) }
            .sortedBy { it.order }.map { Stats.card(s, it, today) }
    }
    val upcoming = remember(s.version) { Stats.upcoming(s, 7, today) }
    // 이 달이 끝나기 전에 나갈 고정지출: 예산 게이지에서 따로 보여 '실제로 쓸 수 있는 돈'을 가려냅니다.
    // 지난달 같은 때까지 쓴 돈. 지난달 기록이 하나도 없으면(첫 달) 비교하지 않습니다.
    val lastSame = remember(s.version, p, today, id.myMemberId, settings.showSenders) {
        val lp = Stats.sameTimeLastPeriod(p, today, start)
        Stats.entries(s, lp, id.myMemberId, settings.showSenders).takeIf { e -> e.any { it.counted } }?.let { Stats.expense(it) }
    }
    val aheadList = remember(s.version, p, today, settings.showSenders) { Stats.ahead(s, today, p.end.minusDays(1), settings.showSenders) }
    val reserved = aheadList.sumOf { it.first.amount }
    // 이번 달 페이스(D-35): 월말 예상·예상 초과일·평소 하루 평균. 첫 3일은 null.
    val pace = remember(entries, aheadList, p, today, totalBudget) { Stats.pace(entries, aheadList, p, today, totalBudget?.budget ?: 0) }
    val goals = s.goals.values.filter { !it.done }.sortedBy { it.order }.take(3)
    val me = s.member(id.myMemberId)
    val allowanceFirst = me != null && me.sharesPicked && me.allowance > 0
    // 용돈이 맨 위인 폰의 내 통장 한 줄(D-46). 숨긴 통장은 넣지 않습니다. 알림 원문을 읽으니 IO에서.
    val mineBanks by androidx.compose.runtime.produceState(emptyList<MineBank>(), tick, s.version, allowanceFirst) {
        value = if (allowanceFirst) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.jeiel85.doran.ui.mineBanks().filter { !it.hidden } } else emptyList()
    }
    var showFamily by rememberSaveable { mutableStateOf(false) }

    if (!id.inHousehold) {
        SenderHome(nav)
        return
    }

    val refreshScope = rememberCoroutineScope()
    val update by com.jeiel85.doran.update.SelfUpdate.state.collectAsStateWithLifecycle()
    val people = homePeople(s, members, settings.showSenders)
    val daysLeft = ChronoUnit.DAYS.between(today, p.end).toInt().coerceAtLeast(1)
    val split = Stats.BudgetSplit(totalBudget?.budget ?: 0, spent, reserved)
    val familyCard: @Composable () -> Unit = {
        SpentCard(spent, split, daysLeft) { nav.go(Route.Budget) }
        // 혼자 쓰는 장부에서는 사람별 금액이 위와 같아 적지 않습니다.
        if (people.size > 1) { Spacer(Modifier.height(14.dp)); PeopleRow(people) { nav.go(Route.Family) } }
    }
    val flow: @Composable () -> Unit = {
        // "남은 날"만 쓰면 월급날부터 세는지 말일까지 세는지 헷갈려서(2026-11-20 리뷰) 가계부 한 달의 끝 날을 함께 씁니다.
        val last = p.end.minusDays(1)
        SectionTitle("이번 달 흐름", note = "${last.monthValue}월 ${last.dayOfMonth}일까지 ${daysLeft}일")
        SoftCard {
            Facts(facts(split.budget, spent, income, split, lastSame, pace, p, today, daysLeft))
            weekLine(split, daysLeft, pace, split.budget)?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft)
            }
        }
    }
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= WIDE
    // 맨 위: 이름·찾기·설정, 초록 판 하나, 식구마다 쓴 돈.
    val head: @Composable () -> Unit = {
        HomeTop(s, p, nav)
        if (allowanceFirst && me != null) {
            val ap = remember(s.version, today, me.id) { Stats.allowancePeriod(s, me.id, today) }
            AllowanceCard(s, me, ap, today) { nav.go(Route.Allowance) }
        } else familyCard()
    }
    val recent: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        // 바로 위 '새로 들어온 내역'에 나온 것은 되풀이하지 않습니다.
        val older = entries.filter { e -> !e.allowanceSummary && fresh.none { it.id == e.txn.id } }
        if (older.isNotEmpty()) item { Spacer(Modifier.height(18.dp)); SectionTitle("최근 내역", action = "전체", onAction = { nav.tab = Tab.LEDGER }) }
        if (older.isNotEmpty()) item {
            SoftCard(padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                older.take(6).forEach { e -> TxnRow(e, s, e.txn.id in unseen, showDate = true) { nav.go(Route.Entry(txnId = e.txn.id)) } }
            }
        }
    }
    val body: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        updateBanner(update)?.let { (title, sub) ->
            item {
                Spacer(Modifier.height(14.dp))
                SoftCard(onClick = {
                    when (val u = update) {
                        is com.jeiel85.doran.update.UpdateState.NeedsConfirm ->
                            runCatching { context.startActivity(u.confirm.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        is com.jeiel85.doran.update.UpdateState.Available, is com.jeiel85.doran.update.UpdateState.StoreUpdate ->
                            refreshScope.launch { com.jeiel85.doran.update.SelfUpdate.run(context, userInitiated = true) }
                        else -> Unit
                    }
                }, color = P.c.incomeSoft, padding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdate, null, tint = P.c.income)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                        }
                    }
                }
            }
        }

        // '정한 결제만 보내기'이고 월 용돈이 있는 사람(남편 폰)은 맨 위가 내 용돈입니다. 가계부 전체 합계는 아내 통장 출금이 대부분이라
        // 내 돈처럼 읽히면 크게 틀려 보여서, 그 아래 한 줄로 두고 누르면 펼칩니다(D-28 A). '함께 관리'하는 사람은 그대로.
        if (allowanceFirst && me != null) {
            // 내 통장(나만 보는 통장, D-46): 용돈 카드 아래 한 줄로 합계만. 누르면 자산 탭에서 통장마다 봅니다.
            if (mineBanks.isNotEmpty()) item {
                Spacer(Modifier.height(12.dp))
                val known = mineBanks.filter { it.p.balance != null }
                SoftCard(onClick = { nav.tab = Tab.ASSETS }, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CatTile("bank", 36.dp, P.c.apricotSoft)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("내 통장 ${mineBanks.size}개 · 나만 봐요", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                            Text(mineBanks.take(3).joinToString(" · ") { it.name }, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft, maxLines = 1)
                        }
                        Text(if (known.isEmpty()) "잔액 모름" else Fmt.won(known.sumOf { it.p.balance ?: 0L }),
                            style = MaterialTheme.typography.titleSmall.merge(Money), color = if (known.isEmpty()) P.c.inkSoft else P.c.ink)
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                SoftCard(onClick = { showFamily = !showFamily }, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("가족 가계부 · ${Fmt.month(p.label)}", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                            Text("쓴 돈 ${Fmt.won(spent)} · 수입 ${Fmt.won(income)}", style = MaterialTheme.typography.bodySmall.merge(Money), color = P.c.inkSoft)
                        }
                        Text(if (showFamily) "접기" else "펼치기", style = MaterialTheme.typography.labelMedium, color = P.c.pine)
                    }
                }
            }
            if (showFamily) item {
                Spacer(Modifier.height(12.dp))
                Column { familyCard() }
            }
        }

        // 새로 들어온 내역이 첫 화면에 보이게 확인할 일들보다 위에 둡니다. 새것이 없으면 최근 내역이 그 자리에 옵니다.
        if (fresh.isNotEmpty()) {
            item { Spacer(Modifier.height(18.dp)); SectionTitle("새로 들어온 내역", action = "모두 확인", go = false) { Hub.local.markAllSeen() } }
            item {
                SoftCard(padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    val c = s.canceled
                    fresh.forEach { t ->
                        val net = (t.amount - (c[t.id] ?: 0)).coerceAtLeast(0)
                        TxnRow(com.jeiel85.doran.logic.Entry(t, net, net == 0L && c[t.id] != null, counted = Stats.counts(s, t)), s, isNew = false, showDate = Fmt.date(t.at) != today) {
                            Hub.local.markSeen(listOf(t.id)); nav.go(Route.Entry(txnId = t.id))
                        }
                    }
                }
            }
        } else if (entries.isNotEmpty()) recent()
        // 정기결제 제안: 두 달 넘게 같은 가게·비슷한 금액·비슷한 날이면 등록할지 묻습니다.
        item { SuggestCard(s, today, nav) }
        // 두 폰이 각자 기록해 두 번 들어간 같은 결제(#64)
        item { DuplicatesCard(s) }
        // 월말 마감(한 달 끝 3일·다음 달 첫 3일): 수입 → 빠진 지출 → 고정지출 → 저축 순서로 점검.
        com.jeiel85.doran.logic.Review.closingPeriod(today, start)?.let { cp ->
            if (!Hub.local.checked("closed.${cp.key}")) item { Spacer(Modifier.height(14.dp)); ClosingCard(s, cp, today, id.myMemberId, settings.showSenders, nav) }
        }

        if (s.activeMembers.count { !it.isSender } <= 1) item {
            Spacer(Modifier.height(14.dp))
            SoftCard(onClick = { nav.go(Route.Invite("member")) }, color = P.c.pineSoft, padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.art_family), null, Modifier.size(64.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("배우자를 초대해 함께 써요", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                        Text("QR을 띄우면 배우자 폰에서 찍기만 하면 돼요", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    }
                    SmallButton("QR 띄우기") { nav.go(Route.Invite("member")) }
                }
            }
        }

        item { FailedRecordsCard(nav) }
        item { MisreadDepositsCard(nav) }
        item { StaleMovesCard(nav) }
        item { GapsCard(nav) }
        item { CandidatesCard(nav) }

        if (!captureOn) item {
            Spacer(Modifier.height(14.dp))
            SoftCard(onClick = { nav.go(Route.Capture) }, color = P.c.apricotSoft, padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.art_capture), null, Modifier.size(64.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("카드 알림을 자동으로 기록할까요?", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                        Text("알림 접근을 허용하면 결제하자마자 장부에 들어가요", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    }
                }
            }
        }

        if (!wide && entries.isNotEmpty()) item { Spacer(Modifier.height(18.dp)); flow() }

        if (cards.isNotEmpty()) {
            item { Spacer(Modifier.height(20.dp)); SectionTitle("카드", action = "자산", onAction = { nav.tab = Tab.ASSETS }) }
            item {
                LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(cards, key = { it.account.id }) { c -> CardTile(c, s.member(c.account.ownerId)) { nav.go(Route.AccountDetail(c.account.id)) } }
                }
            }
        }

        if (budgetLines.isNotEmpty()) {
            item { Spacer(Modifier.height(20.dp)); SectionTitle("카테고리 예산", action = "예산", onAction = { nav.go(Route.Budget) }) }
            item {
                SoftCard {
                    budgetLines.take(4).forEachIndexed { i, b ->
                        if (i > 0) Spacer(Modifier.height(14.dp))
                        val cat = s.category(b.categoryId)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CatTile(cat?.icon, 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row {
                                    Text(cat?.name ?: "", style = MaterialTheme.typography.titleSmall, color = P.c.ink, modifier = Modifier.weight(1f))
                                    Text("${Fmt.num(b.spent)} / ${Fmt.compact(b.budget)}", style = MaterialTheme.typography.bodySmall.merge(Money),
                                        color = if (b.ratio > 1) P.c.expense else P.c.inkSoft)
                                }
                                Spacer(Modifier.height(6.dp))
                                Progress(b.ratio, if (b.ratio > 0.8f) P.c.peach else P.c.pine, height = 8.dp)
                            }
                        }
                    }
                }
            }
        }

        if (me != null && me.allowance > 0 && !allowanceFirst) item {
            Spacer(Modifier.height(20.dp))
            // 남은 용돈은 용돈이 들어온 날부터(주말이면 앞 금요일, D-27). 가계부 한 달과 날짜가 다를 수 있어요.
            val ap = remember(s.version, today, me.id) { Stats.allowancePeriod(s, me.id, today) }
            val mine = remember(s.version, ap) { Stats.allowanceSpent(s, me.id, ap) }
            SoftCard(onClick = { nav.go(Route.Allowance) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatTile("allowance", 44.dp, P.c.apricotSoft)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("내 용돈", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
                        Text("${ap.start.monthValue}.${ap.start.dayOfMonth} ~ ${ap.end.minusDays(1).monthValue}.${ap.end.minusDays(1).dayOfMonth} · 가족에게는 월 합계만 보여요",
                            style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Fmt.won(me.allowance - mine), style = MaterialTheme.typography.titleMedium.merge(Money), color = P.c.ink)
                        Text("남음", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Progress(mine.toFloat() / me.allowance, P.c.peach, height = 8.dp)
            }
        }

        if (upcoming.isNotEmpty()) {
            val shown = upcoming.take(4)
            // 고정 규칙은 수입(월급 등)일 수도 있어, 제목을 보이는 내역의 종류에 맞춥니다.
            val title = "다가오는 ${com.jeiel85.doran.logic.Fixed.label(shown.map { it.first.kind })}"
            item { Spacer(Modifier.height(20.dp)); SectionTitle(title, action = "관리", onAction = { nav.go(Route.Recurring) }) }
            item {
                SoftCard(padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    shown.forEach { (r, d) ->
                        val days = ChronoUnit.DAYS.between(today, d)
                        ListRow(r.name, "${d.monthValue}월 ${d.dayOfMonth}일 · ${if (days == 1L) "내일" else "${days}일 뒤"}",
                            leading = { CatTile(s.category(r.categoryId)?.icon, 40.dp) }, money = true) {
                            Amount(r.amount, r.kind, MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }

        if (goals.isNotEmpty()) {
            item { Spacer(Modifier.height(20.dp)); SectionTitle("저축 목표", action = "전체", onAction = { nav.go(Route.Goals) }) }
            item {
                LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(goals, key = { it.id }) { g ->
                        val saved = Stats.goalSaved(s, g)
                        val done = if (g.target > 0) saved.toFloat() / g.target else 0f
                        SoftCard(Modifier.width(212.dp), onClick = { nav.go(Route.GoalEdit(g.id)) }, padding = PaddingValues(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CatTile(g.icon, 48.dp, P.c.pineSoft)
                                Spacer(Modifier.weight(1f))
                                Text("${(done * 100).toInt()}%", style = MaterialTheme.typography.titleLarge.merge(Money), color = P.c.pine)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(g.name, style = MaterialTheme.typography.titleSmall, color = P.c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Fmt.won(saved)} / ${Fmt.compact(g.target)}", style = MaterialTheme.typography.bodySmall.merge(Money), color = P.c.inkSoft)
                            Spacer(Modifier.height(8.dp))
                            Progress(done, P.c.pine, height = 8.dp)
                        }
                    }
                }
            }
        }

        if (entries.isEmpty()) item {
            Spacer(Modifier.height(16.dp))
            EmptyState(R.drawable.art_empty, "이번 달 내역이 아직 없어요", "가운데 + 버튼으로 첫 내역을 남기거나\n카드 알림 자동 기록을 켜 보세요")
        } else if (fresh.isNotEmpty()) recent()

        item { Spacer(Modifier.height(18.dp)); SyncLine(sync, id.inHousehold) { Hub.requestSync() } }
    }
    PullToSync(Modifier.fillMaxSize()) {
        if (wide) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).statusBarsPadding().padding(start = 24.dp, end = 12.dp, bottom = navBarBottom(DOCK + MIST))) {
                head()
                if (entries.isNotEmpty()) { Spacer(Modifier.height(18.dp)); flow() }
            }
            LazyColumn(Modifier.weight(1f).fillMaxHeight().statusBarsPadding(), contentPadding = PaddingValues(start = 12.dp, end = 24.dp, bottom = navBarBottom(DOCK + MIST)), content = body)
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = pageSide(16.dp), end = pageSide(16.dp), bottom = navBarBottom(DOCK + MIST))) {
            item(key = "head") { Column(Modifier.statusBarsPadding()) { head() } }
            body()
        }
    }
}

/** 이 너비(dp)부터 홈을 두 칸(왼쪽 이번 달, 오른쪽 목록)으로 나눕니다. */
const val WIDE = 840

@Composable
private fun HomeTop(s: com.jeiel85.doran.data.LedgerState, p: com.jeiel85.doran.logic.Period, nav: Nav) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // 이름이 길면 이름만 줄고 달은 늘 보입니다. 가계부 한 달이 1일에 시작하지 않으면 어느 날부터 어느 날까지인지 같이 적습니다.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            Text(s.household.name, style = MaterialTheme.typography.headlineSmall, color = P.c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
            val last = p.end.minusDays(1)
            Text("${p.label.monthValue}월" + if (p.start.dayOfMonth == 1) "" else " ${p.start.monthValue}.${p.start.dayOfMonth}~${last.monthValue}.${last.dayOfMonth}",
                Modifier.padding(start = 6.dp).alignByBaseline(), style = MaterialTheme.typography.titleSmall, color = P.c.inkSoft, maxLines = 1)
        }
        IconButton(onClick = { nav.go(Route.Search) }) { Icon(Icons.Rounded.Search, "검색", tint = P.c.ink) }
        IconButton(onClick = { nav.go(Route.Settings) }) { Icon(Icons.Rounded.Settings, "설정", tint = P.c.ink) }
    }
}

/** 새 버전이 있거나 설치 확인이 필요할 때 홈 맨 위에 띄울 문구. 앱이 떠 있으면 자동 설치를 미루므로(D-8) 여기서 누르게 합니다. */
private fun updateBanner(u: com.jeiel85.doran.update.UpdateState): Pair<String, String>? = when (u) {
    is com.jeiel85.doran.update.UpdateState.Available -> "새 버전 ${u.release.version}이 있어요" to "눌러서 바로 설치해요. 장부는 그대로예요"
    is com.jeiel85.doran.update.UpdateState.StoreUpdate -> "새 버전 ${u.version}이 나왔어요" to "눌러서 Play 스토어에서 업데이트해요. 장부는 그대로예요"
    is com.jeiel85.doran.update.UpdateState.NeedsConfirm -> "업데이트 설치를 허락해 주세요" to "${u.release.version} · 처음 한 번만 확인해요"
    is com.jeiel85.doran.update.UpdateState.Downloading -> "새 버전 받는 중 ${u.percent}%" to u.release.version
    is com.jeiel85.doran.update.UpdateState.Installing -> "업데이트 설치 중…" to "잠시 뒤 다시 열려요"
    else -> null
}

/** 위젯의 큰 금액 밑 한 줄. 홈의 초록 판과 같은 셈입니다. */
fun budgetLine(budget: Long, b: Stats.BudgetSplit, daysLeft: Int): String = when {
    budget <= 0 -> "예산을 정하면 하루에 쓸 수 있는 돈을 알려 드려요"
    b.left < 0 -> "예산보다 ${Fmt.won(-b.left)} 더 썼어요"
    b.free < 0 -> "남은 고정지출이 남은 예산보다 ${Fmt.won(-b.free)} 많아요"
    else -> "${Fmt.won(b.free)} 더 쓸 수 있어요 · 하루 ${Fmt.won(b.perDay(daysLeft))}"
}

/** 홈 맨 위 식구 칸 하나: 이름, 색 번호(0~5), 이번 달 쓴 돈. */
data class HomePerson(val name: String, val color: Int, val spent: Long)

/** 식구 칸은 여섯까지만 놓습니다. 넘으면 다섯을 두고 나머지를 한 칸으로 묶어, 칸을 다 더하면 늘 쓴 돈 합계가 됩니다. */
const val PEOPLE_MAX = 6

fun homePeople(s: com.jeiel85.doran.data.LedgerState, byMember: List<Pair<String?, Long>>, showSenders: Boolean): List<HomePerson> {
    val sums = byMember.toMap()
    val here = s.activeMembers.filter { !it.isSender || showSenders }
    val ids = here.map { it.id }.toSet()
    val all = here.map { HomePerson(it.name, it.color, sums[it.id] ?: 0L) } +
        // 가계부에서 나간 사람이 이 달에 쓴 돈이 있으면 그대로 보입니다.
        byMember.filter { (id, v) -> id != null && id != Stats.FAMILY && id !in ids && v != 0L }.map { (id, v) -> HomePerson(s.member(id)?.name ?: "가족", s.member(id)?.color ?: 5, v) } +
        listOfNotNull(sums[Stats.FAMILY]?.takeIf { it != 0L }?.let { HomePerson("가족 카드", 5, it) }, sums[null]?.takeIf { it != 0L }?.let { HomePerson("공동", 5, it) })
    if (all.size <= PEOPLE_MAX) return all
    val rest = all.drop(PEOPLE_MAX - 1)
    return all.take(PEOPLE_MAX - 1) + HomePerson("외 ${rest.size}명", 5, rest.sumOf { it.spent })
}

/** 이번 달 쓴 돈 → 막대 → 더 쓸 수 있는 돈과 하루치. 홈에서 초록 판은 이것 하나입니다. */
@Composable
private fun SpentCard(spent: Long, b: Stats.BudgetSplit, daysLeft: Int, onClick: () -> Unit) {
    HeroCard(R.drawable.art_coin, "이번 달 쓴 돈", Fmt.won(spent), colors = P.c.hero, artSize = 104.dp, onClick = onClick) {
        if (b.budget <= 0) {
            Spacer(Modifier.height(12.dp))
            Text("예산을 정하면 하루에 쓸 수 있는 돈을 알려 드려요", style = MaterialTheme.typography.bodyMedium, color = OnHero.ink)
            return@HeroCard
        }
        Spacer(Modifier.height(14.dp))
        BudgetGauge(b)
        Spacer(Modifier.height(14.dp))
        when {
            b.left < 0 -> TwoNumbers("예산보다 더 쓴 돈", Fmt.won(-b.left), "이 달이 끝나기까지", "${daysLeft}일", OnHero.warn)
            b.free < 0 -> TwoNumbers("남은 예산", Fmt.won(b.left), "나갈 고정지출", Fmt.won(b.reserved), OnHero.warn)
            else -> TwoNumbers("더 쓸 수 있는 돈", Fmt.won(b.free), "하루에", Fmt.won(b.perDay(daysLeft)))
        }
        if (b.reserved > 0 && b.left >= 0) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val stripe = if (b.free < 0) OnHero.warn else OnHero.butter
                androidx.compose.foundation.Canvas(Modifier.size(width = 16.dp, height = 10.dp).clip(rounded(5.dp))) { stripes(stripe, 0f, size.width) }
                Spacer(Modifier.width(7.dp))
                Text(if (b.free < 0) "고정지출까지 나가면 ${Fmt.won(-b.free)} 모자라요" else "앞으로 나갈 고정지출 ${Fmt.won(b.reserved)}은 뺐어요",
                    style = MaterialTheme.typography.bodySmall.merge(Money).copy(fontWeight = FontWeight.Medium), color = OnHero.soft)
            }
        }
    }
}

/** 초록 판 아래쪽의 두 숫자. 왼쪽은 왼쪽 맞춤, 오른쪽은 오른쪽 맞춤이고 좁으면 위아래로 놓습니다. */
@Composable
private fun TwoNumbers(label: String, value: String, label2: String, value2: String, color: Color = OnHero.ink) {
    val style = MaterialTheme.typography.titleLarge.merge(Money).copy(fontWeight = FontWeight.ExtraBold)
    val one: @Composable (Modifier, String, String, Color, Boolean) -> Unit = { m, l, v, c, end ->
        Column(m.semantics(mergeDescendants = true) {}, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
            Text(l, style = MaterialTheme.typography.bodySmall, color = OnHero.soft)
            FitText(v, style, c, minSize = 13.sp, textAlign = if (end) androidx.compose.ui.text.style.TextAlign.End else null)
        }
    }
    if (roomyRow()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        one(Modifier.weight(1.25f), label, value, color, false)
        one(Modifier.weight(1f), label2, value2, OnHero.ink, true)
    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        one(Modifier, label, value, color, false)
        one(Modifier, label2, value2, OnHero.ink, false)
    }
}

/** 식구마다 이번 달 쓴 돈. 한 줄에 셋, 넷이면 둘씩, 좁은 화면의 큰 글꼴에서도 둘씩. */
@Composable
private fun PeopleRow(people: List<HomePerson>, onClick: () -> Unit) {
    val columns = if (!roomyRow() || people.size == 4) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        people.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { one ->
                    Column(Modifier.weight(1f).clip(rounded(22.dp)).background(P.c.surface).clickable(onClickLabel = "가족 보기", onClick = onClick)
                        .semantics(mergeDescendants = true) {}.padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Initial(one.name.removePrefix("외 "), one.color, 26.dp)
                            Spacer(Modifier.width(7.dp))
                            Text(one.name, style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(6.dp))
                        FitText(Fmt.won(one.spent), MaterialTheme.typography.titleMedium.merge(Money), P.c.ink, minSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** 이번 달 페이스(D-35)와 수입·지난달 견줌. 하루 권장은 고정지출을 뺀 남은 예산을 남은 날로 나눈 값입니다. */
@Composable
private fun facts(budget: Long, spent: Long, income: Long, b: Stats.BudgetSplit, lastSame: Long?, pace: Stats.Pace?,
                  p: com.jeiel85.doran.logic.Period, today: LocalDate, daysLeft: Int): List<Fact> = buildList {
    if (pace != null) add(Fact("이대로면 월말에", Fmt.won(pace.projected), when {
        budget <= 0 || spent > budget -> null
        pace.overDay != null -> "${pace.overDay.monthValue}월 ${pace.overDay.dayOfMonth}일에 예산을 넘어요"
        pace.projected > budget -> "예산을 넘어요"
        else -> "예산 안이에요"
    }, if (budget > 0 && pace.projected > budget) P.c.expense else null))
    // 첫 3일: 평균이 크게 흔들려 아직 셈하지 않습니다. 기록이 전혀 없을 때는 말하지 않습니다.
    else if (spent > 0 && today.isBefore(p.start.plusDays(Stats.PACE_MIN_DAYS.toLong()))) add(Fact("이대로면 월말에", "아직 몰라요", "기록이 ${Stats.PACE_MIN_DAYS}일 쌓이면 보여 드려요", P.c.inkSoft))
    if (budget > 0 && pace != null) add(Fact("하루에 쓰는 돈", Fmt.won(pace.dailyVariable), "하루 ${Fmt.won(b.perDay(daysLeft))}까지 쓸 수 있어요"))
    // 지난달 같은 때까지와 견줌: 한 달 전체와 견주면 월말이 아니면 늘 덜 쓴 것처럼 보여서(뱅크샐러드·똑똑 방식).
    lastSame?.let { prev ->
        val diff = spent - prev
        add(Fact("지난달 이때보다", if (diff == 0L) "같아요" else "${Fmt.compact(kotlin.math.abs(diff))}원", when { diff > 0 -> "더 썼어요"; diff < 0 -> "덜 썼어요"; else -> null }))
    }
    add(Fact("들어온 돈", "+" + Fmt.won(income), "쓰고 남은 돈 ${Fmt.won(income - spent)}", P.c.income))
}

/** 앞으로 며칠(최대 7일)을 한 덩어리로: 월 예산을 주 단위 행동으로 바꿔 줍니다(비주얼 "남은 한 주간 ○만원 이하로"). */
private fun weekLine(b: Stats.BudgetSplit, daysLeft: Int, pace: Stats.Pace?, budget: Long): String? {
    val days = minOf(7, daysLeft)
    val week = b.perDay(daysLeft) * days / 1_000 * 1_000
    return if (budget > 0 && pace != null && b.free > 0 && days >= 2 && week > 0) "앞으로 ${days}일 동안 ${Fmt.compact(week)}원 이하로 쓰면 예산 안이에요" else null
}

/** 앞으로 나갈 고정지출 몫: 흐린 바탕에 빗금. 막대와 그 아래 설명의 작은 견본이 같이 씁니다. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.stripes(color: Color, from: Float, width: Float) {
    drawRect(color.copy(alpha = 0.38f), androidx.compose.ui.geometry.Offset(from, 0f), androidx.compose.ui.geometry.Size(width, size.height))
    val step = 6.dp.toPx()
    clipRect(from, 0f, from + width, size.height) {
        var x = from - size.height
        while (x < from + width) {
            drawLine(color.copy(alpha = 0.95f), androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), 1.6.dp.toPx())
            x += step
        }
    }
}

/** 예산 막대: 쓴 돈(노랑) 뒤에 앞으로 나갈 고정지출을 빗금으로 잇습니다. 그 뒤 빈 자리가 실제로 더 쓸 수 있는 돈입니다. */
@Composable
private fun BudgetGauge(b: Stats.BudgetSplit) {
    val desc = "예산 ${Fmt.won(b.budget)} 중 쓴 돈 ${Fmt.won(b.spent)}, 앞으로 나갈 고정지출 ${Fmt.won(b.reserved)}, 쓸 수 있는 돈 ${Fmt.won(b.free.coerceAtLeast(0))}"
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).semantics { contentDescription = desc }) {
        val (spent, planned) = b.shares()
        drawRect(Color.White.copy(alpha = 0.18f))
        if (planned > 0f) stripes(if (b.free < 0) OnHero.warn else OnHero.butter, size.width * spent, size.width * planned)
        if (spent > 0f) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(if (b.left < 0) OnHero.warn else OnHero.butter, size = androidx.compose.ui.geometry.Size((size.width * spent).coerceAtLeast(size.height), size.height), cornerRadius = r)
        }
    }
}

/** 카드 한 장: 카드 주인의 색. */
@Composable
fun CardTile(c: com.jeiel85.doran.logic.CardStatus, owner: com.jeiel85.doran.model.Member?, onClick: () -> Unit) {
    val ink = Color.White
    val soft = Color(0xE6FFFFFF)
    Box(
        Modifier.width(236.dp).height(150.dp).clip(rounded(24.dp)).background(Brush.linearGradient(memberCard(owner?.color ?: 5)))
            .clickable(onClick = onClick).padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.account.name, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (c.account.family) Text("가족 카드", style = MaterialTheme.typography.labelMedium, color = soft)
                else if (owner != null) Text(owner.name, style = MaterialTheme.typography.labelMedium, color = soft)
            }
            Spacer(Modifier.weight(1f))
            Text("이번 달", style = MaterialTheme.typography.bodySmall, color = soft)
            FitText(Fmt.won(c.monthSpent), MaterialTheme.typography.headlineSmall.merge(Money), ink, minSize = 14.sp)
            // 카드 예산·실적 목표(D-39)
            listOfNotNull(
                c.account.monthBudget.takeIf { it > 0 }?.let { "예산 ${c.monthSpent * 100 / it}%" },
                c.account.perfGoal.takeIf { it > 0 }?.let { g -> if (c.cycleSpent >= g) "실적 채움" else "실적까지 ${Fmt.compact(g - c.cycleSpent)}원" },
            ).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = ink) }
            Spacer(Modifier.height(2.dp))
            Text(
                listOfNotNull(
                    c.issuerCumulative?.let { "카드사 누적 ${Fmt.compact(it)}" },
                    c.dueDate?.let { "${it.monthValue}/${it.dayOfMonth} 결제 ${Fmt.compact(c.dueAmount)}" },
                ).joinToString(" · ").ifEmpty {
                    // 체크카드는 청구가 없어 결제일을 묻지 않습니다(D-29).
                    if (c.account.type == AccountType.CHECK) "체크카드 · 통장에서 바로 나가요" else "결제일을 정하면 결제 예정액을 보여 드려요"
                },
                style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 당겨서 동기화. 동그라미는 손으로 당겼을 때만 띄웁니다. 저절로 도는 동기화에도 띄우면 금액과 날짜를 가립니다(진행은 [SyncLine]에 나옵니다). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToSync(modifier: Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var pulled by remember { mutableStateOf(false) }
    PullToRefreshBox(pulled, { pulled = true; scope.launch { try { Hub.sync.sync() } finally { pulled = false } } }, modifier) { content() }
}

@Composable
fun SyncLine(sync: com.jeiel85.doran.sync.SyncStatus, inHousehold: Boolean, onRetry: () -> Unit) {
    if (!inHousehold) return
    val (icon, text, color) = when {
        sync.removed -> Triple(Icons.Rounded.CloudOff, "이 폰이 가족 가계부에서 빠졌어요. 가족 화면에서 다시 연결하세요", P.c.danger)
        sync.running -> Triple(Icons.Rounded.Sync, "동기화하는 중…", P.c.inkSoft)
        sync.error != null -> Triple(Icons.Rounded.CloudOff, "${sync.error} · 눌러서 다시 시도", P.c.apricot)
        sync.pending > 0 -> Triple(Icons.Rounded.Sync, "올릴 변경 ${sync.pending}건 대기 중", P.c.inkSoft)
        else -> Triple(Icons.Rounded.CloudDone, "동기화됨 · ${Fmt.relative(sync.lastOkAt)}" + if (Hub.sync.realtime) "" else " · 실시간 알림 꺼짐", P.c.inkFaint)
    }
    Row(Modifier.fillMaxWidth().clip(rounded(12.dp)).clickable(onClick = onRetry).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** 보내기 전용 폰(부모님 폰): 장부 대신 보낸 기록과 연결 상태. */
@Composable
private fun SenderHome(nav: Nav) {
    val id by Hub.identity.state.collectAsStateWithLifecycle()
    val logs = remember(id) { Hub.db.captures(30) }
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val captureOn = remember(tick) { CaptureService.isEnabled(context) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = pageSide(20.dp), end = pageSide(20.dp), bottom = navBarBottom(DOCK + MIST))) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("도너디 · 보내기", style = MaterialTheme.typography.headlineSmall, color = P.c.ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { nav.go(Route.Settings) }) { Icon(Icons.Rounded.Settings, "설정", tint = P.c.ink) }
            }
        }
        item {
            SoftCard {
                Image(painterResource(R.drawable.art_family), null, Modifier.fillMaxWidth().height(150.dp))
                Spacer(Modifier.height(10.dp))
                Text(if (id.outLinks.isEmpty()) "아직 연결된 가족이 없어요"
                else id.outLinks.joinToString { l -> (l.memberName?.let { "'$it' 이름으로 " } ?: "") + l.label } + "에 보내고 있어요",
                    style = MaterialTheme.typography.headlineSmall, color = P.c.ink)
                val today = remember(logs) { logs.count { Fmt.date(it.at) == LocalDate.now(Fmt.zone) && it.result.contains("보냄") } }
                if (id.outLinks.isNotEmpty()) Text("오늘 보낸 카드·은행 알림 ${today}건", style = MaterialTheme.typography.titleMedium, color = P.c.pine)
                Text(if (captureOn) "카드·은행 알림이 오면 자동으로 보내요" else "알림 접근을 허용해야 보낼 수 있어요",
                    style = MaterialTheme.typography.bodyMedium, color = if (captureOn) P.c.inkSoft else P.c.apricot)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("QR 찍어서 연결") { nav.go(Route.Join()) }
                    SmallButton("알림 골라 보내기") { nav.go(Route.CaptureLog) }
                    SmallButton("알림 설정") { nav.go(Route.Capture) }
                }
            }
        }
        if (id.outLinks.isNotEmpty()) item {
            Spacer(Modifier.height(12.dp))
            SoftCard(padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                id.outLinks.forEach { l ->
                    ListRow("'${l.label}'에 보내는 알림",
                        (if (l.issuers.isEmpty()) "카드·은행 알림 전부" else l.issuers.joinToString()) + " · 눌러서 바꾸기",
                        Icons.Rounded.Send, P.c.apricot, onClick = { nav.go(Route.LinkScope(l.spaceId)) })
                }
            }
        }
        item { CandidatesCard(nav) }
        item { Spacer(Modifier.height(20.dp)); SectionTitle("보낸 기록") }
        if (logs.isEmpty()) item { Text("아직 보낸 알림이 없어요", style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft) }
        items(logs, key = { it.id }) { l ->
            ListRow(l.title ?: l.text.take(24), "${Fmt.full(l.at)} · ${l.result}", icon = Icons.Rounded.NotificationsActive, tint = P.c.apricot)
        }
    }
}

/** 용돈이 맨 위인 폰의 초록 판(D-28 A): 이번 용돈 기간의 남은 용돈. 용돈 날(주말이면 앞 금요일)부터 다음 용돈 전날까지(D-27). */
@Composable
private fun AllowanceCard(s: com.jeiel85.doran.data.LedgerState, me: com.jeiel85.doran.model.Member, ap: com.jeiel85.doran.logic.Period, today: LocalDate, onClick: () -> Unit) {
    val spent = remember(s.version, ap) { Stats.allowanceSpent(s, me.id, ap) }
    val left = me.allowance - spent
    val last = ap.end.minusDays(1)
    val dow = listOf("월", "화", "수", "목", "금", "토", "일")[ap.end.dayOfWeek.value - 1]
    // 용돈(월급) 들어온 날부터 거꾸로 줄어드는 날 수(2026-11-20 리뷰). 오늘도 쓸 수 있는 날이라 오늘을 넣어 셉니다.
    val daysLeft = ChronoUnit.DAYS.between(today, ap.end).toInt().coerceAtLeast(1)
    HeroCard(R.drawable.art_coin, if (left >= 0) "남은 용돈" else "용돈보다 더 쓴 돈", Fmt.won(kotlin.math.abs(left)), colors = P.c.hero, artSize = 104.dp, onClick = onClick) {
        Spacer(Modifier.height(14.dp))
        BudgetGauge(Stats.BudgetSplit(me.allowance, spent, 0))
        Spacer(Modifier.height(14.dp))
        TwoNumbers("월 용돈 가운데 쓴 돈", Fmt.won(spent), if (left > 0) "하루에" else "다음 용돈까지", if (left > 0) Fmt.won(left / daysLeft) else "${daysLeft}일")
        Spacer(Modifier.height(10.dp))
        Text("월 용돈 ${Fmt.won(me.allowance)} · ${ap.start.monthValue}.${ap.start.dayOfMonth} ~ ${last.monthValue}.${last.dayOfMonth} · 다음 용돈 ${ap.end.monthValue}월 ${ap.end.dayOfMonth}일(${dow}), ${daysLeft}일 뒤",
            style = MaterialTheme.typography.bodySmall.merge(Money).copy(fontWeight = FontWeight.Medium), color = OnHero.soft)
    }
}
