import SwiftUI

/// The small square that says which service a channel is on.
struct PlatformBadge: View {
    let service: Service
    var side: CGFloat = 14
    @Environment(\.colors) private var colors

    var body: some View {
        RoundedRectangle(cornerRadius: side / 4)
            .fill(service == .twitch ? colors.twitch : colors.kick)
            .frame(width: side, height: side)
            .overlay {
                Icon(name: service == .twitch ? .twitch : .kick, side: side * 0.62)
                    .foregroundStyle(service == .twitch ? colors.onTwitch : colors.onKick)
            }
            .accessibilityHidden(true)
    }
}
