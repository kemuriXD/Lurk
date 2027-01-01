package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatItem
import io.github.kemurixd.lurk.chat.Highlight
import io.github.kemurixd.lurk.core.model.Badge
import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.ChatUser
import io.github.kemurixd.lurk.core.model.Cheermote
import io.github.kemurixd.lurk.core.model.CheermoteTier
import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.FfzEffect
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.core.model.MessageKind
import io.github.kemurixd.lurk.core.model.MessagePart
import io.github.kemurixd.lurk.core.model.Paint
import io.github.kemurixd.lurk.core.model.PaintFunction
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.ReplyRef
import io.github.kemurixd.lurk.emotes.seventv.Cosmetics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

private val AT = Instant.parse("2026-11-07T18:00:00Z")
private val NO_PICTURES = ChannelPictures()
private const val SEXUAL = 1 shl 16
private const val FLASHING = 1 shl 17

private fun user(
    name: String = "Pinto",
    badges: List<Badge> = emptyList(),
) = ChatUser("id-$name", name.lowercase(), name, "#DEB2FF", badges)

private fun item(
    id: String = "m-1",
    sender: ChatUser? = user(),
    parts: List<MessagePart> = listOf(MessagePart.Text("hello")),
    kind: MessageKind = MessageKind.CHAT,
    highlight: HighlightType? = null,
    platform: Platform = Platform.TWITCH,
    tags: Map<String, String> = emptyMap(),
    change: ChatMessage.() -> ChatMessage = { this },
) = ChatItem(
    ChatMessage(id, platform, "1000001", sender, "raw", AT, kind, tags = tags).change(),
    parts,
    highlight?.let(::Highlight),
    emoteGeneration = 0,
)

private fun emote(
    name: String,
    width: Int? = null,
    height: Int? = null,
    flags: Int = 0,
) = Emote(
    id = "id-$name",
    name = name,
    provider = EmoteProvider.SEVENTV,
    scope = EmoteScope.CHANNEL,
    images = listOf(EmoteImage(1, "https://cdn.example/$name/1x")),
    contentFlags = flags,
    width = width,
    height = height,
)

@Suppress("TooManyFunctions")
class RowBuilderTest {
    private val builder = RowBuilder(selfLogin = "me")

    private fun rows(
        vararg items: ChatItem,
        pictures: ChannelPictures = NO_PICTURES,
        cosmetics: Cosmetics = Cosmetics(),
    ) = builder.rows(items.toList(), pictures, cosmetics)

    private fun row(
        item: ChatItem,
        pictures: ChannelPictures = NO_PICTURES,
        cosmetics: Cosmetics = Cosmetics(),
    ) = rows(item, pictures = pictures, cosmetics = cosmetics).single()

    private fun heading(item: ChatItem) = row(item).heading

    // Plain messages

    @Test
    fun aMessage() {
        val row = row(item())
        assertEquals("m-1", row.id)
        assertEquals(ChatRowKind.MESSAGE, row.kind)
        assertEquals(AT, row.sentAt)
        assertEquals(ChatAuthor("id-Pinto", "pinto", "Pinto", NameColors.of("#DEB2FF", "pinto")), row.author)
        assertEquals(listOf<ChatPiece>(ChatPiece.Text("hello")), row.pieces)
        assertNull(row.heading)
        assertNull(row.highlight)
    }

    @Test
    fun aTimeTheServiceDidNotSayIsLeftOut() {
        assertNull(row(item { copy(sentAt = Instant.fromEpochMilliseconds(0)) }).sentAt)
    }

    @Test
    fun emojiAreTextAndJoinTheWordsAroundThem() {
        val parts = listOf(MessagePart.Text("so "), MessagePart.Emoji("\uD83D\uDE00"), MessagePart.Text(" good"))
        assertEquals(listOf<ChatPiece>(ChatPiece.Text("so \uD83D\uDE00 good")), row(item(parts = parts)).pieces)
    }

