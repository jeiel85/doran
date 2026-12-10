package com.jeiel85.doran

import com.jeiel85.doran.capture.Parsed
import com.jeiel85.doran.capture.PayApps
import com.jeiel85.doran.capture.SamePayment
import com.jeiel85.doran.data.LedgerState
import com.jeiel85.doran.logic.Banks
import com.jeiel85.doran.model.Account
import com.jeiel85.doran.model.AccountType
import com.jeiel85.doran.model.Defaults
import com.jeiel85.doran.model.Kind
import com.jeiel85.doran.model.Member
import com.jeiel85.doran.model.Source
import com.jeiel85.doran.model.Txn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 받는 곳이 간편결제 앱인 은행 출금(D-48)과 공유 범위 밖 은행의 가계부 통장(D-48). 2026-12-09 사용자 보고: KB 출금 알림 "네이버페이메"
 * −3,400원(메가커피)이 쇼핑으로 쌓이고, KB를 범위 밖으로 돌린 뒤 가계부 KB 통장 잔액이 멈춘 채 순자산에 남았음. 이름·금액은 합성입니다.
 */
class PayAppsTest {
    private val ok: (String) -> Boolean = { true }
    private fun out(merchant: String, amount: Long = 3_400, category: String? = "c.shopping") =
        Txn(id = "w1", kind = Kind.EXPENSE, amount = amount, at = 1_000L, merchant = merchant, memberId = "h", source = Source.PUSH,
            issuer = "KB국민은행", categoryId = category, private = true)

    @Test fun payAppNamesAtTheFrontOnly() {
        assertTrue(PayApps.isPayApp("네이버페이메"))
        assertTrue(PayApps.isPayApp("NAVERPAY 결제"))
        assertTrue(PayApps.isPayApp("카카오페이_홍길동"))
        assertFalse(PayApps.isPayApp("메가MGC(2) 네이버페이")) // 가게 이름이 앞에 있으면 이미 가게를 앎
        assertFalse(PayApps.isPayApp("TPLUS4472243 공동CMS출"))
        assertFalse(PayApps.isPayApp(""))
        assertFalse(PayApps.isPayApp(null))
    }

    @Test fun unknownPayAppWithdrawalIsNotShoppingButNeedsReview() {
        val t = PayApps.apply(out("네이버페이메"), emptyMap(), ruled = false, categoryOk = ok)
        assertEquals(Defaults.EXPENSE_FALLBACK, t.categoryId)
        assertTrue(t.needsReview)
        assertTrue(PayApps.unknown(t))
        assertEquals("네이버페이메", t.merchant)
    }

    @Test fun otherWithdrawalsAreUntouched() {
        val t = out("LGU+ 통신요금", category = "c.phone")
        assertSame(t, PayApps.apply(t, emptyMap(), ruled = false, categoryOk = ok))
        val income = out("네이버페이메").copy(kind = Kind.INCOME)
        assertSame(income, PayApps.apply(income, emptyMap(), ruled = false, categoryOk = ok))
    }

    @Test fun aPersonsMerchantRuleKeepsItsCategory() {
        val t = out("네이버페이메", category = "c.cafe")
        assertSame(t, PayApps.apply(t, emptyMap(), ruled = true, categoryOk = ok))
    }

    @Test fun learnsFromAFixAndFillsTheNextSameNameAndAmount() {
        val before = PayApps.apply(out("네이버페이메"), emptyMap(), ruled = false, categoryOk = ok)
        val after = before.copy(merchant = "메가커피", categoryId = "c.cafe", needsReview = false)
        val add = PayApps.learn(before, after).single()
        val learned = PayApps.read(PayApps.write(emptyMap(), add))
        assertEquals(PayApps.Learned("메가커피", "c.cafe"), learned[PayApps.key("네이버페이메", 3_400)])

        val next = PayApps.apply(out("네이버페이메").copy(id = "w2"), learned, ruled = false, categoryOk = ok)
        assertEquals("메가커피", next.merchant)
        assertEquals("c.cafe", next.categoryId)
        assertFalse(next.needsReview)
        // 금액이 다르면 다른 결제일 수 있어 다시 묻습니다.
        assertTrue(PayApps.apply(out("네이버페이메", amount = 14_400), learned, ruled = false, categoryOk = ok).needsReview)
        // 배운 카테고리를 지웠거나 숨겼으면 쓰지 않습니다.
        assertTrue(PayApps.apply(out("네이버페이메"), learned, ruled = false, categoryOk = { false }).needsReview)
    }

