import LurkShared

/// The shared core's own types, such as `Lurk.core.model.Stream`.
typealias Lurk = ExportedKotlinPackages.io.github.kemurixd.lurk

/// What an app makes once when it starts and keeps until it ends.
@MainActor
final class Core {
    let shared: apple.LurkCore

    /// `tv` is true on Apple TV: channels keep their places there, and the controls stay longer.
    init(tv: Bool) {
        shared = apple.LurkCore(tv: tv, secureStore: nil)
    }
}
