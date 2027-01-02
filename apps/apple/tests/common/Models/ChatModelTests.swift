import Foundation
import LurkShared
import Testing

@testable import LurkApple

@MainActor
struct ChatModelTests {
    private typealias Sample = SampleChat
    private typealias Chat = Lurk.feature.chat

    private let feed = FakeChatFeed()
    private let chat: ChatModel

    init() { chat = ChatModel(feed: feed) }

    /// Runs `body` while the chat is followed.
    private func followed(_ body: () async throws -> Void) async rethrows {
        let following = Task { await chat.follow() }
        let choosing = Task { await chat.followChoices() }
        await settle(until: { feed.isFollowed })
        try await body()
        following.cancel()
        choosing.cancel()
        await settle(until: { !feed.isFollowed })
    }

    private func message(_ id: String) -> Sample.Row { Sample.row(id, Sample.tofu, [Sample.text("still in it")]) }

    @Test func rowsComeFromTheCoreAndKeepTheirCopies() async throws {
        await followed {
            let first = message("1")
            feed.push(Sample.state([first]))
            await settle(until: { chat.rows.count == 1 })
            feed.push(Sample.state([first, message("2")]))
            await settle(until: { chat.rows.count == 2 })
            #expect(chat.rows.map(\.id) == ["1", "2"])
            #expect(chat.hasRows)
            #expect(chat.snapshot.connection == .connected)
        }
    }

    @Test func nothingOfOneChatIsLeftInTheNext() async throws {
        await followed {
            feed.push(Sample.state([message("1")], notices: [Sample.train(level: 3, percent: 64)], login: "one"))
            await settle(until: { chat.hasRows })
            chat.reveal("ball")
            chat.following = ChatFollowing(isOn: false, missed: 3)
            chat.dismiss(chat.snapshot.notices[0])
            feed.push(Sample.state([], .JOINING, login: "other"))
            await settle(until: { chat.snapshot.connection == .joining })
            #expect(!chat.hasRows && chat.rows.isEmpty)
            #expect(chat.look.revealed.isEmpty && chat.following == ChatFollowing() && chat.note == nil)
        }
    }

    @Test func anOpeningStreamBeginsWithoutTheLastChat() async throws {
        await followed {
            feed.push(Sample.state([message("1")]))
            await settle(until: { chat.hasRows })
            chat.opens()
            #expect(chat.snapshot == ChatSnapshot() && chat.rows.isEmpty && !chat.hasRows)
        }
    }

    @Test func whatIsStillBeingCopiedWhenAStreamOpensIsDropped() async throws {
        await followed {
            let many = (0..<1000).map { message("\($0)") }
            feed.push(Sample.state(many, login: "one"))
            // Until the model has it, which is before it is copied.
            await settle(until: { chat.isCopying })
            chat.opens()
            await settle(until: { !chat.isCopying })
            #expect(chat.snapshot == ChatSnapshot() && chat.rows.isEmpty)
            feed.push(Sample.state([message("1")], login: "two"))
            await settle(until: { chat.hasRows })
            #expect(chat.rows.map(\.id) == ["1"])
        }
    }

    @Test func ofManyStatesTheLastOneStays() async throws {
        await followed {
            let many = (0..<1000).map { message("\($0)") }
            for count in stride(from: 100, through: 1000, by: 100) {
                feed.push(Sample.state(Array(many.prefix(count)), count == 1000 ? .RECONNECTING : .CONNECTED))
            }
            await settle(until: { chat.snapshot.connection == .reconnecting })
            #expect(chat.rows.count == 1000)
        }
    }

    @Test func theViewersChoicesAreInTheLook() async throws {
        await followed {
            feed.push(
                Lurk.core.model.ChatSettings(
                    textSize: .LARGEST, emoteSize: .SMALL, showTimes: true, blurSensitive: false, blurUnlisted: true,
                    background: 70, frosted: true, place: .RIGHT, spot: Lurk.core.model.ChatSpot(x: 1, y: 0),
                    docked: false, dockedOver: false, messages: 10, width: .MEDIUM, dockedWidth: .MEDIUM,
                    sideways: .BESIDE, sidewaysWidth: nil, highlights: [:]))
            await settle(until: { chat.look.showsTimes })
            #expect(chat.look.text == .largest && chat.look.emotes == .small)
            #expect(!chat.look.blursSensitive && chat.look.blursUnlisted)
        }
    }

    @Test func hiddenChatComesBackToWhereItWas() async throws {
        await followed {
            chat.choose(.sideways(.over))
            await settle(until: { chat.choices.sideways == .over })
            chat.toggleSideways()
            await settle(until: { chat.choices.sideways == .hidden })
            chat.toggleSideways()
            await settle(until: { chat.choices.sideways == .over })
            #expect(chat.choices.sideways == .over)
            chat.choose(.sidewaysWidth(300))
            await settle(until: { chat.choices.sidewaysWidth != nil })
            #expect(chat.choices.sidewaysWidth == 300)
        }
    }

