import Testing
import UIKit

@testable import LurkApple

/// Hands out the same picture for every address and counts.
actor EmoteServer {
    private(set) var asked: [String] = []
    private var isDown = false
    private let file: Data

    init(_ file: Data) {
        self.file = file
    }

    func goDown(_ isDown: Bool) { self.isDown = isDown }

    func answer(_ url: URL) throws -> Data {
        asked.append(url.lastPathComponent)
        if isDown { throw URLError(.timedOut) }
        return file
    }
}

/// A folder of its own for each test.
final class OwnFolder {
    let url = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)

    deinit { try? FileManager.default.removeItem(at: url) }

    var files: [String] { (try? FileManager.default.contentsOfDirectory(atPath: url.path)) ?? [] }
}

@MainActor
struct EmoteStoreTests {
    private let folder = OwnFolder()
    private let server: EmoteServer
    private let sheetBytes: Int

    init() throws {
        let gif = try EmoteSamples.gif([0xFF0000, 0x00FF00], seconds: [0.1, 0.1], width: 50, height: 50)
        server = EmoteServer(gif)
        sheetBytes = try #require(EmoteReader.sheet(gif, pixels: 50)).bytes
    }

    private func files(limit: Int = 1 << 20) -> EmoteFiles {
        EmoteFiles(folder: folder.url, limit: limit) { [server] in try await server.answer($0) }
    }

    private func key(_ name: String, _ effects: EmoteEffects = []) -> EmoteKey {
        EmoteKey(address: "https://emotes.example/\(name)", pixels: 50, effects: effects)
    }

    private func clock(limit: Int = 96 << 20, waits: [Duration] = [.milliseconds(20)]) -> (EmoteClock, EmoteStore) {
        let store = EmoteStore(files: files(), limit: limit, waits: waits)
        return (EmoteClock(store: store, reduceMotion: false), store)
    }

    private func layer(_ key: EmoteKey, _ effects: EmoteEffects = [], on clock: EmoteClock) -> EmoteLayer {
        let layer = EmoteLayer()
        layer.show(key, effects, at: CGRect(x: 0, y: 0, width: 28, height: 28), clock: clock)
        return layer
    }

    // MARK: Files

    @Test func aFileIsFetchedOnceAndStaysOnDisk() async throws {
        let first = files()
        async let one = first.data(at: key("a").address)
        async let two = first.data(at: key("a").address)
        #expect(try await one == two)
        _ = try await files().data(at: key("a").address)
        #expect(await server.asked == ["a"])
        #expect(folder.files.count == 1)
        #expect(folder.files.allSatisfy { !$0.contains("a.") && $0.count == 64 })
    }

    @Test func theFilesNotUsedForLongestGoFirst() async throws {
        let size = try await files().data(at: key("a").address).count
        let files = files(limit: size * 3 + size / 2)
        for name in ["b", "c", "a", "d"] {
            _ = try await files.data(at: key(name).address)
            try await Task.sleep(for: .milliseconds(20))
        }
        #expect(folder.files.count == 3)
        for name in ["a", "c", "d"] { _ = try await files.data(at: key(name).address) }
        #expect(await server.asked == ["a", "b", "c", "d"])
    }

    @Test func onlySecureAddressesAreAsked() async {
        await #expect(throws: URLError.self) { try await files().data(at: "http://emotes.example/a") }
        await #expect(throws: URLError.self) { try await files().data(at: "") }
        #expect(await server.asked.isEmpty)
    }

    @Test func aFileThatIsTooBigIsNotTakenIn() async throws {
        let url = folder.url.appendingPathExtension("big")
        try Data(repeating: 1, count: 300_000).write(to: url)
        defer { try? FileManager.default.removeItem(at: url) }
        #expect(try await CappedDownload.data(from: url).count == 300_000)
        await #expect(throws: URLError.self) { try await CappedDownload.data(from: url, most: 100_000) }
    }

    // MARK: Sheets

    @Test func equalEmotesShareOneSheet() async {
        let (clock, store) = clock()
        let layers = (0..<5).map { _ in layer(key("a"), on: clock) }
        await settle { layers.allSatisfy { $0.contents != nil } }
        #expect(layers.allSatisfy { $0.contents as AnyObject === layers[0].contents as AnyObject })
        #expect(store.bytes == sheetBytes)
        #expect(await server.asked == ["a"])
    }

