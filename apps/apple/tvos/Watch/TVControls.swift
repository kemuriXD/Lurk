import SwiftUI

/// The buttons under the picture. The one with the focus is white and shows its name.
struct TVControls: View {
    let focus: WatchFocus

    private var snapshot: WatchSnapshot { focus.remote.snapshot }

    var body: some View {
        let isPaused = snapshot.stage == .paused
        HStack(spacing: CGFloat(12).onTV) {
            button(.playPause, isPaused ? "Play" : "Pause", room: 28) {
                PlayPauseIcon(playing: !isPaused, size: CGFloat(41).onTV)
            }
            if snapshot.offersLive {
                // Its icon alone says too little, so its name is always there.
                button(
                    .backToLive, "Back to live",
                    isAlwaysNamed: !focus.remote.chat.isOn || Self.namesLive(focus.remote.chat.choices), room: 20
                ) {
                    Icon(name: .goLive, side: CGFloat(20).onTV)
                }
            }
            notReady(.tvHeart, "Follow", .follow)
            button(.chat, focus.remote.chat.isOn ? "Hide chat" : "Chat") {
                Icon(name: .tvChat, side: CGFloat(24).onTV)
            }
            .accessibilityAction(named: "Chat settings") { focus.remote.hold(.chat) }
            notReady(.tvSliders, "Player settings", .playerMenu)
            button(.switchStream, "Switch stream") { Icon(name: .tvSwitch, side: CGFloat(24).onTV) }
        }
        .focusGroup()
    }

    /// How wide the buttons get with the longest of their names.
    private static let most: CGFloat = 430
    private static let withLive: CGFloat = 490
    private static let withLiveNamed: CGFloat = 590

    static func width(_ snapshot: WatchSnapshot, _ chat: ChatChoices) -> CGFloat {
        if !snapshot.offersLive { return most }
        return namesLive(chat) ? withLiveNamed : withLive
    }

    /// Next to wide chat there is room for its icon only.
    private static func namesLive(_ chat: ChatChoices) -> Bool {
        chat.isOnLeft || chat.frame.minX >= TVChatRoom.start + withLiveNamed
    }

    private func button(
        _ spot: WatchSpot, _ title: String, isAlwaysNamed: Bool = false, room: CGFloat = 24,
        @ViewBuilder icon: @escaping () -> some View
    ) -> some View {
        let isFocused = focus.remote.button == spot
        return WatchButton(spot: spot, focus: focus) {
            ControlLabel(
                title: title, isFocused: isFocused, isNamed: isFocused || isAlwaysNamed, room: room, icon: icon
            )
        }
        .accessibilityLabel(title)
    }

    private func notReady(_ name: IconName, _ title: String, _ feature: ComingLater) -> some View {
        ControlLabel(title: title, isFocused: false, isNamed: false) { Icon(name: name, side: CGFloat(24).onTV) }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(title)
            .accessibilityAddTraits(.isButton)
            .later(feature)
    }
}

/// A round icon, or a pill once it has its name.
private struct ControlLabel<Mark: View>: View {
    let title: String
    let isFocused: Bool
    let isNamed: Bool
    /// The side of the square kept for the icon, in the drawing's measure. Play and pause are drawn past it.
    var room: CGFloat = 24
    @ViewBuilder let icon: Mark
    @Environment(\.colors) private var colors

    private let height = CGFloat(52)
    private let text = TextToken(size: 17, weight: .semibold, line: nil, tracking: 0)

    var body: some View {
        HStack(spacing: CGFloat(8).onTV) {
            icon.frame(width: room.onTV, height: room.onTV)
            if isNamed { Text(title).textStyle(text).fixedSize() }
        }
        .foregroundStyle(isFocused ? colors.onText : colors.onVideo)
        .padding(.leading, (isNamed ? 17 : (height - room) / 2).onTV)
        .padding(.trailing, (isNamed ? 21 : (height - room) / 2).onTV)
        .frame(height: height.onTV)
        .overVideo(in: Capsule(), isFocused: isFocused)
    }
}
