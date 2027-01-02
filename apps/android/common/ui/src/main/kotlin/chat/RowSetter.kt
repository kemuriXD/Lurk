package io.github.kemurixd.lurk.android.common.ui.chat

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import io.github.kemurixd.lurk.android.common.ui.R
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Look
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureKey
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.FfzEffect
import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatColor
import io.github.kemurixd.lurk.feature.chat.ChatPicture
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatReply
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

// As drawn, in dp at the usual text size.
private const val TEXT = 16f
private const val LINE = 21f
private const val BETWEEN_LINES = 2f
private const val TIME = 13f
private const val BADGE = 17f
private const val EMOTE = 28f

/** The widest emotes get lower instead. */
private const val WIDEST_EMOTE = 84f
private const val PADDING = 12f
private const val RADIUS = 12f
private const val HEAD_TEXT = 14f
private const val HEAD_LINE = 18f
private const val HEAD_ICON = 18f
private const val HEAD_GAP = 8f
private const val REPLY_TEXT = 13f
private const val REPLY_LINE = 17f
private const val REPLY_ICON = 14f
private const val REPLY_ICON_GAP = 6f
private const val REPLY_GAP = 3f
private const val NOTE_ICON = 16f
private const val CHIP_PADDING = 5f
private const val CHIP_RADIUS = 6f
private const val CHIP_STRENGTH = 0.22f
private const val EMOJI = "\uD83D\uDE42"
private const val CHIP_TEXT = 0xFF8BE6EE.toInt()
private const val CHIP_TEXT_LIGHT = 0xFF0B6A74.toInt()

/**
 * Lays out lines of chat for one style and one width. It may be used on any thread: what it makes isn't drawn before it
 * is done, and nothing in it changes after that.
 */
