package com.jeiel85.doran.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeiel85.doran.R
import com.jeiel85.doran.core.Hub
import com.jeiel85.doran.model.Kind
import com.jeiel85.doran.sync.Pairing
import com.jeiel85.doran.update.SelfUpdate
import java.time.LocalDate

/** 화면 경로. 탭 4개(홈·내역·통계·자산) 위에 하위 화면을 쌓습니다. */
sealed interface Route {
    data object Main : Route
    /** [copyOf]: 그 내역의 내용·금액·결제 수단을 채운 새 내역(복제). */
    data class Entry(val txnId: String? = null, val kind: Kind = Kind.EXPENSE, val date: LocalDate? = null, val copyOf: String? = null) : Route
    data object Family : Route
    data object Capture : Route
    data object CaptureLog : Route
    data object Settings : Route
    data object Budget : Route
    data object Recurring : Route
    /** [fromTxn]: 그 내역으로 채운 새 규칙("정기결제로 등록"). 저장하면 그 내역도 이 규칙에 잇습니다. */
    data class RecurringEdit(val id: String?, val fromTxn: String? = null) : Route
    data object Goals : Route
    data class GoalEdit(val id: String?) : Route
    data class AccountEdit(val id: String?) : Route
    /** 계좌·카드 한 곳의 입출금과 잔액(D-33). */
    data class AccountDetail(val id: String) : Route
    /** 나만 보는 통장(공유 범위 밖 은행, 이 폰에만, D-33). */
    data class PrivateBank(val bank: String) : Route
    data class PrivateBankEdit(val bank: String) : Route
    data object Allowance : Route
    data object Categories : Route
    data object Search : Route
    /** [name]: 보내는 가족을 같은 이름으로 다시 초대(이름 고르기 건너뜀). */
    data class Invite(val role: String, val name: String? = null) : Route
    data class CategoryTxns(val categoryId: String, val month: String) : Route
    data class SendPicked(val logId: Long) : Route
    data class Share(val memberId: String) : Route
    data object Receipts : Route
    /** 연간 리포트(편한가계부 결산·연말 회고). */
    data class YearReport(val year: Int) : Route
    /** 보내는 폰: 이 링크로 보낼 카드·은행(D-6). */
    data class LinkScope(val spaceId: String) : Route
    data class Join(val link: String? = null) : Route
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("홈", Icons.Rounded.Home), LEDGER("내역", Icons.Rounded.CalendarMonth),
    STATS("통계", Icons.Rounded.PieChart), ASSETS("자산", Icons.Rounded.AccountBalanceWallet)
}

class Nav {
    val stack = mutableStateListOf<Route>(Route.Main)
    var tab by mutableStateOf(Tab.HOME)
    /** 내역 탭에서 보던 달·고른 날·거르기. 내역을 열고 돌아와도 그 자리에 있도록 탭 화면 밖에 둡니다. */
    val ledger = LedgerView()
    /** 복제할 때 고치던 화면 그대로의 내역(저장 안 한 고침 포함). 복제 화면이 한 번 읽고 비웁니다. */
    var copyDraft: com.jeiel85.doran.model.Txn? = null

