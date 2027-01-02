import UIKit

/// Moves every emote on screen. There is one clock for all of them, and it stands still when none moves or nobody
/// looks. Nothing else knows how an emote is made to move.
@MainActor
final class EmoteClock: NSObject {
    enum Pause {
        case background, hidden, lessMotion, still
    }

    private final class Group {
        var sheet: EmoteSheet?
        var layers: Set<EmoteLayer> = []
        var picture = 0
    }

    private let store: EmoteStore
    private var groups: [EmoteKey: Group] = [:]
    /// The emotes that move as a whole.
    private var moving: Set<EmoteLayer> = []
    private var pauses: Set<Pause> = []
    private var link: CADisplayLink?
    #if DEBUG
        /// How often it has ticked, and how often something looked different after that, for measurements.
        private(set) var ticks = 0
        private(set) var draws = 0
    #endif

    init(store: EmoteStore, reduceMotion: Bool) {
        self.store = store
        super.init()
        store.isShown = { [weak self] in self?.groups[$0] != nil }
        store.arrived = { [weak self] in self?.arrived($0, $1) }
        if reduceMotion { pauses.insert(.lessMotion) }
        let centre = NotificationCenter.default
        centre.addObserver(
            self, selector: #selector(left), name: UIApplication.didEnterBackgroundNotification, object: nil)
        centre.addObserver(
            self, selector: #selector(cameBack), name: UIApplication.willEnterForegroundNotification, object: nil)
        centre.addObserver(
            self, selector: #selector(motionChanged), name: UIAccessibility.reduceMotionStatusDidChangeNotification,
            object: nil)
    }

    override convenience init() {
        self.init(store: EmoteStore(), reduceMotion: UIAccessibility.isReduceMotionEnabled)
    }

    /// Whether it ticks.
    var isRunning: Bool { link != nil }

    /// Whether no emote is on screen.
    var isEmpty: Bool { groups.isEmpty }

    func pause(_ reason: Pause, _ isOn: Bool) {
        if isOn { pauses.insert(reason) } else { pauses.remove(reason) }
        if reason == .lessMotion, isOn { rest() }
        update()
    }

    @objc private func left() { pause(.background, true) }
    @objc private func cameBack() { pause(.background, false) }
    @objc private func motionChanged() { pause(.lessMotion, UIAccessibility.isReduceMotionEnabled) }

    // MARK: Emotes come and go

    fileprivate func join(_ layer: EmoteLayer, _ key: EmoteKey) {
        let group = groups[key] ?? Group()
        groups[key] = group
        group.layers.insert(layer)
        if layer.effects.moves { moving.insert(layer) }
        if group.sheet == nil { group.sheet = store.sheet(key) }
        if let sheet = group.sheet { layer.show(sheet, group.picture) }
        update()
    }

    fileprivate func leave(_ layer: EmoteLayer, _ key: EmoteKey) {
        moving.remove(layer)
        guard let group = groups[key] else { return }
        group.layers.remove(layer)
        if group.layers.isEmpty {
            groups[key] = nil
            store.use(key)
        }
        update()
    }

    private func arrived(_ key: EmoteKey, _ sheet: EmoteSheet) {
        guard let group = groups[key] else { return }
        group.sheet = sheet
        for layer in group.layers { layer.show(sheet, group.picture) }
        update()
    }

    // MARK: The movement

    private func update() {
        let hasWork = !moving.isEmpty || groups.values.contains { $0.sheet?.moves == true }
        guard hasWork, pauses.isEmpty else {
            link?.invalidate()
            link = nil
            return
        }
        guard link == nil else { return }
        let link = CADisplayLink(target: self, selector: #selector(tick))
        link.preferredFrameRateRange = CAFrameRateRange(minimum: 30, maximum: 60, preferred: 60)
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    @objc private func tick(_ link: CADisplayLink) {
        #if DEBUG
            ticks += 1
            if move(to: link.targetTimestamp) { draws += 1 }
        #else
            move(to: link.targetTimestamp)
        #endif
    }

    /// Shows what is due at `time`. Only what has changed is touched.
    /// Returns whether there was any.
    @discardableResult
    func move(to time: Double) -> Bool {
        var hasChanged = !moving.isEmpty
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        for group in groups.values {
            guard let sheet = group.sheet, sheet.moves else { continue }
            let picture = sheet.picture(at: time)
            guard picture != group.picture else { continue }
            group.picture = picture
            hasChanged = true
            for layer in group.layers { layer.contentsRect = sheet.windows[picture] }
        }
        for layer in moving { layer.take(EmotePose(layer.effects, size: layer.bounds.size, at: time)) }
        CATransaction.commit()
        return hasChanged
    }

    /// Every emote back to its first picture.
    private func rest() {
        for group in groups.values {
            group.picture = 0
            guard let sheet = group.sheet else { continue }
            for layer in group.layers { layer.show(sheet, 0) }
        }
        for layer in moving { layer.take(EmotePose(layer.effects)) }
    }
}

/// One emote or badge on screen.
final class EmoteLayer: CALayer {
    private weak var clock: EmoteClock?
    private(set) var key: EmoteKey?
    private(set) var effects: EmoteEffects = []

    /// Shows the emote of `key` at `frame`, as soon as it is here. `effects` are those that move or turn it.
    @MainActor
    func show(_ key: EmoteKey, _ effects: EmoteEffects, at frame: CGRect, clock: EmoteClock) {
        if key != self.key || effects != self.effects || clock !== self.clock {
            clear()
            self.key = key
            self.effects = effects
            self.clock = clock
            contentsGravity = .resizeAspect
            take(EmotePose(effects))
            clock.join(self, key)
        }
        bounds = CGRect(origin: .zero, size: frame.size)
        position = CGPoint(x: frame.midX, y: frame.midY)
    }

    @MainActor
    func clear() {
        guard let key else { return }
        self.key = nil
        clock?.leave(self, key)
        contents = nil
    }

    fileprivate func show(_ sheet: EmoteSheet, _ picture: Int) {
        contents = sheet.image
        contentsRect = sheet.windows[min(picture, sheet.windows.count - 1)]
    }

    fileprivate func take(_ pose: EmotePose) {
        transform = pose.transform
        opacity = pose.opacity
    }

    /// Nothing fades or slides by itself when a row is used again.
    override func action(forKey _: String) -> (any CAAction)? { nil }
}
