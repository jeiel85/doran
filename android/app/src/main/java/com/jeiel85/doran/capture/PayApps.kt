package com.jeiel85.doran.capture

import com.jeiel85.doran.model.Defaults
import com.jeiel85.doran.model.Kind
import com.jeiel85.doran.model.Txn
import org.json.JSONObject

/**
 * 받는 곳이 간편결제 앱인 은행 출금(DECISIONS.md D-48): "네이버페이메" −3,400원처럼 은행 알림에는 간편결제 앱 이름만 보이고 실제 가게
 * (메가커피)는 간편결제 알림에만 있습니다. 그 알림이 짝으로 오면 [SamePayment]가 가게를 보태지만, 오지 않으면 가게 이름 사전이
 * '네이버페이'를 쇼핑으로 골라 매일 아침 커피가 쇼핑으로 쌓였습니다(2026-12-09 사용자 보고).
 *
 * 그래서 이런 출금은 쇼핑으로 단정하지 않고 '확인 필요'로 남기고, 사람이 한 번 고치면 같은 이름·같은 금액의 다음 출금에 그 가게와
 * 카테고리를 채웁니다. 배운 것은 이 폰에만 둡니다(kv [KV]) — 나만 보는 통장의 출금일 수 있어 가족 장부의 가게 규칙에 올리지 않습니다.
 */
object PayApps {
    /** 은행 출금의 받는 곳에 보이는 간편결제 앱 이름(정규화한 앞부분). */
    private val NAMES = listOf("네이버페이", "NAVERPAY", "카카오페이", "KAKAOPAY", "토스페이", "TOSSPAY", "페이코", "PAYCO", "스마일페이", "SSGPAY", "쿠페이")

    /** 배운 것을 두는 이 폰의 kv 열쇠. */
    const val KV = "payapps.learned"

    /** 가게 이름 [merchant]가 간편결제 앱 이름으로 시작하는지("네이버페이메", "카카오페이_홍길동" 등). */
    fun isPayApp(merchant: String?): Boolean {
        val m = merchant?.uppercase()?.replace(Regex("""[^0-9A-Z가-힣]"""), "").orEmpty()
        return m.isNotEmpty() && NAMES.any { m.startsWith(it) }
    }

    /** 배운 가게·카테고리를 찾는 열쇠: 은행 알림의 원래 이름과 금액(매일 같은 커피처럼 같은 이름·금액이 되풀이됨). */
    fun key(merchant: String, amount: Long): String = Categorizer.normalize(merchant) + "|" + amount

    data class Learned(val merchant: String, val categoryId: String)

    /**
     * 은행 출금으로 막 만든 지출 [t]: 받는 곳이 간편결제 앱이면 배운 가게로 채우고, 배운 것이 없으면 '기타'·확인 필요로 둡니다.
     * 그 이름에 사람이 정한 카테고리 규칙([ruled], `Hooks.learnCategories`)이 이미 있으면 그 카테고리를 그대로 둡니다. 아니면 그대로.
     */
    fun apply(t: Txn, learned: Map<String, Learned>, ruled: Boolean, categoryOk: (String) -> Boolean): Txn {
        if (t.kind != Kind.EXPENSE || t.cancelOf != null || t.amount <= 0L || !isPayApp(t.merchant)) return t
        learned[key(t.merchant, t.amount)]?.takeIf { categoryOk(it.categoryId) }?.let { return t.copy(merchant = it.merchant, categoryId = it.categoryId) }
        if (ruled) return t
        return t.copy(categoryId = Defaults.EXPENSE_FALLBACK, needsReview = true)
    }

    /** [apply]가 '확인 필요'로 남긴 출금인지: 간편결제 알림이 늦게 짝으로 오면 가게·카테고리를 새로 고르고 확인 필요를 풉니다. */
    fun unknown(t: Txn): Boolean = t.needsReview && t.amount > 0L && t.foreign == null && t.kind == Kind.EXPENSE && isPayApp(t.merchant)

    /**
     * 쓴 돈·옮긴 돈 판정(D-26, `Moves.judge`) 뒤 확인 필요를 맞춥니다(#129 리뷰). 판정 전 [before]가 가게를 몰라 확인 필요였으면:
     * 쓴 돈으로 남으면(`Moves.spent`가 확인 필요를 지움) 다시 붙이고, 옮긴 돈이면 판정이 정한 확인 필요를 그대로 둡니다
     * (월 용돈보다 커서 옮긴 돈으로 짐작한 것은 확인 필요, 짝 입금을 찾은 것은 아님). 아니면 [judged] 그대로.
     */
    fun afterJudge(before: Txn, judged: Txn): Txn =
        if (unknown(before) && judged.kind == Kind.EXPENSE && !judged.needsReview) judged.copy(needsReview = true) else judged

