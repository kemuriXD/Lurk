import LurkShared
import Observation
import UIKit

/// The chat of the open stream and what the viewer does with it. The rows are apart from the rest, because they change
/// every second and only the list reads them.
@MainActor
@Observable
final class ChatModel {
    /// What lies between chat and a video under it.
    struct Ground: Equatable {
        var isFrosted = true
        /// From 0 to 1.
        var strength = 0.7
        /// What is laid on a picture that is blurred already, which needs a little less for the same.
        var overBlur: Double { strength < 0.7 ? strength / 0.7 * 0.62 : 1 - (1 - strength) / 0.3 * 0.38 }

        init() {}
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
    /// What was just sent away, and can be had back for a moment.
    private(set) var note: ChatNote?
    /// The note about 7TV was sent away. It comes back with the next trouble.
    private(set) var hidesTrouble = false
    /// The notices that the viewer has opened or closed.
    private(set) var opened: [String: Bool] = [:]
    var following = ChatFollowing()
    /// What is open over it.
    let panels: ChatPanels
    /// Moves the emotes of all chats.
    @ObservationIgnored let clock: EmoteClock
    @ObservationIgnored private let feed: any ChatFeed
    @ObservationIgnored private var copies = ChatRows()
    /// The newest state that hasn't been copied yet.
    @ObservationIgnored private var waiting: Lurk.feature.chat.ChatUiState?
    @ObservationIgnored private(set) var isCopying = false
    /// Goes up when a stream opens. What was copied for an earlier one is late then.
    @ObservationIgnored private var opening = 0
    /// What the core is asked with.
    @ObservationIgnored private var channel: Lurk.core.model.ChannelRef?
    /// Where chat was before it was hidden.
    @ObservationIgnored private var lastSideways = ChatChoices.Sideways.beside
    @ObservationIgnored private var forgetting: Task<Void, Never>?

    init(feed: any ChatFeed, clock: EmoteClock? = nil) {
        self.feed = feed
        panels = ChatPanels(feed: feed)
        self.clock = clock ?? EmoteClock()
    }

    /// Takes in every state until cancelled. The core is connected to the chat meanwhile.
    func follow() async { await feed.follow { take($0) } }

    /// Takes in what the viewer chooses, also while chat is hidden: that is how it comes back.
    /// Who the viewer asks about comes with it.
    func followChoices() async {
        async let people: Void = panels.follow()
        await feed.followSettings { take($0) }
        await people
    }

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
        channel = state.channel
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
        note = nil
        hidesTrouble = false
        panels.close()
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

    func dismiss(_ notice: ChatNoticeModel) { dismiss(notice.id, notice.kind) }

    /// `kind` is nil for a line of the chat.
    func dismiss(_ id: String, _ kind: ChatNoticeModel.Kind? = nil) {
        feed.send(Lurk.feature.chat.ChatIntent.Dismiss(id: id))
        show(ChatNote(id: id, subject: .notice(kind)))
    }

    /// Leaves out all that somebody writes, here and in every other chat of the service.
    func hide(_ author: ChatAuthorModel) {
        feed.send(Lurk.feature.chat.ChatPersonIntent.Hide(author: author.author))
        panels.close()
        show(ChatNote(id: author.id, subject: .person(author.name)))
    }

    func showAgain(_ person: String) {
        if let channel { feed.send(apple.showAgain(channel: channel, id: person)) }
    }

    private func show(_ note: ChatNote) {
        self.note = note
        forgetting?.cancel()
        forgetting = Task { [weak self] in
            // A control that goes away by itself has to wait for VoiceOver.
            try? await Task.sleep(for: .seconds(UIAccessibility.isVoiceOverRunning ? 15 : 5))
            if !Task.isCancelled { self?.note = nil }
        }
    }

    func undo() {
        guard let note else { return }
        switch note.subject {
        case .notice: feed.send(Lurk.feature.chat.ChatIntent.UndoDismiss(id: note.id))
        case .person: showAgain(note.id)
        }
        self.note = nil
    }

    var showsTrouble: Bool { snapshot.sevenTvFails && !hidesTrouble }
    func hideTrouble() { hidesTrouble = true }
    func reloadEmotes() { feed.send(Lurk.feature.chat.ChatIntent.ReloadEmotes.shared) }

    /// The connection closes at once and not only when the system stops the app.
    func wentAway() { feed.send(Lurk.feature.chat.ChatIntent.AppLeft.shared) }
    func cameBack() { feed.send(Lurk.feature.chat.ChatIntent.AppReturned.shared) }
}
