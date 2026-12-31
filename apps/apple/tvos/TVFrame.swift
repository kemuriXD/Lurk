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

/// The pages, and the menu once it is needed.
struct TVFrame: View {
    let model: TVModel

    /// The system takes no press in a menu that can't be seen at all, so it is there a little from the start.
    private static let appearing = AnyTransition.modifier(active: Seen(part: 0.02), identity: Seen(part: 1))
    /// Goes when the new one covers it.
    private static let covered = AnyTransition.opacity.animation(.linear(duration: 0.01).delay(0.25))

    var body: some View {
        ZStack {
            ForEach([model.menu], id: \.self) { number in
                Layer(model: model, number: number)
                    .transition(.asymmetric(insertion: Self.appearing, removal: Self.covered))
                    .zIndex(Double(number))
            }
        }
        // The menu fades in over the page as it was.
        .animation(.easeOut(duration: 0.2), value: model.menu)
        .frame(width: TVWatch.size.width, height: TVWatch.size.height)
        .onReceive(NotificationCenter.default.publisher(for: UIFocusSystem.didUpdateNotification)) { news in
            let context = news.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext
            guard let context, context.nextFocusedItem != nil else { return }
            model.focusFound(byPress: !context.focusHeading.isEmpty)
        }
    }

    private struct Seen: ViewModifier {
        let part: Double

        func body(content: Content) -> some View { content.opacity(part) }
    }

    private struct Layer: View {
        let model: TVModel
        let number: Int

        var body: some View {
            Group {
                if number > 0 { TVMenu(model: model) } else { TVPlacePage(model: model, place: model.place) }
            }
            // The one that is being covered would still take the focus.
            .disabled(number != model.menu)
        }
    }
}

/// The page of a place. In the menu only the current one is drawn.
struct TVPlacePage: View {
    let model: TVModel
    let place: TVPlace
    @FocusState private var focused: TVSpot?
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var isCurrent: Bool { model.place == place }
    private var down: CGFloat { model.page(of: place).down }

    var body: some View {
        // From the corner of the screen, whatever room the menu wants to keep free.
        Color.clear
            .overlay(alignment: .topLeading) {
                if isCurrent { page }
            }
            .background {
                if model.hasMenu {
                    MenuButtonFollower(down: down)
                }
            }
            .background(colors.background)
            .ignoresSafeArea()
            .background {
                BackPress(
                    action: { model.backWentDown() },
                    whenLost: model.isWatching || model.isOpening ? nil : { model.backWasLost() }
                )
            }
            .onMoveCommand { model.pressed($0) }
            .onExitCommand(perform: isCurrent ? model.back : nil)
            .onChange(of: focused) { _, spot in moved(to: spot) }
            .onChange(of: model.wish, initial: true) { follow(model.wish) }
    }

    private var page: some View {
        let focus = TVFocus(model: model, state: $focused)
        return ZStack(alignment: .topLeading) {
            switch place {
            case .spotlight: TVSpotlight(focus: focus)
            case .following: TVFollowing(focus: focus)
            case .browse: TVBrowse(focus: focus)
            }
            if !model.hasMenu {
                DrawnMenuButton(place: place, focus: focus)
                    .slid(down: -down)
                    .animation(reduceMotion ? nil : RowScroll.slide, value: down)
            }
        }
        .frame(width: TVWatch.size.width, height: TVWatch.size.height, alignment: .topLeading)
    }

    private func moved(to spot: TVSpot?) {
        guard isCurrent else { return }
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
        guard isCurrent else { return }
        Task {
            for _ in 0..<20 {
                guard model.isWishOpen, model.wish == wish else { return }
                focused = wish.spot
                try? await Task.sleep(for: .milliseconds(100))
            }
        }
    }
}
