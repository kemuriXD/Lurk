import ImageIO
import UIKit

/// The pictures of channels: fetched once for each address, made as small as they are shown, and kept in memory.
@MainActor
final class Pictures {
    private struct Kept {
        let picture: UIImage
        let at: ContinuousClock.Instant
    }

    /// The services change a live picture about this often.
    private static let fresh = Duration.seconds(5 * 60)

    private let kept = NSCache<NSURL, Box>()
    private var running: [URL: Task<UIImage?, Never>] = [:]
    private let now: () -> ContinuousClock.Instant
    private let fetch: @Sendable (URL) async throws -> Data

    private final class Box {
        let kept: Kept

        init(_ kept: Kept) {
            self.kept = kept
        }
    }

    nonisolated init(
        now: @escaping () -> ContinuousClock.Instant = { .now },
        fetch: @escaping @Sendable (URL) async throws -> Data = { try await Pictures.download($0) }
    ) {
        self.now = now
        self.fetch = fetch
        kept.totalCostLimit = 40 * 1024 * 1024
    }

    /// The picture as last fetched, however old.
    func cached(_ address: URL) -> UIImage? {
        kept.object(forKey: address as NSURL)?.kept.picture
    }

    /// The picture, its longer side no more than `pixels`. An old one stays when a new one can't be had.
    func load(_ address: URL, pixels: CGFloat) async -> UIImage? {
        if let held = kept.object(forKey: address as NSURL)?.kept, now() - held.at < Self.fresh {
            return held.picture
        }
        if let task = running[address] { return await task.value }
        let task = Task { [fetch] in
            guard let data = try? await fetch(address) else { return UIImage?.none }
            return await Self.decode(data, pixels: pixels)
        }
        running[address] = task
        let picture = await task.value
        running[address] = nil
        guard let picture else { return cached(address) }
        let cost = Int(picture.size.width * picture.size.height * picture.scale * picture.scale) * 4
        kept.setObject(Box(Kept(picture: picture, at: now())), forKey: address as NSURL, cost: cost)
        return picture
    }

    private nonisolated static func decode(_ data: Data, pixels: CGFloat) async -> UIImage? {
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: pixels,
        ]
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
            let small = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
        else { return nil }
        return UIImage(cgImage: small)
    }

    nonisolated static func download(_ address: URL) async throws -> Data {
        let (data, response) = try await URLSession.shared.data(from: address)
        if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
            throw URLError(.badServerResponse)
        }
        return data
    }
}
