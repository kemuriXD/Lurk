import ImageIO
import UIKit

/// The pictures of channels: fetched once for each address, made as small as they are shown, and kept in memory.
@MainActor
final class Pictures {
    private struct Kept {
        let picture: UIImage
        let at: ContinuousClock.Instant
        /// How big it was asked for.
        let pixels: CGFloat

        /// Whether it needn't be made again for this size: it is as big, or there is none bigger.
        func serves(_ wanted: CGFloat) -> Bool {
            wanted <= pixels || max(picture.size.width, picture.size.height) * picture.scale < pixels
        }
    }

    private struct Request: Hashable {
        let address: URL
        let pixels: CGFloat
    }

    /// The services change a live picture about this often.
    private static let fresh = Duration.seconds(5 * 60)

    private let kept = NSCache<NSURL, Box>()
    /// The address each channel's latest picture came from.
    private var latest: [String: URL] = [:]
    private var running: [Request: Task<UIImage?, Never>] = [:]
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

    /// What a row of `channel` shows for `address` before anything new has arrived.
    func shown(_ address: URL, for channel: String?) -> UIImage? {
        cached(address) ?? channel.flatMap { latest[$0] }.flatMap(cached)
    }

    /// The picture, its longer side no more than `pixels`. An old one stays when a new one can't be had.
    func load(_ address: URL, for channel: String? = nil, pixels: CGFloat) async -> UIImage? {
        let picture = await load(address, pixels: pixels)
        if picture != nil, let channel { latest[channel] = address }
        return picture
    }

    private func load(_ address: URL, pixels: CGFloat) async -> UIImage? {
        if let held = held(address, pixels: pixels) { return held }
        let request = Request(address: address, pixels: pixels)
        if let task = running[request] { return await task.value }
        let task = Task { [fetch] in
            guard let data = try? await fetch(address) else { return UIImage?.none }
            return await Self.decode(data, pixels: pixels)
        }
        running[request] = task
        let picture = await task.value
        running[request] = nil
        guard let picture else { return cached(address) }
        // A bigger one may have arrived first.
        if let held = held(address, pixels: pixels) { return held }
        let cost = Int(picture.size.width * picture.size.height * picture.scale * picture.scale) * 4
        kept.setObject(Box(Kept(picture: picture, at: now(), pixels: pixels)), forKey: address as NSURL, cost: cost)
        return picture
    }

    /// The picture, if it is fresh and big enough.
    private func held(_ address: URL, pixels: CGFloat) -> UIImage? {
        guard let held = kept.object(forKey: address as NSURL)?.kept, now() - held.at < Self.fresh,
            held.serves(pixels)
        else { return nil }
        return held.picture
    }

    nonisolated private static func decode(_ data: Data, pixels: CGFloat) async -> UIImage? {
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

    nonisolated static func download(_ address: URL, over session: URLSession = .shared) async throws -> Data {
        let (data, response) = try await session.data(from: address)
        if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
            throw URLError(.badServerResponse)
        }
        if isStandIn(response.url) { throw URLError(.resourceUnavailable) }
        return data
    }

    /// Twitch answers for a preview that doesn't exist with a redirect to a grey picture. Seen as a failure instead,
    /// the row keeps its own surface and nothing grey is cached.
    nonisolated private static func isStandIn(_ address: URL?) -> Bool {
        guard let address, address.host() == "static-cdn.jtvnw.net" else { return false }
        return address.path().contains("404_preview")
    }
}
