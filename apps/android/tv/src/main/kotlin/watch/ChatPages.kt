package io.github.kemurixd.lurk.android.tv.watch

import io.github.kemurixd.lurk.android.tv.TvMove
import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent

/** What of the settings of chat is open. On the last two the arrows change chat itself. */
internal enum class ChatPage {
    SETTINGS,
    POSITION,
    BACKGROUND,
    TEXT_SIZE,
    HIGHLIGHTS,
    MOVE,
    RESIZE,
    ;

    val isList: Boolean get() = this != MOVE && this != RESIZE
}

/** One line of a page. */
internal sealed interface ChatChoice {
    data class Open(
        val page: ChatPage,
        val what: What,
    ) : ChatChoice

    /** What a line that leads to another page is about. Two of them lead to the same one. */
    enum class What { POSITION, MESSAGES, WIDTH, BACKGROUND, TEXT_SIZE, HIGHLIGHTS, BY_HAND }

    data object OverVideo : ChatChoice

    data object Dock : ChatChoice

    data class At(
        val place: ChatPlace,
    ) : ChatChoice

    data class Background(
        val percent: Int,
    ) : ChatChoice

    data class Text(
        val size: ChatSize,
    ) : ChatChoice

    data class Turn(
        val highlight: ChatHighlight,
    ) : ChatChoice
}

private val Position = ChatChoice.Open(ChatPage.POSITION, ChatChoice.What.POSITION)
private val Messages = ChatChoice.Open(ChatPage.RESIZE, ChatChoice.What.MESSAGES)
private val Width = ChatChoice.Open(ChatPage.RESIZE, ChatChoice.What.WIDTH)
private val Background = ChatChoice.Open(ChatPage.BACKGROUND, ChatChoice.What.BACKGROUND)
private val TextSize = ChatChoice.Open(ChatPage.TEXT_SIZE, ChatChoice.What.TEXT_SIZE)
private val Highlights = ChatChoice.Open(ChatPage.HIGHLIGHTS, ChatChoice.What.HIGHLIGHTS)
private val ByHand = ChatChoice.Open(ChatPage.MOVE, ChatChoice.What.BY_HAND)

private const val TENTH = 10
private const val SOLID = 100

/** The lines of [page] from top to bottom, in groups with a line between them. */
internal fun ChatSettings.choices(
    page: ChatPage,
    platform: Platform?,
): List<List<ChatChoice>> =
    when (page) {
        ChatPage.SETTINGS -> {
            // Beside the picture there is nothing behind chat to see through to.
            val look = listOfNotNull(Background.takeIf { !docked || dockedOver }, TextSize, Highlights)
            listOf(
                if (docked) listOf(Position, ChatChoice.OverVideo, Width) else listOf(Position, Messages, Width),
                look,
            )
        }

        ChatPage.POSITION -> {
            val places = ChatPlace.entries.filter { it != ChatPlace.FREE }.map(ChatChoice::At)
            listOf(listOf(ChatChoice.Dock) + places, listOf(ByHand))
        }

        ChatPage.BACKGROUND -> {
            listOf((ChatSettings.LEAST_TV_BACKGROUND..SOLID step TENTH).map(ChatChoice::Background))
        }

        ChatPage.TEXT_SIZE -> {
            listOf(ChatSize.entries.filter { it != ChatSize.SMALLEST }.map(ChatChoice::Text))
        }

        ChatPage.HIGHLIGHTS -> {
            ChatHighlight
                .of(platform)
                .groupBy { it.platform }
                .values
                .map { it.map(ChatChoice::Turn) }
        }

        ChatPage.MOVE, ChatPage.RESIZE -> {
            emptyList()
        }
    }

/** Whether [choice] is the one that applies now, of those that exclude each other. */
internal fun ChatSettings.isChosen(choice: ChatChoice): Boolean =
    when (choice) {
        ChatChoice.Dock -> docked
        is ChatChoice.At -> !docked && place == choice.place
        is ChatChoice.Background -> shownBackground / TENTH == choice.percent / TENTH
        is ChatChoice.Text -> textSize == choice.size
        ByHand -> !docked && place == ChatPlace.FREE
        else -> false
    }

