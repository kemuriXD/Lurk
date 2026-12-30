import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// When the opening starts, and that it goes by the time of the frames.
@MainActor
struct OpeningTimeTests {
    private let time = OpeningTime()

    @Test func startsWithTheSecondFrameWhenThatIsOnTime() {
        time.frame(at: 10)
        time.frame(at: 10.016)
        #expect(time.seconds == 0)
        time.frame(at: 10.032)
        #expect(abs(time.seconds - 0.016) < 0.0001)
    }

    @Test func waitsForALateFrameToPass() {
        for now in [10, 10.15, 10.166] { time.frame(at: now) }
        #expect(time.seconds == 0)
        time.frame(at: 10.266)
        #expect(abs(time.seconds - 0.1) < 0.0001)
    }

    @Test func aDeviceThatIsAlwaysLateGetsItsOpeningAllTheSame() {
        for now in [10, 10.1, 10.2, 10.3, 10.4] { time.frame(at: now) }
        #expect(time.seconds == 0)
        time.frame(at: 10.5)
        #expect(abs(time.seconds - 0.1) < 0.0001)
    }
}

/// The opening on a page in one colour, with frames that the test sends.
@MainActor
struct OpeningTests {
    @MainActor
    private final class Frames {
        private var frame: ((Double) -> Void)?
        private(set) var ends = 0
        var isRunning: Bool { frame != nil }

        func view(still: Bool) -> some View {
            let source = ScreenFrames { [self] frame in
                self.frame = frame
                return { self.frame = nil }
            }
            return OpeningPlay(isStill: still, frames: source) { self.ends += 1 }
        }

        /// Two frames until it starts, then one at `seconds`.
        func start() {
            frame?(0)
            frame?(0.016)
        }

        func at(_ seconds: Double) { frame?(0.016 + seconds) }
    }

    private static let background = Dot(0x0E, 0x0F, 0x11)
    private static let letter = Dot(0xF4, 0xF5, 0xF7)
    private static let face = Dot(0x4F, 0xD1, 0xDE)
    private static let page = Dot(0xFF, 0, 0xFF)
    private static let size = CGSize(width: 400, height: 800)

    private func window(_ view: some View) throws -> UIWindow {
        let window = try testWindow()
        window.frame = CGRect(origin: .zero, size: Self.size)
        let page = ZStack {
            Color(.sRGB, red: 1, green: 0, blue: 1)
            view
        }
        let host = UIHostingController(rootView: page.lurkTheme())
        host.safeAreaRegions = []
        window.rootViewController = host
        window.isHidden = false
        window.layoutIfNeeded()
        return window
    }

    private func dots(at seconds: Double) async throws -> Dots {
        try await dots(OpeningFrame(pose: OpeningPose(at: seconds)))
    }

    private func dots(_ view: some View) async throws -> Dots {
        let window = try window(view)
        defer { window.isHidden = true }
        await settle(for: 0.2)
        return try Dots(window.picture(scale: 1))
    }

    @Test func startsOnAnEmptyScreen() async throws {
        #expect(try await dots(at: 0).all { $0 == Self.background })
    }

    @Test func theLogoStandsInTheMiddleOrAsMuchHigherAsDrawn() async throws {
        let letter = try #require(try await dots(at: 0.96).box(of: Self.letter))
        #expect(abs(letter.midX - Self.size.width / 2) <= 1)
        #expect(abs(letter.midY - (Self.size.height / 2 - Opening.raise)) <= 1)
        #expect(abs(letter.height - 118.33 * Geist.pointsPerUnit) <= 2)
    }

    /// Not even as a line around the pupil.
    @Test(arguments: [0.96, 1.1, 1.152, 1.2, 1.244]) func nothingOfThePageIsSeenBeforeTheLogoIsDark(
        seconds: Double
    ) async throws {
        #expect(!(try await dots(at: seconds).any(\.hasSomeOfThePage)))
    }

