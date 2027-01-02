import LurkShared
import SwiftUI

/// The open stream over the lists, for as long as there is one.
struct TVStream: View {
    let watch: WatchModel
    let chat: TVChatModel

    var body: some View {
        if let snapshot = watch.snapshot { TVWatch(watch: watch, chat: chat, snapshot: snapshot) }
    }
}

extension TVModel {
    /// Streams are watched with `watch`, whichever page they are opened from, and `chat` is over them.
    func watches(with watch: WatchModel, chat: TVChatModel) {
        onWatch = {
            chat.chat.opens()
            watch.open($0)
        }
        onLeaveStream = { watch.close() }
        isPlaying = { watch.isPlaying }
        videoFrame = {
            let beside = chat.isOn ? chat.choices.pictureBeside : nil
            return (beside ?? CGRect(origin: .zero, size: TVChatPlan.page)).onTV
        }
        onAway = {
            if $0 {
                watch.wentAway()
                chat.chat.wentAway()
            } else {
                watch.cameBack()
                chat.chat.cameBack()
            }
        }
        flight.player = watch.player
        watch.onClose = { [weak self] in
            self?.flight.hasVideo = watch.leftVideo
            if let left = watch.left?.channel { self?.flight.shows(left.preview, of: left.id) }
            self?.streamClosed(on: watch.left?.channel.id)
        }
    }
}
