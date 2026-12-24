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

let core = apple.LurkCore(secureStore: nil)
let state = core.topLive().state.value
let platforms = state.platforms.map(describe)
core.close()

guard platforms.count == 2, platforms.allSatisfy({ $0.contains("loading") }), state.streams.isEmpty else {
    print("Unexpected first state: \(platforms)")
    exit(1)
}
print("Read from Swift: \(platforms)")