    @Test func thePageFadesInThroughThePupilAndIsEverywhereAtTheEnd() async throws {
        let half = try await dots(at: 1.305)
        #expect(!half.any { $0 == Self.page })
        let faint = try #require(half.box(of: Dot(0x87, 0x08, 0x88)))
        #expect(faint.width > 40 * Geist.pointsPerUnit)
        #expect(half.any { $0 == Self.background })
        let full = try await dots(at: 1.365)
        let seen = try #require(full.box(of: Self.page))
        #expect(seen.width > faint.width)
        #expect(full.any { $0 == Self.background })
        #expect(try await dots(at: OpeningPose.length).all { $0 == Self.page })
    }

    @Test func endsWithTheMovementAndNotBefore() async throws {
        let frames = Frames()
        let window = try window(frames.view(still: false))
        defer { window.isHidden = true }
        await settle(until: { frames.isRunning })
        frames.start()
        frames.at(1.44)
        #expect(frames.ends == 0)
        frames.at(1.451)
        #expect(frames.ends == 1)
        #expect(!frames.isRunning)
    }

    @Test func withLessMovementTheFinishedLogoStandsStillForAMoment() async throws {
        let frames = Frames()
        let window = try window(frames.view(still: true))
        defer { window.isHidden = true }
        await settle(until: { frames.isRunning })
        await settle(until: { (try? Dots(window.picture(scale: 1)))?.any { $0 == Self.letter } == true }, for: 20)
        let first = try Dots(window.picture(scale: 1))
        #expect(first.any { $0 == Self.letter })
        #expect(first.any { $0 == Self.face })
        frames.start()
        frames.at(0.49)
        await settle(for: 0.1)
        #expect(try Dots(window.picture(scale: 1)).all == first.all)
        #expect(frames.ends == 0)
        frames.at(0.501)
        #expect(frames.ends == 1)
    }

    /// Nothing may be in it that isn't in the first frame, so it is only the background.
    @Test func theSystemsOpeningPictureIsEmpty() throws {
        let launch = try #require(Bundle.main.object(forInfoDictionaryKey: "UILaunchScreen") as? [String: String])
        #expect(launch == ["UIColorName": "LaunchBackground"])
        let colour = try #require(UIColor(named: "LaunchBackground"))
        #expect(colour.cgColor.components?.prefix(3).map { ($0 * 255).rounded() } == [0x0E, 0x0F, 0x11])
    }
}

private struct Dot: Equatable {
    let red: UInt8
    let green: UInt8
    let blue: UInt8

    init(_ red: UInt8, _ green: UInt8, _ blue: UInt8) {
        self.red = red
        self.green = green
        self.blue = blue
    }

    /// The page has more red than green, and nothing in the logo has. Its edges are off by up to 5.
    var hasSomeOfThePage: Bool { Int(red) > Int(green) + 10 }

    static func == (one: Dot, other: Dot) -> Bool {
        abs(Int(one.red) - Int(other.red)) <= 2 && abs(Int(one.green) - Int(other.green)) <= 2
            && abs(Int(one.blue) - Int(other.blue)) <= 2
    }
}

private struct Dots {
    let all: [Dot]
    private let width: Int

    init(_ picture: UIImage) throws {
        let image = try #require(picture.cgImage)
        width = image.width
        var bytes = [UInt8](repeating: 0, count: image.width * image.height * 4)
        let space = try #require(CGColorSpace(name: CGColorSpace.sRGB))
        let context = try #require(
            CGContext(
                data: &bytes, width: image.width, height: image.height, bitsPerComponent: 8,
                bytesPerRow: image.width * 4, space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            )
        )
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        all = stride(from: 0, to: bytes.count, by: 4).map { Dot(bytes[$0], bytes[$0 + 1], bytes[$0 + 2]) }
    }

    func any(_ isWanted: (Dot) -> Bool) -> Bool { all.contains(where: isWanted) }
    func all(_ isWanted: (Dot) -> Bool) -> Bool { all.allSatisfy(isWanted) }

    func box(of colour: Dot) -> CGRect? {
        let places = all.indices.filter { all[$0] == colour }
        let across = places.map { $0 % width }
        guard let first = places.first, let last = places.last, let left = across.min(), let right = across.max()
        else { return nil }
        return CGRect(x: left, y: first / width, width: right - left + 1, height: last / width - first / width + 1)
    }
}
