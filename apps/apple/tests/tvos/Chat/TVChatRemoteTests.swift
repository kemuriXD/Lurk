import LurkShared
import Testing

@testable import LurkApple

/// The settings of chat, and the notices above it.
extension WatchRemoteTests {
    private func following(_ body: () async throws -> Void) async rethrows {
        let choices = Task { await chat.chat.followChoices() }
        let messages = Task { await chat.chat.follow() }
        defer {
            choices.cancel()
            messages.cancel()
        }
        await wait(until: { chatFeed.isFollowed })
        try await body()
    }

    private func press(_ row: TVChatRow) {
        move(to: .setting(row))
        remote.press(.setting(row))
        settle()
    }

    @Test func theChatButtonOpensItsSettingsWhenItIsHeld() {
        show()
        move(to: .switchStream)
        remote.hold(.switchStream)
        #expect(chat.page == nil)
        remote.hold(.chat)
        #expect(chat.page == .settings)
        #expect(remote.spot == .setting(.position))
        settle()
        #expect(!remote.canFocus(.playPause) && !remote.canFocus(.picture))
        move(to: .setting(.highlights))
        #expect(remote.spot == .setting(.highlights))
        // The buttons may go meanwhile.
        show(controls: false)
        #expect(remote.spot == .setting(.highlights))
        show()
        remote.back()
        #expect(chat.page == nil && remote.spot == .chat)
        #expect(asked().isEmpty)
    }

    @Test func hiddenChatHasNothingToSet() {
        show()
        move(to: .chat)
        remote.press(.chat)
        remote.hold(.chat)
        #expect(chat.page == nil)
    }

    @Test func aPageOpensOnWhatIsChosenAndBackGoesToItsRow() async {
        await following {
            show()
            remote.hold(.chat)
            settle()
            press(.position)
            #expect(remote.spot == .setting(.place(.right)))
            press(.place(.topLeft))
            await wait(until: { chat.choices.place == .topLeft && chat.choices.messages == 5 })
            #expect(chat.choices.place == .topLeft && chat.choices.messages == 5)
            #expect(chat.page == .position)
            remote.back()
            #expect(remote.spot == .setting(.position))
            settle()
            press(.frosted)
            await wait(until: { !chat.choices.isFrosted })
            #expect(!chat.choices.isFrosted && remote.spot == .setting(.frosted))
        }
    }

    @Test func theArrowsMoveTheBoxAndThenChangeItsSize() async {
        await following {
            show()
            remote.hold(.chat)
            settle()
            press(.position)
            press(.byHand)
            #expect(remote.spot == .placing)
            await wait(until: { chat.choices.place == .free })
            let before = chat.choices.frame
            remote.moved(.left)
            await wait(until: { chat.choices.frame != before })
            #expect(abs(chat.choices.frame.minX - before.minX + 24) < 0.01)
            remote.press(.placing)
            #expect(chat.page == .size && remote.spot == .placing)
            remote.moved(.left)
            await wait(until: { chat.choices.width != .medium })
            #expect(chat.choices.width == .wide)
            remote.back()
            #expect(chat.page == .move)
            remote.back()
            #expect(remote.spot == .setting(.byHand))
        }
    }

    @Test func theTilesCloseTheSettings() {
        show()
        remote.hold(.chat)
        show(switching: true)
        #expect(chat.page == nil)
        #expect(remote.spot == tile(0))
    }

    @Test func upFromTheButtonsLeadsToTheNotices() async {
        await following {
            let train = SampleChat.poll("Which one?", [("This", 60), ("That", 40)], endsAt: nil)
            let pin = SampleChat.pin(SampleChat.row("a", SampleChat.tofu, [SampleChat.text("read this")]))
            chatFeed.push(SampleChat.state([], notices: [pin, train]))
            await wait(until: { chat.notices.count == 2 })
            let ids = chat.notices.map(\.id)
            show()
            move(to: .chat)
            remote.moved(.up)
            #expect(remote.spot == .notice(ids[1]))
            #expect(remote.isOnNotice && !remote.canFocus(.chat))
            settle()
            remote.moved(.up)
            remote.moved(.up)
            #expect(remote.spot == .notice(ids[0]))
            settle()
            remote.press(remote.spot)
            chatFeed.push(SampleChat.state([], notices: [train]))
            await wait(until: { chat.notices.count == 1 })
            #expect(remote.spot == .chat)
            remote.moved(.up)
            remote.moved(.down)
            #expect(remote.spot == .chat)
        }
    }
}
