package io.github.kemurixd.lurk.android.common.ui.chat.pictures

private const val MOST_CODES = 4_096
private const val MOST_BITS = 12
private const val LARGEST_START = 8

/**
 * Unpacks the numbers of a GIF's colours from [at] on into [into], and returns how many there are. What is missing or
 * makes no sense ends it, and what has come until then counts.
 */
internal fun unpackGif(
    file: ByteArray,
    at: Int,
    into: ByteArray,
): Int {
    val start = file[at].toInt()
    return if (start in 1..LARGEST_START) Unpacking(Bits(file, at + 1), start, into).run() else 0
}

/** The bits of a GIF's data, which lies in blocks of up to 255 bytes. */
private class Bits(
    private val file: ByteArray,
    private var at: Int,
) {
    private var held = 0
    private var count = 0
    private var left = 0

    /** The next [size] bits as a number, or -1 at the end. */
    fun next(size: Int): Int {
        while (count < size) {
            if (left == 0) left = if (at < file.size) file[at++].toUByte().toInt() else 0
            if (left == 0 || at >= file.size) return -1
            held = held or (file[at++].toUByte().toInt() shl count)
            count += Byte.SIZE_BITS
            left--
        }
        val number = held and ((1 shl size) - 1)
        held = held ushr size
        count -= size
        return number
    }
}

/** Each code stands for a row of numbers: that of an earlier code, and one more. */
private class Unpacking(
    private val bits: Bits,
    private val start: Int,
    private val into: ByteArray,
) {
    private val clear = 1 shl start
    private val end = clear + 1
    private val before = ShortArray(MOST_CODES)
    private val last = ByteArray(MOST_CODES) { if (it < clear) it.toByte() else 0 }
    private val row = ByteArray(MOST_CODES + 1)

    private var size = start + 1
    private var known = end + 1
    private var previous = -1
    private var first: Byte = 0
    private var written = 0

    fun run(): Int {
        while (written < into.size) {
            val code = bits.next(size)
            when {
                code == clear -> restart()
                code < 0 || code == end || !take(code) -> break
            }
        }
        return written
    }

    private fun restart() {
        size = start + 1
        known = end + 1
        previous = -1
    }

    /** Returns false for a code that can't be. */
    private fun take(code: Int): Boolean {
        val isNew = code == known && previous >= 0
        // The first one after a restart stands for itself.
        if (!isNew && code >= if (previous < 0) clear else known) return false
        var length = 0
        // One that is only just being made ends with what it begins with.
        if (isNew) row[length++] = first
        var at = if (isNew) previous else code
        while (at >= clear) {
            row[length++] = last[at]
            at = before[at].toInt()
        }
        first = last[at]
        row[length++] = first
        while (length > 0 && written < into.size) into[written++] = row[--length]
        learn()
        previous = code
        return true
    }

    private fun learn() {
        if (previous < 0 || known >= MOST_CODES) return
        before[known] = previous.toShort()
        last[known] = first
        known++
        if (known == 1 shl size && size < MOST_BITS) size++
    }
}