    // MARK: Notices

    @Test func aNoticeIsSentAwayAndHadBack() async throws {
        await followed {
            feed.push(Sample.state([], notices: [Sample.pin(message("1"))]))
            await settle(until: { !chat.snapshot.notices.isEmpty })
            chat.dismiss(chat.snapshot.notices[0])
            #expect(chat.note?.text == "Pinned message dismissed")
            chat.undo()
            #expect(chat.note == nil)
            #expect(feed.asked == ["dismiss pin:1", "undo pin:1"])
        }
    }

    @Test func onlyTheFirstPollStandsOpen() async throws {
        await followed {
            feed.push(
                Sample.state(
                    [],
                    notices: [
                        Sample.pin(message("1")), Sample.poll("Where next?", [("North", 60), ("South", 40)]),
                        Sample.train(level: 2, percent: 10),
                    ]))
            await settle(until: { chat.snapshot.notices.count == 3 })
            #expect([false, true, false] as [Bool] == chat.snapshot.notices.map(chat.isOpen))
            for notice in chat.snapshot.notices { chat.toggle(notice) }
            #expect([true, false, true] as [Bool] == chat.snapshot.notices.map(chat.isOpen))
        }
    }

    @Test func theNoteAbout7TVComesBackWithTheNextTrouble() async throws {
        await followed {
            feed.push(Sample.state([], sevenTvFails: true))
            await settle(until: { chat.showsTrouble })
            #expect(chat.showsTrouble)
            chat.hideTrouble()
            #expect(!chat.showsTrouble)
            feed.push(Sample.state([]))
            await settle(until: { !chat.snapshot.sevenTvFails })
            feed.push(Sample.state([], sevenTvFails: true))
            await settle(until: { chat.showsTrouble })
            #expect(chat.showsTrouble)
            chat.reloadEmotes()
            #expect(feed.asked == ["reload emotes"])
        }
    }
}

struct ChatSnapshotTests {
    private typealias Sample = SampleChat
    private typealias Chat = Lurk.feature.chat

    @Test func everyConnectionOfTheCoreIsKnown() {
        let all: [(Chat.ChatConnection, ChatSnapshot.Connection)] = [
            (.NONE, .none), (.JOINING, .joining), (.CONNECTED, .connected), (.RECONNECTING, .reconnecting),
            (.CANT_CONNECT, .cantConnect),
        ]
        for (core, own) in all { #expect(ChatSnapshot(Sample.state([], core)).connection == own) }
        #expect(ChatSnapshot.Connection.allCases.count == all.count)
    }

    @Test func theRulesAreOneLine() {
        func words(
            _ slow: Int32 = 0, _ followers: Int32? = nil, _ emotes: Bool = false, _ subs: Bool = false
        ) -> String? {
            ChatSnapshot(
                Sample.state(
                    [],
                    rules: Chat.ChatRules(
                        slowSeconds: slow, followersOnlyMinutes: followers, emotesOnly: emotes, subscribersOnly: subs))
            ).rules
        }
        #expect(words() == nil)
        #expect(words(5, 0, true) == "Emotes only, followers only, slow mode 5 s")
        #expect(words(0, nil, false, true) == "Subscribers only")
    }

    @Test func noticesAreCopied() throws {
        let row = Sample.row("1", Sample.pinto, [Sample.text("winner takes "), Sample.emote("ball")])
        let state = Sample.state(
            [],
            notices: [
                Sample.pin(row), Sample.pin(row, by: nil), Sample.poll("Where?", [("A", 62), ("B", nil)], endsAt: 90),
                Sample.poll("Where?", [("A", 62), ("B", 38)], isOver: true, endsAt: 90),
                Sample.prediction("Who?", [("A", 62)], .LOCKED, endsAt: 90), Sample.train(level: 3, percent: 64),
            ])
        let notices = ChatSnapshot(state).notices
        #expect(
            notices.map(\.title) == [
                "Pinned by softserve", "Pinned message", "Poll", "Poll ended", "Prediction closed", "Hype Train",
            ])
        #expect(notices[0].text == "winner takes ball")
        #expect(notices[2].answers.map(\.percent) == [62, nil])
        #expect(notices[2].endsAt == Date(timeIntervalSince1970: 90))
        #expect(notices[3].endsAt == nil && notices[4].endsAt == nil)
        #expect(notices[3].answers.map(\.won) == [true, false])
        #expect(notices[5].answers == [ChatNoticeModel.Answer(id: "level", title: "Level 3", percent: 64)])
    }
}
