package com.jeiel85.doran

import com.jeiel85.doran.data.LedgerState
import com.jeiel85.doran.logic.Gaps
import com.jeiel85.doran.logic.Gaps.Step
import com.jeiel85.doran.logic.Moves
import com.jeiel85.doran.logic.Stats
import com.jeiel85.doran.model.Kind
import com.jeiel85.doran.model.Member
import com.jeiel85.doran.model.Source
import com.jeiel85.doran.model.Txn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 알림 없이 나간 돈 찾기(DECISIONS.md D-31): 토스뱅크는 내가 한 이체·송금에 출금 알림이 없어(2026-11-23),
 * 체크카드 결제 알림의 '잔액'으로 그 사이 빈틈을 찾습니다. 입금은 '내 통장끼리 옮긴 돈'으로 고칠 수 있습니다.
 */
class GapsTest {
    private val min = 60_000L
    private val t0 = 1_795_392_000_000L // 2026-11-23 09:00 KST
    private fun at(m: Int) = t0 + m * min
    private val toss = "토스뱅크"

    @Test fun bankOfGroupsCheckCardsWithTheirBank() {
        assertEquals("토스뱅크", Gaps.bankOf("토스뱅크"))
        assertEquals("KB국민은행", Gaps.bankOf("KB국민카드"))
        assertEquals("KB국민은행", Gaps.bankOf("국민은행"))
        assertEquals("NH농협", Gaps.bankOf("NH농협카드"))
        assertNull(Gaps.bankOf("현대카드")) // 통장이 없는 카드사
        assertNull(Gaps.bankOf("네이버페이"))
        assertNull(Gaps.bankOf(null))
    }

    @Test fun aTransferWithoutNoticeShowsAsAGap() {
        // 체크카드 결제(잔액 200,000) → 알림 없는 이체 70,000 → 체크카드 결제 3,000(잔액 127,000)
        val steps = listOf(
            Step("c1", at(0), 0, -6_000, balance = 200_000),
            Step("c2", at(300), 0, -3_000, balance = 127_000),
        )
        val g = Gaps.find(toss, steps).single()
        assertEquals(70_000L, g.amount)
        assertEquals(at(0), g.fromAt)
        assertEquals(at(300), g.toAt)
        assertEquals("토스뱅크|c2", g.key)
    }

    @Test fun recordedMoneyInAndOutExplainsTheBalance() {
        val steps = listOf(
            Step("c1", at(0), 0, -6_000, balance = 200_000),
            Step("w1", at(10), 0, -15_000), // 자동이체(잔액 없는 출금 알림)
            Step("w2", at(10), 1, -15_000),
            Step("d1", at(20), 0, +30_000), // 입금(잔액 없는 입금 알림)
            Step("x1", at(30), 0, +6_000), // 결제 취소
            Step("c2", at(40), 0, -3_000, balance = 203_000),
        )
        assertTrue(Gaps.find(toss, steps).isEmpty())
    }

    @Test fun smallOrPositiveDifferencesAreNotAsked() {
        // 잔돈 모으기·수수료처럼 조금씩 빠지는 돈(5,000원 아래), 이자처럼 더 많은 쪽은 묻지 않음
        val small = listOf(Step("c1", at(0), 0, -6_000, balance = 200_000), Step("c2", at(5), 0, -3_000, balance = 196_010))
        val more = listOf(Step("c1", at(0), 0, -6_000, balance = 200_000), Step("c2", at(5), 0, -3_000, balance = 260_000))
        assertTrue(Gaps.find(toss, small).isEmpty())
        assertTrue(Gaps.find(toss, more).isEmpty())
        // 딱 5,000원이면 물음
        val edge = listOf(Step("c1", at(0), 0, -6_000, balance = 200_000), Step("c2", at(5), 0, -3_000, balance = 192_000))
        assertEquals(5_000L, Gaps.find(toss, edge).single().amount)
    }