    @Test
    fun namesAndLinks() {
        val parts =
            listOf(
                MessagePart.Mention("me", "@Me"),
                MessagePart.Text(" "),
                MessagePart.Mention("other", "@other"),
                MessagePart.Link("https://example.com/a", "example.com/a"),
            )
        assertEquals(
            listOf(
                ChatPiece.Mention("@Me", "me", isSelf = true),
                ChatPiece.Text(" "),
                ChatPiece.Mention("@other", "other", isSelf = false),
                ChatPiece.Link("example.com/a", "https://example.com/a"),
            ),
            row(item(parts = parts)).pieces,
        )
    }

    @Test
    fun anEmoteHasItsSizeAndWhatLiesOnIt() {
        val part =
            MessagePart.EmotePart(
                emote("Wide", 96, 32),
                overlays = listOf(emote("Rain")),
                effects = setOf(FfzEffect.FLIP_X),
                source = "Wide Rain",
            )
        val piece = row(item(parts = listOf(part))).pieces.single() as ChatPiece.Emote
        assertEquals("Wide", piece.name)
        assertEquals(96 to 32, piece.picture.width to piece.picture.height)
        assertEquals(setOf(FfzEffect.FLIP_X), piece.effects)
        // No size said: what Twitch and Kick use for theirs.
        assertEquals(
            28 to 28,
            piece.overlays
                .single()
                .picture
                .let { it.width to it.height },
        )
    }

    @Test
    fun whatSevenTvMarks() {
        fun piece(flags: Int) =
            row(item(parts = listOf(MessagePart.EmotePart(emote("E", flags = flags), source = "E"))))
                .pieces
                .single() as ChatPiece.Emote
        assertTrue(piece(SEXUAL).flagged && !piece(SEXUAL).flashing)
        assertTrue(piece(FLASHING).flashing && !piece(FLASHING).flagged)
        assertTrue(!piece(0).flagged && !piece(0).flashing && !piece(0).unlisted)
    }

    @Test
    fun bitsTakeThePictureOfTheirTier() {
        val tiers = listOf(CheermoteTier(1, "#979797", "https://x/1"), CheermoteTier(100, "#9C3EE8", "https://x/100"))
        val pictures = ChannelPictures(cheermotes = listOf(Cheermote("Cheer", tiers)))
        val cheer = item(parts = listOf(MessagePart.Cheer("cheer", 500, "cheer500")))
        val piece = row(cheer, pictures).pieces.single() as ChatPiece.Cheer
        assertEquals(500, piece.bits)
        assertEquals(
            "https://x/100",
            piece.picture
                ?.images
                ?.single()
                ?.url,
        )
        assertEquals(NameColors.of("#9C3EE8", ""), piece.color)
        assertEquals(ChatPiece.Cheer("cheer500", 500, null, null), row(cheer).pieces.single())
    }

    @Test
    fun aDeletedMessageKeepsOnlyItsAuthor() {
        val row = row(item(change = { copy(reply = ReplyRef("m-0", "a", "b")) }).copy(deleted = true))
        assertTrue(row.deleted)
        assertEquals("Pinto", row.author?.name)
        assertEquals(emptyList(), row.pieces)
        assertNull(row.reply)
    }

    @Test
    fun aReplySaysToWhomOnlyOnce() {
        val reply = ReplyRef("m-0", "other", "first time here")
        val named =
            item(
                parts = listOf(MessagePart.Mention("other", "@Other"), MessagePart.Text(" yes")),
            ) { copy(reply = reply) }
        assertEquals(ChatReply("other", "first time here"), row(named).reply)
        assertEquals(listOf<ChatPiece>(ChatPiece.Text("yes")), row(named).pieces)

        val someoneElse =
            item(
                parts = listOf(MessagePart.Mention("third", "@third"), MessagePart.Text(" yes")),
            ) { copy(reply = reply) }
        assertEquals(2, row(someoneElse).pieces.size)
    }

    // Badges and 7TV's names

