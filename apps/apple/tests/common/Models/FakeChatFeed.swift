import LurkShared

@testable import LurkApple

/// The core's chat as a test hands it out, and what was asked of it.
@MainActor
final class FakeChatFeed: ChatFeed {
    private(set) var current: Lurk.feature.chat.ChatUiState?
    private(set) var asked: [String] = []
    private var follower: AsyncStream<Lurk.feature.chat.ChatUiState>.Continuation?
    /// Counts who has followed. One that ends late doesn't take the next one away.
    private var followers = 0
    private var settings: AsyncStream<Lurk.core.model.ChatSettings>.Continuation?

    /// What the core keeps of the viewer's choices. Each of them is in `asked` too.
    var choices: SampleChoices {
        didSet { settings?.yield(choices.settings) }
    }

    var isFollowed: Bool { follower != nil }

    init(_ state: Lurk.feature.chat.ChatUiState? = nil, choices: SampleChoices = SampleChoices()) {
        current = state
        self.choices = choices
    }

    func push(_ state: Lurk.feature.chat.ChatUiState) {
        current = state
        follower?.yield(state)
    }

    func push(_ new: Lurk.core.model.ChatSettings) { settings?.yield(new) }

    func follow(_ receive: (Lurk.feature.chat.ChatUiState) -> Void) async {
        let (states, continuation) = AsyncStream.makeStream(of: Lurk.feature.chat.ChatUiState.self)
        follower = continuation
        followers += 1
        let own = followers
        defer { if own == followers { follower = nil } }
        if let current { receive(current) }
        for await state in states { receive(state) }
    }

    func followSettings(_ receive: (Lurk.core.model.ChatSettings) -> Void) async {
        let (all, continuation) = AsyncStream.makeStream(of: Lurk.core.model.ChatSettings.self)
        settings = continuation
        receive(choices.settings)
        for await next in all { receive(next) }
    }

    func send(_ intent: any Lurk.feature.chat.ChatIntent) {
        if choices.take(intent) {
            asked.append("choose \(type(of: intent))")
            return
        }
        switch intent {
        case let dismiss as Lurk.feature.chat.ChatIntent.Dismiss: asked.append("dismiss \(dismiss.id)")
        case let undo as Lurk.feature.chat.ChatIntent.UndoDismiss: asked.append("undo \(undo.id)")
        case is Lurk.feature.chat.ChatIntent.ReloadEmotes: asked.append("reload emotes")
        case is Lurk.feature.chat.ChatIntent.AppLeft: asked.append("app left")
        case is Lurk.feature.chat.ChatIntent.AppReturned: asked.append("app returned")
        default: asked.append("something else")
        }
    }
}