    @Test fun unknownAmountSkipsThatStretchOnly() {
        // 원화 확정 전 해외 결제(금액 모름)가 낀 구간은 보지 않지만, 다음 구간은 다시 봄
        val steps = listOf(
            Step("c1", at(0), 0, -6_000, balance = 200_000),
            Step("f1", at(1), 0, null),
            Step("c2", at(2), 0, -3_000, balance = 100_000),
            Step("c3", at(3), 0, -1_000, balance = 59_000),
        )
        val g = Gaps.find(toss, steps).single()
        assertEquals("토스뱅크|c3", g.key)
        assertEquals(40_000L, g.amount)
    }

    @Test fun sameMinuteStepsFollowRecordingOrder() {
        // 같은 분의 두 결제: 기록한 순서대로(잔액도 그 순서)
        val steps = listOf(
            Step("b", at(0), 2, -2_000, balance = 95_000),
            Step("a", at(0), 1, -3_000, balance = 97_000),
            Step("z", at(-5), 0, 0, balance = 100_000),
        )
        assertTrue(Gaps.find(toss, steps).isEmpty())
    }

    @Test fun creditCardMovesStayOutOfTheBankFlow() {
        // 같은 금융그룹이라도 신용카드 결제·취소는 통장이 아니라 카드값을 바꿈 — 체크카드 알림으로 기록된 것과 그 취소만 통장 흐름에(#72 리뷰)
        val credit = Txn("c", Kind.EXPENSE, 40_000, t0, issuer = "KB국민카드", private = true, memberId = "h")
        val creditCancel = Txn("x", Kind.EXPENSE, 40_000, t0 + 1, cancelOf = "c", issuer = "KB국민카드", private = true, memberId = "h")
        val check = credit.copy(id = "k")
        val checkCancel = creditCancel.copy(id = "y", cancelOf = "k")
        val checks = setOf("k")
        assertFalse(Gaps.inPot(credit, checks))
        assertFalse(Gaps.inPot(creditCancel, checks))
        assertTrue(Gaps.inPot(check, checks))
        assertTrue(Gaps.inPot(checkCancel, checks))
        assertTrue(Gaps.inPot(Txn("b", Kind.EXPENSE, 1, t0, issuer = "KB국민은행"), emptySet())) // 통장 출금
        assertTrue(Gaps.inPot(Txn("t", Kind.EXPENSE, 1, t0, issuer = "토스뱅크"), emptySet())) // 은행이 낸 체크카드
        assertFalse(Gaps.inPot(Txn("h", Kind.EXPENSE, 1, t0, issuer = "현대카드"), setOf("h"))) // 통장 없는 카드사
        // 리뷰의 예: 통장 잔액 200,000 → 신용카드 취소 40,000 → 체크카드 결제 3,000(잔액 197,000).
        val bank = listOf(Step("b1", at(0), 0, -1_000, balance = 200_000), Step("k2", at(20), 0, -3_000, balance = 197_000))
        assertEquals(40_000L, Gaps.find("KB국민은행", bank + Step("x", at(10), 0, Gaps.delta(creditCancel))).single().amount) // 넣으면 없는 빈틈
        assertTrue(Gaps.find("KB국민은행", bank).isEmpty()) // inPot이 빼면 맞음
    }

    @Test fun aPrivateBankCollectsItsSharedCheckCardToo() {
        // KB국민카드(체크)만 공유하고 KB국민은행은 범위 밖: 체크카드 결제는 공유 거래로 기록되지만 통장에서는 나간 돈(#72 리뷰)
        val m = Member("h", "남편", share = Member.SHARE_PICKED, shareIssuers = listOf("KB국민카드"))
        val s = LedgerState(members = mapOf(m.id to m))
        assertTrue(Gaps.eligible(s, "h", "KB국민은행"))
        assertFalse(Gaps.eligible(LedgerState(members = mapOf("w" to Member("w", "아내"))), "w", "신한은행")) // 함께 관리: 보지 않음
        val sharedCheck = Txn("k", Kind.EXPENSE, 40_000, at(10), issuer = "KB국민카드", memberId = "h", createdBy = "me", createdAt = at(10))
        assertTrue(Gaps.collects(sharedCheck, "h", "me", setOf("k")))
        assertFalse(Gaps.collects(sharedCheck.copy(createdBy = "wife-phone"), "h", "me", setOf("k"))) // 가족 폰이 기록한 것
        assertFalse(Gaps.collects(sharedCheck.copy(personal = true), "h", "me", setOf("k"))) // 용돈 금액 자리
        // 리뷰의 예: 통장 잔액 200,000 → 공유된 체크카드 40,000 → 통장 출금 3,000(잔액 157,000) — 모으면 빈틈 없음
        val steps = listOf(Step("b1", at(0), 0, -1_000, balance = 200_000), Step("k", at(10), 0, Gaps.delta(sharedCheck)),
            Step("b2", at(20), 0, -3_000, balance = 157_000))
        assertTrue(Gaps.find("KB국민은행", steps).isEmpty())
    }

