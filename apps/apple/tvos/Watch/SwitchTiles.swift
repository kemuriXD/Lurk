import SwiftUI

/// Other channels to switch to, in a row at the bottom.
struct SwitchTiles: View {
    let focus: WatchFocus
    @Environment(\.colors) private var colors

    private var snapshot: WatchSnapshot { focus.remote.snapshot }

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(10).onTV) {
            Text("Switch to")
                .textStyle(Tokens.Text.TV.button)
                .foregroundStyle(colors.onVideo)
                .fixedSize()
                .frame(height: CGFloat(21).onTV)
                .accessibilityAddTraits(.isHeader)
            HStack(spacing: CGFloat(12).onTV) {
                if snapshot.others.isEmpty { VideoSpinner().padding(.vertical, CGFloat(4).onTV) }
                ForEach(snapshot.others) { other in
                    let spot = WatchSpot.tile(other.id)
                    WatchButton(spot: spot, focus: focus) {
                        SwitchTile(channel: other, isFocused: focus.remote.spot == spot, ground: ground)
                    }
                    .accessibilityLabel(other.spoken)
                }
            }
            .focusGroup()
        }
        .padding(.leading, Tokens.Space.TV.margin.onTV)
        .padding(.top, CGFloat(423).onTV)
    }

    private var ground: Color { .white.opacity(snapshot.stage.isOver ? 0.14 : 0.16) }
}

private struct SwitchTile: View {
    let channel: OtherChannel
    let isFocused: Bool
    /// What it is filled with while it doesn't have the focus.
    let ground: Color
    @Environment(\.colors) private var colors

    private static let quiet = Color(.sRGB, red: 0xD0 / 255, green: 0xD4 / 255, blue: 0xDA / 255)
    private static let quietFocused = Color(.sRGB, red: 0x4A / 255, green: 0x4E / 255, blue: 0x56 / 255)

    var body: some View {
        HStack(spacing: CGFloat(10).onTV) {
            Avatar(address: channel.avatar, channel: channel.id, side: CGFloat(40).onTV)
            VStack(alignment: .leading, spacing: 0) {
                Text(channel.name)
                    .textStyle(Tokens.Text.TV.name)
                    .foregroundStyle(isFocused ? colors.onText : colors.onVideo)
                if let category = channel.category {
                    Text(category)
                        .textStyle(Tokens.Text.TV.detail)
                        .foregroundStyle(isFocused ? Self.quietFocused : Self.quiet)
                }
            }
            .lineLimit(1)
            .truncationMode(.tail)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.leading, CGFloat(8).onTV)
        .padding(.trailing, CGFloat(12).onTV)
        .frame(width: CGFloat(207).onTV, height: CGFloat(56).onTV)
        .background(isFocused ? colors.text : ground, in: RoundedRectangle(cornerRadius: CGFloat(14).onTV))
    }
}
