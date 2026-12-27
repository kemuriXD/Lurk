import SwiftUI

/// Whose stream it is, under the video.
struct ChannelBar: View {
    let channel: WatchedChannel
    /// Nobody is watching any more.
    let isOver: Bool
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 14) {
                Picture(address: channel.avatar, channel: "avatar \(channel.id)")
                    .frame(width: 44, height: 44)
                    .clipShape(Circle())
                about
                follow
            }
            .padding(.horizontal, Tokens.Space.Phone.margin)
            .frame(minHeight: 84)
            colors.surfaceHigh.frame(height: 1)
        }
    }

    private var about: some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 10) {
                HStack(spacing: 6) {
                    Text(channel.name).textStyle(Tokens.Text.Phone.name).foregroundStyle(colors.text)
                    PlatformBadge(service: channel.service, side: 15)
                }
                if !isOver {
                    HStack(spacing: 8) {
                        LiveDot(moving: true)
                        Text(channel.viewers).textStyle(Tokens.Text.Phone.number).fixedSize()
                    }
                    .foregroundStyle(colors.textQuiet)
                }
            }
            Text(channel.title).textStyle(Tokens.Text.Phone.detail).foregroundStyle(colors.textQuiet)
        }
        .lineLimit(1)
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(isOver ? channel.spokenWhenOver : channel.spoken)
        .reads(.channel)
    }

    private var follow: some View {
        Button {
        } label: {
            Icon(name: .heart, side: 20)
                .foregroundStyle(colors.text)
                .frame(width: 52, height: 48)
                .background(colors.surface, in: RoundedRectangle(cornerRadius: 24))
        }
        .buttonStyle(PressedStyle())
        .accessibilityLabel("Follow")
        .later(.follow)
        .reads(.follow)
    }
}
