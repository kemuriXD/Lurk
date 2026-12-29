import Foundation
import LurkShared

@testable import LurkApple

/// A live channel that no one has, for tests.
func sampleStream(
    _ name: String = "PixelHarbor", kick: Bool = false, title: String = "Building a lighthouse, block by block",
    category: String? = "Sandbox Worlds", viewers: Int64 = 8400, picture: String? = nil,
    startedAt: Date? = nil, avatar: String? = nil
) -> Lurk.core.model.Stream {
    Lurk.core.model.Stream(
        channel: Lurk.core.model.ChannelRef(platform: kick ? .KICK : .TWITCH, login: name.lowercased()),
        channelId: "", displayName: name, title: title,
        category: category.map {
            Lurk.core.model.Category(platform: kick ? .KICK : .TWITCH, id: "0", name: $0, boxArtUrl: nil, viewers: nil)
        },
        viewers: viewers, startedAt: startedAt.map(instant), thumbnailUrl: picture, avatarUrl: avatar,
        tags: [], language: nil
    )
}

private func instant(_ date: Date) -> ExportedKotlinPackages.kotlin.time.Instant {
    let millis = Int64((date.timeIntervalSince1970 * 1000).rounded())
    return ExportedKotlinPackages.kotlin.time.Instant.Companion.shared.fromEpochMilliseconds(epochMilliseconds: millis)
}
