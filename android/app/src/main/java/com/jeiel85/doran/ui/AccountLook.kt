package com.jeiel85.doran.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jeiel85.doran.model.Account
import com.jeiel85.doran.model.AccountType

/**
 * 계좌·통장 아이콘 꾸미기(D-46, 비주얼 가계부의 계좌 관리): 고를 수 있는 그림과 바탕색. 색 0은 기본 바탕([P.c.surface2]),
 * 1부터 [chartColors]를 옅게 깐 것. 그림은 카테고리 그림([Art])을 그대로 씁니다.
 */
val ACCOUNT_ICONS = listOf(
    "bank", "savings", "card", "cash", "invest", "allowance", "salary", "side", "interest", "housing",
    "travel", "gift", "education", "childcare", "pets", "car", "medical", "shopping", "insurance", "etc",
)

/** 바탕색 고르기에 보이는 색 수(0 기본 + 1..[ACCOUNT_COLORS]). */
const val ACCOUNT_COLORS = 8

/** 종류마다의 기본 그림. */
fun typeIcon(type: AccountType): String = when (type) {
    AccountType.CASH -> "cash"; AccountType.CARD, AccountType.CHECK -> "card"
    AccountType.SAVINGS -> "savings"; AccountType.INVEST -> "invest"; AccountType.LOAN -> "tax"
    AccountType.POINT -> "income_etc"; AccountType.BANK -> "bank"
}

/** 바탕색 [i](0 기본). */
@Composable
fun accountTint(i: Int): Color = if (i <= 0) P.c.surface2 else chartColors[(i - 1) % chartColors.size].copy(alpha = if (P.c.dark) 0.34f else 0.22f)

/** 고른 바탕색의 진한 색(고르기 동그라미). */
private fun accountSolid(i: Int): Color = chartColors[(i - 1) % chartColors.size]

/** 계좌 [a]의 아이콘 타일: 고른 그림·색, 없으면 종류 그림. */
@Composable
fun AccountTile(a: Account, size: Dp = 42.dp) {
    CatTile(a.icon ?: typeIcon(a.type), size, accountTint(a.color))
}

/** 그림과 바탕색 고르기. 미리보기 타일을 맨 앞에 둡니다. */
@Composable
fun IconColorPicker(icon: String, color: Int, onIcon: (String) -> Unit, onColor: (Int) -> Unit) {
    Column {
        Text("아이콘", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ACCOUNT_ICONS.forEach { name ->
                val on = name == icon
                Box(Modifier.clip(RoundedCornerShape(16.dp)).border(2.dp, if (on) P.c.pine else Color.Transparent, RoundedCornerShape(16.dp))
                    .selectable(selected = on, onClick = { onIcon(name) })) {
                    CatTile(name, 48.dp, if (on) accountTint(color) else P.c.surface2)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("바탕색", style = MaterialTheme.typography.titleSmall, color = P.c.ink)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (0..ACCOUNT_COLORS).forEach { i ->
                val on = i == color
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (i == 0) P.c.surface2 else accountSolid(i))
                    .border(1.dp, P.c.line, CircleShape).selectable(selected = on, onClick = { onColor(i) }),
                    contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Rounded.Check, if (i == 0) "기본 색" else "색 $i", tint = if (i == 0) P.c.ink else Color.White,
                        modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** 나만 보는 통장 하나와 이 폰에서 꾸민 것(D-46). */
data class MineBank(val p: com.jeiel85.doran.logic.Banks.Private, val look: com.jeiel85.doran.logic.Banks.Look?) {
    /** 고른 이름, 없으면 통장 이름("KB국민은행 ···886"). */
    val name: String get() = look?.name ?: p.bank
    val icon: String get() = look?.icon ?: "bank"
    val color: Int get() = look?.color ?: 0
    val hidden: Boolean get() = look?.hidden == true
}

/** 이 폰의 나만 보는 통장과 꾸민 것. 알림 원문을 읽으니 IO 스레드에서. */
fun mineBanks(): List<MineBank> {
    val looks = com.jeiel85.doran.core.Hub.capture.privateLooks()
    return com.jeiel85.doran.core.Hub.capture.privateBanks().map { MineBank(it, com.jeiel85.doran.logic.Banks.lookOf(it, looks)) }
}

/** 보정 한 줄(D-46): "알림 잔액으로 맞추며 기록에 없던 +3,000원". 차이가 없으면 null. */
fun fixLine(fix: Long?): String? = fix?.takeIf { it != 0L }?.let {
    "마지막 잔액 맞춤에서 기록에 없던 ${if (it > 0) "+" else "−"}${com.jeiel85.doran.core.Fmt.won(kotlin.math.abs(it))}"
}
