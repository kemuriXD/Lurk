import CoreGraphics

extension CGFloat {
    /// A measure of a TV drawing, which is 960 x 540, in points of the screen it is drawn on.
    var onTV: CGFloat { self * Geist.pointsPerUnit }
}
