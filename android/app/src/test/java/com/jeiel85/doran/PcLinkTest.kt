package com.jeiel85.doran

import com.jeiel85.doran.model.Member
import com.jeiel85.doran.sync.Pairing
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** 가족 → 'PC에서 보기'(D-43): 같은 초대를 도너디 PC 주소로 보냅니다. */
class PcLinkTest {
    private val secret = ByteArray(32) { 7 }
    private val code = Pairing.link(secret, "member", "남편")

    @Test fun pcLinkKeepsTheInvite() {
        val pc = Pairing.pcLink(code)
        assertEquals(Pairing.PC_LINK + code.removePrefix(Pairing.LINK), pc)
        // 웹(web/src/sync/join.ts parseInvite)과 같은 모양: …/doran/app/#m.<비밀값>.<초대한 사람>
        assert(pc.startsWith("https://jeiel85.github.io/doran/app/#m."))
    }

    @Test fun phoneReadsPcLinkToo() {
        val p = Pairing.parse(Pairing.pcLink(code))!!
        assertArrayEquals(secret, p.secret)
        assertEquals("member", p.role)
        assertEquals("남편", p.inviter)
    }

    @Test fun otherCodesUntouched() {
        assertEquals("doran:1:abc", Pairing.pcLink("doran:1:abc"))
    }

    @Test fun removedDeviceLeavesTheMemberLists() {
        // 폰에서 PC를 내보내면 구성원 기기 목록에서도 빠집니다(#115). 다른 기기·다른 구성원은 그대로.
        val h = Member("m.h", "남편", deviceIds = listOf("phone", "pc"), webDeviceIds = listOf("pc"))
        val w = Member("m.w", "아내", deviceIds = listOf("wifePhone"))
        val changed = Pairing.withoutDevice(listOf(h, w), "pc")
        assertEquals(listOf(h.copy(deviceIds = listOf("phone"), webDeviceIds = emptyList())), changed)
        assertEquals(emptyList<Member>(), Pairing.withoutDevice(listOf(h, w), "unknown"))
    }
}
