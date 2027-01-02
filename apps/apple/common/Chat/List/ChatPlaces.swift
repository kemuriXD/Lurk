import UIKit

/// Rows under each other, from heights that are known beforehand. So the list never guesses, and never moves by itself.
final class ChatPlaces: UICollectionViewLayout {
    /// The top of each row, and after the last one where the next would be.
    private(set) var tops: [CGFloat] = [0]
    private var heights: [CGFloat] = []
    private var gap: CGFloat = 0
    /// Free above the first row and below the last.
    var edges = UIEdgeInsets.zero {
        didSet { if edges != oldValue { build() } }
    }
    private var room: CGFloat = 0
    /// Where the list is going to be after the step it is in, so that the system fills that part in one go.
    var target: CGFloat?

    /// Where something lies over the list, in its own frame. Rows that don't fit whole above that aren't shown.
    var cover: CGFloat? {
        didSet { if cover != oldValue { invalidateLayout() } }
    }

    func set(_ heights: [CGFloat], gap: CGFloat, room: CGFloat) {
        self.heights = heights
        self.gap = gap
        self.room = room
        build()
    }

    private func build() {
        let total = heights.reduce(0, +) + gap * CGFloat(max(0, heights.count - 1)) + edges.top + edges.bottom
        // A few rows stand at the bottom, where the next ones come.
        var top = edges.top + max(0, room - total)
        tops = [top]
        tops.reserveCapacity(heights.count + 1)
        for height in heights {
            top += height + gap
            tops.append(top)
        }
        invalidateLayout()
    }

    var length: CGFloat { max(room, (tops.last ?? 0) - (heights.isEmpty ? 0 : gap) + edges.bottom) }

    /// How far down the list is when its last row is in sight.
    var end: CGFloat { max(0, length - room) }

    /// With the gap below it, so that a finger always has a row under it.
    func frame(_ index: Int) -> CGRect {
        CGRect(
            x: 0, y: tops[index], width: collectionView?.bounds.width ?? 0,
            height: heights[index] + (index < heights.count - 1 ? gap : 0))
    }

    /// The first row that reaches below `line`. The number of rows when there is none.
    func first(below line: CGFloat) -> Int {
        var low = 0
        var high = heights.count
        while low < high {
            let middle = (low + high) / 2
            if tops[middle] + heights[middle] <= line { low = middle + 1 } else { high = middle }
        }
        return low
    }

    /// The first row on screen when the list starts at `line`. On Apple TV the oldest one is left out if it doesn't fit
    /// whole, unless it is all there is.
    func firstShown(from line: CGFloat) -> Int {
        let first = first(below: line)
        #if os(tvOS)
            if first < heights.count - 1, tops[first] < line - 0.5 { return first + 1 }
        #endif
        return first
    }

    #if os(tvOS)
        /// Which row is left out depends on where the list stands.
        override func shouldInvalidateLayout(forBoundsChange _: CGRect) -> Bool { true }
    #else
        override func shouldInvalidateLayout(forBoundsChange _: CGRect) -> Bool { cover != nil }
    #endif

    override func targetContentOffset(forProposedContentOffset offset: CGPoint) -> CGPoint {
        target.map { CGPoint(x: 0, y: $0) } ?? offset
    }

    override var collectionViewContentSize: CGSize {
        CGSize(width: collectionView?.bounds.width ?? 0, height: length)
    }

    override func layoutAttributesForItem(at path: IndexPath) -> UICollectionViewLayoutAttributes? {
        guard path.item < heights.count else { return nil }
        let place = UICollectionViewLayoutAttributes(forCellWith: path)
        place.frame = frame(path.item)
        let line = collectionView?.contentOffset.y ?? 0
        let isUnder = cover.map { tops[path.item] + heights[path.item] > line + $0 } ?? false
        place.isHidden = path.item < firstShown(from: line) || isUnder
        return place
    }

    override func layoutAttributesForElements(in rect: CGRect) -> [UICollectionViewLayoutAttributes]? {
        var found: [UICollectionViewLayoutAttributes] = []
        var index = first(below: rect.minY)
        while index < heights.count, tops[index] < rect.maxY {
            if let place = layoutAttributesForItem(at: IndexPath(item: index, section: 0)) { found.append(place) }
            index += 1
        }
        return found
    }
}
