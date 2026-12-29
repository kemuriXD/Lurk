package io.github.kemurixd.lurk.android.common.app.player

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals

class UserDataMessagesTest {
    @Test
    fun hidesUserDataBeforeThePicture() =
        assertEquals(
            PARAMETERS + TIMING + HIDDEN + PICTURE,
            hidden(PARAMETERS + TIMING + USER_DATA + PICTURE),
        )

    @Test
    fun hidesEveryOne() = assertEquals(HIDDEN + HIDDEN + PICTURE, hidden(USER_DATA + USER_DATA + PICTURE))

    @Test
    fun hidesOneAfterALongStartCode() = assertEquals("00$HIDDEN$PICTURE", hidden("00$USER_DATA$PICTURE"))

    @Test
    fun hidesOneWithEscapedBytes() {
        // Three bytes of content are 00 00 01, which is written as 00 00 03 01.
        val rest = "0503" + "00000301" + "80"
        assertEquals("0000011e$rest$PICTURE", hidden("00000106$rest$PICTURE"))
    }

    @Test
    fun hidesOneLongerThanASizeByteCanSay() {
        val rest = "05ff01" + "aa".repeat(256) + "80"
        assertEquals("0000011e$rest$PICTURE", hidden("00000106$rest$PICTURE"))
    }

    @Test
    fun leavesOtherMessages() {
        val captions = "00000106" + "0402b50080"
        assertEquals(TIMING + captions + PICTURE, hidden(TIMING + captions + PICTURE))
    }

    @Test
    fun leavesUserDataThatSharesItsUnitWithAnotherMessage() {
        val shared = "00000106" + "0502aabb" + "0104f0081080" + "80"
        assertEquals(shared + PICTURE, hidden(shared + PICTURE))
    }

    @Test
    fun readsNoFurtherThanThePicture() = assertEquals(PICTURE + USER_DATA, hidden(PICTURE + USER_DATA))

    @Test
    fun staysWithinItsPartOfTheBuffer() {
        val buffer = ByteBuffer.wrap((USER_DATA + USER_DATA + USER_DATA).hexToByteArray())
        val one = USER_DATA.length / 2
        buffer.hideUserData(one, 2 * one)
        assertEquals(USER_DATA + HIDDEN + USER_DATA, buffer.array().toHexString())
    }

    @Test
    fun leavesWhatIsCutShort() =
        listOf(
            "",
            "0000",
            "000001",
            "00000106",
            "0000010605",
            "000001060504aa",
        ).forEach { assertEquals(it, hidden(it)) }

    @Test
    fun leavesOneThatClaimsToBeLongerThanItsUnit() {
        val tooLong = "00000106" + "0508aabb80"
        assertEquals(tooLong + HIDDEN + PICTURE, hidden(tooLong + USER_DATA + PICTURE))
    }

    private fun hidden(bytes: String): String {
        val buffer = ByteBuffer.wrap(bytes.hexToByteArray())
        buffer.hideUserData(0, buffer.limit())
        return buffer.array().toHexString()
    }

    private companion object {
        const val PARAMETERS = "0000000167640029" + "0000000168ee3c80"
        const val TIMING = "00000106" + "010400f0081080"
        const val USER_DATA = "00000106" + "0504aabbccdd80"
        const val HIDDEN = "0000011e" + "0504aabbccdd80"
        const val PICTURE = "00000165" + "88840021"
    }
}
