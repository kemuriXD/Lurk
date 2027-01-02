import CoreGraphics

extension ChatRowDrawing {
    /// What is at a point of the row, or so close to it that a finger means it.
    func hit(at point: CGPoint) -> ChatHit? { nearest(point)?.hit }

    func nearest(_ point: CGPoint) -> (hit: ChatHit, away: CGFloat)? {
        hits.map { ($0.hit, $0.frame.distance(to: point)) }.filter { $0.1 <= 8 }.min { $0.1 < $1.1 }
    }
}

extension CGRect {
    /// 0 inside.
    fileprivate func distance(to point: CGPoint) -> CGFloat {
        hypot(max(minX - point.x, 0, point.x - maxX), max(minY - point.y, 0, point.y - maxY))
    }
}
