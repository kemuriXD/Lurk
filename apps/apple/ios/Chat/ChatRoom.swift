import SwiftUI

/// The measures that differ between the places chat has on a phone.
struct ChatRoom: Equatable {
    /// The line to write in.
    struct Composer: Equatable {
        /// How high the field is, and how wide and high the button beside it.
        let side: CGFloat
        /// Before the words in the field.
        let inside: CGFloat
        /// Between the field and the button.
        let gap: CGFloat
        let top: CGFloat
        let bottom: CGFloat
    }

    let leading: CGFloat
    let trailing: CGFloat
    /// Under the last message.
    let bottom: CGFloat
    /// Above the first notice.
    let noticeTop: CGFloat
    /// nil where nothing is written.
    let composer: Composer?
    var isOverVideo = false

    /// Under the video of an upright phone. `bottom` is what the device keeps there.
    static func under(bottom: CGFloat) -> ChatRoom {
        ChatRoom(
            leading: Tokens.Space.Phone.margin, trailing: Tokens.Space.Phone.margin, bottom: 16, noticeTop: 8,
            composer: Composer(side: 52, inside: 20, gap: 12, top: 12, bottom: max(12, bottom - 4)))
    }

    static func beside(_ insets: EdgeInsets, cameraIsRight: Bool) -> ChatRoom {
        ChatRoom(
            leading: margin, trailing: end(insets, cameraIsRight, 38), bottom: 12, noticeTop: 12, composer: low)
    }

    /// Nothing is written over a picture that somebody watches.
    static func over(_ insets: EdgeInsets, cameraIsRight: Bool, hasControls: Bool) -> ChatRoom {
        ChatRoom(
            leading: margin, trailing: end(insets, cameraIsRight, 34), bottom: hasControls ? 12 : 18, noticeTop: 12,
            composer: hasControls ? low : nil, isOverVideo: true)
    }

    private static let margin: CGFloat = 14
    private static let low = Composer(side: 46, inside: 19, gap: 8, top: 6, bottom: 10)

    /// A phone with round corners keeps as much free at both ends, but only the camera needs all of it.
    private static func end(_ insets: EdgeInsets, _ cameraIsRight: Bool, _ round: CGFloat) -> CGFloat {
        max(margin, cameraIsRight ? insets.trailing : min(insets.trailing, round))
    }
}