    @Test func theOnesNotShownForLongestGoFirst() async {
        let (clock, store) = clock(limit: sheetBytes * 3)
        let stays = layer(key("a"), on: clock)
        await settle { stays.contents != nil }
        let other = EmoteLayer()
        for name in ["b", "c", "d", "e"] {
            other.show(key(name), [], at: .zero, clock: clock)
            await settle { other.contents != nil }
        }
        #expect(store.bytes <= sheetBytes * 3)
        #expect(store.sheet(key("a")) != nil, "It is on screen")
        #expect(store.sheet(key("e")) != nil)
        #expect(store.sheet(key("b")) == nil)
    }

    @Test func oneThatHasGoneByIsNotMade() async {
        let (clock, store) = clock()
        layer(key("a"), on: clock).clear()
        await settle(for: 0.3)
        #expect(store.bytes == 0)
    }

    @Test func itIsTriedAgainWhileItIsOnScreen() async {
        await server.goDown(true)
        let (clock, _) = clock(waits: [.milliseconds(30), .milliseconds(200)])
        let layer = layer(key("a"), on: clock)
        await settle(for: 0.1)
        #expect(layer.contents == nil)
        await server.goDown(false)
        await settle { layer.contents != nil }
        #expect(layer.contents != nil)
    }

    @Test func aSpoiltFileIsNotKept() async {
        let bad = EmoteServer(Data("nothing".utf8))
        let store = EmoteStore(
            files: EmoteFiles(folder: folder.url) { try await bad.answer($0) }, waits: [.milliseconds(10)])
        let clock = EmoteClock(store: store, reduceMotion: false)
        let first = layer(key("a"), on: clock)
        await settle(for: 0.3)
        #expect(folder.files.isEmpty)
        #expect(await bad.asked.count == 2)
        // Somebody who writes it again and again doesn't make us fetch it again and again.
        first.clear()
        _ = layer(key("a"), on: clock)
        await settle(for: 0.2)
        #expect(await bad.asked.count == 2)
    }

    // MARK: The clock

    @Test func movesAllEqualEmotesTogether() async {
        let (clock, _) = clock()
        let layers = (0..<3).map { _ in layer(key("a"), on: clock) }
        await settle { layers[0].contents != nil }
        clock.pause(.still, true)
        clock.move(to: 0.05)
        let first = layers.map(\.contentsRect)
        clock.move(to: 0.15)
        let second = layers.map(\.contentsRect)
        #expect(Set(first).count == 1 && Set(second).count == 1)
        #expect(first != second)
        // One that comes now doesn't begin from the start.
        #expect(layer(key("a"), on: clock).contentsRect == second[0])
    }

    @Test func runsOnlyWhileSomethingMovesAndSomebodyLooks() async {
        let (clock, _) = clock()
        #expect(!clock.isRunning)
        let layer = layer(key("a"), on: clock)
        #expect(!clock.isRunning, "Nothing to move yet")
        await settle { layer.contents != nil }
        #expect(clock.isRunning)
        for reason in [EmoteClock.Pause.background, .hidden, .lessMotion, .still] {
            clock.pause(reason, true)
            #expect(!clock.isRunning)
            clock.pause(reason, false)
            #expect(clock.isRunning)
        }
        NotificationCenter.default.post(name: UIApplication.didEnterBackgroundNotification, object: nil)
        #expect(!clock.isRunning)
        NotificationCenter.default.post(name: UIApplication.willEnterForegroundNotification, object: nil)
        #expect(clock.isRunning)
        layer.clear()
        #expect(!clock.isRunning)
        #expect(clock.isEmpty)
    }

    @Test func withLessMotionTheFirstPictureStands() async {
        let (clock, _) = clock()
        let layer = layer(key("a"), .shake, on: clock)
        await settle { layer.contents != nil }
        let first = layer.contentsRect
        clock.move(to: 0.15)
        #expect(layer.contentsRect != first)
        clock.pause(.lessMotion, true)
        #expect(layer.contentsRect == first)
        #expect(CATransform3DIsIdentity(layer.transform))
    }

    @Test func aStillEmoteThatShakesKeepsTheClockGoing() async {
        let (clock, _) = clock()
        let layer = layer(key("a", .still), .shake, on: clock)
        #expect(clock.isRunning)
        clock.pause(.still, true)
        clock.move(to: 0.04)
        #expect(!CATransform3DIsIdentity(layer.transform))
    }
}