    /** 가운데 + 버튼이 쓸 날짜: 내역 달력에서 날을 골라 두었으면 그날, 아니면 오늘(null). */
    fun addDate(): LocalDate? = if (tab == Tab.LEDGER) ledger.shownDay() else null
    val top: Route get() = stack.last()
    fun go(r: Route) { stack.add(r) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

class MainActivity : FragmentActivity() {
    private val nav = Nav()
    private var locked by mutableStateOf(false)
    /** 웹 안내 페이지·카메라에서 받은 초대 링크. 온보딩 전이면 온보딩이, 뒤면 합류 화면이 이어 받습니다. */
    private var pendingInvite by mutableStateOf<String?>(null)
    private var lastStop = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Hub.init(this)
        locked = Hub.settings.value.appLock
        nav.ledger.restore(savedInstanceState)
        handle(intent)
        setContent {
            val settings by Hub.settings.collectAsStateWithLifecycle()
            val id by Hub.identity.state.collectAsStateWithLifecycle()
            // 앱 테마를 폰 설정과 다르게 고르면 상태 표시줄 아이콘 색도 따라 바꿔야 보입니다.
            val dark = when (settings.theme) { "light" -> false; "dark" -> true; else -> androidx.compose.foundation.isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            DoranTheme(settings.theme) {
                Box(Modifier.fillMaxSize().background(P.c.bg)) {
                    when {
                        locked -> LockScreen { authenticate() }
                        !id.onboarded -> Onboarding(pendingInvite)
                        // 좌우는 카메라 구멍·가로 내비 바만큼 띄웁니다(폴더블·멀티윈도, #84). 위아래는 화면마다 처리하고 아래 띠가 덮습니다.
                        else -> Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) { Root(nav) }
                    }
                    // 지운 뒤 되돌리기 띠: 하단 막대(높이 약 86dp) 위에 띄웁니다.
                    if (!locked && id.onboarded) UndoBar(Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottom(96.dp)))
                    // 화면은 시스템 바 밑까지 그려지므로(edge-to-edge) 스크롤한 내용이 위 상태 표시줄·아래 뒤로/홈/최근 앱 버튼과
                    // 겹쳐 보이지 않게 그 자리에 배경색 띠를 덮습니다. 제스처 탐색이면 아래 띠는 얇은 막대 높이만큼만 생깁니다.
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(P.c.bg))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).background(P.c.bg))
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val link = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString
        if (link != null && Pairing.parse(link) != null) {
            pendingInvite = link
            if (Hub.identity.value.onboarded) { nav.home(); nav.go(Route.Join(link)) }
            intent.data = null
            return
        }
        if (intent?.getBooleanExtra(Notifier.EXTRA_NEW, false) == true) {
            intent.removeExtra(Notifier.EXTRA_NEW)
            nav.home(); nav.go(Route.Entry())
            return
        }
        val txn = intent?.getStringExtra(Notifier.EXTRA_TXN) ?: return
        nav.home()
        nav.go(Route.Entry(txnId = txn))
        intent.removeExtra(Notifier.EXTRA_TXN)
    }

    override fun onStart() {
        super.onStart()
        // 30초 넘게 밖에 있다 돌아오면 다시 잠급니다.
        if (Hub.settings.value.appLock && lastStop > 0 && System.currentTimeMillis() - lastStop > 30_000) locked = true
        if (locked) authenticate()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        nav.ledger.save(outState)
    }

    override fun onResume() {
        super.onResume()
        SelfUpdate.onAppVisible(true)
        Hub.requestSync()
    }

    override fun onPause() {
        super.onPause()
        SelfUpdate.onAppVisible(false)
    }

    override fun onStop() {
        super.onStop()
        lastStop = System.currentTimeMillis()
    }

    /** 폰의 지문·얼굴·화면 잠금 PIN으로 엽니다 (DECISIONS.md D-10). */
    private fun authenticate() {
        val authenticators = if (Build.VERSION.SDK_INT >= 30) Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL
        else Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked = false }
        })
        val info = BiometricPrompt.PromptInfo.Builder().setTitle("둥지 열기").setSubtitle("가계부를 보려면 잠금을 풀어 주세요")
            .setAllowedAuthenticators(authenticators).build()
        runCatching { prompt.authenticate(info) }.onFailure {
            // 폰에 화면 잠금이 아예 없으면 잠글 수 없으므로 잠금을 끕니다(설정 화면에서 안내).
            Hub.local.update { s -> s.copy(appLock = false) }
            locked = false
        }
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(R.mipmap.ic_launcher_foreground), null, Modifier.size(140.dp))
        Text("둥지", style = MaterialTheme.typography.headlineSmall, color = P.c.ink)
        Spacer(Modifier.height(6.dp))
        Text("우리 집 가계부가 잠겨 있어요", style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft)
        Spacer(Modifier.height(32.dp))
        Row(Modifier.clip(RoundedCornerShape(18.dp)).background(P.c.pine).clickable(onClick = onUnlock).padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = Color.White)
            Spacer(Modifier.size(8.dp))
            Text("잠금 풀기", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Root(nav: Nav) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED && Hub.local.once("ask.postNotifications")) {
            askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    BackHandler(enabled = nav.stack.size > 1 || nav.tab != Tab.HOME) {
        if (!nav.back()) nav.tab = Tab.HOME
    }
    LaunchedEffect(Unit) { Hub.requestSync() }
    AnimatedContent(
        targetState = nav.top,
        transitionSpec = {
            val forward = nav.stack.size > 1 && targetState == nav.top && initialState != targetState && targetState != Route.Main
            if (forward) (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200))) togetherWith fadeOut(tween(150))
            else fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(180)))
        },
        label = "route",
    ) { route ->
        when (route) {
            Route.Main -> MainTabs(nav)
            is Route.Entry -> EntryScreen(route, nav)
            Route.Family -> FamilyScreen(nav)
            Route.Capture -> CaptureScreen(nav)
            Route.CaptureLog -> CaptureLogScreen(nav)
            Route.Settings -> SettingsScreen(nav)
            Route.Budget -> BudgetScreen(nav)
            Route.Recurring -> RecurringScreen(nav)
            is Route.RecurringEdit -> RecurringEditScreen(route.id, nav, route.fromTxn)
            Route.Goals -> GoalsScreen(nav)
            is Route.GoalEdit -> GoalEditScreen(route.id, nav)
            is Route.AccountEdit -> AccountEditScreen(route.id, nav)
            is Route.AccountDetail -> AccountDetailScreen(route.id, nav)
            is Route.PrivateBank -> PrivateBankScreen(route.bank, nav)
            is Route.PrivateBankEdit -> PrivateBankEditScreen(route.bank, nav)
            Route.Allowance -> AllowanceScreen(nav)
            Route.Categories -> CategoriesScreen(nav)
            Route.Search -> SearchScreen(nav)
            is Route.Invite -> InviteScreen(route.role, nav, route.name)
            is Route.CategoryTxns -> CategoryTxnsScreen(route.categoryId, route.month, nav)
            is Route.SendPicked -> SendPickedScreen(route.logId, nav)
            is Route.Share -> ShareScreen(route.memberId, nav)
            Route.Receipts -> ReceiptsScreen(nav)
            is Route.YearReport -> YearReportScreen(route.year, nav)
            is Route.LinkScope -> LinkScopeScreen(route.spaceId, nav)
            is Route.Join -> JoinScreen(route.link, nav)
        }
    }
}