/** In percent. Less than this can't be chosen on a TV. */
internal val ChatSettings.shownBackground: Int get() = background.coerceAtLeast(ChatSettings.LEAST_TV_BACKGROUND)

/** What is to change for [choice]. */
internal fun ChatSettings.choose(choice: ChatChoice): List<ChatSettingsIntent> =
    when (choice) {
        ChatChoice.OverVideo -> {
            listOf(ChatSettingsIntent.SetDockedOver(!dockedOver))
        }

        ChatChoice.Dock -> {
            listOf(ChatSettingsIntent.SetDocked(true))
        }

        is ChatChoice.At -> {
            val height = choice.place.messages.takeIf { it != place.messages }
            listOfNotNull(ChatSettingsIntent.SetPlace(choice.place), height?.let(ChatSettingsIntent::SetMessages))
        }

        is ChatChoice.Background -> {
            listOf(ChatSettingsIntent.SetBackground(choice.percent))
        }

        is ChatChoice.Text -> {
            listOf(ChatSettingsIntent.SetTextSize(choice.size))
        }

        is ChatChoice.Turn -> {
            listOf(ChatSettingsIntent.SetHighlight(choice.highlight, !isOn(choice.highlight)))
        }

        ByHand -> {
            listOf(ChatSettingsIntent.PutAt(spotNow()))
        }

        is ChatChoice.Open -> {
            emptyList()
        }
    }

private const val BESIDE = 10
private const val CORNER = 5
private const val LOW = 3

/** How high the box gets when it comes from a place with another height. Put there by hand it keeps its own. */
private val ChatPlace.messages: Int?
    get() =
        when (this) {
            ChatPlace.RIGHT, ChatPlace.LEFT -> BESIDE
            ChatPlace.BOTTOM -> LOW
            ChatPlace.FREE -> null
            else -> CORNER
        }

/** How far one press moves the box. */
private const val STEP = 24f

/** What an arrow changes on [page], or null where it goes no further that way. */
internal fun ChatSettings.step(
    page: ChatPage,
    way: TvMove,
): ChatSettingsIntent? =
    when {
        page == ChatPage.MOVE -> moved(way)
        way == TvMove.LEFT || way == TvMove.RIGHT -> wider((way == TvMove.RIGHT) == isOnLeft)
        docked -> null
        else -> higher((way == TvMove.DOWN) == growsDown)
    }

private fun ChatSettings.moved(way: TvMove): ChatSettingsIntent? {
    val spot =
        when (way) {
            TvMove.UP -> spotBeside(0f, -STEP)
            TvMove.DOWN -> spotBeside(0f, STEP)
            TvMove.LEFT -> spotBeside(-STEP, 0f)
            TvMove.RIGHT -> spotBeside(STEP, 0f)
        }
    return ChatSettingsIntent.PutAt(spot).takeIf { spot != spotNow() }
}

private fun ChatSettings.wider(more: Boolean): ChatSettingsIntent? {
    val now = if (docked) dockedWidth else width
    val next = ChatWidth.entries.getOrNull(now.ordinal + if (more) 1 else -1) ?: return null
    return if (docked) ChatSettingsIntent.SetDockedWidth(next) else ChatSettingsIntent.SetWidth(next)
}

private fun ChatSettings.higher(more: Boolean): ChatSettingsIntent? {
    val next = messagesShown + if (more) 1 else -1
    return ChatSettingsIntent.SetMessages(next).takeIf { next in ChatSettings.FEWEST_MESSAGES..mostMessages }
}

/** Whether the lower edge of the box is the one that moves with its height. */
internal val ChatSettings.growsDown: Boolean
    get() =
        when (place) {
            ChatPlace.TOP_RIGHT, ChatPlace.TOP_LEFT -> true
            ChatPlace.FREE -> spot.y < MIDDLE
            else -> false
        }

private const val MIDDLE = 0.5f
