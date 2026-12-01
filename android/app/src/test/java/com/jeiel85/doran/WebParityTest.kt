package com.jeiel85.doran

import com.jeiel85.doran.core.Fmt
import com.jeiel85.doran.data.LedgerState
import com.jeiel85.doran.logic.Stats
import com.jeiel85.doran.model.Defaults
import com.jeiel85.doran.model.Kind
import com.jeiel85.doran.model.T
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.YearMonth

/**
 * PC 웹(DECISIONS.md D-43)이 옮긴 합계 계산이 폰과 같은지: 웹 시험(web/test/stats.test.ts)과 같은 장부·같은 기대값을 씁니다.
 * 폰의 계산을 바꿔 이 시험이 깨지면 web/src/ledger/stats.ts도 같이 고치고 기대값을 둘 다 맞춥니다.
 */
class WebParityTest {
    private val fx = JSONObject(File("../../web/test/fixtures/stats-parity.json").readText())
    private val me = fx.getString("me")
    private val s: LedgerState = run {
        var st = LedgerState()
        for (c in Defaults.categories) st = st.with(T.CATEGORY, c.id, c.json())
        val ents = fx.getJSONArray("entities")
        for (i in 0 until ents.length()) {
            val e = ents.getJSONObject(i)
            st = st.with(e.getString("type"), e.getString("id"), e.getJSONObject("json"))
        }
        st
    }

    private fun pairs(a: JSONArray) = (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getString(0) to p.getLong(1) } }
    private fun strs(a: JSONArray) = (0 until a.length()).map(a::getString).sorted()

    @Test fun sameTotalsAsWeb() {
        val cases = fx.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.getString("name")
            val ym = c.getJSONArray("ym")
            val p = Stats.period(YearMonth.of(ym.getInt(0), ym.getInt(1)), c.getInt("startDay"))
            val e = Stats.entries(s, p, me)
            assertEquals(name, c.getInt("entryCount"), e.size)
            assertEquals(name, c.getLong("expense"), Stats.expense(e))
            assertEquals(name, c.getLong("income"), Stats.income(e))
            val net = c.getJSONObject("net")
            for (k in net.keys()) assertEquals("$name $k", net.getLong(k), e.first { it.txn.id == k }.net)
            assertEquals(name, strs(c.getJSONArray("canceled")), e.filter { it.canceled }.map { it.txn.id }.sorted())
            assertEquals(name, strs(c.getJSONArray("notCounted")), e.filter { !it.counted }.map { it.txn.id }.sorted())
            assertEquals(name, pairs(c.getJSONArray("byCategoryTop")), Stats.byCategory(e, Kind.EXPENSE, s))
            assertEquals(name, pairs(c.getJSONArray("byCategory")), Stats.byCategory(e, Kind.EXPENSE))
            assertEquals(name, pairs(c.getJSONArray("byMember")), Stats.byMember(e, Kind.EXPENSE, s).map { (k, v) -> (k ?: "") to v })
            val days = c.getJSONObject("byDay")
            val got = Stats.byDay(e).mapKeys { it.key.toString() }
            assertEquals(name, days.keys().asSequence().toSortedSet(), got.keys.toSortedSet())
            for (d in days.keys()) {
                val v = days.getJSONArray(d)
                assertEquals("$name $d", v.getLong(0) to v.getLong(1), got[d])
            }
            val carry = Stats.carryIn(s, p, me)
            assertEquals(name, c.getLong("carryIn"), carry)
            val (total, lines) = Stats.budgets(s, e, carry)
            val bt = c.getJSONArray("budgetTotal")
            assertEquals(name, bt.getLong(0) to bt.getLong(1), total!!.budget to total.spent)
            val bl = c.getJSONArray("budgetLines")
            assertEquals(name, (0 until bl.length()).map { bl.getJSONArray(it).let { l -> Triple(l.getString(0), l.getLong(1), l.getLong(2)) } },
                lines.map { Triple(it.categoryId, it.budget, it.spent) })
        }
    }

    @Test fun fixtureTimesAreNoonInKorea() {
        // 시험 장부의 시각은 한국 정오(UTC 3시)라 시간대가 달라도 날짜가 같습니다.
        assertEquals("2026-12-02", Fmt.date(1_796_180_400_000).toString())
    }
}
