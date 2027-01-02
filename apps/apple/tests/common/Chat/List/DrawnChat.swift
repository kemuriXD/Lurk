import LurkShared
import UIKit

@testable import LurkApple

extension UIView {
    /// The list of the chat in here.
    var chatList: ChatListView? { self as? ChatListView ?? subviews.lazy.compactMap(\.chatList).first }

    /// Every message is laid out, and every emote on screen has its picture.
    func hasDrawn(_ state: Lurk.feature.chat.ChatUiState) -> Bool {
        guard let list = chatList, list.rows.count == state.rows.count else { return false }
        return Self.isComplete(list.layer)
    }

    private static func isComplete(_ layer: CALayer) -> Bool {
        if let emote = layer as? EmoteLayer, emote.key != nil, emote.contents == nil { return false }
        return layer.sublayers?.allSatisfy(isComplete) ?? true
    }
}