    @Test fun deltaFollowsTheMoney() {
        fun t(kind: Kind, amount: Long = 10_000, cancelOf: String? = null, foreign: String? = null) =
            Txn("t", kind, amount, t0, cancelOf = cancelOf, foreign = foreign)
        assertEquals(-10_000L, Gaps.delta(t(Kind.EXPENSE)))
        assertEquals(10_000L, Gaps.delta(t(Kind.EXPENSE, cancelOf = "o"))) // 결제 취소는 돌아온 돈
        assertEquals(10_000L, Gaps.delta(t(Kind.INCOME)))
        assertEquals(-10_000L, Gaps.delta(t(Kind.TRANSFER))) // 옮긴 돈으로 본 출금도 통장에서는 나감
        assertNull(Gaps.delta(t(Kind.EXPENSE, amount = 0, foreign = "USD 12.34")))
    }

    private val me = Member("h", "남편", allowance = 370_000)
    private fun state(vararg txns: Txn) = LedgerState(members = mapOf(me.id to me), txns = txns.associateBy { it.id })
    private fun kbDeposit(id: String, amount: Long, at: Long, private: Boolean = true) =
        Txn(id, Kind.INCOME, amount, at, merchant = "토스뱅크 홍*동", memberId = "h", source = Source.PUSH, issuer = "KB국민은행",
            private = private, createdBy = "me", createdAt = at)

    @Test fun answersFillTheGapAndPairWithTheDeposit() {
        val g = Gaps.Gap(toss, 70_000, at(0), at(300), "c2")
        val dep = kbDeposit("d", 70_000, at(100))
        val s = state(dep)
        assertEquals(dep, Gaps.counterpart(s, g, "h"))
        // 옮긴 돈: 계좌 없는 이체(용돈에서 안 뺌), 짝 입금 시각으로
        val moved = Gaps.answer(s, g, spent = false, me = "h", installId = "me", deposit = dep, now = at(400))
        assertEquals(Kind.TRANSFER, moved.kind)
        assertTrue(Moves.isMoved(moved))
        assertEquals(at(100), moved.at)
        assertEquals("토스뱅크 → KB국민은행", moved.merchant)
        assertTrue(moved.private && moved.accountId == null && moved.toAccountId == null)
        // 쓴 돈: 용돈에서 쓴 지출, 빈틈 안의 시각으로
        val spent = Gaps.answer(s, g, spent = true, me = "h", installId = "me", deposit = null, now = at(400))
        assertEquals(Kind.EXPENSE, spent.kind)
        assertEquals(at(300) - 1, spent.at)
        assertEquals(70_000L, Stats.allowanceSpent(state(spent), "h", com.jeiel85.doran.logic.Period(java.time.YearMonth.of(2026, 11),
            java.time.LocalDate.of(2026, 11, 21), java.time.LocalDate.of(2026, 12, 19))))
        // 답을 흐름에 넣으면 빈틈이 메워짐
        val steps = listOf(Step("c1", at(0), 0, -6_000, balance = 200_000), Step("c2", at(300), 0, -3_000, balance = 127_000),
            Step(spent.id, spent.at, spent.createdAt, Gaps.delta(spent)))
        assertTrue(Gaps.find(toss, steps).isEmpty())
    }

