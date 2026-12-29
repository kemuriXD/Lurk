import SwiftUI

/// Browse, Live channels. The list runs under the title and the bar.
struct LiveScreen: View {
    let model: LiveModel
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.holdsStill) private var holdsStill
    /// Holds the list at what is being read while a new order comes in.
    @State private var position = ScrollPosition(idType: String.self)
    @State private var place = ReadingPlace()

    /// Where the list is near enough its end to ask for more, and how long it was then.
    private struct End: Equatable {
        let isNear: Bool
        let rows: Int
    }

    private var roomForNotices: Animation? {
        guard !reduceMotion, !holdsStill, case let .channels(failed) = model.snapshot.page else { return nil }
        return .easeOut(duration: failed == nil ? 0.15 : 0.2)
    }

    var body: some View {
        list
            .overlay { LiveMessage(model: model) }
            .overlay(alignment: .bottomTrailing) {
                // Unless there is nothing to choose between.
                if model.snapshot.page.canBeFiltered {
                    FilterMenu(model: model).padding(.trailing, 21).padding(.bottom, 12)
                }
            }
            .background { colors.background.ignoresSafeArea() }
            .titled("Browse")
    }

    private var list: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                PageSwitch()
                    .padding(.horizontal, Tokens.Space.Phone.margin)
                    .padding(.top, 10)
                    .padding(.bottom, 21)
                    .accessibilityAction(named: "Refresh") {
                        // Only a pull brings out the system's control, so this is said instead.
                        AccessibilityNotification.Announcement("Refreshing").post()
                        model.askAgain()
                    }
                LiveRows(model: model, place: place)
            }
            .scrollTargetLayout()
            // The list makes room for a notice, and closes up behind it.
            .animation(roomForNotices, value: model.snapshot.page)
            // The last row can be scrolled clear of the filter button.
            .padding(.bottom, 60)
        }
        .scrollPosition($position)
        .onChange(of: model.returnsToTop) { position.scrollTo(edge: .top) }
        .onChange(of: model.snapshot.rows.map(\.id)) { place.restore($position) }
        .onAppear {
            model.willShow = { rows in
                place.hold(staying: Set(rows.map(\.id)))
            }
        }
        .onScrollGeometryChange(for: CGFloat.self) {
            $0.contentOffset.y + $0.contentInsets.top
        } action: {
            place.offset = $1
        }
        .onScrollGeometryChange(for: CGFloat.self) {
            $0.containerSize.height - $0.contentInsets.top - $0.contentInsets.bottom
        } action: {
            place.height = $1
        }
        .scrollIndicators(.hidden)
        .scrollBounceBehavior(.always)
        .onScrollGeometryChange(for: End.self) { [rows = model.snapshot.rows.count] geometry in
            // Told of new rows before they are laid out, the content is still as high as what stood there before.
            let height = max(geometry.contentSize.height, CGFloat(rows) * Tokens.Space.Phone.rowStep)
            return End(isNear: height - geometry.visibleRect.maxY < 600, rows: rows)
        } action: { _, end in
            if end.isNear, end.rows > 0 { model.nearEnd() }
        }
        .refreshable { [model] in
            // A task of its own: SwiftUI may cancel this one when the view is drawn again, as a new list does.
            await Task { await model.refresh() }.value
        }
        .onScrollPhaseChange { _, phase in model.isHeld = phase == .interacting }
        .softUnderTheTitle()
    }
}

extension View {
    /// 27 cuts the list off along a line there. The drawings let it fade out.
    @ViewBuilder
    fileprivate func softUnderTheTitle() -> some View {
        if #available(iOS 26, *) { scrollEdgeEffectStyle(.soft, for: .top) } else { self }
    }
}
