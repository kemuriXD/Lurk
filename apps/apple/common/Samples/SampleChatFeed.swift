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
            if choices.take(intent) { chosen?.yield(choices.settings) }
        }
    }
#endif
