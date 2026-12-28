import LurkShared
import SwiftUI

/// The open stream over the lists, for as long as there is one.
struct TVStream: View {
    let watch: WatchModel

    var body: some View {
        if let snapshot = watch.snapshot { TVWatch(watch: watch, snapshot: snapshot) }
    }
}

extension TVModel {
    /// Streams are watched with `watch`, whichever page they are opened from.
    func watches(with watch: WatchModel) {
        onWatch = { watch.open($0) }
        onLeaveStream = { watch.close() }
        isPlaying = { watch.isPlaying }
        onAway = { $0 ? watch.wentAway() : watch.cameBack() }
        watch.onClose = { [weak self] in self?.streamClosed() }
    }
}