internal class RowSetter(
    private val context: Context,
    val style: ChatStyle,
    val width: Int,
) {
    private val resources: Resources = context.resources
    private val regular = resources.getFont(R.font.geist_regular)
    private val semibold = resources.getFont(R.font.geist_semibold)
    private val colors = if (style.isLight) Tokens.light else Tokens.dark
    private val text = colors.text.toArgb()
    private val quiet = colors.textQuiet.toArgb()
    private val accent = colors.accent.toArgb()
    private val icons = ConcurrentHashMap<Pair<Int, Int>, Drawable>()

    /** Lines somebody tapped to see the emotes that were hidden in it. */
    private val revealed = ConcurrentHashMap.newKeySet<String>()

    fun reveal(row: String) {
        revealed += row
    }

    private val body = paint(TEXT, regular, text)
    private val lines = evenLines(body, LINE)
    private val small = paint(HEAD_TEXT, regular, quiet)
    private val reply = paint(REPLY_TEXT, regular, quiet)

    /**
     * Draws an emoji nobody sees. The first one drawn loads the font for them, tens of milliseconds on a slow TV: here
     * that holds up no frame.
     */
    fun loadEmoji(): Bitmap {
        val size = ceil(body.textSize * 2).toInt()
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawText(EMOJI, 0f, body.textSize, body)
        }
    }

    private fun px(dp: Float): Int = (dp * style.scale).roundToInt()

    private fun paint(
        size: Float,
        font: Typeface,
        color: Int,
    ) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).also {
        it.textSize = size * style.scale
        it.typeface = font
        it.color = color
    }

    private fun middleOf(paint: TextPaint): Int = paint.fontMetricsInt.let { (it.ascent + it.descent) / 2 }

    private fun evenLines(
        paint: TextPaint,
        height: Float,
    ) = EvenLines(px(height), middleOf(paint))

    fun set(row: ChatRow): SetRow {
        val look = row.highlight?.let { lookOf(it, isGift = "gifted" in row.heading.orEmpty()) }
        val placing = Placing(if (look == null) 0 else px(PADDING))
        if (look != null) {
            placing.head(row.heading.orEmpty(), look.icon, look.textColor(style.isLight), semibold, HEAD_ICON)
        } else if (row.heading != null) {
            placing.head(row.heading.orEmpty(), R.drawable.ic_chat_eyeoff, quiet, regular, NOTE_ICON)
        }
        if (row.hasMessage) {
            row.reply?.let(placing::reply)
            placing.message(row)
        }
        val card = look?.let { SetRow.Card(it.color.at(style.cardStrength), px(RADIUS).toFloat()) }
        return placing.done(card, row)
    }

    /** Puts the parts of one row below each other. */
    private inner class Placing(
        private val padding: Int,
    ) {
        private val texts = ArrayList<SetRow.SetText>()
        private val setIcons = ArrayList<SetRow.SetIcon>()
        private val pictures = ArrayList<SetRow.SetPicture>()
        private var isHiding = false
        private val inner = width - 2 * padding
        private var y = padding

        fun head(
            text: String,
            icon: Int,
            color: Int,
            font: Typeface,
            iconSize: Float,
        ) {
            val size = px(iconSize)
            val from = size + px(HEAD_GAP)
            val spanned = SpannableStringBuilder(text)
            spanned.span(FontSpan(font, color), 0)
            spanned.span(evenLines(small, HEAD_LINE), 0)
            val layout = layout(spanned, small, inner - from)
            val height = maxOf(size, layout.height)
            texts += SetRow.SetText(layout, padding + from, y + (height - layout.height) / 2)
            addIcon(icon, color, padding, y + (height - size) / 2, size)
            y += height + px(HEAD_GAP)
        }

        fun reply(to: ChatReply) {
            val size = px(REPLY_ICON)
            val from = size + px(REPLY_ICON_GAP)
            val line = listOfNotNull(to.name, to.text?.replace('\n', ' ')).joinToString(": ")
            val spanned = SpannableStringBuilder(TextUtils.ellipsize(line, reply, (inner - from).toFloat(), END))
            spanned.span(evenLines(reply, REPLY_LINE), 0)
            val layout = layout(spanned, reply, inner - from)
            texts += SetRow.SetText(layout, padding + from, y)
            addIcon(R.drawable.ic_chat_reply, quiet, padding, y + (layout.height - size) / 2, size)
            y += layout.height + px(REPLY_GAP)
        }

        private fun addIcon(
            icon: Int,
            color: Int,
            x: Int,
            y: Int,
            size: Int,
        ) {
            val drawable =
                icons.getOrPut(
                    icon to color,
                ) { checkNotNull(context.getDrawable(icon)).mutate().apply { setTint(color) } }
            setIcons += SetRow.SetIcon(drawable, Rect(x, y, x + size, y + size))
        }

        fun message(row: ChatRow) {
            val message = MessageText(row)
            isHiding = message.isHiding
            val layout = layout(message.text, body, inner)
            texts += SetRow.SetText(layout, padding, y)
            message.place(layout)
            message.pictures.forEach { place(layout, it) }
            y += layout.height + px(HEAD_GAP)
        }

        private fun place(
            layout: Layout,
            room: Room,
        ) {
            val at = room.at
            val edge = layout.getPrimaryHorizontal(at)
            val middleX = padding + edge + if (layout.isRtlCharAt(at)) -room.span.width / 2f else room.span.width / 2f
            val middleY = y + layout.getLineBaseline(layout.getLineForOffset(at)) + middleOf(body)
            room.drawn.forEach {
                val left = (middleX - it.key.width / 2f).roundToInt()
                val top = middleY - it.key.height / 2
                val place = Rect(left, top, left + it.key.width, top + it.key.height)
                pictures +=
                    SetRow.SetPicture(
                        it.key,
                        place,
                        FfzEffect.FLIP_X in it.effects,
                        FfzEffect.FLIP_Y in it.effects,
                        room.emote,
                    )
            }
        }

        fun done(
            card: SetRow.Card?,
            row: ChatRow,
        ): SetRow {
            // Each part left room for another one.
            val height = maxOf(0, y - px(HEAD_GAP)) + padding
            val canBeHeld = row.kind == ChatRowKind.MESSAGE
            return SetRow(width, height, card, texts, setIcons, pictures, descriptionOf(row), isHiding, canBeHeld)
        }
    }

    private fun layout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
    ): StaticLayout =
        StaticLayout.Builder
            .obtain(text, 0, text.length, paint, maxOf(width, 1))
            .setIncludePad(false)
            .setLineSpacing(BETWEEN_LINES * style.scale, 1f)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()

    private class Room(
        val at: Int,
        val span: RoomSpan,
        val drawn: List<Drawn>,
        val emote: ChatPiece.Emote?,
    )

    private class Drawn(
        val key: PictureKey,
        val effects: Set<FfzEffect> = emptySet(),
    )

    /** The badges, the name and the message as one text, with room for the pictures. */
    private inner class MessageText(
        row: ChatRow,
    ) {
        val text = SpannableStringBuilder()
        val pictures = ArrayList<Room>()
        private val name: NamePaintSpan?
        private val isRevealed = row.id in revealed

        /** It has hidden emotes, and says that a tap shows them. */
        var isHiding = false
            private set

        init {
            val author = checkNotNull(row.author)
            if (style.showTimes) row.sentAt?.let { time(it.toEpochMilliseconds()) }
            if (style.showNames) author.badges.mapNotNull { it.picture }.forEach(::badge)
            name = if (style.showNames) name(author) else null
            if (row.deleted) {
                quietly(resources.getString(R.string.chat_deleted))
            } else {
                val from = text.length
                row.pieces.forEach(::piece)
                if (isHiding) text.append(' ').append(resources.getString(R.string.chat_tap_to_see))
                if (row.action) text.span(ForegroundColorSpan(author.color.here), from)
            }
            text.span(lines, 0)
        }

        private fun time(at: Long) {
            quietly(DateFormat.getTimeFormat(context).format(Date(at)), TIME * style.scale)
            text.append(' ')
        }

        private fun quietly(
            words: String,
            size: Float = 0f,
        ) {
            val from = text.length
            text.append(words)
            text.span(FontSpan(regular, quiet, size), from)
        }

        private fun badge(picture: ChatPicture) {
            val size = px(BADGE)
            picture(listOf(Drawn(PictureKey(picture.urlFor(size), size, size, Look.STILL))), size, size)
            text.append(' ')
        }

        private fun name(author: ChatAuthor): NamePaintSpan? {
            val from = text.length
            text.append(author.name)
            text.span(FontSpan(semibold, author.color.here), from)
            text.span(NameSpan(), from)
            val paint = NamePaintSpan.of(author.paint)?.also { text.span(it, from) }
            text.append(' ')
            return paint
        }

        private fun piece(piece: ChatPiece) {
            val from = text.length
            when (piece) {
                is ChatPiece.Text -> {
                    text.append(piece.text)
                }

                is ChatPiece.Mention -> {
                    text.append(piece.text)
                    if (piece.isSelf) text.span(chip(), from)
                }

                is ChatPiece.Link -> {
                    text.append(piece.text)
                    text.span(LinkSpan(piece.url, accent), from)
                }

                is ChatPiece.Emote -> {
                    emote(piece)
                }

                is ChatPiece.Cheer -> {
                    cheer(piece)
                }
            }
        }

        private fun chip() =
            ChipSpan(
                font = semibold,
                color = if (style.isLight) CHIP_TEXT_LIGHT else CHIP_TEXT,
                background = accent.at(CHIP_STRENGTH),
                padding = CHIP_PADDING * style.scale,
                radius = CHIP_RADIUS * style.scale,
                height = px(LINE),
                middle = middleOf(body),
            )

        private fun emote(emote: ChatPiece.Emote) {
            val drawn = (listOf(emote) + emote.overlays).map { Drawn(keyOf(it, isRevealed), it.effects) }
            isHiding = isHiding || (style.canBeTapped && drawn.any { it.key.look == Look.BLURRED })
            picture(drawn, drawn.maxOf { it.key.width }, drawn.maxOf { it.key.height }, emote)
        }

        private fun cheer(cheer: ChatPiece.Cheer) {
            val picture = cheer.picture
            if (picture == null) {
                text.append(cheer.text)
                return
            }
            val size = (EMOTE * style.emoteScale).roundToInt()
            picture(listOf(Drawn(PictureKey(picture.urlFor(size), size, size, movingLook))), size, size)
            val from = text.length
            text.append(cheer.bits.toString())
            text.span(FontSpan(semibold, cheer.color?.here ?: this@RowSetter.text), from)
        }

        private fun picture(
            drawn: List<Drawn>,
            width: Int,
            height: Int,
            emote: ChatPiece.Emote? = null,
        ) {
            val room = RoomSpan(width, height)
            val at = text.length
            text.append(PICTURE)
            text.span(room, at)
            pictures += Room(at, room, drawn, emote)
        }

        /** What can only be done once the place of everything is known. */
        fun place(layout: Layout) {
            val span = name ?: return
            val from = text.getSpanStart(span)
            val line = layout.getLineForOffset(from)
            span.place(
                layout.getPrimaryHorizontal(from),
                layout.getLineTop(line).toFloat(),
                layout.getPrimaryHorizontal(text.getSpanEnd(span)),
                layout.getLineBottom(line).toFloat(),
            )
        }
    }

    private val movingLook = if (style.moves) Look.MOVING else Look.STILL

    private fun keyOf(
        emote: ChatPiece.Emote,
        isRevealed: Boolean,
    ): PictureKey {
        val (width, height) = emote.picture.sizeIn(EMOTE * style.emoteScale, WIDEST_EMOTE * style.emoteScale)
        val isHidden = (emote.flagged && style.blurSensitive) || (emote.unlisted && style.blurUnlisted)
        val look =
            when {
                isHidden && !isRevealed -> Look.BLURRED
                emote.flashing -> Look.STILL
                else -> movingLook
            }
        val wide = if (FfzEffect.GROW_X in emote.effects) 2 * width else width
        return PictureKey(emote.picture.urlFor(height), wide, height, look)
    }

    private val ChatColor.here: Int get() = if (style.isLight) onLight else onDark

    private fun descriptionOf(row: ChatRow): String {
        val message =
            row.author?.takeIf { row.hasMessage }?.let { author ->
                val words =
                    if (row.deleted) {
                        resources.getString(R.string.chat_deleted)
                    } else {
                        row.words
                    }
                "${author.name}: $words"
            }
        return listOfNotNull(row.heading, message).joinToString(". ")
    }

    private companion object {
        val END = TextUtils.TruncateAt.END
    }
}

