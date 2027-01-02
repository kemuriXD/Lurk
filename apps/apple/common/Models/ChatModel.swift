import LurkShared
import Observation

/// The chat of the open stream and what the viewer does with it. The rows are apart from the rest, because they change
/// every second and only the list reads them.
@MainActor
@Observable
final class ChatModel {
    /// A notice that was sent away a moment ago and can be had back.
    struct Dismissed: Equatable {
        let id: String
        let name: String
    }

    /// What lies between chat and a video under it.
    struct Ground: Equatable {
        var isFrosted = true
        /// From 0 to 1.
        var strength = 0.7
    }

    private(set) var snapshot = ChatSnapshot()
    private(set) var rows: [ChatRowModel] = []
    private(set) var hasRows = false
    /// What the viewer has chosen for how chat looks. The rest of a look comes from the page.
    private(set) var look = ChatLook()
    private(set) var ground = Ground()
    private(set) var dismissed: Dismissed?
    /// The note about 7TV was sent away. It comes back with the next trouble.
    private(set) var hidesTrouble = false
    /// The notices that the viewer has opened or closed.
    private(set) var opened: [String: Bool] = [:]
    var following = ChatFollowing()
    /// Moves the emotes of all chats.
    @ObservationIgnored let clock: EmoteClock
    @ObservationIgnored private let feed: any ChatFeed
    @ObservationIgnored private var copies = ChatRows()
    @ObservationIgnored private var forgetting: Task<Void, Never>?

    init(feed: any ChatFeed, clock: EmoteClock? = nil) {
        self.feed = feed
        self.clock = clock ?? EmoteClock()
    }

    /// Takes in every state until cancelled. The core is connected to the chat meanwhile.
    func follow() async {
        await withTaskGroup(of: Void.self) { group in
            group.addTask { @MainActor in await self.feed.followSettings { self.take($0) } }
            group.addTask { @MainActor in await self.feed.follow { self.take($0) } }
        }
    }

    private func take(_ settings: Lurk.core.model.ChatSettings) {
        var next = look
        next.text = ChatLook.Size(rawValue: apple.textSizeOf(settings: settings)) ?? .normal
        next.emotes = ChatLook.Size(rawValue: apple.emoteSizeOf(settings: settings)) ?? .normal
        next.showsTimes = settings.showTimes
        next.blursSensitive = settings.blurSensitive
        next.blursUnlisted = settings.blurUnlisted
        if next != look { look = next }
        let ground = Ground(isFrosted: settings.frosted, strength: Double(settings.background) / 100)
        if ground != self.ground { self.ground = ground }
    }

    private func take(_ state: Lurk.feature.chat.ChatUiState) {
        let next = ChatSnapshot(state)
        if next.channel != snapshot.channel { forget() }
        if !next.sevenTvFails { hidesTrouble = false }
        if next != snapshot { snapshot = next }
        let count = copies.models.count
        guard copies.show(state.rows) > 0 || copies.models.count != count else { return }
        rows = copies.models
        if hasRows == rows.isEmpty { hasRows = !rows.isEmpty }
    }

    /// A stream opens. Until the core has its chat, nothing of the last one shows.
    func opens() {
        forget()
        snapshot = ChatSnapshot()
    }

    /// Nothing of one chat is left in the next.
    private func forget() {
        copies = ChatRows()
        rows = []
        hasRows = false
        look.revealed = []
        opened = [:]
        following = ChatFollowing()
        dismissed = nil
        hidesTrouble = false
    }

    // MARK: What the viewer does

    /// Shows a hidden emote wherever it is in this chat.
    func reveal(_ emote: String) { look.revealed.insert(emote) }

    /// A poll, a prediction or a Hype Train is open, unless another stands above it. A pin shows its first line.
    func isOpen(_ notice: ChatNoticeModel) -> Bool {
        opened[notice.id] ?? (notice.id == snapshot.notices.first { $0.kind != .pin }?.id)
    }

    func toggle(_ notice: ChatNoticeModel) { opened[notice.id] = !isOpen(notice) }

    func dismiss(_ notice: ChatNoticeModel) {
        feed.send(Lurk.feature.chat.ChatIntent.Dismiss(id: notice.id))
        dismissed = Dismissed(id: notice.id, name: notice.name)
        forgetting?.cancel()
        forgetting = Task { [weak self] in
            try? await Task.sleep(for: .seconds(5))
            if !Task.isCancelled { self?.dismissed = nil }
        }
    }

    func undoDismiss() {
        guard let dismissed else { return }
        feed.send(Lurk.feature.chat.ChatIntent.UndoDismiss(id: dismissed.id))
        self.dismissed = nil
    }

    var showsTrouble: Bool { snapshot.sevenTvFails && !hidesTrouble }
    func hideTrouble() { hidesTrouble = true }
    func reloadEmotes() { feed.send(Lurk.feature.chat.ChatIntent.ReloadEmotes.shared) }

    /// The connection closes at once and not only when the system stops the app.
    func wentAway() { feed.send(Lurk.feature.chat.ChatIntent.AppLeft.shared) }
    func cameBack() { feed.send(Lurk.feature.chat.ChatIntent.AppReturned.shared) }
}
