package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatSpot
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.core.model.Platform
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val RAID =
    "@display-name=user_b;id=raid;login=user_b;msg-id=raid;msg-param-viewerCount=20;room-id=1;system-msg=x;" +
        "tmi-sent-ts=1794074400000;user-id=u2 :tmi.twitch.tv USERNOTICE #streamer_a"

class ChatSettingsTest {
    @Test
    fun aHighlightTurnedOffChangesWhatIsOnScreen() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            val line = rig.open.single()
            line.say(1)
            line.send(RAID)
            line.say(2)
            rig.wait()
            assertEquals(listOf("streamer_a-1", "raid", "streamer_a-2"), rig.ids)
            assertEquals(HighlightType.TWITCH_RAID, rig.state.rows[1].highlight)
            val (first, _, last) = rig.state.rows

            rig.choices.change(ChatSettingsIntent.SetHighlight(ChatHighlight.RAIDS, false))
            rig.wait()
            assertEquals(listOf("streamer_a-1", "streamer_a-2"), rig.ids)
            assertSame(first, rig.state.rows[0])
            assertSame(last, rig.state.rows[1])

            rig.choices.change(ChatSettingsIntent.SetHighlight(ChatHighlight.RAIDS, true))
            rig.wait()
            assertEquals("user_b is raiding with 20 viewers", rig.state.rows[1].heading)
            assertEquals(1, rig.lines.size, "no new connection")
        }

    @Test
    fun aNoticeFromASharedChatSaysWhatHappened() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.open.single().send(RAID.replace("msg-id=raid", "msg-id=sharedchatnotice;source-msg-id=raid"))
            rig.wait()
            val row = rig.state.rows.single()
            assertEquals("user_b is raiding with 20 viewers", row.heading)
            assertEquals(ChatHighlight.SHARED_CHAT, row.switch)
        }

    @Test
    fun aSettingThatOnlyTheAppDrawsLeavesTheChatAlone() =
        runTest {
            val rig = ChatRig(this)
            rig.look()
            rig.openStream(A)
            rig.open.single().say(1)
            rig.wait()
            val shown = rig.seen.size
            rig.choices.change(ChatSettingsIntent.SetTextSize(ChatSize.LARGE))
            rig.wait()
            assertEquals(ChatSize.LARGE, rig.choices.settings.value.textSize)
            assertEquals(
                ChatSize.LARGE,
                rig.store.settings
                    .first()
                    .chat.textSize,
            )
            assertEquals(shown, rig.seen.size)
        }

    @Test
    fun whatWasSavedCountsFromTheFirstMessage() =
        runTest {
            val rig = ChatRig(this)
            rig.store.update { it.copy(chat = it.chat.withHighlight(ChatHighlight.RAIDS, false)) }
            rig.look()
            rig.openStream(A)
            rig.open.single().send(RAID)
            rig.wait()
            assertTrue(rig.seen.all { it.rows.isEmpty() })
        }

    @Test
    fun theSettingsCanBeReadWithoutAStream() =
        runTest {
            val rig = ChatRig(this)
            rig.store.update { it.copy(chat = it.chat.copy(showTimes = true)) }
            rig.wait()
            assertTrue(rig.choices.settings.value.showTimes)
            assertEquals(0, rig.lines.size)
        }

    @Test
    fun changesStayWithinWhatCanBeDrawn() {
        fun changed(change: ChatSettingsIntent) = ChatSettings(docked = true).with(change)
        assertEquals(100, changed(ChatSettingsIntent.SetBackground(140)).background)
        assertEquals(0, changed(ChatSettingsIntent.SetBackground(-1)).background)
        assertEquals(3, changed(ChatSettingsIntent.SetMessages(1)).messages)
        assertEquals(11, changed(ChatSettingsIntent.SetMessages(40)).messages)
        val put = changed(ChatSettingsIntent.PutAt(ChatSpot(-1f, 0.4f)))
        assertEquals(ChatSpot(0f, 0.4f), put.spot)
        assertEquals(ChatPlace.FREE, put.place)
        assertEquals(false, put.docked)
        assertEquals(false, changed(ChatSettingsIntent.SetPlace(ChatPlace.LEFT)).docked)
        assertEquals(true, changed(ChatSettingsIntent.SetDockedOver(true)).dockedOver)
    }

    /** As drawn: what is on, what is off, and nothing of the other service. */
    @Test
    fun theSwitchesOfEachService() {
        fun names(platform: Platform?) = ChatHighlight.of(platform)
        assertEquals(4 + 11, names(Platform.TWITCH).size)
        assertEquals(4 + 4, names(Platform.KICK).size)
        assertEquals(ChatHighlight.entries, names(null))
        val off = ChatHighlight.entries.filterNot { ChatSettings().isOn(it) }
        assertEquals(
            listOf(
                ChatHighlight.WATCH_STREAKS,
                ChatHighlight.HIGHLIGHTED_MESSAGES,
                ChatHighlight.FIRST_MESSAGES,
                ChatHighlight.POWER_UPS,
                ChatHighlight.MOD_ANNIVERSARIES,
                ChatHighlight.REWARDS,
            ),
            off,
        )
    }

    /** A switch has to name the same default as the types behind it. */
    @Test
    fun theDefaultsAreThoseOfTheTypes() {
        assertEquals(HighlightType.DEFAULTS, ChatSettings().highlightTypes())
        assertNull(HighlightType.entries.find { type -> type !in everyType() && type != HighlightType.SUB_ONLY_MODE })
    }

    private fun everyType() =
        ChatHighlight.entries.fold(ChatSettings()) { all, switch -> all.withHighlight(switch, true) }.highlightTypes()
}
