import SwiftUI

/// What chat takes at the right of a screen that lies sideways.
struct ChatColumn: Equatable {
    var width: CGFloat
    /// It lies over the video, which keeps the whole screen.
    let isOver: Bool

    /// nil while it is hidden.
    init?(_ choices: ChatChoices, on screen: CGSize) {
        guard screen.width > screen.height, choices.sideways != .hidden else { return nil }
        let wanted = choices.sidewaysWidth.map(CGFloat.init) ?? Self.usual(on: screen)
        width = wanted.clamped(to: Self.limits(on: screen))
        isOver = choices.sideways == .over
    }

    /// The picture always keeps more than half.
    static func limits(on screen: CGSize) -> ClosedRange<CGFloat> {
        240...max(240, (screen.width * 0.45).rounded())
    }

    /// As drawn on a small and on a usual phone.
    private static func usual(on screen: CGSize) -> CGFloat { max(250, (screen.width * 0.371).rounded()) }
}

extension CGFloat {
    func clamped(to limits: ClosedRange<CGFloat>) -> CGFloat {
        Swift.min(Swift.max(self, limits.lowerBound), limits.upperBound)
    }
}

/// Where a stream has its video: under what the device keeps at the top, or sideways on the whole screen or beside its
/// chat.
enum VideoPlace {
    /// The part of the screen with the video and its controls.
    static func frame(on screen: CGSize, insets: EdgeInsets, beside column: ChatColumn? = nil) -> CGRect {
        guard screen.width < screen.height else {
            let chat = column.map { $0.isOver ? 0 : $0.width } ?? 0
            return CGRect(x: 0, y: 0, width: screen.width - chat, height: screen.height)
        }
        return CGRect(
            x: 0, y: PhoneEdges(insets).top, width: screen.width, height: (screen.width * 9 / 16).rounded()
        )
    }

    /// What a picture beside chat leaves free at the left, where the camera can be. Alone it has the whole screen.
    static func margin(_ insets: EdgeInsets, beside column: ChatColumn?) -> CGFloat {
        column?.isOver == false ? insets.leading : 0
    }

    /// The part of it that a preview fills.
    static func preview(on screen: CGSize, insets: EdgeInsets, beside column: ChatColumn? = nil) -> CGRect {
        var room = frame(on: screen, insets: insets, beside: column)
        let margin = margin(insets, beside: column)
        room.origin.x += margin
        room.size.width -= margin
        guard screen.width > screen.height else { return room }
        let width = min(room.width, room.height * 16 / 9)
        let height = column == nil ? room.height : width * 9 / 16
        return CGRect(x: room.midX - width / 2, y: room.midY - height / 2, width: width, height: height)
    }
}