    @Test fun nothingToLearnWithoutAChangeOrFromManualEntries() {
        val t = out("네이버페이메", category = Defaults.EXPENSE_FALLBACK)
        assertTrue(PayApps.learn(t, t.copy(needsReview = false)).isEmpty())
        assertTrue(PayApps.learn(t.copy(source = Source.MANUAL), t.copy(merchant = "메가커피")).isEmpty())
        assertTrue(PayApps.learn(t, t.copy(kind = Kind.TRANSFER, categoryId = null)).isEmpty())
        // 카테고리만 고쳐도 배웁니다(가게 이름은 그대로).
        assertEquals(PayApps.Learned("네이버페이메", "c.cafe"), PayApps.learn(t, t.copy(categoryId = "c.cafe")).single().second)
    }

    @Test fun cardPurchasesAreNotLearnedHereSoTheirMerchantRuleStays() {
        // 신용카드 결제의 가맹점 '네이버페이'는 은행 출금이 아니라 여기서 배우지 않고, 가게 규칙으로 배웁니다(#129 리뷰).
        val card = out("네이버페이").copy(issuer = "신한카드")
        assertTrue(PayApps.learn(card, card.copy(categoryId = "c.cafe")).isEmpty())
        assertFalse(PayApps.handlesRule(card))
        assertTrue(PayApps.handlesRule(out("네이버페이메")))
    }

    @Test fun correctingAnAlreadyFilledWithdrawalUpdatesItsKey() {
        val k = PayApps.key("네이버페이메", 3_400)
        val learned = mapOf(k to PayApps.Learned("메가커피", "c.cafe"), PayApps.key("네이버페이메", 4_000) to PayApps.Learned("메가커피", "c.cafe"))
        val filled = PayApps.apply(out("네이버페이메"), learned, ruled = false, categoryOk = ok)
        val fixed = PayApps.learn(filled, filled.copy(merchant = "컴포즈커피"), learned)
        // 같은 금액의 열쇠만 바꿉니다.
        assertEquals(listOf(k to PayApps.Learned("컴포즈커피", "c.cafe")), fixed)
    }

    @Test fun aFilledWithdrawalRemembersMovesUnderTheBankName() {
        // 배운 가게로 채운 출금에 '앞으로도 옮긴 돈'을 고르면, 다음 출금이 찾는 원래 은행 이름으로 규칙을 겁니다(#129 리뷰).
        val learned = mapOf(PayApps.key("네이버페이메", 3_400) to PayApps.Learned("메가커피", "c.cafe"))
        val filled = PayApps.apply(out("네이버페이메"), learned, ruled = false, categoryOk = ok)
        val name = PayApps.originalName(filled, learned)!!
        assertEquals(com.jeiel85.doran.logic.Moves.ruleKey("KB국민은행", "네이버페이메"), com.jeiel85.doran.logic.Moves.ruleKey(filled.issuer, name))
        // 채운 것이 아니면(금액이 다르거나 원래 이름 그대로) 없음
        assertNull(PayApps.originalName(filled.copy(amount = 4_000), learned))
        assertNull(PayApps.originalName(out("네이버페이메"), learned))
    }

    @Test fun writeKeepsTheLatestAndAtMostMax() {
        var json: String? = null
        for (i in 0 until PayApps.MAX + 5) json = PayApps.write(PayApps.read(json), PayApps.key("네이버페이메", i.toLong() + 1) to PayApps.Learned("가게$i", "c.cafe"))
        val all = PayApps.read(json)
        assertEquals(PayApps.MAX, all.size)
        assertEquals("가게${PayApps.MAX + 4}", all[PayApps.key("네이버페이메", PayApps.MAX + 5L)]!!.merchant)
    }

