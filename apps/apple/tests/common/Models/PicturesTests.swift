import Testing
import UIKit

@testable import LurkApple

@MainActor
struct PicturesTests {
    /// Answers with a picture of 400 x 200, and counts how often it was asked.
    private actor Server {
        private(set) var asked = 0
        var isDown = false

        func goDown(_ isDown: Bool) { self.isDown = isDown }

        func answer() async throws -> Data {
            asked += 1
            try await Task.sleep(for: .milliseconds(20))
            if isDown { throw URLError(.timedOut) }
            return await MainActor.run { plainPicture(width: 400, height: 200) }
        }
    }

    private let server = Server()
    private let address = URL(fileURLWithPath: "/pictures/a.jpg")

    private func pictures(now: @escaping () -> ContinuousClock.Instant = { .now }) -> Pictures {
        Pictures(now: now) { [server] _ in try await server.answer() }
    }

    @Test func oneAddressIsFetchedOnce() async {
        let pictures = pictures()
        async let first = pictures.load(address, pixels: 100)
        async let second = pictures.load(address, pixels: 100)
        let both = await [first, second]
        #expect(both.allSatisfy { $0 != nil })
        _ = await pictures.load(address, pixels: 100)
        #expect(await server.asked == 1)
        #expect(pictures.cached(address) != nil)
    }

    @Test func isMadeNoBiggerThanItIsShown() async throws {
        let picture = try #require(await pictures().load(address, pixels: 100))
        #expect(max(picture.size.width, picture.size.height) * picture.scale <= 100)
    }

    /// A card's picture is too small for the top of Spotlight. The bigger one then serves both.
    @Test func isMadeAgainWhereItIsShownBigger() async throws {
        let pictures = pictures()
        let small = try #require(await pictures.load(address, for: "a", pixels: 100))
        async let bigger = pictures.load(address, for: "a", pixels: 300)
        #expect(pictures.shown(address, for: "a") === small)
        #expect(try #require(await bigger).size.width == 300)
        #expect(await pictures.load(address, for: "a", pixels: 100)?.size.width == 300)
        #expect(await server.asked == 2)
    }

    /// The server has none bigger than 400.
    @Test func isNotAskedForAgainWhenThereIsNoneBigger() async throws {
        let pictures = pictures()
        #expect(try #require(await pictures.load(address, pixels: 1000)).size.width == 400)
        _ = await pictures.load(address, pixels: 2000)
        #expect(await server.asked == 1)
    }

    @Test func aFailedPictureIsAskedForAgain() async {
        let pictures = pictures()
        await server.goDown(true)
        #expect(await pictures.load(address, pixels: 100) == nil)
        await server.goDown(false)
        #expect(await pictures.load(address, pixels: 100) != nil)
        #expect(await server.asked == 2)
    }

    @Test func anOldPictureIsShownWhileItIsFetchedAgain() async {
        var now = ContinuousClock.now
        let pictures = pictures { now }
        _ = await pictures.load(address, pixels: 100)
        now += .seconds(6 * 60)
        #expect(pictures.cached(address) != nil)
        await server.goDown(true)
        #expect(await pictures.load(address, pixels: 100) != nil)
        #expect(await server.asked == 2)
    }

    private let next = URL(fileURLWithPath: "/pictures/a-later.jpg")

    @Test func aChannelKeepsItsPictureUntilTheNextHasArrived() async throws {
        let pictures = pictures()
        let first = try #require(await pictures.load(address, for: "a", pixels: 100))
        #expect(pictures.shown(next, for: "a") === first)
        await server.goDown(true)
        _ = await pictures.load(next, for: "a", pixels: 100)
        #expect(pictures.shown(next, for: "a") === first)
        await server.goDown(false)
        let second = try #require(await pictures.load(next, for: "a", pixels: 100))
        #expect(second !== first)
        #expect(pictures.shown(next, for: "a") === second)
    }

    @Test func anotherChannelIsShownNothingOfTheOldOne() async {
        let pictures = pictures()
        _ = await pictures.load(address, for: "a", pixels: 100)
        #expect(pictures.shown(next, for: "b") == nil)
        #expect(pictures.shown(next, for: nil) == nil)
    }

    @Test(arguments: [
        ("static-cdn.jtvnw.net", "/ttv-static/404_preview-440x248.jpg", false),
        ("static-cdn.jtvnw.net", "/previews-ttv/live_user_a-440x248.jpg", true),
        ("pictures.example", "/ttv-static/404_preview-440x248.jpg", true),
    ])
    func twitchsGreyStandInCountsAsNoPicture(host: String, path: String, isPicture: Bool) async throws {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [Redirecting.self]
        let session = URLSession(configuration: configuration)
        defer { session.invalidateAndCancel() }
        var asked = URLComponents()
        asked.scheme = "https"
        asked.host = host
        asked.path = "/first.jpg"
        asked.queryItems = [URLQueryItem(name: "to", value: path)]
        let address = try #require(asked.url)
        let pictures = Pictures { try await Pictures.download($0, over: session) }
        let picture = await pictures.load(address, for: "a", pixels: 100)
        #expect((picture != nil) == isPicture)
        #expect((pictures.cached(address) != nil) == isPicture)
    }
}

/// Sends a first request on to the path it names, as a picture host does for one it hasn't got.
private final class Redirecting: URLProtocol {
    override static func canInit(with request: URLRequest) -> Bool { true }
    override static func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        guard let url = request.url, var parts = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return }
        if let path = parts.queryItems?.first?.value {
            parts.path = path
            parts.queryItems = nil
            guard let target = parts.url,
                let moved = HTTPURLResponse(url: url, statusCode: 302, httpVersion: nil, headerFields: nil)
            else { return }
            client?.urlProtocol(self, wasRedirectedTo: URLRequest(url: target), redirectResponse: moved)
        } else {
            guard let found = HTTPURLResponse(url: url, statusCode: 200, httpVersion: nil, headerFields: nil) else {
                return
            }
            client?.urlProtocol(self, didReceive: found, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: Self.dot)
            client?.urlProtocolDidFinishLoading(self)
        }
    }

    /// One dot.
    private static let dot =
        Data(
            base64Encoded:
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="
        ) ?? Data()
}

@MainActor
func plainPicture(width: CGFloat, height: CGFloat, colour: UIColor = .darkGray) -> Data {
    let format = UIGraphicsImageRendererFormat()
    format.scale = 1
    let size = CGSize(width: width, height: height)
    return UIGraphicsImageRenderer(size: size, format: format).pngData { context in
        colour.setFill()
        context.fill(CGRect(origin: .zero, size: size))
    }
}
