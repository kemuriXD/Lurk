import UIKit

/// Whether the list goes along with what is written, and what has come since it stopped.
struct ChatFollowing: Equatable {
    var isOn = true
    var missed = 0
}

/// The list of a chat. Rows are laid out and drawn away from the main thread and then put on screen in one step. At the
/// bottom it goes along. Scrolled up, the line that is being read stays where it is, whatever comes, goes or changes.
final class ChatListView: UIView {
    /// As close to the end as this counts as being there.
    private static let nearEnd: CGFloat = 40 * ChatLook.unit

    /// Told when the viewer scrolls up or comes back, and how many rows have come meanwhile.
    var onFollowing: (ChatFollowing) -> Void = { _ in }
    var onLink: (URL) -> Void = { _ in }
    /// A hidden emote was asked for, by its `id`.
    var onReveal: (String) -> Void = { _ in }
    var onPerson: (ChatAuthorModel) -> Void = { _ in }
    /// An emote was asked about that can be seen.
    var onEmote: (ChatEmoteModel) -> Void = { _ in }
    /// What can be done with a row that is held.
    var menu: (ChatRowModel) -> UIMenu? = { _ in nil }

    let list: UICollectionView
    private let places = ChatPlaces()
    private let clock: EmoteClock
    let margin: CGFloat
    private let desk = DispatchQueue(label: "chat.rows", qos: .userInitiated)
    private let drawn = NSCache<ChatRowDrawing, ChatRowDrawing.Pictures>()

    /// What is on screen.
    private(set) var rows: [ChatRowDrawing] = []
    /// What should be, as last told.
    private var models: [ChatRowModel] = []
    private var look = ChatLook()
    private var tools: ChatTools?
    private var isMaking = false
    private var needsMaking = false
    /// Ready, and kept back while the viewer's finger has the list.
    private var waiting: [ChatRowDrawing]?
    private var isLooking = false
    private let finger = Finger()
    private var following = ChatFollowing() {
        didSet { if following != oldValue { onFollowing(following) } }
    }
    /// The newest row when the viewer scrolled up.
    private var lastSeen: String?
    var hasMenu = false
    /// A menu is open over a row or about to, so nothing may move under it.
    var isHeld = false {
        didSet { if !isHeld { letGo() } }
    }