    @Test fun aWronglyLearnedShopCanBeRemoved() {
        // #131: 설정에서 잘못 배운 가게를 지우면 다음 같은 출금은 다시 확인 필요로 남습니다.
        val coffee = PayApps.key("네이버페이메", 3_400)
        val lunch = PayApps.key("카카오페이", 9_000)
        var all = PayApps.read(PayApps.write(emptyMap(), coffee to PayApps.Learned("메가커피", "c.cafe")))
        all = PayApps.read(PayApps.write(all, lunch to PayApps.Learned("김밥천국", "c.food")))
        val left = PayApps.read(PayApps.remove(all, coffee))
        assertEquals(setOf(lunch), left.keys)
        assertEquals(left, PayApps.read(PayApps.remove(left, "없는 열쇠")))
        val next = PayApps.apply(out("네이버페이메"), left, ruled = false, categoryOk = ok)
        assertEquals("네이버페이메", next.merchant)
        assertTrue(next.needsReview)
        assertEquals(PayApps.describe(coffee), Pair(coffee.substringBefore('|'), 3_400L))
        assertNull(PayApps.describe("이름만"))
    }

    @Test fun aLatePayAppNoticeFillsTheShopAndClearsReview() {
        val t = PayApps.apply(out("네이버페이메"), emptyMap(), ruled = false, categoryOk = ok)
        val notice = Parsed(issuer = "네이버페이", isCard = true, amount = 3_400, merchant = "메가커피 가산점", type = Parsed.Type.APPROVAL, payMethod = "계좌 간편결제")
        val joined = SamePayment.enrich(LedgerState(), t, notice, "네이버페이")
        assertTrue(joined.merchant.startsWith("메가커피"))
        assertEquals("c.cafe", joined.categoryId)
        assertFalse(joined.needsReview)
    }

    @Test fun aLatePayAppNoticeKeepsAChosenOrLearnedCategory() {
        // 사람이 '네이버페이메'를 쇼핑으로 고른 것(확인 필요 아님)은 늦게 온 간편결제 알림이 가게를 보태도 카테고리를 바꾸지 않습니다(#129 리뷰).
        val chosen = out("네이버페이메", category = "c.shopping")
        val notice = Parsed(issuer = "네이버페이", isCard = true, amount = 3_400, merchant = "메가커피 가산점", type = Parsed.Type.APPROVAL, payMethod = "계좌 간편결제")
        val joined = SamePayment.enrich(LedgerState(), chosen, notice, "네이버페이")
        assertTrue(joined.merchant.startsWith("메가커피"))
        assertEquals("c.shopping", joined.categoryId)
    }

    @Test fun reviewSurvivesTheSpentOrMovedJudgement() {
        val s = LedgerState(members = mapOf("h" to Member("h", "남편", allowance = 350_000)))
        // 쓴 돈으로 남으면 Moves.spent가 지운 확인 필요를 다시 붙입니다(#129 리뷰).
        val small = PayApps.apply(out("네이버페이메"), emptyMap(), ruled = false, categoryOk = ok)
        val spent = PayApps.afterJudge(small, com.jeiel85.doran.logic.Moves.judge(s, small, 350_000, rule = null))
        assertEquals(Kind.EXPENSE, spent.kind)
        assertTrue(spent.needsReview)
        assertEquals(Defaults.EXPENSE_FALLBACK, spent.categoryId)
        // 월 용돈보다 커서 옮긴 돈으로 짐작한 것은 판정의 확인 필요를 그대로 둡니다.
        val big = PayApps.apply(out("네이버페이메", amount = 500_000), emptyMap(), ruled = false, categoryOk = ok)
        val moved = PayApps.afterJudge(big, com.jeiel85.doran.logic.Moves.judge(s, big, 350_000, rule = null))
        assertEquals(Kind.TRANSFER, moved.kind)
        assertTrue(moved.needsReview)
        // 가게를 아는 출금은 판정 그대로입니다.
        val known = out("LGU+ 통신요금", category = "c.phone")
        val judged = com.jeiel85.doran.logic.Moves.judge(s, known, 350_000, rule = null)
        assertSame(judged, PayApps.afterJudge(known, judged))
    }

