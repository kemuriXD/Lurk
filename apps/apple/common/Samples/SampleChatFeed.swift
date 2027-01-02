#if DEBUG
    import Foundation
    import LurkShared

    /// The core's chat with messages that nobody wrote. Each second some more come, as with the core.
    @MainActor
    final class SampleChatFeed: ChatFeed {
        private let perSecond: Int
        private let writer = Writer()
        private var rows: [SampleChat.Row] = []
        private var choices = SampleChoices()
        private var person: Lurk.feature.chat.ChatPerson? { didSet { asked?.yield(person) } }
        private var asked: AsyncStream<Lurk.feature.chat.ChatPerson?>.Continuation?
        private var chosen: AsyncStream<Lurk.core.model.ChatSettings>.Continuation?

        init() {
            perSecond = ProcessInfo.processInfo.environment["LURK_CHAT"].flatMap { Int($0) } ?? 2
        }

        func follow(_ receive: (Lurk.feature.chat.ChatUiState) -> Void) async {
            receive(SampleChat.state(rows, .JOINING))
            try? await Task.sleep(for: .milliseconds(400))
            if rows.isEmpty { rows = await writer.next(perSecond == 0 ? 0 : 60) }
            while !Task.isCancelled {
                receive(SampleChat.state(rows))
                try? await Task.sleep(for: .seconds(1))
                rows = Array((rows + (await writer.next(perSecond))).suffix(1000))
            }
        }

        /// Making them up takes longer than showing them, so that is done elsewhere, as in the core.
        private actor Writer {
            private var stream = SampleChat.Stream(emotes: SampleFiles.names())

            func next(_ count: Int) -> [SampleChat.Row] { stream.next(count) }
        }

        func followSettings(_ receive: (Lurk.core.model.ChatSettings) -> Void) async {
            let (all, continuation) = AsyncStream.makeStream(of: Lurk.core.model.ChatSettings.self)
            chosen = continuation
            receive(choices.settings)
            for await next in all { receive(next) }
        }

        func send(_ intent: any Lurk.feature.chat.ChatIntent) {
            if choices.take(intent) {
                chosen?.yield(choices.settings)
            } else if let intent = intent as? any Lurk.feature.chat.ChatPersonIntent {
                answer(intent)
            }
        }

        func followPerson(_ receive: (Lurk.feature.chat.ChatPerson?) -> Void) async {
            let (all, continuation) = AsyncStream.makeStream(of: Lurk.feature.chat.ChatPerson?.self)
            asked = continuation
            receive(person)
            for await next in all { receive(next) }
        }

        /// An archive that kept the last messages.
        private func answer(_ intent: any Lurk.feature.chat.ChatPersonIntent) {
            typealias Intent = Lurk.feature.chat.ChatPersonIntent
            switch intent {
            case let open as Intent.Open:
                person = card(open.author, rows.reversed().filter { $0.author?.id == open.author.id })
            case is Intent.OpenHistory:
                guard let person else { return }
                let days = [(Date.now.timeIntervalSince1970, person.rows)]
                self.person = card(person.author, person.rows, SampleChat.history(.READY, days))
            case is Intent.CloseHistory: person = person.map { card($0.author, $0.rows) }
            case is Intent.Close: person = nil
            default: break
            }
        }

        private func card(
            _ author: Lurk.feature.chat.ChatAuthor, _ rows: [SampleChat.Row],
            _ history: Lurk.feature.chat.ChatHistory? = nil
        ) -> Lurk.feature.chat.ChatPerson {
            Lurk.feature.chat.ChatPerson(
                author: author, channel: Lurk.core.model.ChannelRef(platform: .TWITCH, login: author.login),
                pictureUrl: nil, rows: rows, hidden: false, history: history)
        }
    }
#endif
