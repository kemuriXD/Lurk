import LurkShared
import Testing

@testable import LurkApple

/// What opens over a chat, and what the core is asked for it.
@MainActor
@Suite(.serialized)
struct ChatPanelsTests {
    private typealias Sample = SampleChat

    private let feed = FakeChatFeed()
    private let chat: ChatModel
    private let wren = ChatAuthorModel(SampleChat.author(SampleChat.wren))

    init() { chat = ChatModel(feed: feed, clock: SampleFiles.clock()) }

    private func followed(_ test: () async throws -> Void) async rethrows {
        let following = Task { await chat.follow() }
        let choices = Task { await chat.followChoices() }
        defer {
            following.cancel()
            choices.cancel()
        }
        feed.push(Sample.state([]))
        await settle(until: { chat.snapshot.connection == .connected && !chat.choices.highlights.isEmpty })
        try await test()
    }

    private func line(_ id: String, _ text: String = "good save") -> Sample.Row {
        Sample.row(id, Sample.wren, [Sample.text(text)])
    }

    @Test func aCardShowsWhoItIsAbout() async throws {
        try await followed {
            chat.panels.open(.person(wren))
            #expect(feed.asked == ["open wren"])
            #expect(chat.panels.person == nil)
            feed.push(Sample.person(Sample.wren, [line("2"), line("1")], picture: "https://pictures.example/wren"))
            await settle(until: { chat.panels.person != nil })
            let card = try #require(chat.panels.person)
            #expect(card.author.name == "wren" && card.picture != nil && !card.isHidden && card.history == nil)
            #expect(card.rows.map(\.id) == ["2", "1"])
            chat.panels.close()
            #expect(chat.panels.pages.isEmpty)
            #expect(feed.asked.count == 2)
        }
    }

    @Test func nobodyIsAskedForAHistoryBeforeItIsWanted() async throws {
        try await followed {
            chat.panels.open(.person(wren))
            feed.push(Sample.person(Sample.wren))
            await settle(until: { chat.panels.person != nil })
            #expect(!feed.asked.contains { $0.contains("OpenHistory") })
            chat.panels.open(.history(wren))
            #expect(feed.asked.last?.contains("OpenHistory") == true)
            chat.panels.back()
            #expect(feed.asked.last?.contains("CloseHistory") == true)
            #expect(chat.panels.pages.count == 1)
        }
    }

    @Test func aHistoryIsCopiedDayByDay() async throws {
        try await followed {
            chat.panels.open(.person(wren))
            let days = [(1_800_000_000.0, [line("4"), line("3")]), (1_799_900_000.0, [line("2")])]
            feed.push(Sample.person(Sample.wren, history: Sample.history(.READY, days, hasMore: true)))
            await settle(until: { chat.panels.person?.history != nil })
            let history = try #require(chat.panels.person?.history)
            #expect(history.state == .ready && !history.isEmpty && history.asksByItself)
            #expect(history.days.map { $0.rows.map(\.id) } == [["4", "3"], ["2"]])
            #expect(history.days[0].start.timeIntervalSince1970 == 1_800_000_000)
            #expect(history.website?.host() == "archive.example")
        }
    }

    @Test func anEmptyHistoryIsOneWithNothingMoreToAskFor() async throws {
        try await followed {
            func copy(_ history: Lurk.feature.chat.ChatHistory) -> ChatHistoryModel? {
                var copies = ChatPersonCopies()
                return copies.copy(Sample.person(Sample.wren, history: history)).history
            }
            #expect(copy(Sample.history(.NOTHING_KEPT))?.isEmpty == true)
            #expect(copy(Sample.history(.READY))?.isEmpty == true)
            #expect(copy(Sample.history(.READY, hasMore: true))?.isEmpty == false, "There may be older ones")
            #expect(copy(Sample.history(.READY, search: "goal"))?.isEmpty == false)
            #expect(copy(Sample.history(.LOADING))?.isEmpty == false)
            #expect(copy(Sample.history(.CANT_LOAD))?.isEmpty == false)
            // A search could go on for years, and one that failed would fail again at once.
            #expect(copy(Sample.history(.READY, search: "goal", hasMore: true))?.asksByItself == false)
            #expect(copy(Sample.history(.READY, hasMore: true, moreFailed: true))?.asksByItself == false)
            #expect(copy(Sample.history(.READY, hasMore: true, isLoadingMore: true))?.asksByItself == false)
        }
    }

