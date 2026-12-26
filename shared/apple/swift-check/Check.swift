import Foundation
import KotlinRuntime
import LurkShared
import ObjectiveC

// Links the exported core the way an app does and reads it once. A type that Swift export cannot hand over still
// compiles, and only ends the program when it is read. The network is answered here, so nothing leaves the machine.

typealias Lurk = ExportedKotlinPackages.io.github.kemurixd.lurk

func describe(_ platform: Lurk.feature.browse.TopLivePlatform) -> String {
    let slice = switch platform.slice.sealedType() {
    case .loading: "loading"
    case .notSignedIn: "not signed in"
    case .loaded: "loaded"
    case let .failed(failed): "failed: \(failed.value.error)"
    }
    let more = platform.loadMoreError.map { "\($0)" } ?? "none"
    return "\(platform.platform) \(slice), next page error: \(more), retrying: \(platform.retrying)"
}

func describe(_ page: Lurk.feature.browse.LivePage) -> String {
    switch page.sealedType() {
    case .loading: "loading"
    case .offline: "offline"
    case let .channels(page): "channels, not responding: \(name(page.value.notResponding))"
    case let .quiet(page): "quiet on \(name(page.value.on)), instead: \(name(page.value.instead))"
    case let .notResponding(page): "not responding: \(name(page.value.platform))"
    }
}

func name(_ platform: Lurk.core.model.Platform?) -> String { platform?.description ?? "none" }

func describe(_ state: Lurk.feature.browse.SpotlightUiState) -> String {
    let rows = state.rows.map { "\($0.id) \($0.category ?? "all") \($0.streams.count) \($0.loading)" }
    return "\(describe(state.page)), picked: \(state.picked?.displayName ?? "none"), rows: \(rows)"
}

func describe(_ state: Lurk.feature.player.WatchUiState) -> String {
    let flags = [
        "buffering": state.buffering, "controls": state.controls, "live": state.live,
        "backToLive": state.backToLive, "switching": state.switching,
    ].filter(\.value).keys.sorted()
    return "\(state.stream?.title ?? "nothing") \(state.view) \(flags) \(state.switchTo.count)"
}

/// Stops the program with [message] unless [met].
func expect(_ met: Bool, _ message: @autoclosure () -> String) {
    guard !met else { return }
    print(message())
    exit(1)
}

/// Lets the main thread work, where the shared controller runs, until [done] or ten seconds have passed.
func wait(until done: () -> Bool) {
    let end = Date(timeIntervalSinceNow: 10)
    while !done(), Date() < end { RunLoop.main.run(until: Date(timeIntervalSinceNow: 0.01)) }
}

/// Answers every request of the core: one live Kick channel with its playlists, and nothing else.
final class Answers: URLProtocol {
    static let master = "https://playback.example/master.m3u8"
    static let media = "https://playback.example/video.m3u8"
    private static let channel =
        #"{"id":1000001,"slug":"somechannel","playback_url":"\#(master)","livestream":{"is_live":true}}"#

    override class func canInit(with _: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let url = request.url!
        let text: String? = switch url.absoluteString {
        case Self.master: "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000000\nvideo.m3u8\n"
        case Self.media: "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:2.000,live\n1.ts\n"
        default: url.path.lowercased().hasSuffix("/channels/somechannel") ? Self.channel : nil
        }
        let reply = HTTPURLResponse(
            url: url, statusCode: text == nil ? 404 : 200, httpVersion: "HTTP/1.1",
            headerFields: ["Content-Type": url.pathExtension == "m3u8" ? "text/plain" : "application/json"]
        )!
        client?.urlProtocol(self, didReceive: reply, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data((text ?? "{}").utf8))
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}