    @Test
    fun badgesGetThePicturesOfTheChannel() {
        val author = user(badges = listOf(Badge("moderator", "1"), Badge("unknown", "1")))
        val pictures = ChannelPictures(mapOf("moderator/1" to Badge("moderator", "1", "Moderator", "https://x/mod")))
        val badges = row(item(sender = author), pictures).author!!.badges
        assertEquals("Moderator", badges[0].title)
        assertEquals(18 to 18, badges[0].picture?.let { it.width to it.height })
        assertEquals(
            "https://x/mod",
            badges[0]
                .picture
                ?.images
                ?.single()
                ?.url,
        )
        assertEquals(ChatBadge("unknown", null, null), badges[1])
    }

    @Test
    fun aKickSubscriberGetsTheLastBadgeReached() {
        val pictures =
            ChannelPictures(
                listOf(1, 3, 6).associate {
                    "subscriber/$it" to
                        Badge("subscriber", "$it", null, "https://x/$it")
                },
            )

        fun url(months: String) =
            row(
                item(
                    sender = user(badges = listOf(Badge("subscriber", months, "Subscriber"))),
                    platform = Platform.KICK,
                ),
                pictures,
            ).author!!
                .badges
                .single()
                .picture
                ?.images
                ?.single()
                ?.url
        assertEquals("https://x/3", url("5"))
        assertEquals("https://x/6", url("40"))
        assertEquals("https://x/1", url("1"))
        assertNull(url("0"))
    }

    @Test
    fun sevenTvPaintAndBadge() {
        val paint = Paint("p", "Gold", PaintFunction.LINEAR_GRADIENT)
        val cosmetics =
            Cosmetics(
                paints = mapOf("p" to paint),
                badges = mapOf("b" to Badge("7tv", "b", "7TV", "https://x/b")),
                userPaint = mapOf("id-Pinto" to "p"),
                userBadge = mapOf("id-Pinto" to "b"),
            )
        val author = row(item(), cosmetics = cosmetics).author!!
        assertSame(paint, author.paint)
        assertEquals(listOf("7TV"), author.badges.map { it.title })
    }

    // What is built again

    @Test
    fun onlyWhatChangedIsBuiltAgain() {
        val a = item("m-1")
        val b = item("m-2", sender = user("Wren"))
        val first = rows(a, b)
        val deleted = b.copy(deleted = true)
        val c = item("m-3")
        val second = rows(a, deleted, c)
        assertSame(first[0], second[0])
        assertNotSame(first[1], second[1])
        assertSame(second, rows(a, deleted, c), "the list as well")
        assertEquals(listOf("m-1", "m-2", "m-3"), second.map { it.id })

        val paint = Paint("p", "Gold", PaintFunction.LINEAR_GRADIENT)
        val cosmetics = Cosmetics(paints = mapOf("p" to paint), userPaint = mapOf("id-Wren" to "p"))
        val third = rows(a, b, cosmetics = cosmetics)
        assertSame(first[0], third[0])
        assertSame(paint, third[1].author?.paint)
    }

    @Test
    fun newPicturesReachTheRowsAlreadyThere() {
        val item = item(sender = user(badges = listOf(Badge("moderator", "1"))))
        assertNull(
            row(item)
                .author!!
                .badges
                .single()
                .picture,
        )
        val pictures = ChannelPictures(mapOf("moderator/1" to Badge("moderator", "1", null, "https://x/mod")))
        assertEquals(
            1,
            row(item, pictures)
                .author!!
                .badges
                .single()
                .picture!!
                .images.size,
        )
    }

    // Headings

    private fun notice(
        id: String,
        highlight: HighlightType?,
        vararg tags: Pair<String, String>,
        parts: List<MessagePart> = emptyList(),
        systemText: String? = null,
    ) = item(
        sender = user("bram"),
        parts = parts,
        kind = MessageKind.TWITCH_USER_NOTICE,
        highlight = highlight,
        tags = mapOf("msg-id" to id, *tags),
    ) { copy(systemText = systemText) }

