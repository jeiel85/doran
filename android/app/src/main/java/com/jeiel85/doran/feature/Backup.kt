package com.jeiel85.doran.feature

import android.content.Context
import android.net.Uri
import com.jeiel85.doran.core.Hub
import com.jeiel85.doran.crypto.Crypto
import com.jeiel85.doran.data.RemoteRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 비밀번호로 암호화한 백업 파일 (DECISIONS.md D-11).
 * 형식: JSON {"doran":"backup","v":1,"kdf":{"alg":"pbkdf2-sha256","iter":N,"salt":b64},"data":봉투}
 * data 평문 = {"entities":[{type,id,hlc,deleted,json}], "keys":{...}, "at":ms}
 */
object Backup {
    private const val ITERATIONS = 310_000
    private val AAD = "doran1|backup".toByteArray()

    suspend fun export(context: Context, uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        val entities = JSONArray()
        for (r in Hub.db.allEntities()) {
            entities.put(JSONObject().put("type", r.type).put("id", r.id).put("hlc", r.hlc).put("deleted", r.deleted).put("json", r.json))
        }
        val plain = JSONObject().put("entities", entities).put("keys", Hub.identity.exportKeys()).put("at", System.currentTimeMillis())
            .put("rules", JSONArray(Hub.local.rules.value.map { it.json() }))
            .put("moveRules", JSONArray(Hub.local.moveRules.value.map { it.json() }))
            // 나만 보는 통장의 이름·아이콘·잔액(이 폰에만 있는 것, D-46).
            .put("privateBanks", Hub.capture.exportPrivate())
        val salt = Crypto.randomBytes(16)
        val key = Crypto.passwordKey(password, salt, ITERATIONS)
        val file = JSONObject().put("doran", "backup").put("v", 1)
            .put("kdf", JSONObject().put("alg", "pbkdf2-sha256").put("iter", ITERATIONS).put("salt", Crypto.b64(salt)))
            .put("data", Crypto.seal(key, plain.toString().toByteArray(), AAD))
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(file.toString().toByteArray()) }
            ?: error("파일을 열 수 없어요")
        Hub.local.update { it.copy(lastBackupAt = System.currentTimeMillis()) }
    }

    class WrongPassword : Exception("비밀번호가 맞지 않아요")

    /**
     * 되살린 결과(#120): [txns]는 실제로 이 폰 장부에 들어간 내역 수(백업 파일 안의 수가 아님 — 이 폰에서 더 나중에 고치거나 지운 것은
     * 더 최근 것이 남아 들어가지 않습니다). [deletedHere]는 이 폰에서 백업 뒤에 지운 내역의 백업 속 모습: 물어서 [revive]로 되살립니다.
     */
    data class Summary(val entities: Int, val txns: Int, val at: Long, val deletedHere: List<RemoteRow> = emptyList())

    /**
     * 백업의 내역 중 이 폰에서 그 뒤에 지운 것(#120): 백업에서는 살아 있고, 이 폰의 행은 지운 표시이며 더 늦은 것. 되살리기의 "더 최근 것이 남음"
     * 규칙 때문에 그대로는 돌아오지 않으니 따로 물어봅니다. [local]은 (종류, id) → (HLC, 지움 여부).
     */
    fun deletedHere(rows: List<RemoteRow>, local: (String, String) -> Pair<String, Boolean>?): List<RemoteRow> =
        rows.filter { r ->
            r.type == "txn" && !r.deleted && r.json != null &&
                local(r.type, r.id)?.let { (h, deleted) -> deleted && h > r.hlc } == true
        }

    /** [deletedHere]로 고른 내역을 새 시각으로 다시 씁니다(가족 폰에도 다시 보임). */
    fun revive(rows: List<RemoteRow>) {
        Hub.ledger.putAll(rows.mapNotNull { r -> r.json?.let { Triple(r.type, r.id, it) } })
        Hub.requestSync()
    }

    /**
     * 복원: 백업의 엔티티를 HLC 기준으로 합칩니다(더 새것이 이김). 키 고리도 되살리고, 가구는 서버에 새로 만들어
     * 전부 다시 올립니다 — 잃어버린 옛 폰들이 아직 옛 가구의 member로 남아 있기 때문입니다.
     * 배우자 폰이 살아 있다면 그 폰에서 다시 초대하면 같은 id끼리 합쳐집니다.
     */
    suspend fun restore(context: Context, uri: Uri, password: CharArray): Summary = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("파일을 열 수 없어요")
        val file = runCatching { JSONObject(text) }.getOrNull()?.takeIf { it.optString("doran") == "backup" }
            ?: error("도너디 백업 파일이 아니에요")
        val kdf = file.getJSONObject("kdf")
        val key = Crypto.passwordKey(password, Crypto.unb64(kdf.getString("salt")), kdf.getInt("iter"))
        val plain = Crypto.open(key, file.getString("data"), AAD) ?: throw WrongPassword()
        val o = JSONObject(String(plain))
        val arr = o.getJSONArray("entities")
        val rows = (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            RemoteRow(it.getString("type"), it.getString("id"), it.getString("hlc"), it.optBoolean("deleted"),
                if (it.optBoolean("deleted")) null else JSONObject(it.getString("json")))
        }
        val keys = o.getJSONObject("keys")
        val sameHousehold = Hub.identity.value.spaceId != null && Hub.identity.householdKey?.let { mine ->
            keys.optString("hk").takeIf { it.isNotEmpty() }?.let { Crypto.kid(Crypto.unb64(it)) == Crypto.kid(mine) }
        } == true
        // 지금 같은 가구에 연결돼 있으면(지운 내역만 되살리는 경우) 연결은 그대로 둡니다.
        if (!sameHousehold) {
            keys.remove("spaceId")
            Hub.identity.importKeys(keys)
        }
        val deleted = deletedHere(rows) { t, id -> Hub.db.entity(t, id)?.let { it.hlc to it.deleted } }
        val changes = Hub.ledger.applyRemote(rows)
        o.optJSONArray("rules")?.let { a ->
            Hub.local.importRules((0 until a.length()).mapNotNull { runCatching { com.jeiel85.doran.data.ForwardRule.from(a.getJSONObject(it)) }.getOrNull() })
        }
        o.optJSONArray("moveRules")?.let { a ->
            Hub.local.importMoveRules((0 until a.length()).mapNotNull { runCatching { com.jeiel85.doran.data.MoveRule.from(a.getJSONObject(it)) }.getOrNull() })
        }
        o.optJSONObject("privateBanks")?.let { Hub.capture.importPrivate(it) }
        Hub.sync.enqueueAll()
        Hub.requestSync()
        Summary(rows.size, changes.count { it.type == "txn" && it.after != null }, o.optLong("at"), deleted)
    }
}
