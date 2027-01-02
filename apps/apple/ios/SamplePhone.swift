#if DEBUG
    import SwiftUI

    /// The app with channels that no one has, for the tests that touch the screen. `LURK_SAMPLE` names how it starts,
    /// and `LURK_STREAM` what becomes of a stream. `LURK_CHAT` is how many messages come each second.
    @MainActor
    enum SamplePhone {
        /// `player` never has anything to play here.
        static func make(player: LurkPlayer) -> PhoneModel? {
            let name = ProcessInfo.processInfo.environment["LURK_SAMPLE"]
            guard let start = name.flatMap(SampleFeed.Start.init) else { return nil }
            return PhoneModel(
                live: LiveModel(feed: SampleFeed(start)), watch: WatchModel(feed: SampleWatch(), player: player),
                chat: ChatModel(feed: SampleChatFeed(), clock: SampleFiles.clock())
            )
        }
    }
#endif
