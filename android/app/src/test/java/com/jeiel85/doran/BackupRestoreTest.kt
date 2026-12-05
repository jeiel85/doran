package com.jeiel85.doran

import com.jeiel85.doran.data.RemoteRow
import com.jeiel85.doran.feature.Backup
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 백업 되살리기에서 이 폰에서 지운 내역 찾기(#120). */
class BackupRestoreTest {
    private fun row(id: String, h: String, deleted: Boolean = false, type: String = "txn") =
        RemoteRow(type, id, h, deleted, if (deleted) null else JSONObject().put("amount", 1000))

    @Test fun onlyTxnsDeletedHereAfterTheBackupAreOffered() {
        val backup = listOf(
            row("gone", "1000000000000-00000-a"),      // 백업 뒤 이 폰에서 지움 → 물음
            row("edited", "1000000000000-00000-a"),    // 이 폰에서 더 나중에 고침 → 그대로
            row("new", "1000000000000-00000-a"),       // 이 폰에 없음 → 되살리기가 그냥 넣음
            row("old", "1000000000000-00000-a"),       // 이 폰에서 지웠지만 백업이 더 나중 → 되살리기가 그냥 넣음
            row("deadInBackup", "1000000000000-00000-a", deleted = true),
            row("acc", "1000000000000-00000-a", type = "account"),
        )
        val local = mapOf(
            "gone" to ("2000000000000-00000-b" to true),
            "edited" to ("2000000000000-00000-b" to false),
            "old" to ("0900000000000-00000-b" to true),
            "deadInBackup" to ("2000000000000-00000-b" to true),
            "acc" to ("2000000000000-00000-b" to true),
        )
        assertEquals(listOf("gone"), Backup.deletedHere(backup) { _, id -> local[id] }.map { it.id })
    }
}