    private fun kick(
        kind: MessageKind,
        highlight: HighlightType?,
        vararg tags: Pair<String, String>,
    ) = item(
        sender = user("tofu"),
        parts = emptyList(),
        kind = kind,
        highlight = highlight,
        tags = mapOf(*tags),
        platform = Platform.KICK,
    )

    @Test
    fun twitchSubscriptions() {
        val sub = HighlightType.TWITCH_SUB
        assertEquals("bram subscribed", heading(notice("sub", sub, "msg-param-cumulative-months" to "1")))
        assertEquals(
            "bram subscribed for 12 months",
            heading(notice("resub", sub, "msg-param-cumulative-months" to "12")),
        )
        assertEquals("bram gifted 5 subs", heading(notice("submysterygift", sub, "msg-param-mass-gift-count" to "5")))
        assertEquals("bram gifted 1 sub", heading(notice("submysterygift", sub, "msg-param-mass-gift-count" to "1")))
        assertEquals(
            "bram gifted a sub to Wren",
            heading(notice("subgift", sub, "msg-param-recipient-display-name" to "Wren")),
        )
    }

    @Test
    fun raidsAndOtherNotices() {
        assertEquals(
            "bram is raiding with 240 viewers",
            heading(notice("raid", HighlightType.TWITCH_RAID, "msg-param-viewerCount" to "240")),
        )
        assertEquals(
            "bram is raiding with 1 viewer",
            heading(notice("raid", HighlightType.TWITCH_RAID, "msg-param-viewerCount" to "1")),
        )
        assertEquals("bram did a thing", heading(notice("somethingnew", null, systemText = "bram did a thing")))
        for (type in listOf(HighlightType.TWITCH_CHARITY, HighlightType.TWITCH_WATCH_STREAK)) {
            assertEquals("bram did a thing", heading(notice("any", type, systemText = "bram did a thing")))
        }
        assertEquals(
            "Announcement",
            heading(notice("announcement", HighlightType.TWITCH_ANNOUNCEMENT, parts = listOf(MessagePart.Text("hi")))),
        )
    }

    @Test
    fun aTypeThatIsTurnedOffLeavesOnlyTheMessage() {
        assertEquals(emptyList(), rows(notice("sub", null, systemText = "bram subscribed with Prime.")))
        assertEquals(emptyList(), rows(notice("viewermilestone", null, systemText = "bram watched 10 streams")))
        assertEquals(emptyList(), rows(notice("raid", null, "msg-param-viewerCount" to "240", systemText = "a raid")))
        val withText = row(notice("resub", null, parts = listOf(MessagePart.Text("still here"))))
        assertNull(withText.heading)
        assertEquals(1, withText.pieces.size)
    }

    @Test
    fun highlightedMessages() {
        fun of(
            type: HighlightType,
            change: ChatMessage.() -> ChatMessage = { this },
        ) = heading(item(highlight = type, change = change))
        assertEquals("Pinto cheered 500 bits", of(HighlightType.TWITCH_CHEER) { copy(bits = 500) })
        assertEquals("Pinto cheered 1 bit", of(HighlightType.TWITCH_CHEER) { copy(bits = 1) })
        assertEquals("Pinto mentioned you", of(HighlightType.MENTION))
        assertEquals("First message", of(HighlightType.FIRST_MESSAGE))
        assertEquals("Highlighted message", of(HighlightType.CHANNEL_POINTS_HIGHLIGHT))
        assertEquals("Pinned message", of(HighlightType.KICK_PINNED))
    }

