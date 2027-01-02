import Observation
import SwiftUI

/// What can have the focus while a stream is open.
enum WatchSpot: Hashable {
    /// The picture itself, while there is nothing on it to press.
    case picture
    case playPause
    case backToLive
    case chat
    case switchStream
    /// The button of a message.
    case answer
    /// A channel to switch to.
    case tile(String)
    /// A notice above the chat, which can be dismissed.
    case notice(String)
    /// A row of the settings of chat.
    case setting(TVChatRow)
    /// The arrows change chat itself.
    case placing

    var identifier: String {
        switch self {
        case .picture: "picture"
        case .playPause: "play or pause"
        case .backToLive: "back to live"
        case .chat: "chat"
        case .switchStream: "switch"
        case .answer: "answer"
        case let .tile(id): "tile \(id)"
        case let .notice(id): "notice \(id)"
        case let .setting(row): row.identifier
        case .placing: "placing chat"
        }
    }
}

/// What the remote does while a stream is open: where the focus is to be in each view, and what a press asks for.
///
/// The focus itself belongs to the system. `spot` follows from the stream and from where the viewer has been, so it is
/// never something that isn't there. `wish` says where the system still has to put the focus.
@MainActor
@Observable
final class WatchRemote {
    private(set) var snapshot: WatchSnapshot
    /// The button that was used last.
    private var lastButton = WatchSpot.playPause
    /// The tile the viewer has been on since the tiles came up. nil: the first.
    private var lastTile: String?
    /// The notice the viewer has gone up to from the buttons.
    private var lastNotice: String?
    /// The focus is below the message of a stream that won't play.
    private var isBelow = false
    /// What has the system's focus.
    private var focused: WatchSpot?
    /// The controls came up with the picture, and the focus isn't on them yet.
    private var areControlsNew = false
    /// The move that showed the controls still goes on. It does nothing else.
    private var isWaking = false
    @ObservationIgnored private var wakingEnds: Task<Void, Never>?
    @ObservationIgnored private let watch: WatchModel
    @ObservationIgnored let chat: TVChatModel

    init(watch: WatchModel, chat: TVChatModel, snapshot: WatchSnapshot) {
        self.watch = watch
        self.chat = chat
        self.snapshot = snapshot
    }

    // MARK: - Focus

    var spot: WatchSpot {
        switch snapshot.stage {
        case .starting: .picture
        case .reconnecting: .answer
        case .wontPlay: isBelow ? tile ?? .answer : .answer
        // The button of this message isn't ready.
        case .ended: tile ?? .picture
        case .playing, .paused:
            if snapshot.isSwitching {
                tile ?? .picture
            } else if let page = chat.page {
                page.isList ? chat.row.map(WatchSpot.setting) ?? .picture : .placing
            } else {
                snapshot.hasControlsUp ? notice ?? button : .picture
            }
        }
    }

    private var notice: WatchSpot? {
        chat.isOn && chat.notices.contains { $0.id == lastNotice } ? lastNotice.map(WatchSpot.notice) : nil
    }

    /// The viewer is at a notice, which shows its button then.
    var isOnNotice: Bool { hasControls && notice != nil }

    /// The button with the focus, also while the controls fade away and nothing on them has it any more.
    var button: WatchSpot { buttons.contains(lastButton) ? lastButton : .playPause }

    /// Where the system is to put the focus. nil once it is there.
    var wish: WatchSpot? { focused == spot ? nil : spot }

    /// Whether the focus may be there, or go there with the next move.
    func canFocus(_ wanted: WatchSpot) -> Bool {
        // The picture lies behind everything. It is let go only when the focus has left it, so that a press on the way
        // isn't lost.
        if wanted == spot || wanted == .picture && focused == .picture { return true }
        switch wanted {
        case .picture: return false
        case .playPause, .backToLive, .chat, .switchStream:
            return hasControls && !isWaking && notice == nil && chat.page == nil && buttons.contains(wanted)
        case .answer: return snapshot.stage == .wontPlay
        // They are far from the buttons, so the focus is led there.
        case .notice, .placing: return false
        case let .setting(row):
            guard case .setting = spot else { return false }
            return chat.rows.joined().contains(row)
        case .tile:
            // From the message above them they are entered where they were left.
            guard case .tile = spot else { return snapshot.stage == .wontPlay && wanted == tile }
            return tiles.contains(wanted)
        }
    }

    /// The system has put the focus somewhere. It counts as the viewer's move only if it was in its place before:
    /// otherwise the system chose something by itself, because what had the focus has gone.
    func reached(_ new: WatchSpot?) {
        let wasInPlace = focused == spot
        focused = new
        if let new, new != .picture { areControlsNew = false }
        guard wasInPlace, let new, new != spot, canFocus(new) else { return }
        focus(new)
        stay()
    }