    init(clock: EmoteClock, margin: CGFloat) {
        self.clock = clock
        self.margin = margin
        list = UICollectionView(frame: .zero, collectionViewLayout: places)
        super.init(frame: .zero)
        drawn.totalCostLimit = 32 << 20
        list.dataSource = self
        list.delegate = self
        list.register(ChatCell.self, forCellWithReuseIdentifier: ChatCell.name)
        list.backgroundColor = .clear
        list.contentInsetAdjustmentBehavior = .never
        list.showsVerticalScrollIndicator = false
        list.isPrefetchingEnabled = false
        if #available(iOS 26, tvOS 26, *) {
            list.topEdgeEffect.isHidden = true
            list.bottomEdgeEffect.isHidden = true
        }
        #if os(iOS)
            list.scrollsToTop = false
            list.alwaysBounceVertical = true
            list.addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(tapped)))
            list.addGestureRecognizer(finger)
        #else
            list.isUserInteractionEnabled = false
        #endif
        addSubview(list)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) { nil }

    var edges: UIEdgeInsets {
        get { places.edges }
        set {
            guard newValue != places.edges else { return }
            keepingPlace { places.edges = newValue }
        }
    }

    /// Where something begins that lies over the list, in the window. Only whole rows show above it.
    var cover: CGFloat? { didSet { if cover != oldValue { setNeedsLayout() } } }

    // MARK: New rows

    func show(_ models: [ChatRowModel], _ look: ChatLook) {
        self.models = models
        if look != self.look {
            self.look = look
            tools = nil
        }
        count()
        make()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        places.cover = cover.map { convert(CGPoint(x: 0, y: $0), from: nil).y }
        guard list.frame != bounds else { return }
        let isWider = list.bounds.width != bounds.width
        keepingPlace {
            list.frame = bounds
            measure()
        }
        if isWider { tools = nil }
        make()
    }

    /// Lays out the rows that aren't yet, one round at a time. What is told meanwhile waits for the next.
    private func make() {
        guard bounds.width > 2 * margin else { return }
        guard !isMaking else {
            needsMaking = true
            return
        }
        isMaking = true
        needsMaking = false
        let tools = tools ?? ChatTools(look, width: bounds.width - 2 * margin)
        self.tools = tools
        let known = Dictionary(
            (waiting ?? rows).filter { $0.tools === tools }.map { (ObjectIdentifier($0.model.row), $0) },
            uniquingKeysWith: { first, _ in first })
        let wanted = models
        let room = bounds.height
        let reading = following.isOn ? nil : topRow?.model.id
        desk.async { [drawn] in
            let made = wanted.map { known[ObjectIdentifier($0.row)] ?? ChatRowDrawing($0, tools) }
            Self.draw(made, reading, room, drawn)
            DispatchQueue.main.async { [weak self] in self?.take(made, tools) }
        }
    }

    /// Draws what is going to be on screen: up from the newest, or on from the one that is being read.
    private static func draw(
        _ rows: [ChatRowDrawing], _ reading: String?, _ room: CGFloat,
        _ drawn: NSCache<ChatRowDrawing, ChatRowDrawing.Pictures>
    ) {
        var left = room
        let start = reading.flatMap { id in rows.firstIndex { $0.model.id == id } }
        let seen = start.map { Array(rows[$0...]) } ?? rows.reversed()
        for row in seen {
            guard left > 0 else { return }
            if drawn.object(forKey: row) == nil, let pictures = row.draw() {
                drawn.setObject(pictures, forKey: row, cost: pictures.bytes)
            }
            left -= row.height
        }
    }

    private func take(_ made: [ChatRowDrawing], _ tools: ChatTools) {
        isMaking = false
        // Made for a width or look that is gone by now.
        guard tools === self.tools else { return make() }
        if isBusy {
            waiting = made
            lookAgain()
        } else {
            put(made)
        }
        if needsMaking { make() }
    }

    private var isBusy: Bool { finger.isDown || list.isTracking || list.isDecelerating || isHeld }

    private func letGo() {
        guard !isBusy, let waiting else { return }
        put(waiting)
    }

    /// A finger that only rests on the list doesn't say when it leaves.
    private func lookAgain() {
        guard !isLooking else { return }
        isLooking = true
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { [weak self] in
            guard let self else { return }
            isLooking = false
            letGo()
            if waiting != nil { lookAgain() }
        }
    }

    private func put(_ new: [ChatRowDrawing]) {
        waiting = nil
        let old = rows
        let change = ChatChange(from: old, to: new, id: { $0.model.id }, same: { $0 === $1 })
        guard change != .nothing else { return }
        // The list counts its rows when it is asked, and both counts have to be right for a step.
        let isCounted = list.numberOfItems(inSection: 0) == old.count
        let anchor = anchor(in: new)
        UIView.performWithoutAnimation {
            if case let .step(gone, more, changed) = change, isCounted {
                list.performBatchUpdates {
                    rows = new
                    measure()
                    places.target = line(of: anchor)
                    list.deleteItems(at: (0..<gone).map { IndexPath(item: $0, section: 0) })
                    list.insertItems(at: (new.count - more..<new.count).map { IndexPath(item: $0, section: 0) })
                }
                places.target = nil
                for index in changed {
                    let cell = list.cellForItem(at: IndexPath(item: index, section: 0))
                    if let cell = cell as? ChatCell { fill(cell, new[index]) }
                }
            } else {
                rows = new
                measure()
                list.reloadData()
            }
            go(to: anchor)
            list.layoutIfNeeded()
        }
        count()
    }

    private func measure() {
        places.set(rows.map(\.height), gap: tools?.gap ?? 0, room: bounds.height)
    }

    // MARK: Staying in place

    private struct Anchor {
        let id: String
        /// How far below the top of the list it stands.
        let from: CGFloat
    }

    private var topRow: ChatRowDrawing? {
        let index = places.first(below: list.contentOffset.y)
        return rows.indices.contains(index) ? rows[index] : nil
    }

    /// The first row on screen that is also among `new`. nil at the end, where the list goes along.
    private func anchor(in new: [ChatRowDrawing]) -> Anchor? {
        guard !following.isOn else { return nil }
        let ids = Set(new.map(\.model.id))
        let first = places.firstShown(from: list.contentOffset.y)
        guard let index = (first..<rows.count).first(where: { ids.contains(rows[$0].model.id) }) else { return nil }
        return Anchor(id: rows[index].model.id, from: places.tops[index] - list.contentOffset.y)
    }

    private func line(of anchor: Anchor?) -> CGFloat {
        guard let anchor, let index = rows.firstIndex(where: { $0.model.id == anchor.id }) else { return places.end }
        return min(max(0, places.tops[index] - anchor.from), places.end)
    }

    private func go(to anchor: Anchor?) {
        let line = line(of: anchor)
        if list.contentOffset.y != line { list.contentOffset.y = line }
    }

    private func keepingPlace(_ change: () -> Void) {
        let anchor = anchor(in: rows)
        UIView.performWithoutAnimation {
            change()
            go(to: anchor)
            list.layoutIfNeeded()
        }
    }

    /// Back to the newest row, and along with what comes.
    func toEnd() {
        stopFollowing(false)
        list.setContentOffset(list.contentOffset, animated: false)
        if let waiting { put(waiting) }
        keepingPlace {}
    }

    private func stopFollowing(_ stops: Bool) {
        guard stops == following.isOn else { return }
        lastSeen = stops ? models.last?.id : nil
        following = ChatFollowing(isOn: !stops, missed: 0)
    }

    /// Counts what has come since the viewer scrolled up, also what isn't on screen yet.
    private func count() {
        guard !following.isOn else { return }
        let seen = lastSeen.flatMap { id in models.lastIndex { $0.id == id } }
        following.missed = models.count - 1 - (seen ?? -1)
    }
}