    @Test fun aSharedPayAppWithdrawalCanStillPairAsAMove() {
        // 가계부 통장의 '카카오페이_홍길동' 출금이 가게를 몰라 확인 필요여도, 다른 가계부 통장의 같은 금액 입금과 옮긴 돈 한 쌍이 됩니다(#129 리뷰).
        val a = Account(id = "a.kb", name = "KB", type = AccountType.BANK, ownerId = "h", institution = "KB국민은행")
        val b = Account(id = "a.sh", name = "신한", type = AccountType.BANK, ownerId = "w", institution = "신한은행")
        val w = PayApps.apply(out("카카오페이_홍길동", amount = 50_000).copy(private = false, accountId = a.id), emptyMap(), ruled = false, categoryOk = ok)
        val d = Txn(id = "d1", kind = Kind.INCOME, amount = 50_000, at = 61_000L, accountId = b.id, merchant = "홍길동", memberId = "w",
            source = Source.SMS, issuer = "신한은행")
        val s = LedgerState(members = mapOf("h" to Member("h", "남편"), "w" to Member("w", "아내")), accounts = mapOf(a.id to a, b.id to b),
            txns = mapOf(w.id to w, d.id to d))
        assertTrue(w.needsReview)
        assertTrue(com.jeiel85.doran.logic.Moves.linkable(s, w))
        assertTrue(com.jeiel85.doran.logic.Moves.pairFits(s, w, d))
        // 짝이 돼도 가게 확인 필요는 남깁니다(짝이 풀리면 다시 쓴 돈이라서).
        assertTrue(com.jeiel85.doran.logic.Moves.link(w, d).first { it.id == w.id }.needsReview)
    }

    // --- 공유 범위 밖 은행의 가계부 통장---------------------------------------------------------------------

    private val kbShared = Account(id = "a.kb", name = "KB국민은행", type = AccountType.BANK, ownerId = "h", institution = "KB국민은행")

    private fun state(m: Member, vararg a: Account) = LedgerState(members = mapOf(m.id to m), accounts = a.associateBy { it.id })

    @Test fun aBankLeftOutOfTheOwnersScopeIsFlagged() {
        val husband = Member("h", "남편", share = Member.SHARE_PICKED, shareIssuers = listOf("현대카드", "KB국민카드"))
        assertTrue(Banks.outOfScope(state(husband, kbShared), kbShared))
        // 숨겼으면, 은행을 공유하면, 함께 관리면, 주인이 없으면, 통장이 아니면 아님
        assertFalse(Banks.outOfScope(state(husband, kbShared), kbShared.copy(hidden = true)))
        val shares = husband.copy(shareIssuers = husband.shareIssuers + "KB국민은행")
        assertFalse(Banks.outOfScope(state(shares, kbShared), kbShared))
        assertFalse(Banks.outOfScope(state(Member("h", "남편"), kbShared), kbShared))
        assertFalse(Banks.outOfScope(state(husband, kbShared), kbShared.copy(ownerId = null)))
        val card = kbShared.copy(id = "a.card", type = AccountType.CARD, institution = "신한카드")
        assertFalse(Banks.outOfScope(state(husband, card), card))
    }

    @Test fun narrowingTheScopeAsksOnlyForNewlyStaleBanks() {
        // #131: 공유 범위 화면에서 은행을 빼는 그 자리에서 물을 통장. 이미 범위 밖이던 통장·다른 사람 통장·숨긴 통장은 넣지 않습니다.
        val shinhan = Account(id = "a.sh", name = "신한", type = AccountType.BANK, ownerId = "h", institution = "신한은행")
        val wifes = kbShared.copy(id = "a.wkb", ownerId = "w")
        val hidden = kbShared.copy(id = "a.kb2", hidden = true)
        val all = Member("h", "남편")
        val picked = Member("h", "남편", share = Member.SHARE_PICKED, shareIssuers = listOf("현대카드", "신한은행"))
        val s = LedgerState(members = mapOf("h" to all, "w" to Member("w", "아내")),
            accounts = listOf(kbShared, shinhan, wifes, hidden).associateBy { it.id })
        assertEquals(listOf(kbShared), Banks.newlyOutOfScope(s, all, picked))
        // 이미 KB를 뺀 범위에서 신한까지 빼면 신한만
        val fewer = picked.copy(shareIssuers = listOf("현대카드"))
        assertEquals(listOf(shinhan), Banks.newlyOutOfScope(s.copy(members = s.members + ("h" to picked)), picked, fewer))
        // 넓히면 없음
        assertTrue(Banks.newlyOutOfScope(s, picked, all).isEmpty())
    }
}
