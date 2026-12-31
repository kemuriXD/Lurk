import SwiftUI

/// What stands under the page tabs while there is a list, or one on the way.
struct LiveRows: View {
    let model: LiveModel
    let place: ReadingPlace
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.holdsStill) private var holdsStill
    @Environment(\.movement) private var movement

    private static let gap = Tokens.Space.Phone.rowStep - Tokens.Space.Phone.rowHeight

    /// The list makes room for a notice, and closes up behind it.
    private var roomForNotices: Animation? {
        guard !reduceMotion, !holdsStill, case let .channels(failed) = model.snapshot.page else { return nil }
        return movement ?? .easeOut(duration: failed == nil ? 0.15 : 0.2)
    }

    private func notice(_ service: Service, retry: @escaping () -> Void) -> some View {
        Notice(text: "\(service.name) isn't responding", button: "Retry", action: retry)
            .padding(.horizontal, Tokens.Space.Phone.margin)
            .padding(.bottom, 20)
            .transition(.notice(lessMotion: reduceMotion))
    }

    var body: some View {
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
                    // On each row: a lazy list doesn't hand one down to where its rows stand.
                    .animation(roomForNotices, value: model.snapshot.page)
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
        if let message = ListMessage(model.snapshot.page) {
            CentredMessage {
                PageMessage(icon: message.icon, title: message.title, text: message.text) {
                    MessageButton(title: message.button, mark: message.mark) { model.answer(message) }
                }
            }
        }
    }
}

/// In the middle of the screen, clear of the bars, and scrolled when large text makes it higher than that.
struct CentredMessage<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        GeometryReader { space in
            let taken = max(space.safeAreaInsets.top, space.safeAreaInsets.bottom)
            ViewThatFits(in: .vertical) {
                content.frame(maxHeight: .infinity)
                ScrollView { content }
            }
            .frame(maxWidth: .infinity)
            .padding(.top, taken - space.safeAreaInsets.top)
            .padding(.bottom, taken - space.safeAreaInsets.bottom)
        }
    }
}
