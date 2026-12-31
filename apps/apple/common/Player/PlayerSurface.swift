import AVFoundation
import SwiftUI
import UIKit

/// The picture of a player. Only one place shows it at a time. A new surface takes it over without a reload, so a page
/// can be laid out anew while the stream goes on.
struct PlayerSurface: UIViewRepresentable {
    let player: LurkPlayer

    func makeUIView(context _: Context) -> UIView {
        let place = UIView()
        place.isUserInteractionEnabled = false
        take(place)
        return place
    }

    func updateUIView(_ place: UIView, context _: Context) {
        take(place)
    }

    private func take(_ place: UIView) {
        guard player.screen.superview !== place else { return }
        player.screen.frame = place.bounds
        player.screen.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        place.addSubview(player.screen)
    }
}

/// Holds the layer of what plays and, for a moment, that of what comes next behind it.
final class PlayerScreen: UIView {
    var onWindow: (() -> Void)?
    /// It is on no page any more, if only for a moment.
    var onLeave: (() -> Void)?

    func put(_ layer: CALayer, behind front: CALayer?) {
        withoutAnimation {
            layer.frame = bounds
            if let front {
                self.layer.insertSublayer(layer, below: front)
            } else {
                self.layer.addSublayer(layer)
            }
        }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        withoutAnimation { layer.sublayers?.forEach { $0.frame = bounds } }
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        onWindow?()
        if window == nil { onLeave?() }
    }

    private func withoutAnimation(_ change: () -> Void) {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        change()
        CATransaction.commit()
    }
}
