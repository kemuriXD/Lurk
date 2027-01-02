import UIKit

/// One emote as it is shown: equal ones have one sheet.
struct EmoteKey: Hashable, Sendable {
    let address: String
    /// How high, in pixels.
    let pixels: Int
    var effects: EmoteEffects = []
}

/// The sheets of the emotes in use. They come from the files, are made away from the main thread, and the ones not
/// shown for longest go when there are too many.
@MainActor
final class EmoteStore {
    private struct Kept {
        let sheet: EmoteSheet
        var used: Int
    }

    private let files: EmoteFiles
    private let limit: Int
    /// How long to wait before each new try.
    private let waits: [Duration]
    private var kept: [EmoteKey: Kept] = [:]
    private var loading: Set<EmoteKey> = []
    /// Couldn't be had several times over, and until when it isn't asked for again.
    private var given: [EmoteKey: ContinuousClock.Instant] = [:]
    private var uses = 0
    private(set) var bytes = 0
    /// More than two at once would take the time of the list and the video.
    private let desks = Desks(2)

    /// Whether anything on screen shows it. Only then is it worth making, and it isn't thrown away.
    var isShown: (EmoteKey) -> Bool = { _ in false }
    var arrived: (EmoteKey, EmoteSheet) -> Void = { _, _ in }

    init(
        files: EmoteFiles = EmoteFiles(), limit: Int = 96 << 20,
        waits: [Duration] = [.seconds(3), .seconds(15), .seconds(60)]
    ) {
        self.files = files
        self.limit = limit
        self.waits = waits
        NotificationCenter.default.addObserver(
            self, selector: #selector(makeRoom), name: UIApplication.didReceiveMemoryWarningNotification, object: nil)
    }

    /// The sheet, if it is here. Else it is fetched, and `arrived` hears of it.
    func sheet(_ key: EmoteKey) -> EmoteSheet? {
        if let sheet = kept[key]?.sheet {
            use(key)
            return sheet
        }
        if let until = given[key], until > .now { return nil }
        if loading.insert(key).inserted { Task { await load(key) } }
        return nil
    }

    /// It was on screen until now.
    func use(_ key: EmoteKey) {
        uses += 1
        kept[key]?.used = uses
    }

    private func load(_ key: EmoteKey) async {
        defer { loading.remove(key) }
        var tries = 0
        while isShown(key) {
            if let sheet = await make(key) {
                given[key] = nil
                keep(sheet, key)
                return arrived(key, sheet)
            }
            guard tries < waits.count else {
                given[key] = .now + .seconds(60)
                return
            }
            try? await Task.sleep(for: waits[tries])
            tries += 1
        }
    }

    private func make(_ key: EmoteKey) async -> EmoteSheet? {
        guard let data = try? await files.data(at: key.address) else { return nil }
        await desks.sit()
        defer { desks.leave() }
        // It may have gone by while it waited. Its file is here for the next time.
        guard isShown(key) else { return nil }
        let sheet = await Task.detached(priority: .utility) {
            autoreleasepool { EmoteReader.sheet(data, pixels: key.pixels, effects: key.effects) }
        }.value
        if sheet == nil { await files.forget(key.address) }
        return sheet
    }

    private func keep(_ sheet: EmoteSheet, _ key: EmoteKey) {
        uses += 1
        kept[key] = Kept(sheet: sheet, used: uses)
        bytes += sheet.bytes
        if bytes > limit { shrink(to: limit / 10 * 9) }
    }

    private func shrink(to size: Int) {
        for (key, old) in kept.sorted(by: { $0.value.used < $1.value.used }) where bytes > size && !isShown(key) {
            kept[key] = nil
            bytes -= old.sheet.bytes
        }
    }

    @objc private func makeRoom() { shrink(to: 0) }
}

/// Lets in a few at a time; the others wait in turn.
@MainActor
private final class Desks {
    private var free: Int
    private var waiting: [CheckedContinuation<Void, Never>] = []

    init(_ count: Int) {
        free = count
    }

    func sit() async {
        if free > 0 {
            free -= 1
        } else {
            await withCheckedContinuation { waiting.append($0) }
        }
    }

    func leave() {
        if waiting.isEmpty { free += 1 } else { waiting.removeFirst().resume() }
    }
}
