import SwiftUI

/// The whole TV app: the menu and its pages, a stream over them, and the opening over everything.
struct TVRoot<Stream: View>: View {
    let model: TVModel
    /// What is on screen while a stream is open. It takes the focus and Back, and ends with `model.streamClosed()`.
    @ViewBuilder let stream: Stream
    @Environment(\.scenePhase) private var phase
    @Environment(\.colors) private var colors

    var body: some View {
        ZStack {
            // What the lists fade into, and out of.
            colors.background
            TVFrame(model: model)
                .fades(behind: model.flight)
                .accessibilityHidden(model.isWatching || model.isOpening)
            FlightLayer(
                flight: model.flight, video: CGRect(origin: .zero, size: TVWatch.size),
                corner: Tokens.Space.TV.pictureCorner.onTV
            ) {
                if model.isWatching { stream }
            } shade: {
            }
            if model.isOpening {
                Opening { model.openingEnded() }
            }
        }
        .ignoresSafeArea()
        .environment(\.places, model.places)
        .task(id: model.followed) {
            if let place = model.followed { await model.page(of: place).follow() }
        }
        .onChange(of: phase) { _, now in
            if now == .background { model.wentAway() }
            if now == .active { model.cameBack() }
        }
    }
}

/// The pages with the menu beside them, and over them while it is open.
struct TVFrame: View {
    let model: TVModel
    @FocusState private var focused: TVSpot?
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let focus = TVFocus(model: model, state: $focused)
        ZStack(alignment: .topLeading) {
            colors.background
            switch model.place {
            case .spotlight: TVSpotlight(focus: focus)
            case .following: TVFollowing(focus: focus)
            default: TVBrowse(focus: focus)
            }
            RailShade()
                .opacity(model.isMenuOpen ? 1 : 0)
                .animation(reduceMotion ? nil : Rail.fade, value: model.isMenuOpen)
            Rail(focus: focus)
        }
        .frame(width: CGFloat(960).onTV, height: CGFloat(540).onTV)
        .onExitCommand(perform: model.back)
        .onChange(of: focused) { _, spot in moved(to: spot) }
        .onChange(of: model.wish, initial: true) { _, wish in follow(wish) }
    }

    private func moved(to spot: TVSpot?) {
        model.focusMoved(to: spot)
        guard !model.isWatching else { return }
        if model.isWishOpen {
            follow(model.wish)
        } else if spot == nil {
            // The system found nothing to focus, or what had it is no longer there.
            model.focusWasLost()
        }
    }

    /// What is wished for may only be drawn, or let in, with the change that led to the wish.
    /// Until then the system refuses it without a word, so it is asked again.
    private func follow(_ wish: TVModel.Wish) {
        Task {
            for _ in 0..<20 {
                focused = wish.spot
                try? await Task.sleep(for: .milliseconds(100))
                guard model.isWishOpen, model.wish == wish else { return }
            }
        }
    }
}
