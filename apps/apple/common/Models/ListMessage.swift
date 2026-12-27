/// What a list says when it has no channels to show, and what its button does.
struct ListMessage: Equatable {
    enum Action: Equatable {
        case tryAgain
        case show(Service)
    }

    let icon: IconName
    let title: String
    var text: String?
    var action = Action.tryAgain

    /// nil: the page shows channels, or will.
    init?(_ page: LiveListPage) {
        switch page {
        case .loading, .channels:
            return nil
        case .offline:
            icon = .wifiOff
            title = "You're offline"
            text = "Lurk will load this page as soon as you have a connection."
        case let .quiet(on?, instead?):
            icon = .moon
            title = "It's quiet on \(on.name) right now"
            text = "Plenty of people are live on \(instead.name), though."
            action = .show(instead)
        case let .quiet(on, _):
            icon = .moon
            title = on.map { "It's quiet on \($0.name) right now" } ?? "It's quiet right now"
        case let .notResponding(service):
            icon = .alert
            title = service.map { "\($0.name) isn't responding" } ?? "Twitch and Kick aren't responding"
        }
    }

    var button: String {
        switch action {
        case .tryAgain: "Try again"
        case let .show(service): "Watch \(service.name) instead"
        }
    }

    /// The service whose mark stands on the button.
    var mark: Service? {
        if case let .show(service) = action { service } else { nil }
    }
}

extension LiveModel {
    func answer(_ message: ListMessage) {
        switch message.action {
        case .tryAgain: retry()
        case let .show(service): choose(service == .twitch ? .twitch : .kick)
        }
    }
}
