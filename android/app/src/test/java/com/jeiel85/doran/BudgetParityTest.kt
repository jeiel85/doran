package com.jeiel85.doran

import com.jeiel85.doran.data.LedgerState
import com.jeiel85.doran.logic.Stats
import com.jeiel85.doran.ui.PEOPLE_MAX
import com.jeiel85.doran.ui.homePeople
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 예산 막대의 몫·달력의 진하기·홈의 식구 칸(D-51). 앞의 둘은 PC 웹의 web/test/budget.test.ts와 같은 기대값을 읽습니다. */
class BudgetParityTest {
    private val fx = JSONObject(File("../../web/test/fixtures/budget-parity.json").readText())
    private fun rows(key: String): List<JSONObject> = fx.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    @Test fun sameBarAsWeb() {
        for (c in rows("shares")) {
            val (out, planned) = Stats.BudgetSplit(c.getLong("budget"), c.getLong("spent"), c.getLong("reserved")).shares()
            assertEquals("$c", c.getDouble("out"), out.toDouble(), 1e-5)
            assertEquals("$c", c.getDouble("planned"), planned.toDouble(), 1e-5)
            assertTrue("$c", out + planned <= 1.00001f)
        }
    }

    @Test fun sameCalendarShadeAsWeb() {
        for (c in rows("refs")) assertEquals(c.getLong("ref"), Stats.heatRef(c.getJSONArray("spent").let { a -> (0 until a.length()).map { a.getLong(it) } }))
        val cells: JSONArray = fx.getJSONArray("heat")
        for (i in 0 until cells.length()) cells.getJSONArray(i).let { assertEquals("$it", it.getDouble(2), Stats.heat(it.getLong(0), it.getLong(1)).toDouble(), 1e-5) }
    }

    private fun family(n: Int): LedgerState = (0 until n).fold(LedgerState()) { s, i ->
        s.with("member", "m$i", JSONObject().put("name", "식구$i").put("role", if (i == n - 1) "sender" else "member").put("color", i % 6).put("order", i))
    }

    @Test fun peopleAlwaysAddUpToTheTotal() {
        val sums = listOf<Pair<String?, Long>>("m0" to 100L, "m6" to 7L, "m7" to 9L, Stats.FAMILY to 40L, null to 3L, "gone" to 5L)
        for (n in 1..10) {
            val s = family(n)
            val people = homePeople(s, sums, showSenders = true)
            assertEquals("$n", sums.sumOf { it.second }, people.sumOf { it.spent })
            assertTrue("$n", people.size <= PEOPLE_MAX)
        }
        // 일곱 칸이 되면 다섯을 두고 나머지를 묶는다
        val seven = homePeople(family(7), emptyList(), showSenders = true)
        assertEquals(listOf("식구0", "식구1", "식구2", "식구3", "식구4", "외 2명"), seven.map { it.name })
        assertEquals(6, homePeople(family(6), emptyList(), showSenders = true).size)
    }

    @Test fun sendersShowOnlyWhenCounted() {
        val s = family(3)
        assertEquals(listOf("식구0", "식구1", "식구2"), homePeople(s, emptyList(), showSenders = true).map { it.name })
        assertEquals(listOf("식구0", "식구1"), homePeople(s, emptyList(), showSenders = false).map { it.name })
    }
}