    @Test func somebodyIsHiddenAndHadBack() async {
        await followed {
            chat.panels.open(.person(wren))
            chat.hide(wren)
            #expect(chat.panels.pages.isEmpty)
            #expect(chat.note?.text == "Messages from wren hidden")
            #expect(feed.asked.contains("hide wren"))
            chat.undo()
            #expect(feed.asked.last == "show wren" && chat.note == nil)
        }
    }

    @Test func whatIsOpenClosesWithItsChat() async {
        await followed {
            chat.panels.open(.settings)
            chat.panels.open(.highlights)
            feed.push(Sample.state([], login: "another"))
            await settle(until: { chat.panels.pages.isEmpty })
            #expect(chat.panels.pages.isEmpty)
        }
    }

    // MARK: Highlights

    @Test func everyHighlightOfTheCoreHasItsSwitch() {
        let core = Lurk.core.model.ChatHighlight.allCases.map { String(describing: $0) }
        #expect(ChatSwitch.allCases.map(\.rawValue) == core)
        for highlight in Lurk.core.model.ChatHighlight.allCases {
            let own = ChatSwitch(rawValue: String(describing: highlight))
            let core: Service? = highlight.platform.map { $0 == .TWITCH ? .twitch : .kick }
            #expect(own?.service == core)
        }
    }

    @Test func aHighlightIsTurnedOff() async {
        await followed {
            let before = chat.choices.highlights
            #expect(before.contains(.raids))
            chat.choose(.highlight(.raids, false))
            await settle(until: { !chat.choices.highlights.contains(.raids) })
            #expect(chat.choices.highlights == before.subtracting([.raids]))
            chat.choose(.highlight(.raids, true))
            await settle(until: { chat.choices.highlights.contains(.raids) })
            #expect(chat.choices.highlights == before)
        }
    }

    @Test func everyChoiceIsAskedOfTheCore() async {
        await followed {
            chat.choose(.text(.large))
            chat.choose(.emotes(.smallest))
            chat.choose(.times(true))
            chat.choose(.background(35))
            await settle(until: { chat.choices.background == 35 })
            #expect(chat.choices.text == .large && chat.choices.emotes == .smallest && chat.choices.showsTimes)
            #expect(chat.look.text == .large && chat.look.showsTimes)
        }
    }

    // MARK: Words

    @Test func anEmoteSaysWhereItIsFrom() {
        func origin(_ provider: String, _ scope: String) -> String {
            var emote = ChatEmoteModel(Sample.emote("gem"))
            emote.provider = provider
            emote.scope = scope
            return emote.origin("AuzioMF")
        }
        #expect(origin("SEVENTV", "CHANNEL") == "7TV emote on AuzioMF’s channel")
        #expect(origin("BTTV", "GLOBAL") == "BTTV emote for every channel")
        #expect(origin("TWITCH", "PERSONAL") == "Twitch emote of their own")
        #expect(ChatEmoteModel(Sample.emote("gem")).site?.address.absoluteString == "https://7tv.app/emotes/gem")
    }

    @Test func aBadgeSaysWhatSomebodyIsHere() {
        func role(_ badges: [String]) -> String? {
            var person = Sample.wren
            person.badges = ["gem"]
            person.role = badges.first
            return ChatAuthorModel(Sample.author(person)).role
        }
        #expect(role(["moderator"]) == "Moderator here")
        #expect(role(["broadcaster"]) == "Runs this channel")
        #expect(role(["glhf"]) == nil)
    }
}
