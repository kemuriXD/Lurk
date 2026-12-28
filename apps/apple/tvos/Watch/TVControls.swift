import SwiftUI

/// The buttons under the picture. The one with the focus is white and shows its name.
struct TVControls: View {
    let focus: WatchFocus

    private var snapshot: WatchSnapshot { focus.remote.snapshot }

    var body: some View {
        let isPaused = snapshot.stage == .paused
        HStack(spacing: CGFloat(12).onTV) {
            button(.playPause, isPaused ? .tvPlay : .tvPause, isPaused ? "Play" : "Pause")
            if snapshot.offersLive {
                // Its icon alone says too little, so its name is always there.
                button(.backToLive, .goLive, "Back to live", isAlwaysNamed: true, icon: 18)
            }
            notReady(.tvHeart, "Follow", .follow)
            notReady(.tvChat, "Chat", .chat)
            notReady(.tvSliders, "Player settings", .playerMenu)
            button(.switchStream, .tvSwitch, "Switch stream")
        }
        .focusGroup()
        .padding(.leading, Tokens.Space.TV.margin.onTV)
        .padding(.top, CGFloat(462).onTV)
    }

    private func button(
        _ spot: WatchSpot, _ name: IconName, _ title: String, isAlwaysNamed: Bool = false, icon: CGFloat = 24
    ) -> some View {
        let isFocused = focus.remote.button == spot
        return WatchButton(spot: spot, focus: focus) {
            ControlLabel(
                name: name, title: title, isFocused: isFocused, isNamed: isFocused || isAlwaysNamed, icon: icon
            )
        }
        .accessibilityLabel(title)
    }

    private func notReady(_ name: IconName, _ title: String, _ feature: ComingLater) -> some View {
        ControlLabel(name: name, title: title, isFocused: false, isNamed: false, icon: 24)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(title)
            .accessibilityAddTraits(.isButton)
            .later(feature)
    }
}

/// A round icon, or a pill once it has its name.
private struct ControlLabel: View {
    let name: IconName
    let title: String
    let isFocused: Bool
    let isNamed: Bool
    /// The side of the icon, in the drawing's measure.
    let icon: CGFloat
    @Environment(\.colors) private var colors

    private static let height = CGFloat(48)

    var body: some View {
        HStack(spacing: CGFloat(icon < 24 ? 6 : 8).onTV) {
            Icon(name: name, side: icon.onTV)
            if isNamed { Text(title).textStyle(Tokens.Text.TV.button).fixedSize() }
        }
        .foregroundStyle(isFocused ? colors.onText : colors.onVideo)
        .padding(.horizontal, (isNamed ? 18 : (Self.height - icon) / 2).onTV)
        .frame(height: Self.height.onTV)
        .background(isFocused ? colors.text : .white.opacity(0.16), in: Capsule())
    }
}
