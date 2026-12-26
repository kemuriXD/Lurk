import AVFoundation
import AVKit
import UIKit

#if os(tvOS)
    /// Asks the TV for the display mode that fits a stream, such as 60 Hz for 60 frames a second. A TV that is set not to
    /// match content stays as it is.
    @MainActor
    final class DisplayMode {
        /// How long the mode stays after a stream: the screen is black while it changes, and the same stream is often
        /// loaded again right away.
        nonisolated private static let stay = Duration.seconds(3)

        private let screen: PlayerScreen
        private let stay: Duration
        private weak var asked: AVDisplayManager?
        private var asset: AVAsset?
        private var task: Task<Void, Never>?
        private(set) var wanted: AVDisplayCriteria?

        init(screen: PlayerScreen, stay: Duration = DisplayMode.stay) {
            self.screen = screen
            self.stay = stay
            screen.onWindow = { [weak self] in self?.apply() }
        }

        func ask(for asset: AVAsset) {
            guard asset !== self.asset else { return }
            self.asset = asset
            task?.cancel()
            task = Task { [weak self] in
                let criteria = try? await asset.load(.preferredDisplayCriteria)
                guard !Task.isCancelled, let self, let criteria else { return }
                self.wanted = criteria
                self.apply()
            }
        }

        /// The stream was left, so the menus get their own mode back.
        func giveBack() {
            guard asset != nil || wanted != nil else { return }
            asset = nil
            task?.cancel()
            task = Task { [weak self, stay] in
                try? await Task.sleep(for: stay)
                guard !Task.isCancelled, let self else { return }
                self.wanted = nil
                self.apply()
            }
        }

        private func apply() {
            let manager = screen.window?.avDisplayManager ?? asked
            manager?.preferredDisplayCriteria = wanted
            asked = manager
        }
    }
#else
    /// A phone shows every rate by itself.
    @MainActor
    final class DisplayMode {
        init(screen _: PlayerScreen) {}
        func ask(for _: AVAsset) {}
        func giveBack() {}
    }
#endif