@Composable
private fun MainTabs(nav: Nav) {
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(nav.tab, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "tab") { tab ->
            when (tab) {
                Tab.HOME -> HomeScreen(nav)
                Tab.LEDGER -> LedgerScreen(nav)
                Tab.STATS -> StatsScreen(nav)
                Tab.ASSETS -> AssetsScreen(nav)
            }
        }
        BottomBar(nav, Modifier.align(Alignment.BottomCenter))
    }
}

/** 떠 있는 하단 막대: 탭 4개 사이 가운데에 + 버튼. */
@Composable
private fun BottomBar(nav: Nav, modifier: Modifier) {
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            // 큰 글꼴에서 탭 글자가 잘리지 않게 높이는 최소값만 둡니다(BENCHMARK.md 7-4).
            Modifier.fillMaxWidth().heightIn(min = 66.dp)
                .shadow(18.dp, RoundedCornerShape(24.dp), ambientColor = P.c.shadow, spotColor = Color(0x22000000))
                .clip(RoundedCornerShape(24.dp)).background(P.c.surface).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Tab.HOME, Tab.LEDGER).forEach { TabItem(it, nav, Modifier.weight(1f)) }
            Spacer(Modifier.weight(1f))
            listOf(Tab.STATS, Tab.ASSETS).forEach { TabItem(it, nav, Modifier.weight(1f)) }
        }
        Box(
            Modifier.align(Alignment.Center).offset(y = (-14).dp).size(60.dp)
                .shadow(14.dp, CircleShape, spotColor = P.c.pine.copy(alpha = 0.5f))
                .clip(CircleShape).background(P.c.pine)
                .clickable { nav.go(Route.Entry(date = nav.addDate())) },
            contentAlignment = Alignment.Center,
        ) {
            // 내역 달력에서 다른 날을 골라 두었으면 그날로 씁니다. 화면 읽기 프로그램에도 어느 날로 쓰는지 알려 줍니다.
            val day = nav.addDate()?.takeIf { it != LocalDate.now(com.jeiel85.doran.core.Fmt.zone) }
            Icon(Icons.Rounded.Add, day?.let { "${it.monthValue}월 ${it.dayOfMonth}일 내역 쓰기" } ?: "내역 쓰기", tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun TabItem(tab: Tab, nav: Nav, modifier: Modifier) {
    val selected = nav.tab == tab
    Column(
        // 내역 탭에 있는데 한 번 더 누르면 오늘로 돌아옵니다(다른 화면을 다녀와도 보던 날에 남아 있으므로).
        // 탭 역할·선택 상태를 화면 읽기에 알리고, 아이콘 설명은 빼서 "내역 내역"으로 두 번 읽히지 않게 합니다.
        modifier.clip(RoundedCornerShape(16.dp)).selectable(selected = selected, role = androidx.compose.ui.semantics.Role.Tab) {
            if (selected && tab == Tab.LEDGER) nav.ledger.show(LocalDate.now(com.jeiel85.doran.core.Fmt.zone)) else nav.tab = tab
        }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon, null, tint = if (selected) P.c.pine else P.c.inkFaint, modifier = Modifier.size(24.dp))
        Text(tab.label, style = MaterialTheme.typography.labelMedium, color = if (selected) P.c.pine else P.c.inkFaint)
    }
}
