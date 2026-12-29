package io.github.kemurixd.lurk.android.common.app.player

import java.nio.ByteBuffer

private const val START_CODE = 3
private const val TYPE_BITS = 0x1f
private const val LAST_SLICE = 5
private const val MESSAGES = 6

/** A type H.264 leaves open. Decoders skip it. */
private const val UNUSED = 30
private const val USER_DATA = 5
private const val END_OF_UNIT = 0x80
private const val BYTE = 0xff
private const val ESCAPE = 3
private const val NOTHING = -1

/**
 * Hides the "user data" messages (SEI, unregistered) of the H.264 picture between [start] and [end] from its decoder,
 * in place and without changing its length: their unit gets an [UNUSED] type. They carry an encoder's notes and never
 * change the picture. A unit that also holds another kind of message stays as it is. Only what comes before the picture
 * itself is read, so this costs next to nothing.
 */
internal fun ByteBuffer.hideUserData(
    start: Int,
    end: Int,
) {
    var unit = afterStartCode(start, end)
    while (unit < end) {
        val header = get(unit).toInt()
        val type = header and TYPE_BITS
        if (type in 1..LAST_SLICE) return
        if (type == MESSAGES && isUserDataOnly(unit + 1, end)) {
            put(unit, (header and TYPE_BITS.inv() or UNUSED).toByte())
        }
        unit = afterStartCode(unit + 1, end)
    }
}

/** Where the next unit begins, or [end] when there is none. */
private fun ByteBuffer.afterStartCode(
    from: Int,
    end: Int,
): Int {
    for (at in from until end - START_CODE) {
        if (get(at).toInt() == 0 && get(at + 1).toInt() == 0 && get(at + 2).toInt() == 1) return at + START_CODE
    }
    return end
}

private fun ByteBuffer.isUserDataOnly(
    from: Int,
    end: Int,
): Boolean {
    val content = UnitContent(this, from, end)
    var byte = content.next()
    do {
        if (content.number(byte) != USER_DATA) return false
        repeat(content.number(content.next())) { content.next() }
        byte = content.next()
    } while (byte != END_OF_UNIT && byte != NOTHING)
    return byte == END_OF_UNIT
}

/** The bytes of one unit, without those that are only there so that none of it looks like a start code. */
private class UnitContent(
    private val buffer: ByteBuffer,
    private var at: Int,
    private val end: Int,
) {
    private var zeros = 0

    /** The next byte, or [NOTHING] where the unit ends. */
    fun next(): Int {
        if (zeros >= 2 && peek() == ESCAPE) {
            at++
            zeros = 0
        }
        val byte = peek()
        if (byte == NOTHING || (zeros >= 2 && byte == 1)) return NOTHING
        at++
        zeros = if (byte == 0) zeros + 1 else 0
        return byte
    }

    private fun peek(): Int = if (at < end) buffer.get(at).toInt() and BYTE else NOTHING

    /** A message's kind or length: 255 for each full byte, and the rest. */
    fun number(first: Int): Int {
        var sum = 0
        var byte = first
        while (byte == BYTE) {
            sum += byte
            byte = next()
        }
        return sum + byte
    }
}