    @Test fun aSpentGapPaidWithFamilyMoneyLeavesTheAllowance() {
        // 2026-11-30: 아내가 남편 KB로 보낸 19만 원(가족 돈, D-28 C)이 사흘 뒤 알림 없이 나감. '쓴 돈'으로 답해도 용돈에서 빠지면 안 됨.
        val kb = "KB국민은행"
        val fund = kbDeposit("f", 190_000, at(0)).copy(move = "fund:wife-out")
        val g = Gaps.Gap(kb, 190_000, at(3 * 24 * 60), at(3 * 24 * 60 + 5), "c9")
        val s = state(fund)
        assertEquals(fund, Gaps.fund(s, g, "h"))
        val t = Gaps.answer(s, g, spent = true, me = "h", installId = "me", deposit = null, now = at(5000))
        assertEquals(Kind.TRANSFER, t.kind)
        assertEquals("f", Moves.fromOf(t))
        assertTrue(t.private && t.memberId == "h")
        val p = com.jeiel85.doran.logic.Period(java.time.YearMonth.of(2026, 11), java.time.LocalDate.of(2026, 11, 21), java.time.LocalDate.of(2026, 12, 19))
        assertEquals(0L, Stats.allowanceSpent(state(fund, t), "h", p))
        // 그래도 흐름에서는 나간 돈이라 빈틈은 메워짐
        assertEquals(-190_000L, Gaps.delta(t))
        // 가족 돈 하나는 출금 하나와만: 이미 쓴 가족 돈이면 예전처럼 쓴 돈
        assertNull(Gaps.fund(state(fund, t), g.copy(toKey = "c10"), "h"))
        // 다른 통장·다른 금액의 빈틈은 가족 돈과 상관없음
        assertNull(Gaps.fund(s, g.copy(bank = toss), "h"))
        assertNull(Gaps.fund(s, g.copy(amount = 180_000), "h"))
        assertEquals(Kind.EXPENSE, Gaps.answer(s, g.copy(amount = 180_000), spent = true, me = "h", installId = "me", deposit = null, now = at(5000)).kind)
    }

    @Test fun aMovedGapPaidWithFamilyMoneyUsesUpThatMoney() {
        // #110: 가족 돈과 같은 빈틈을 '옮긴 돈'으로 답해도 그 가족 돈을 쓴 것으로 이어야, 35일 안의 같은 금액 다른 출금이
        // 그 가족 돈에서 나간 것으로 잘못 이어지지 않습니다.
        val kb = "KB국민은행"
        val fund = kbDeposit("f", 190_000, at(0)).copy(move = "fund:wife-out")
        val g = Gaps.Gap(kb, 190_000, at(3 * 24 * 60), at(3 * 24 * 60 + 5), "c9")
        val s = state(fund)
        val t = Gaps.answer(s, g, spent = false, me = "h", installId = "me", deposit = null, now = at(5000))
        assertEquals(Kind.TRANSFER, t.kind)
        assertEquals("f", Moves.fromOf(t))
        assertTrue(Moves.picked(t)) // 사용자가 답한 것: 자동 판정처럼 다시 판정하지 않음
        assertFalse(Moves.automatic(t.move))
        assertEquals("알림 없이 옮긴 돈", t.merchant)
        // 그 뒤 같은 통장·같은 금액 출금은 이 가족 돈과 이어지지 않음
        val later = Txn("w2", Kind.EXPENSE, 190_000, at(10 * 24 * 60), merchant = "관리비", memberId = "h", source = Source.PUSH,
            issuer = kb, private = true, createdBy = "me", createdAt = at(10 * 24 * 60))
        assertNull(Moves.fundFor(state(fund, t, later), later))
        // 가족 돈 표시가 풀리면 옮긴 돈으로 돌아감
        val released = Moves.orphanedPicks(state(fund.copy(move = null), t), "h", "me")
        assertEquals(listOf(Moves.USER), released.map { it.move })
        // 가족 돈이 없으면 예전처럼 옮긴 돈(USER)
        assertEquals(Moves.USER, Gaps.answer(state(), g, spent = false, me = "h", installId = "me", deposit = null, now = at(5000)).move)
    }

