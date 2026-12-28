import LurkShared
import UIKit

@testable import LurkApple

/// The channels of the pictures of pages. No one has them.
@MainActor var channels: [Lurk.core.model.Stream] {
    [
        channel("PixelHarbor", kick: true, "Sandbox Worlds", 8400, 225),
        channel("MapleRoute", "Path of Embers", 8000, 232),
        channel("QuietComet", "Tank Arena", 7300, 436),
        channel("NorthOtter", "League of Towers", 6500, 62),
        channel("Driftwood7", "Harbour Village", 5400, 64),
        channel("TinLantern", "Vanguard Five", 5400, 345),
        channel("CopperFox", "Football 27", 4200, 226),
        channel("LowTide", "City Stories", 3900, 137),
        channel("Fernweh", "Just Chatting", 3800, 231),
        channel("SlateGull", kick: true, "Block Builders", 3700, 258),
        channel("PaperKite", "Just Chatting", 3600, 187),
        channel("OldMill", "Frontier Hunt", 3500, 245),
        channel("RustyAnchor", "Field Works", 3400, 185),
        channel("NightTram", "Night Drive", 3200, 154),
        channel("CloudBerry", "Tank Arena", 3100, 436),
        channel("WoodPigeon", "Slow Travel", 3000, 62),
        channel("SaltLamp", "Sandbox Worlds", 2900, 12),
    ]
}

func channel(
    _ name: String, kick: Bool = false, _ category: String, _ viewers: Int64, _ minutes: Int,
    title: String = "Building a lighthouse, block by block", startedAt: Date? = nil
) -> Lurk.core.model.Stream {
    let hasFace = name != "NorthOtter"
    return sampleStream(
        name, kick: kick, title: title, category: category, viewers: viewers,
        picture: "https://pictures.example/\(name).png",
        startedAt: startedAt ?? RunningTime.stillAt.addingTimeInterval(TimeInterval(-60 * minutes)),
        avatar: hasFace ? "https://pictures.example/face/\(name).png" : nil
    )
}

/// Fetched before a page is shown, so that no picture of a page depends on when they arrive.
@MainActor
func pictures(of channels: [Lurk.core.model.Stream]) async -> Pictures {
    let hues = Dictionary(
        channels.enumerated().map { ($1.displayName, CGFloat($0) / CGFloat(channels.count)) },
        uniquingKeysWith: { first, _ in first }
    )
    let kept = Pictures { address in
        let hue = hues[address.deletingPathExtension().lastPathComponent] ?? 0
        let light: CGFloat = address.path().contains("/face/") ? 0.7 : 0.45
        return await plainPicture(
            width: 376, height: 212, colour: UIColor(hue: hue, saturation: 0.45, brightness: light, alpha: 1)
        )
    }
    for address in channels.flatMap({ [$0.thumbnailUrl, $0.avatarUrl] }) {
        if let address = address.flatMap(URL.init(string:)) { _ = await kept.load(address, pixels: 376) }
    }
    return kept
}
