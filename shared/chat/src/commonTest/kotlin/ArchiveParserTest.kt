package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.Platform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArchiveParserTest {
    private val whose = ArchiveSubject(Platform.KICK, channelId = "500", personId = "7")

    private fun line(
        id: String,
        room: String = "500",
        user: String = "7",
        text: String = "user_aHELLO there",
        emotes: String = "37226:6-10",
    ) = "@id=$id;room-id=$room;user-id=$user;display-name=User_A;tmi-sent-ts=1794074400000;emotes=$emotes " +
        ":user_a!user_a@user_a.tmi.twitch.tv PRIVMSG #streamer_k :$text"

    private fun body(vararg lines: String) =
        lines.joinToString(",", """{"messages":[""", "]}") { """{"text":"x","raw":"$it","type":1}""" }

    @Test
    fun anEmoteOfKickIsOneOfKick() {
        val message = ArchiveParser.parse(body(line("m1")), whose)!!.messages.single()
        assertEquals(Platform.KICK, message.platform)
        val span = message.nativeEmotes.single()
        assertEquals(listOf("37226", "HELLO"), listOf(span.emote.id, span.emote.name))
        assertEquals(EmoteProvider.KICK, span.emote.provider)
        assertEquals(
            "https://files.kick.com/emotes/37226/fullsize",
            span.emote.images
                .single()
                .url,
        )
    }

    @Test
    fun messagesOfAnotherPersonOrChannelAreLeftOut() {
        val page = ArchiveParser.parse(body(line("m1"), line("m2", user = "8"), line("m3", room = "501")), whose)!!
        assertEquals(listOf("m1"), page.messages.map { it.id })
        assertEquals(3, page.received)
    }

    @Test
    fun aLineThatIsNoMessageIsLeftOut() {
        val page = ArchiveParser.parse(body("nonsense", ":tmi CLEARCHAT #streamer_k :user_a", line("m1")), whose)!!
        assertEquals(1, page.messages.size)
        assertEquals(0, ArchiveParser.parse("""{"messages":[]}""", whose)!!.received)
    }

    @Test
    fun anAnswerThatIsNoneGivesNull() {
        assertNull(ArchiveParser.parse("<html>", whose))
        assertNull(ArchiveParser.parse("""{"error":"x"}""", whose))
    }
}