    /**
     * 사람이 고친 것 [before] → [after]에서 배울 것: 알림으로 기록된 간편결제 출금의 가게 이름이나 카테고리를 고친 경우.
     * 배울 것이 없으면 null.
     */
    fun learn(before: Txn, after: Txn, learned: Map<String, Learned> = emptyMap()): List<Pair<String, Learned>> {
        if (!before.source.captured || before.kind != Kind.EXPENSE || after.kind != Kind.EXPENSE || after.cancelOf != null) return emptyList()
        if (!bankIssuer(before.issuer) || before.amount <= 0L) return emptyList()
        val category = after.categoryId ?: return emptyList()
        val merchant = after.merchant.trim().ifEmpty { return emptyList() }
        if (merchant == before.merchant.trim() && category == before.categoryId) return emptyList()
        val next = Learned(merchant, category)
        if (isPayApp(before.merchant)) return listOf(key(before.merchant, before.amount) to next)
        // 이미 배운 것으로 채운 출금("메가커피")을 다시 고친 것이면, 그 출금을 채운 열쇠를 새것으로 바꿉니다(#129 리뷰 — 원래 이름을 잃어
        // 다시 배우지 못하고 옛 고침을 계속 쓰던 것). 같은 금액·같은 가게·같은 카테고리로 채워진 열쇠만.
        val was = Learned(before.merchant.trim(), before.categoryId ?: return emptyList())
        return learned.filter { (k, v) -> v == was && k.endsWith("|" + before.amount) }.keys.map { it to next }
    }

    /**
     * 은행 이름의 거래인지: [apply]는 은행 출금과 은행이 낸 체크카드 결제(토스뱅크 등)에 쓰고, 카드사 카드 결제의 가맹점 '네이버페이'는
     * 지금처럼 가게 규칙으로 배웁니다(#129 리뷰).
     */
    fun bankIssuer(issuer: String?): Boolean {
        val c = issuer?.takeIf { it.isNotBlank() }?.let(Issuers::canonical) ?: return false
        return Issuers.banks.any { it.name == c }
    }

    /**
     * 배운 것([learned])으로 가게 이름을 바꿔 채운 은행 출금 [t]의 원래 이름(정규화한 것, [key]의 앞부분). 같은 금액·같은 가게로 채운
     * 열쇠가 하나일 때만, 아니면 null. 옮긴 돈 규칙(`Moves.ruleKey`)은 은행 알림의 원래 이름으로 찾으므로 그 이름으로 기억하는 데 씁니다.
     */
    fun originalName(t: Txn, learned: Map<String, Learned>): String? {
        if (!bankIssuer(t.issuer) || isPayApp(t.merchant)) return null
        val m = t.merchant.trim()
        return learned.filter { (k, v) -> v.merchant == m && k.endsWith("|" + t.amount) }.keys.singleOrNull()?.substringBeforeLast('|')
    }

    /** [learn]이 맡는 고침인지: 은행 출금의 간편결제 앱 이름 그대로인 것(가족 장부의 가게 규칙으로 배우지 않음). */
    fun handlesRule(t: Txn): Boolean = bankIssuer(t.issuer) && isPayApp(t.merchant)

    fun read(json: String?): Map<String, Learned> {
        val o = json?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyMap()
        return o.keys().asSequence().mapNotNull { k ->
            o.optJSONObject(k)?.let { v ->
                val m = v.optString("merchant"); val c = v.optString("categoryId")
                if (m.isBlank() || c.isBlank()) null else k to Learned(m, c)
            }
        }.toMap()
    }

    /** 배운 것을 더한 kv 값. 너무 쌓이지 않게 [MAX]개만 둡니다(가장 최근에 배운 것이 남음). */
    fun write(all: Map<String, Learned>, add: Pair<String, Learned>): String {
        val next = LinkedHashMap(all).apply { remove(add.first); put(add.first, add.second) }
        val kept = next.entries.toList().takeLast(MAX)
        return JSONObject().apply { kept.forEach { (k, v) -> put(k, JSONObject().put("merchant", v.merchant).put("categoryId", v.categoryId)) } }.toString()
    }

    const val MAX = 300

    /** 배운 것에서 [key]를 뺀 kv 값(#131 — 잘못 배운 가게를 지우는 길). 없는 열쇠면 그대로. */
    fun remove(all: Map<String, Learned>, key: String): String =
        JSONObject().apply { all.forEach { (k, v) -> if (k != key) put(k, JSONObject().put("merchant", v.merchant).put("categoryId", v.categoryId)) } }.toString()

    /** 화면에 보일 열쇠 [key]의 은행 알림 이름(정규화한 것)과 금액. 모양이 어긋나면 null. */
    fun describe(key: String): Pair<String, Long>? {
        val name = key.substringBeforeLast('|', "").ifEmpty { return null }
        val amount = key.substringAfterLast('|').toLongOrNull() ?: return null
        return name to amount
    }
}
