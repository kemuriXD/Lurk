import SwiftUI

/// A control can be drawn smaller than a finger. It then takes presses on 48 by 48, while what stands around it keeps
/// the distance that is drawn: `fingerSized` goes on the label of a button and `drawn` on the button.
extension View {
    @ViewBuilder
    func fingerSized(drawn size: CGSize) -> some View {
        if FingerRoom(size) == .none {
            self
        } else {
            frame(minWidth: FingerRoom.side, minHeight: FingerRoom.side).contentShape(Rectangle())
        }
    }

    func drawn(_ size: CGSize) -> some View {
        let room = FingerRoom(size)
        return padding(.horizontal, -room.across).padding(.vertical, -room.down)
    }
}

/// How far a press may miss what is drawn, on each side.
private struct FingerRoom: Equatable {
    static let side = Tokens.Space.Phone.touch
    static let none = FingerRoom(CGSize(width: side, height: side))

    let across: CGFloat
    let down: CGFloat

    init(_ size: CGSize) {
        across = max(0, (Self.side - size.width) / 2)
        down = max(0, (Self.side - size.height) / 2)
    }
}
