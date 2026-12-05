package com.jeiel85.doran

import com.jeiel85.doran.core.Hlc
import com.jeiel85.doran.data.RemoteRow
import com.jeiel85.doran.model.T
import com.jeiel85.doran.sync.SyncEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** 보내는 가족 폰이 링크 키로 올린 계좌는 없을 때만 만들기(#118). */
class SenderRowTest {
    private val h = "1795392000000-00003-dev"

    @Test fun aSenderAccountGetsTheEarliestClockSoAnyExistingRowWins() {
        val acc = RemoteRow(T.ACCOUNT, "acc.m.p.x", h, false, JSONObject().put("name", "현대카드"))
        assertEquals(Hlc.SEED, SyncEngine.senderRow(acc, viaLink = true).hlc)
        // 가족이 고친 행(가구 키, 더 이른 시각이어도)이 이겨야 하므로 SEED는 어떤 HLC보다 작아야 함
        assertEquals(true, Hlc.SEED < "0000000000001-00000-a")
    }

    @Test fun householdRowsAndSenderTxnsKeepTheirClock() {
        val acc = RemoteRow(T.ACCOUNT, "a", h, false, JSONObject())
        val txn = RemoteRow(T.TXN, "t", h, false, JSONObject())
        assertSame(acc, SyncEngine.senderRow(acc, viaLink = false))
        assertSame(txn, SyncEngine.senderRow(txn, viaLink = true))
    }

    @Test fun restoredSenderAccountsAreRepublishedButDefaultCategoriesAreNot() {
        assertEquals(true, SyncEngine.republishes(T.ACCOUNT, Hlc.SEED))
        assertEquals(false, SyncEngine.republishes(T.CATEGORY, Hlc.SEED))
        assertEquals(true, SyncEngine.republishes(T.TXN, h))
    }

    @Test fun aRevokedLinkOnlyOpensWhatWasWrittenBeforeTheRevoke() {
        val revokedAt = "1795392000000-00000-hh"
        assertEquals(true, SyncEngine.sentBeforeRevoke("1795391999000-00007-dev", revokedAt))
        assertEquals(true, SyncEngine.sentBeforeRevoke(revokedAt, revokedAt))
        assertEquals(false, SyncEngine.sentBeforeRevoke("1795392000001-00000-dev", revokedAt))
        assertEquals(false, SyncEngine.sentBeforeRevoke(h, null))
    }
}
