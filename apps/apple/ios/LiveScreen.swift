import SwiftUI

/// Browse, Live channels. The title scrolls away and the page tabs stay.
struct LiveScreen: View {
    let model: LiveModel
    let edges: PhoneEdges
    @Environment(\.colors) private var colors
    /// Holds the list at what is being read while a new order comes in.
    @State private var position = ScrollPosition(idType: String.self)
    @State private var place = ReadingPlace()
    @State private var isPastTitle = false
    @ScaledMetric(relativeTo: .body) private var headerHeight: CGFloat = 60

    /// Where the list is near enough its end to ask for more, and how long it was then.
    private struct End: Equatable {
        let isNear: Bool
        let rows: Int
    }

    /// The header and tabs of the drawing.
    private var head: CGFloat { headerHeight + 61 }

    var body: some View {
        ZStack(alignment: .top) {
            list
            if isPastTitle {
                PageTabs()
                    .background(colors.background)
                    .padding(.top, edges.top)
                    .accessibilityHidden(true)
            }
            LiveMessage(model: model)
                .padding(.vertical, edges.top + head)
        }
    }

    private var list: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                PageHeader(title: "Browse")
                    .accessibilityAction(named: "Refresh") {
                        // Only a pull brings out the system's control, so this is said instead.
                        AccessibilityNotification.Announcement("Refreshing").post()
                        model.askAgain()
                    }
                PageTabs()
                LiveRows(model: model, place: place)
            }
            .scrollTargetLayout()
            // The last row can be scrolled clear of the bar and the filter button.
            .padding(.bottom, 160 + edges.bottom)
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
            $0.contentOffset.y
        } action: {
            place.offset = $1
        }
        .onScrollGeometryChange(for: CGFloat.self) {
            $0.containerSize.height
        } action: {
            place.height = $1
        }
        .scrollIndicators(.hidden)
        .scrollBounceBehavior(.always)
        .onScrollGeometryChange(for: Bool.self) { [headerHeight] in
            $0.contentOffset.y >= headerHeight
        } action: {
            isPastTitle = $1
        }
        .onScrollGeometryChange(for: End.self) { [rows = model.snapshot.rows.count] geometry in
            End(isNear: geometry.contentSize.height - geometry.visibleRect.maxY < 600, rows: rows)
        } action: { _, end in
            if end.isNear, end.rows > 0 { model.nearEnd() }
        }
        .refreshable { [model] in
            // A task of its own: SwiftUI may cancel this one when the view is drawn again, as a new list does.
            await Task { await model.refresh() }.value
        }
        .onScrollPhaseChange { _, phase in model.isHeld = phase == .interacting }
        .withoutTopEdgeEffect()
        .padding(.top, edges.top)
        .clipped()
    }
}

extension View {
    /// Newer systems blur what scrolls near the top. The drawings cut it off sharply under the status bar.
    @ViewBuilder
    fileprivate func withoutTopEdgeEffect() -> some View {
        if #available(iOS 26.0, *) {
            scrollEdgeEffectHidden(true, for: .top)
        } else {
            self
        }
    }
}
