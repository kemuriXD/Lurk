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

        fileprivate init() {}
        fileprivate init(_ choices: ChatChoices) {
            isFrosted = choices.isFrosted
            strength = Double(choices.background) / 100
        }
    }

    private(set) var snapshot = ChatSnapshot()
    private(set) var rows: [ChatRowModel] = []
    private(set) var hasRows = false
    private(set) var choices = ChatChoices()
    /// What the viewer has chosen for how rows look. The rest of a look comes from the page.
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
    /// The newest state that hasn't been copied yet.
    @ObservationIgnored private var waiting: Lurk.feature.chat.ChatUiState?
    @ObservationIgnored private(set) var isCopying = false
    /// Goes up when a stream opens. What was copied for an earlier one is late then.
    @ObservationIgnored private var opening = 0
    /// Where chat was before it was hidden.
    @ObservationIgnored private var lastSideways = ChatChoices.Sideways.beside
    @ObservationIgnored private var forgetting: Task<Void, Never>?

    init(feed: any ChatFeed, clock: EmoteClock? = nil) {
        self.feed = feed
        self.clock = clock ?? EmoteClock()
    }

    /// Takes in every state until cancelled. The core is connected to the chat meanwhile.
    func follow() async { await feed.follow { take($0) } }

    /// Takes in what the viewer chooses, also while chat is hidden: that is how it comes back.
    func followChoices() async { await feed.followSettings { take($0) } }

    private func take(_ settings: Lurk.core.model.ChatSettings) {
        let next = ChatChoices(settings)
        if next.sideways != .hidden { lastSideways = next.sideways }
        guard next != choices else { return }
        choices = next
        var look = look
        look.text = next.text
        look.emotes = next.emotes
        look.showsTimes = next.showsTimes
        look.blursSensitive = next.blursSensitive
        look.blursUnlisted = next.blursUnlisted
        if look != self.look { self.look = look }
        let ground = Ground(next)
        if ground != self.ground { self.ground = ground }
    }

    /// A state as plain values.
    private struct Copied: @unchecked Sendable {
        let snapshot: ChatSnapshot
        let rows: ChatRows
        let hasChanged: Bool
    }

    /// Copies a state away from the main thread: now and then a thousand rows change at once. What comes meanwhile
    /// waits, and only the last of it counts.
    private func take(_ state: Lurk.feature.chat.ChatUiState) {
        waiting = state
        guard !isCopying else { return }
        isCopying = true
        Task {
            while let state = waiting {
                waiting = nil
                let opening = opening
                let copied = await Self.copy(state, copies)
                if opening == self.opening { take(copied) }
            }
            isCopying = false
        }
    }

    nonisolated private static func copy(
        _ state: Lurk.feature.chat.ChatUiState, _ copies: ChatRows
    ) async -> Copied {
        var rows = copies
        let count = rows.models.count
        let changed = rows.show(state.rows)
        return Copied(
            snapshot: ChatSnapshot(state), rows: rows, hasChanged: changed > 0 || rows.models.count != count)
    }

    private func take(_ copied: Copied) {
        let next = copied.snapshot
        let isAnother = next.channel != snapshot.channel
        if isAnother { forget() }
        if !next.sevenTvFails { hidesTrouble = false }
        if next != snapshot { snapshot = next }
        guard copied.hasChanged || isAnother else { return }
        copies = copied.rows
        rows = copies.models
        if hasRows == rows.isEmpty { hasRows = !rows.isEmpty }
    }

    /// A stream opens. Until the core has its chat, nothing of the last one shows.
    func opens() {
        opening += 1
        waiting = nil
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

    func choose(_ choice: ChatChoice) { feed.send(choice.intent) }

    /// Hides chat on a phone that lies sideways, or brings it back to where it was.
    func toggleSideways() { choose(.sideways(choices.sideways == .hidden ? lastSideways : .hidden)) }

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