    /// From now on, for every session that is made from the default configuration.
    static func takeOver() {
        let kind: AnyClass = URLSessionConfiguration.self
        method_exchangeImplementations(
            class_getClassMethod(kind, NSSelectorFromString("defaultSessionConfiguration"))!,
            class_getClassMethod(kind, #selector(URLSessionConfiguration.answered))!
        )
    }
}

extension URLSessionConfiguration {
    @objc class func answered() -> URLSessionConfiguration {
        // The implementations are swapped, so this is the system's own.
        let configuration = answered()
        configuration.protocolClasses = [Answers.self]
        return configuration
    }
}

/// A player as the apps write it, without the video.
final class Player: KotlinBase, apple.ApplePlayer {
    private(set) var calls: [String] = []
    private(set) var id: Int32 = 0
    private(set) var address = ""

    func load(id: Int32, address: String, play: Bool, behindLive: Double?) {
        self.id = id
        self.address = address
        calls.append("load \(play) \(behindLive.map { "\($0)" } ?? "nil")")
    }

    func play() { calls.append("play") }
    func pause() { calls.append("pause") }
    func seekToLive() { calls.append("seekToLive") }
    func setBehindLive(seconds: Double?) { calls.append("behind \(seconds.map { "\($0)" } ?? "nil")") }
    func unload() { calls.append("unload") }
}

/// Remembers an object from Kotlin without keeping it.
final class Handed {
    weak var object: AnyObject?
    init(_ object: AnyObject) { self.object = object }
}

/// How many of 200 objects from Kotlin are still in memory once Swift has let go of them. Kotlin only cleans up when
/// new things pile up, so this makes long texts until all are gone or it gives up.
func kept(_ make: (_ n: Int32) -> AnyObject) -> Int {
    let channel = Lurk.core.model.ChannelRef(platform: .TWITCH, login: String(repeating: "a", count: 16000))
    let handed = (0 ..< 200).map { n in autoreleasepool { Handed(make(n)) } }
    for _ in 0 ..< 50 where handed.contains(where: { $0.object != nil }) {
        for _ in 0 ..< 100 { autoreleasepool { _ = channel.description } }
    }
    return handed.count { $0.object != nil }
}

typealias Outcome = Lurk.core.common.Outcome

typealias Texts = Lurk.feature.common

Answers.takeOver()

let core = apple.LurkCore(tv: true, secureStore: nil)
let state = core.topLive().state.value
let platforms = state.platforms.map(describe)
expect(
    platforms.count == 2 && platforms.allSatisfy { $0.contains("loading") } && state.streams.isEmpty,
    "Unexpected first state: \(platforms)"
)
expect(describe(state.page) == "loading", "Unexpected first page: \(describe(state.page))")
let spotlight = describe(core.spotlight().state.value)
expect(spotlight.hasPrefix("loading, picked: none"), "Unexpected first spotlight: \(spotlight)")
print("Read from Swift: \(platforms), \(spotlight)")

// Every case can be told apart, with what it carries.
typealias Page = Lurk.feature.browse.LivePage
let pages = [
    Page.Offline.shared, Page.Channels(notResponding: .KICK), Page.Quiet(on: .TWITCH, instead: nil),
    Page.NotResponding(platform: nil),
].map(describe)
expect(
    pages == ["offline", "channels, not responding: KICK", "quiet on TWITCH, instead: none", "not responding: none"],
    "Unexpected pages: \(pages)"
)

let stream = Lurk.core.model.Stream(
    channel: Lurk.core.model.ChannelRef(platform: .KICK, login: "SomeChannel"), channelId: "", displayName: "Some Channel",
    title: "A title", category: nil, viewers: 8400,
    startedAt: ExportedKotlinPackages.kotlin.time.Instant.Companion.shared.fromEpochMilliseconds(epochMilliseconds: 0),
    thumbnailUrl: nil, avatarUrl: nil, tags: [], language: nil
)
let started = stream.startedAt!.toEpochMilliseconds()
let texts = [
    Texts.getKey(stream), Texts.formatViewers(count: stream.viewers), Texts.spokenViewers(count: stream.viewers),
    Texts.formatRunningTime(startedAtMillis: started, nowMillis: 13_572_000),
    Texts.formatRunningTimeShort(startedAtMillis: started, nowMillis: 13_572_000),
    "\(Texts.startsFresh(awayMillis: 1_800_000, playing: false))",
    "\(Texts.Features.shared.ready(feature: .SIGN_IN))",
    "\(Texts.tvBack(layerOpen: false, watching: true, onFirstRow: true, onRail: false))",
]
expect(
    texts == ["KICK:somechannel", "8.4K", "8,400 viewers", "3:46:12", "3:46", "true", "false", "LEAVE_STREAM"],
    "Unexpected texts: \(texts)"
)
print("Texts and rules: \(texts)")

/// Watches a stream with a player written in Swift, and returns it to see whether anything still holds it.
func watchOnce() -> Handed {
    let player = Player()
    let engine = core.player
    let watch = core.watch()
    engine.attach(player: player)
    expect(describe(watch.state.value) == "nothing STARTING [\"controls\"] 0", "First: \(describe(watch.state.value))")

    watch.onIntent(intent: Lurk.feature.player.WatchIntent.Open(stream: stream))
    wait { !player.calls.isEmpty }
    expect(player.calls == ["load true nil"], "Expected a load: \(player.calls), \(describe(watch.state.value))")
    expect(player.address == "lurkhls://playback.example/master.m3u8", "Not an address for the loader")

    // What the resource loader does, on whatever thread it is asked.
    var playlist: String??
    Task { @MainActor in playlist = try? await engine.playlist(id: player.id, address: player.address) }
    wait { playlist != nil }
    expect(playlist??.contains("\nlurkhls://playback.example/video.m3u8") == true, "Not the playlist: \(playlist as Any)")

    engine.onState(id: player.id, state: .PLAYING)
    engine.onPlayhead(id: player.id, epochMillis: 1_700_000_000_000)
    engine.onDelay(id: player.id, seconds: 8.5)
    let delay = engine.stats.value?.latency?.inWholeMilliseconds
    expect(delay == 8500, "Unexpected delay: \(delay as Any)")
    wait { watch.state.value.view == .PLAYING }
    let playing = describe(watch.state.value)
    expect(playing == "A title PLAYING [\"controls\", \"live\"] 0", "Playing: \(playing)")

    watch.onIntent(intent: Lurk.feature.player.WatchIntent.PlayPause.shared)
    wait { player.calls.count > 1 }
    engine.onState(id: player.id, state: .PAUSED)
    wait { watch.state.value.view == .PAUSED }
    let paused = describe(watch.state.value)
    expect(paused == "A title PAUSED [\"backToLive\", \"controls\"] 0", "Paused: \(paused)")

    core.close()
    expect(player.calls == ["load true nil", "pause", "unload"], "Unexpected calls: \(player.calls)")
    print("Watched from Swift: \(player.calls)")
    return Handed(player)
}

let player = autoreleasepool(invoking: watchOnce)


// A copy is made in Kotlin and handed over like any other result.
let held = Outcome.Success(value: "still here").copy(value: "still here")
let keptResults = kept { n in Outcome.Success(value: "\(n)").copy(value: "\(n)") }
let keptErrors = kept { n in Outcome.Failure(error: Lurk.core.common.LurkError.Http(code: n)).error }
guard keptResults == 0, keptErrors == 0 else {
    print("Still in memory after Swift let go: \(keptResults) of 200 results, \(keptErrors) of 200 errors")
    exit(1)
}
guard held.value as? String == "still here" else {
    print("A result that Swift still holds is gone")
    exit(1)
}
print("Results and errors leave memory once Swift lets go")
// By now Kotlin has cleaned up as well.
expect(player.object == nil, "The closed core still holds the player")
print("The player is released once the core is closed")