    private func focus(_ spot: WatchSpot) {
        switch spot {
        case let .tile(id):
            lastTile = id
            isBelow = true
        case .answer: isBelow = false
        case .playPause, .backToLive, .chat, .switchStream: lastButton = spot
        case let .setting(row): chat.reached(row)
        case .picture, .notice, .placing: break
        }
    }

    // MARK: - The stream

    /// Takes in what the stream has become.
    func show(_ next: WatchSnapshot) {
        let before = snapshot
        snapshot = next
        areControlsNew = areControlsNew && next.stage == .playing || before.stage == .starting && next.stage == .playing
        // One that has gone is forgotten, or the focus would jump to it when it is back.
        lastButton = button
        if !next.hasControlsUp { lastNotice = nil }
        if next.isSwitching || !next.stage.hasControls { chat.closeSettings() }
        if before.stage.isOver != next.stage.isOver || before.isSwitching != next.isSwitching {
            lastTile = nil
            isBelow = false
        }
    }

    /// The controls of a picture can be used.
    private var hasControls: Bool { snapshot.stage.hasControls && snapshot.hasControlsUp && !snapshot.isSwitching }
    private var areHidden: Bool { snapshot.stage == .playing && !snapshot.hasControlsUp && !snapshot.isSwitching }

    private var buttons: [WatchSpot] {
        snapshot.offersLive ? [.playPause, .backToLive, .chat, .switchStream] : [.playPause, .chat, .switchStream]
    }

    private var tiles: [WatchSpot] { snapshot.others.map { .tile($0.id) } }
    private var tile: WatchSpot? { tiles.first { $0 == lastTile.map(WatchSpot.tile) } ?? tiles.first }

    // MARK: - What the viewer does

    /// A press on a spot. One on the picture is for the button when the focus is still on its way there.
    func press(_ pressed: WatchSpot) {
        switch pressed == .picture && hasControls ? button : pressed {
        case .picture: stay()
        case .playPause: watch.playPause()
        case .backToLive: watch.backToLive()
        case .chat:
            chat.isOn.toggle()
            stay()
        case .switchStream: watch.showSwitch(true)
        case .answer: answer()
        case let .tile(id): watch.switchTo(id)
        case let .notice(id): chat.dismiss(id)
        case let .setting(row):
            chat.press(row)
            stay()
        case .placing:
            chat.turnPage()
            stay()
        }
    }

    /// Held down, the button of chat opens what there is to set about it.
    func hold(_ held: WatchSpot) {
        guard held == .chat, chat.page == nil, hasControls else { return }
        lastButton = .chat
        chat.openSettings(on: snapshot.channel.service)
        stay()
    }

    private func answer() {
        if snapshot.stage == .wontPlay { watch.tryAgain() } else { watch.reload() }
    }

    /// The viewer asked for a move, whether or not there was anywhere to go.
    func moved(_ way: MoveCommandDirection? = nil) {
        if chat.page != nil {
            if let way { chat.move(way) }
        } else if areHidden || isWaking {
            wake()
        } else if let way {
            toNotice(way)
        }
        stay()
    }

    /// The notices are above the buttons, the last one closest to them.
    private func toNotice(_ way: MoveCommandDirection) {
        guard hasControls, chat.isOn, way == .up || way == .down else { return }
        let all = chat.notices.map(\.id)
        let now = notice == nil ? all.count : all.firstIndex { $0 == lastNotice } ?? all.count
        let next = way == .up ? max(0, now - 1) : now + 1
        lastNotice = all.indices.contains(next) ? all[next] : nil
    }

    /// The remote's own button. It needs no controls on the screen.
    func playPause() {
        if !snapshot.stage.isOver { watch.playPause() }
    }

    /// Closes the tiles or takes the controls away. When there is nothing left of either, it leaves the stream. So does
    /// a press on a stream that was still starting a moment ago: it isn't about controls that nobody has seen yet.
    func back() {
        if snapshot.isSwitching {
            watch.showSwitch(false)
        } else if chat.back() {
            stay()
        } else if snapshot.stage == .playing, snapshot.hasControlsUp, !areControlsNew {
            watch.tap()
        } else {
            watch.close()
        }
    }

    /// Shows the controls, or keeps them longer. In front of a message they would only come up after it.
    private func stay() {
        if snapshot.stage.hasControls { watch.press() }
    }

    /// The system doesn't say when a swipe or a held button ends, only that nothing comes any more.
    private func wake() {
        isWaking = true
        wakingEnds?.cancel()
        wakingEnds = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(400))
            if !Task.isCancelled { self?.isWaking = false }
        }
    }
}
