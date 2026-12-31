import SwiftUI

/// Who is on: the name with its service and viewers, and the title under it.
struct TVWatchChannel: View {
    let channel: WatchedChannel
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(alignment: .top, spacing: CGFloat(12).onTV) {
            Avatar(address: channel.avatar, channel: channel.id, side: CGFloat(48).onTV)
                .padding(.top, CGFloat(1).onTV)
            VStack(alignment: .leading, spacing: CGFloat(3).onTV) {
                name.frame(height: CGFloat(27).onTV)
                Text(channel.title)
                    .textStyle(Tokens.Text.TV.watchingTitle)
                    .foregroundStyle(colors.onVideoQuiet)
                    .frame(height: CGFloat(20).onTV)
            }
            .lineLimit(1)
            .truncationMode(.tail)
            .frame(width: CGFloat(420).onTV, alignment: .leading)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(channel.spoken)
        .accessibilityIdentifier("channel")
    }

    /// A long name is cut before the viewers are.
    private var name: some View {
        HStack(spacing: CGFloat(9).onTV) {
            Text(channel.name).textStyle(Tokens.Text.TV.watching).foregroundStyle(colors.onVideo)
            PlatformBadge(service: channel.service, side: CGFloat(15).onTV)
            HStack(spacing: CGFloat(8).onTV) {
                LiveDot(moving: true, side: CGFloat(7).onTV)
                Text(channel.viewers)
                    .textStyle(TextToken(size: 14, weight: .medium, line: nil, tracking: 0))
                    .foregroundStyle(colors.textQuiet)
                    .fixedSize()
            }
        }
    }
}

/// How long the stream has run. The dot is grey once the picture isn't live.
struct TVWatchTime: View {
    let snapshot: WatchSnapshot
    @Environment(\.colors) private var colors

    private static let dot = CGFloat(9).onTV
    private static let text = TextToken(size: 15, weight: .medium, line: nil, tracking: 0)

    var body: some View {
        HStack(spacing: CGFloat(8).onTV) {
            if snapshot.isLive {
                LiveDot(moving: true, side: Self.dot)
            } else {
                Circle().fill(colors.textQuiet).frame(width: Self.dot, height: Self.dot).accessibilityHidden(true)
            }
            if let startedAt = snapshot.channel.startedAt {
                RunningTime(startedAt: startedAt, style: Self.text, isLive: snapshot.isLive)
                    .foregroundStyle(colors.onVideo)
            }
        }
        .padding(.leading, CGFloat(15).onTV)
        .padding(.trailing, CGFloat(17).onTV)
        .frame(height: CGFloat(34).onTV)
        .lurkGlass(in: Capsule(), over: .video)
    }
}
