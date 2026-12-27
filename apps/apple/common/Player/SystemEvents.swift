import AVFoundation

/// What the system does to a stream without being asked.
enum SystemEvent {
    /// A call or Siri. One interruption can be told twice: by the audio session, and by AVPlayer when it paused for it.
    case interrupted
    case interruptionEnded(shouldResume: Bool)
    /// The headphones are gone, and the sound would go on aloud.
    case unplugged
    case lostMediaServices
}

/// Listens for them as long as it is kept, and passes them on on the main thread.
@MainActor
final class SystemEvents {
    private let onEvent: @MainActor (SystemEvent) -> Void
    private var notices: [any NSObjectProtocol] = []

    init(onEvent: @escaping @MainActor (SystemEvent) -> Void) {
        self.onEvent = onEvent
        watch(AVAudioSession.interruptionNotification, Self.interruption)
        watch(AVAudioSession.routeChangeNotification) { note in
            let reason = note[AVAudioSessionRouteChangeReasonKey] as? UInt
            let isUnplugged = reason.flatMap(AVAudioSession.RouteChangeReason.init) == .oldDeviceUnavailable
            return isUnplugged ? .unplugged : nil
        }
        watch(AVPlayer.rateDidChangeNotification) { note in
            let reason = note[AVPlayer.rateDidChangeReasonKey] as? AVPlayer.RateDidChangeReason
            return reason == .audioSessionInterrupted ? .interrupted : nil
        }
        watch(AVAudioSession.mediaServicesWereResetNotification) { _ in .lostMediaServices }
    }

    deinit {
        notices.forEach(NotificationCenter.default.removeObserver)
    }

    private static func interruption(_ note: [AnyHashable: Any]) -> SystemEvent? {
        let type = note[AVAudioSessionInterruptionTypeKey] as? UInt
        switch type.flatMap(AVAudioSession.InterruptionType.init) {
        case .began: return .interrupted
        case .ended:
            let options = AVAudioSession.InterruptionOptions(
                rawValue: note[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
            )
            return .interruptionEnded(shouldResume: options.contains(.shouldResume))
        default: return nil
        }
    }

    private func watch(_ name: Notification.Name, _ event: @escaping @MainActor ([AnyHashable: Any]) -> SystemEvent?) {
        notices.append(
            NotificationCenter.default.addObserver(forName: name, object: nil, queue: nil) { [weak self] note in
                let info = note.userInfo ?? [:]
                DispatchQueue.main.async {
                    guard let self, let event = event(info) else { return }
                    self.onEvent(event)
                }
            }
        )
    }
}