    @Test fun onlyCapturedWithdrawalsOfferARule() {
        // #110: 알림 없이 나간 돈의 답(직접 남긴 내역)에는 '앞으로도 이렇게'를 두지 않음 — 그 이름의 출금 알림이 오지 않아 쓰이지 않음
        val g = Gaps.Gap(toss, 70_000, at(0), at(300), "c2")
        val answered = Gaps.answer(state(), g, spent = true, me = "h", installId = "me", deposit = null, now = at(400))
        assertFalse(Moves.canRemember(answered))
        val captured = answered.copy(source = Source.PUSH, merchant = "홍*동")
        assertTrue(Moves.canRemember(captured))
        assertFalse(Moves.canRemember(captured.copy(merchant = ""))) // 메모가 비면 기억하지 않음(ruleKey)
    }

    @Test fun counterpartSkipsTheSameBankAndOtherAmounts() {
        val g = Gaps.Gap(toss, 70_000, at(0), at(300), "c2")
        assertNull(Gaps.counterpart(state(kbDeposit("d", 40_000, at(100))), g, "h"))
        assertNull(Gaps.counterpart(state(kbDeposit("d", 70_000, at(100)).copy(issuer = "토스뱅크")), g, "h"))
        assertNull(Gaps.counterpart(state(kbDeposit("d", 70_000, at(-60))), g, "h")) // 빈틈보다 한참 전
    }

    @Test fun depositMarkedAsSelfTransferLeavesIncome() {
        // 아내 폰 같은 '함께 관리' 입금: 내 통장끼리 옮긴 돈으로 고르면 수입·가계부 합계에서 빠짐
        val wife = Member("w", "아내")
        val dep = kbDeposit("d", 70_000, at(0), private = false).copy(memberId = "w", issuer = "신한은행")
        val s = LedgerState(members = mapOf(wife.id to wife), txns = mapOf(dep.id to dep))
        assertTrue(Moves.canMarkSelf(dep))
        assertTrue(Stats.counts(s, dep))
        val self = Moves.markSelf(dep, on = true)
        assertTrue(Moves.selfIn(self))
        assertFalse(Stats.counts(s, self))
        assertFalse(Moves.canMarkSelf(self))
        assertEquals("내 다른 통장에서 옮겨 온 돈으로 바꿨어요", Moves.reason(s, self, "w"))
        // "수입이 맞아요": 처음처럼
        assertEquals(dep, Moves.markSelf(self, on = false))
        // 카드 취소·손으로 쓴 수입·가족 돈 표시가 있는 입금은 고르지 않음
        assertFalse(Moves.canMarkSelf(dep.copy(source = Source.MANUAL)))
        assertFalse(Moves.canMarkSelf(dep.copy(cancelOf = "o")))
        assertFalse(Moves.canMarkSelf(dep.copy(move = "fund:x")))
    }

    @Test fun aSelfDepositCanStillPairWithALateWithdrawal() {
        // '내 통장끼리'로 고른 입금도, 나중에 온 보낸 쪽 출금(범위 밖 통장)의 짝이 되어 그 출금을 옮긴 돈으로
        val dep = Moves.markSelf(kbDeposit("d", 70_000, at(0)), on = true)
        val w = Txn("w", Kind.EXPENSE, 70_000, at(2), merchant = "내 KB", memberId = "h", source = Source.PUSH, issuer = "토스뱅크",
            private = true, createdBy = "me", createdAt = at(2))
        val judged = Moves.judge(state(dep, w), w, 370_000, rule = null)
        assertTrue(Moves.isMoved(judged))
        assertEquals("d", Moves.pairOf(judged))
    }

    // --- 같은 은행 두 통장 (2026-12-05) -------------------------------------------------------------------

