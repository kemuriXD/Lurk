import Foundation
import LurkShared

// Links the exported core the way an app does and reads it once. A type that Swift export cannot hand over still
// compiles, and only ends the program when it is read. Nothing here needs the network.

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

/// Only has to compile and link: calling it would ask the platform.
func masterUrl(_ core: apple.LurkCore, _ channel: Lurk.core.model.ChannelRef) async throws -> String? {
    switch try await core.resolve(channel: channel).sealedType() {
    case let .success(found): (found.value.value as? Lurk.playback.ResolvedStream)?.masterUrl
    case .failure: nil
    }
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

let core = apple.LurkCore(secureStore: nil)
let state = core.topLive().state.value
let platforms = state.platforms.map(describe)
core.close()

guard platforms.count == 2, platforms.allSatisfy({ $0.contains("loading") }), state.streams.isEmpty else {
    print("Unexpected first state: \(platforms)")
    exit(1)
}
print("Read from Swift: \(platforms)")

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
