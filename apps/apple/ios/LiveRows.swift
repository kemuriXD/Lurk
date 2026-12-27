import SwiftUI

/// What stands under the page tabs while there is a list, or one on the way.
struct LiveRows: View {
    let model: LiveModel
    let place: ReadingPlace

    private static let gap = Tokens.Space.Phone.rowStep - Tokens.Space.Phone.rowHeight

    private func notice(_ service: Service, retry: @escaping () -> Void) -> some View {
        Notice(text: "\(service.name) isn't responding", button: "Retry", action: retry)
            .padding(.horizontal, Tokens.Space.Phone.margin)
            .padding(.bottom, 20)
    }

    var body: some View {
        if model.isPulled {
            Spinner()
                .frame(maxWidth: .infinity)
                .padding(.bottom, Self.gap)
                .id("refreshing")
                .accessibilityLabel("Refreshing")
        }
        switch model.snapshot.page {
        case let .channels(failed):
            if let failed {
                notice(failed) { model.retry() }
                    .id("notice")
            }
            ForEach(model.snapshot.rows) { row in
                StreamRow(row: row) { model.open(row) }
                    .padding(.horizontal, Tokens.Space.Phone.margin)
                    .padding(.bottom, Self.gap)
                    .onGeometryChange(for: CGRect.self) {
                        $0.frame(in: .scrollView)
                    } action: {
                        place.note(row.id, at: $0)
                    }
                    .onDisappear { place.forget(row.id) }
            }
            ForEach(model.snapshot.failedMore, id: \.name) { service in
                notice(service) { model.retry(service) }
                    .id("more \(service.name)")
            }
        case .loading:
            LoadingRows()
                .padding(.horizontal, Tokens.Space.Phone.margin)
                .id("loading")
        default:
            EmptyView()
        }
    }
}

/// The pages that say something instead of showing a list, in the middle of the screen.
struct LiveMessage: View {
    let model: LiveModel

    var body: some View {
        switch model.snapshot.page {
        case .offline:
            message(.wifiOff, "You're offline", "Lurk will load this page as soon as you have a connection.") {
                MessageButton(title: "Try again") { model.retry() }
            }
        case let .quiet(on, instead):
            quiet(on: on, instead: instead)
        case let .notResponding(service):
            let title = service.map { "\($0.name) isn't responding" } ?? "Twitch and Kick aren't responding"
            message(.alert, title, nil) {
                MessageButton(title: "Try again") { model.retry() }
            }
        case .loading, .channels:
            EmptyView()
        }
    }

    @ViewBuilder
    private func quiet(on: Service?, instead: Service?) -> some View {
        if let on, let instead {
            let text = "Plenty of people are live on \(instead.name), though."
            message(.moon, "It's quiet on \(on.name) right now", text) {
                MessageButton(title: "Watch \(instead.name) instead", mark: instead) {
                    model.choose(instead == .twitch ? .twitch : .kick)
                }
            }
        } else {
            let title = on.map { "It's quiet on \($0.name) right now" } ?? "It's quiet right now"
            message(.moon, title, nil) {
                MessageButton(title: "Try again") { model.retry() }
            }
        }
    }

    private func message(
        _ icon: IconName, _ title: String, _ text: String?, @ViewBuilder buttons: () -> some View
    ) -> some View {
        CentredMessage {
            PageMessage(icon: icon, title: title, text: text, buttons: buttons)
        }
    }
}

/// In the middle of the room it is given, and scrolled when large text makes it higher than that.
struct CentredMessage<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        ViewThatFits(in: .vertical) {
            content.frame(maxHeight: .infinity)
            ScrollView { content }
        }
        .frame(maxWidth: .infinity)
    }
}