// MARK: - The rows on screen

extension ChatListView: UICollectionViewDataSource, UICollectionViewDelegate {
    func collectionView(_: UICollectionView, numberOfItemsInSection _: Int) -> Int { rows.count }

    func collectionView(_ view: UICollectionView, cellForItemAt path: IndexPath) -> UICollectionViewCell {
        let cell = view.dequeueReusableCell(withReuseIdentifier: ChatCell.name, for: path)
        if let cell = cell as? ChatCell, rows.indices.contains(path.item) { fill(cell, rows[path.item]) }
        return cell
    }

    func collectionView(_: UICollectionView, didEndDisplaying cell: UICollectionViewCell, forItemAt _: IndexPath) {
        (cell as? ChatCell)?.clear()
    }

    /// Nothing in it takes the focus of a remote.
    func collectionView(_: UICollectionView, canFocusItemAt _: IndexPath) -> Bool { false }

    private func fill(_ cell: ChatCell, _ row: ChatRowDrawing) {
        var pictures = drawn.object(forKey: row)
        if pictures == nil {
            // Scrolled to faster than it was drawn.
            pictures = row.draw()
            if let pictures { drawn.setObject(pictures, forKey: row, cost: pictures.bytes) }
        }
        cell.show(row, pictures, margin: margin, clock: clock)
        cell.onRead = { [weak self] in self?.isRead($0) }
        cell.onChoose = { [weak self] in self?.choose($0) }
    }

    /// VoiceOver has come to a row. It would lose its place if the list went on.
    private func isRead(_ cell: ChatCell) {
        guard cell.row != nil else { return }
        stopFollowing(true)
    }

    // MARK: Fingers

    func scrollViewDidScroll(_ view: UIScrollView) {
        guard view.isTracking || view.isDecelerating else { return }
        scrolled()
    }

    /// The viewer has moved the list.
    func scrolled() {
        stopFollowing(list.contentOffset.y < places.end - Self.nearEnd)
        drawAbove()
    }

    /// Has the rows above ready before they are reached.
    private func drawAbove() {
        let first = places.first(below: list.contentOffset.y)
        let next = rows[max(0, first - 12)..<min(first, rows.count)].filter { drawn.object(forKey: $0) == nil }
        guard !next.isEmpty else { return }
        desk.async { [drawn] in
            for row in next where drawn.object(forKey: row) == nil {
                if let pictures = row.draw() { drawn.setObject(pictures, forKey: row, cost: pictures.bytes) }
            }
        }
    }

    func scrollViewDidEndDragging(_: UIScrollView, willDecelerate goesOn: Bool) {
        // The list still counts as held until this is over.
        if !goesOn { DispatchQueue.main.async { self.letGo() } }
    }

    func scrollViewDidEndDecelerating(_: UIScrollView) { DispatchQueue.main.async { self.letGo() } }

    override func accessibilityScroll(_ direction: UIAccessibilityScrollDirection) -> Bool {
        let step = bounds.height * 0.8 * (direction == .down ? -1 : 1)
        guard direction == .up || direction == .down else { return false }
        let line = min(max(0, list.contentOffset.y + step), places.end)
        guard line != list.contentOffset.y else { return false }
        list.contentOffset.y = line
        scrolled()
        UIAccessibility.post(notification: .pageScrolled, argument: nil)
        return true
    }

    @objc private func tapped(_ tap: UITapGestureRecognizer) {
        // Held that long it isn't a tap, also where no menu opens.
        guard finger.time < 0.5 else { return }
        if let hit = hit(at: tap.location(in: list)) { choose(hit) }
    }

    /// What is at a point of the list, or so close to it that a finger means it.
    func hit(at point: CGPoint) -> ChatHit? {
        let index = places.first(below: point.y)
        let close = [index - 1, index].filter(rows.indices.contains).compactMap { index in
            rows[index].nearest(CGPoint(x: point.x - margin, y: point.y - places.frame(index).minY))
        }
        return close.min { $0.away < $1.away }?.hit
    }

    func choose(_ hit: ChatHit) {
        switch hit {
        case let .link(url): onLink(url)
        case let .emote(emote):
            if emote.isBlurred(look) || emote.isStill(look) { onReveal(emote.id) } else { onEmote(emote) }
        case let .person(author): onPerson(author)
        case .mention: break
        }
    }
}
