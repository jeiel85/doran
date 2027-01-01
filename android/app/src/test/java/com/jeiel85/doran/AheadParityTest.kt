package com.jeiel85.doran

import com.jeiel85.doran.data.LedgerState
import com.jeiel85.doran.logic.Stats
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** 앞으로 나갈 고정지출이 PC 웹과 같은지(D-49): web/test/ahead.test.ts와 같은 장부·같은 기대값. 홈의 '더 쓸 수 있는 돈'이 폰과 PC에서 같아야 합니다. */
class AheadParityTest {
    private val fx = JSONObject(File("../../web/test/fixtures/ahead-parity.json").readText())
    private val s: LedgerState = run {
        var st = LedgerState()
        val ents = fx.getJSONArray("entities")
        for (i in 0 until ents.length()) ents.getJSONObject(i).let { st = st.with(it.getString("type"), it.getString("id"), it.getJSONObject("json")) }
        st
    }

    @Test fun sameAheadAsWeb() {
        val cases = fx.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val got = Stats.ahead(s, LocalDate.parse(c.getString("from")), LocalDate.parse(c.getString("to")), c.getBoolean("senders"))
            val want = c.getJSONArray("ahead").let { a -> (0 until a.length()).map { k -> a.getJSONArray(k).let { it.getString(0) to it.getString(1) } } }
            assertEquals(c.getString("name"), want, got.map { it.first.id to it.second.toString() })
            assertEquals(c.getString("name"), c.getLong("sum"), got.sumOf { it.first.amount })
        }
    }
}