/** Notices can have only a heading. */
private val ChatRow.hasMessage: Boolean get() = author != null && (pieces.isNotEmpty() || deleted)

/** The message as plain text, with the names of its emotes. */
val ChatRow.words: String get() = pieces.joinToString("") { it.words }

private val ChatPiece.words: String
    get() =
        when (this) {
            is ChatPiece.Text -> text
            is ChatPiece.Mention -> text
            is ChatPiece.Link -> text
            is ChatPiece.Emote -> name
            is ChatPiece.Cheer -> text
        }

/** As high as the others, unless it would get wider than [widest]. A small one isn't blown up. */
private fun ChatPicture.sizeIn(
    highest: Float,
    widest: Float,
): Pair<Int, Int> {
    val own = height.coerceIn(1, EMOTE.toInt()) / EMOTE
    val factor = min(highest * own / maxOf(height, 1), widest / maxOf(width, 1))
    return (width * factor).roundToInt().coerceAtLeast(1) to (height * factor).roundToInt().coerceAtLeast(1)
}

/** The smallest that needn't be blown up to be [pixels] high. */
internal fun ChatPicture.urlFor(pixels: Int): String =
    (images.firstOrNull { it.scale * height >= pixels } ?: images.lastOrNull())?.url.orEmpty()

private fun Int.at(strength: Float): Int =
    ColorUtils.setAlphaComponent(this, (strength * Color.alpha(this)).roundToInt())

private fun SpannableStringBuilder.span(
    span: Any,
    from: Int,
) = setSpan(span, from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