    @Test fun twoAccountsOfTheSameBankAreCheckedApart() {
        val kb = "KB국민은행"
        // 966: 100,000 → 5,000 출금 → 95,000 / 886: 40,000 → 입금 23,000 → 63,000. 한 통장으로 보면 없는 빈틈이 생김.
        val entries = listOf(
            "966" to Step("a0", at(0), 0, -1_000, balance = 100_000),
            "886" to Step("b0", at(1), 0, +1_000, balance = 40_000),
            "966" to Step("a1", at(10), 0, -5_000, balance = 95_000),
            "886" to Step("b1", at(11), 0, +23_000, balance = 63_000),
        )
        assertTrue(Gaps.findSplit(kb, entries).isEmpty())
        assertTrue(Gaps.find(kb, entries.map { it.second }).isNotEmpty()) // 나누지 않으면 틀린 빈틈
        // 966에서 알림 없이 30,000이 나가면 그 통장의 빈틈으로
        val gap = Gaps.findSplit(kb, entries + ("966" to Step("a2", at(20), 0, -1_000, balance = 64_000))).single()
        assertEquals(30_000L, gap.amount)
        assertEquals("966", gap.tail)
        assertEquals("$kb ···966", gap.pot)
        assertEquals("$kb ···966|a2", gap.key)
    }

    @Test fun anUntailedPaymentOfASplitBankSilencesItsInterval() {
        // 끝자리 없는 체크카드 결제는 어느 통장 돈인지 몰라, 그 구간의 빈틈은 묻지 않습니다.
        val kb = "KB국민은행"
        val entries = listOf(
            "966" to Step("a0", at(0), 0, -1_000, balance = 100_000),
            "886" to Step("b0", at(1), 0, +1_000, balance = 40_000),
            null to Step("c1", at(5), 0, -30_000, balance = 70_000),
            "966" to Step("a1", at(10), 0, -1_000, balance = 69_000),
        )
        assertTrue(Gaps.findSplit(kb, entries).isEmpty())
        // 나누지 않은 은행(끝자리 하나뿐)은 예전처럼 은행 하나로, 열쇠도 예전 그대로
        val one = Gaps.findSplit(toss, listOf("111" to Step("t0", at(0), 0, -1_000, balance = 100_000), null to Step("t1", at(5), 0, -1_000, balance = 50_000))).single()
        assertNull(one.tail)
        assertEquals("$toss|t1", one.key)
    }

    @Test fun aShorterTailOfTheSameAccountDoesNotSplitIt() {
        // 앱 푸시는 "966", 문자는 "66"으로 가려도 같은 통장(#123 리뷰): 나누지 않고, 하나뿐이니 은행 하나로.
        val kb = "KB국민은행"
        assertEquals(mapOf(kb to listOf("966")), Gaps.tailGroups(listOf(kb to "966", kb to "66", kb to null)))
        val entries = listOf(
            "966" to Step("a0", at(0), 0, -1_000, balance = 100_000),
            "66" to Step("a1", at(10), 0, -5_000, balance = 95_000),
        )
        assertTrue(Gaps.findSplit(kb, entries).isEmpty())
        // 다른 통장이 하나 더 있으면 "66"은 966 통장으로
        val g = Gaps.tailGroups(listOf(kb to "966", kb to "66", kb to "886"))
        assertEquals(listOf("886", "966"), g[kb])
        assertEquals("$kb ···966", Gaps.pot(kb, "66", g))
        assertEquals("$kb ···886", Gaps.pot(kb, "123-**-886", g))
        assertEquals(kb, Gaps.pot(kb, null, g))
    }

    @Test fun keptFlowsFollowTheOldestAccountBalanceOfASplitBank() {
        // 통장을 나눈 은행은 통장마다 가장 늦은 잔액 기억 중 가장 이른 것까지 남겨야(#123 리뷰), 잔액 알림이 뜸한 통장의 흐름이 안 지워짐.
        val kb = "KB국민은행"
        val marks = mapOf(
            kb to (1L to at(100)), // 나누기 전 기억: 어느 통장인지 몰라 안 씀
            Gaps.anchorKey(kb, "966") to (2L to at(10)),
            Gaps.anchorKey(kb, "66") to (3L to at(50)), // 966과 같은 통장의 더 늦은 기억
            Gaps.anchorKey(kb, "886") to (4L to at(30)),
            Gaps.anchorKey(toss, "111") to (5L to at(5)),
            toss to (6L to at(7)),
        )
        val p = Gaps.pruneMarks(marks)
        assertEquals(4L to at(30), p[kb])
        assertEquals(6L to at(7), p[toss]) // 나누지 않은 은행은 가장 늦은 것
    }
}