    @Test
    fun kickNotices() {
        val sub = HighlightType.KICK_SUB
        assertEquals("tofu subscribed for 6 months", heading(kick(MessageKind.KICK_SUBSCRIPTION, sub, "months" to "6")))
        assertEquals(
            "tofu gifted a sub to a",
            heading(kick(MessageKind.KICK_GIFTED_SUBS, sub, "gifted_usernames" to "a")),
        )
        assertEquals(
            "tofu gifted subs to a and b",
            heading(kick(MessageKind.KICK_GIFTED_SUBS, sub, "gifted_usernames" to "a,b")),
        )
        assertEquals(
            "tofu gifted subs to a and 4 others",
            heading(kick(MessageKind.KICK_GIFTED_SUBS, sub, "gifted_usernames" to "a,b,c,d,e")),
        )
        assertEquals(
            "tofu sent 100 Kicks",
            heading(kick(MessageKind.KICKS_GIFT, HighlightType.KICKS_GIFT, "gift_amount" to "100")),
        )
        assertEquals(
            "tofu is hosting with 310 viewers",
            heading(kick(MessageKind.KICK_HOST, HighlightType.KICK_HOST, "number_viewers" to "310")),
        )
        assertEquals("Chat is moving to tofu", heading(kick(MessageKind.KICK_HOST, HighlightType.KICK_CHAT_MOVING)))
        assertEquals(
            "tofu redeemed Pick the opening",
            heading(kick(MessageKind.KICK_REWARD, HighlightType.KICK_REWARD, "reward_title" to "Pick the opening")),
        )
    }

    @Test
    fun aGiftToldTwiceIsShownOnce() {
        val names = "gifted_usernames" to "a,b"
        val first = kick(MessageKind.KICK_GIFTED_SUBS, HighlightType.KICK_SUB, names)
        val again = kick(MessageKind.KICK_LUCKY_GIFTEES, HighlightType.KICK_SUB, "usernames" to "a,b")
        assertEquals(1, rows(first, again.copy(message = again.message.copy(id = "m-2"))).size)
        assertEquals("tofu gifted subs to a and b", heading(again))

        val gift = "msg-param-community-gift-id" to "7"
        val all = notice("submysterygift", HighlightType.TWITCH_SUB, gift, "msg-param-mass-gift-count" to "1")
        val one = notice("subgift", HighlightType.TWITCH_SUB, gift, "msg-param-recipient-display-name" to "Wren")
        val shown = rows(all, one.copy(message = one.message.copy(id = "m-2")))
        assertEquals(listOf<String?>("bram gifted 1 sub"), shown.map { it.heading })
    }

    /** Each of them comes again for every channel that shares the chat. */
    @Test
    fun whatHappenedInASharedChatReadsLikeTheRest() {
        val shared = HighlightType.TWITCH_SHARED_CHAT
        val gift = "msg-param-community-gift-id" to "7"
        val all =
            notice(
                "sharedchatnotice",
                shared,
                gift,
                "source-msg-id" to "submysterygift",
                "msg-param-mass-gift-count" to "5",
            )
        val one = notice("sharedchatnotice", shared, gift, "source-msg-id" to "subgift")
        val shown = rows(all, one.copy(message = one.message.copy(id = "m-2")))
        assertEquals(listOf<String?>("bram gifted 5 subs"), shown.map { it.heading })
        assertEquals(
            "bram is raiding with 20 viewers",
            heading(notice("sharedchatnotice", shared, "source-msg-id" to "raid", "msg-param-viewerCount" to "20")),
        )
        assertEquals(
            "bram did a thing",
            heading(
                notice("sharedchatnotice", shared, "source-msg-id" to "modiversary", systemText = "bram did a thing"),
            ),
        )
    }

    @Test
    fun linesOfTheSession() {
        fun line(name: String) =
            item(
                id = "system:$name:1",
                sender = null,
                parts = emptyList(),
                kind = MessageKind.SYSTEM,
                tags =
                    mapOf("system" to name),
            )
        val cleared = row(line("cleared"))
        assertEquals(ChatRowKind.LINE, cleared.kind)
        assertEquals("Chat was cleared", cleared.heading)
        // ChatUiState.connection says it.
        assertEquals(emptyList(), rows(line("reconnecting")))
    }
}
