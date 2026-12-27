package io.github.kemurixd.lurk.android.tv.spotlight

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.key

/** One picture of [stream] in a [PictureStack]. */
internal class BigImage(
    val id: Int,
    stream: Stream,
) {
    var stream by mutableStateOf(stream)

    /** Whether there is a picture to see. Null while that isn't known. */
    var isThere by mutableStateOf<Boolean?>(null)

    /** It has begun to be seen. */
    var isAppearing = false
}

/**
 * The pictures of the big channels, the latest on top. One is kept until the next has quite covered it, so that the
 * page never goes dark between two of them.
 */
internal class PictureStack {
    private val stack = mutableStateListOf<BigImage>()
    private var nextId = 0

    val pictures: List<BigImage> get() = stack

    fun show(stream: Stream) {
        val top = stack.lastOrNull()
        if (top?.stream?.key == stream.key) {
            top.stream = stream
            return
        }
        if (top?.isAppearing == false) stack.removeAt(stack.lastIndex)
        stack += BigImage(nextId++, stream)
    }

    /** Nothing can be seen any more of what lies below [picture]. */
    fun covered(picture: BigImage) {
        picture.isAppearing = true
        val place = stack.indexOf(picture)
        if (place > 0) stack.removeRange(0, place)
    }
}
