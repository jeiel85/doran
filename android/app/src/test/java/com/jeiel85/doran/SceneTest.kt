package com.jeiel85.doran

import com.jeiel85.doran.logic.Period
import com.jeiel85.doran.ui.SkyFold
import com.jeiel85.doran.ui.scene.SceneBird
import com.jeiel85.doran.ui.scene.SceneDay
import com.jeiel85.doran.ui.scene.SceneGeo
import com.jeiel85.doran.ui.scene.SceneModel
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** 이번 달 그림의 셈(D-49). 자리·크기는 웹의 web/test/scene.test.ts와 같은 기대값을 읽습니다. */
class SceneTest {
    private val fx = JSONObject(File("../../web/test/fixtures/scene-parity.json").readText())
    private fun rows(key: String): List<JSONArray> = fx.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONArray(it) } }

    @Test fun samePlacesAsWeb() {
        for (r in rows("points")) SceneGeo.point(r.getInt(0), r.getInt(1)).let { (x, y) ->
            assertEquals(r.getDouble(2), x.toDouble(), 0.1); assertEquals(r.getDouble(3), y.toDouble(), 0.1)
        }
        for (r in rows("jitter")) assertEquals(r.getDouble(2), SceneGeo.jitter(r.getInt(0), r.getInt(1)).toDouble(), 1e-4)
    }

    @Test fun sameFlowersAsWeb() {
        val days = fx.getJSONArray("spent").let { a -> (0 until a.length()).map { SceneDay(a.getLong(it), 0, false) } }
        val ref = SceneGeo.sizeRef(days)
        assertEquals(fx.getLong("ref"), ref)
        for (r in rows("cells")) SceneGeo.cell(days[r.getInt(0)], true, ref, r.getInt(0)).let { (col, row, k) ->
            assertEquals(r.getInt(1) to r.getInt(2), col to row); assertEquals(r.getDouble(3), k.toDouble(), 1e-3)
        }
    }

    @Test fun tappingADayFindsThatDay() {
        for (n in 28..31) for (i in 0 until n) SceneGeo.point(i, n).let { (x, y) -> assertEquals(i, SceneGeo.dayAt(x, y, n)) }
        assertEquals(-1, SceneGeo.dayAt(SceneGeo.MOON_X, SceneGeo.MOON_Y, 31))
    }

    @Test fun moonSharesFollowTheBudget() {
        // 250만 가운데 82만 2,100원을 썼고 24만 4,500원이 나갈 예정
        val (free, reserved) = SceneModel.split(2_500_000, 822_100, 244_500)
        assertEquals(1_433_400 / 2_500_000.0, free.toDouble(), 1e-4)
        assertEquals(244_500 / 2_500_000.0, reserved.toDouble(), 1e-4)
        assertEquals(0f to 0f, SceneModel.split(1_000_000, 1_200_000, 50_000)) // 예산을 넘음
        assertEquals(0f to 0.1f, SceneModel.split(1_000_000, 900_000, 300_000)) // 남은 돈보다 나갈 돈이 많음
    }

    private val jan = Period(YearMonth.of(2027, 1), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1))
    private fun model(today: LocalDate, budget: Long = 0) = SceneModel.of(
        jan, today, mapOf(LocalDate.of(2027, 1, 3) to (-5_000L to 0L), LocalDate.of(2027, 1, 25) to (40_000L to 3_000_000L)),
        setOf(LocalDate.of(2027, 1, 26)), budget, 40_000, 0, listOf(SceneBird(0, false)), emptyList(),
    )

    @Test fun daysFollowTheLedgerMonth() {
        val m = model(LocalDate.of(2027, 1, 17))
        assertEquals(31, m.days.size); assertEquals(16, m.today); assertEquals(1, m.month)
        assertEquals(0, m.days[2].spent) // 취소가 더 많은 날은 꽃이 없다
        assertEquals(40_000, m.days[24].spent); assertEquals(3_000_000, m.days[24].income); assertTrue(m.days[25].planned)
        assertEquals(31, model(LocalDate.of(2027, 2, 5)).today); assertEquals(-1, model(LocalDate.of(2026, 12, 20)).today)
    }

    @Test fun withoutBudgetTheMoonShowsDaysLeft() {
        assertEquals(14 / 31.0, model(LocalDate.of(2027, 1, 17)).free.toDouble(), 1e-4)
        assertEquals(0.0, model(LocalDate.of(2027, 2, 5)).free.toDouble(), 1e-6)
        assertEquals(1.0, model(LocalDate.of(2026, 12, 20)).free.toDouble(), 1e-6)
    }

    @Test fun everyMemberHasAPlace() {
        for (n in 0..6) SceneGeo.perches(n).let { p -> assertEquals(n, p.size); assertEquals(n, p.map { it.x }.distinct().size) }
    }

    /** 가장 많은 달에 견줘 아주 조금 쓴 달이 있어도 꽃의 여백이 음수가 되지 않습니다(음수면 연간 결산이 꺼집니다). */
    @Test
    fun aMonthWithLittleSpendingStaysOnTheGround() {
        for (spent in listOf(0L, 1L, 100_000L, 128_000L, 130_000L, 500_000L, 1_000_000L)) {
            assertTrue("$spent", SceneGeo.lift(spent, 1_000_000) >= 0f)
        }
        assertEquals(0f, SceneGeo.lift(100_000, 1_000_000), 0.001f)
        assertEquals(54f, SceneGeo.lift(1_000_000, 1_000_000), 0.001f)
        assertEquals(0f, SceneGeo.lift(0, 0), 0.001f)
    }

    /** 처음 열었을 때 막대에 걸치는 줄은 통째로 내려가고, 그 앞 줄이 막대 바로 위에 온전히 놓입니다. */
    @Test
    fun aRowThatWouldCrossTheDockMovesBelowIt() {
        // 머리 50 · 금액 110 · 장면 350 · 사람 50 · 몫 60 · 사실 70, 접히는 곳 600
        val h = listOf(50, 110, 350, 50, 60, 70)
        val y = SkyFold.tops(h, scene = 2, fold = 600)
        assertEquals(listOf(0, 50, 180, 550, 600, 660), y)
        h.indices.forEach { i -> if (i > 2) assertTrue("$i", y[i] >= 600 || y[i] + h[i] <= 600) }
        // 걸치는 줄이 없으면 그대로
        assertEquals(listOf(0, 50, 160, 510, 560, 620), SkyFold.tops(h, 2, 560))
        assertEquals(listOf(0, 50, 160, 510, 560, 620), SkyFold.tops(h, 2, 2_000))
        // 장면까지만 들어가는 작은 화면
        assertEquals(listOf(0, 50, 165, 520, 570, 630), SkyFold.tops(h, 2, 520))
    }
}
