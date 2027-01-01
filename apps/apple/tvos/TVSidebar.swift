import SwiftUI
import UIKit

/// The system's menu, with a page for each of its rows. Closed, it is a button that names the current place.
struct TVMenu: View {
    let model: TVModel

    var body: some View {
        TabView(selection: Binding(get: { model.place }, set: { model.open($0) })) {
            ForEach(TVPlace.allCases, id: \.self) { place in
                Tab(value: place) {
                    TVPlacePage(model: model, place: place)
                } label: {
                    Label {
                        Text(place.name)
                    } icon: {
                        Image(uiImage: place.icon.inMenu)
                    }
                }
            }
        }
        .tabViewStyle(.sidebarAdaptable)
        .modifier(MenuTop())
    }
}

/// Room between the rows, and the account above them, to be read only. Before tvOS 27 the menu takes neither.
private struct MenuTop: ViewModifier {
    func body(content: Content) -> some View {
        if #available(tvOS 27, *) {
            content.tabViewSidebarHeader {
                // 8 from the edges of the menu. The system keeps more room than this on all sides.
                AccountBox()
                    .padding(.horizontal, CGFloat(-1).onTV)
                    .padding(.top, CGFloat(-1.5).onTV)
                    .padding(.bottom, CGFloat(-16.5).onTV)
            }
            .environment(\.defaultMinListRowHeight, CGFloat(38).onTV)
        } else {
            content
        }
    }
}

/// The box at the top of the menu. Unlike the system's rows it keeps its colours with the focus and gets a line around
/// it.
struct AccountBox: View {
    var isFocused = false
    @Environment(\.colors) private var colors

    private static let corner = CGFloat(18).onTV
    private static let line = CGFloat(2.5).onTV

    var body: some View {
        HStack(spacing: CGFloat(12).onTV) {
            Icon(name: .person, side: CGFloat(18).onTV)
                .frame(width: CGFloat(32).onTV, height: CGFloat(32).onTV)
                .background(.white.opacity(0.12), in: Circle())
            Text("Sign in")
                .textStyle(TextToken(size: 16, weight: .medium, line: nil, tracking: 0))
                .lineLimit(1)
                .later(.signIn)
        }
        .foregroundStyle(colors.text)
        .padding(.leading, CGFloat(8).onTV)
        .frame(maxWidth: .infinity, alignment: .leading)
        .frame(height: CGFloat(48).onTV)
        .background(.white.opacity(0.09), in: RoundedRectangle(cornerRadius: Self.corner))
        .overlay {
            if isFocused {
                RoundedRectangle(cornerRadius: Self.corner + Self.line)
                    .strokeBorder(colors.text, lineWidth: Self.line)
                    .padding(-Self.line)
            }
        }
    }
}

extension IconName {
    /// The system makes a picture in its menu as large as a letter's line, so the icon gets some room around it.
    @MainActor fileprivate var inMenu: UIImage {
        let side = CGFloat(25).onTV
        let icon = CGRect(x: 0, y: 0, width: side, height: side).insetBy(dx: CGFloat(4).onTV, dy: CGFloat(4).onTV)
        return UIGraphicsImageRenderer(size: CGSize(width: side, height: side)).image { _ in
            UIImage(named: rawValue)?.draw(in: icon)
        }
        .withRenderingMode(.alwaysTemplate)
    }
}

/// Looks like the system's button for its menu, which takes its place with the first press that leads there.
struct DrawnMenuButton: View {
    let place: TVPlace
    let focus: TVFocus

    var body: some View {
        HStack(spacing: 0) {
            Image(systemName: "chevron.compact.backward")
                .font(.system(size: 31, weight: .semibold))
                .frame(width: CGFloat(8).onTV, alignment: .leading)
                .offset(x: -1)
                .accessibilityHidden(true)
            TVButton(spot: .menuButton, focus: focus) {
            } label: { _ in
                HStack(spacing: CGFloat(8).onTV) {
                    Icon(name: place.icon, side: CGFloat(17).onTV)
                    Text(place.name).font(.system(size: 30, weight: .semibold)).fixedSize()
                }
                .padding(.leading, CGFloat(6.5).onTV)
                .padding(.trailing, CGFloat(11.5).onTV)
                .frame(height: CGFloat(30).onTV)
                .lurkGlass(in: Capsule(), over: .page)
            }
            .accessibilityLabel(place.name)
        }
        .foregroundStyle(.white.opacity(0.96))
        .padding(.leading, CGFloat(17).onTV)
        .padding(.top, CGFloat(25).onTV)
    }
}

/// Makes the menu's button go away with a page that moves by itself. The system moves it with the page's own scroll
/// view, so there is one that nobody sees or reaches.
struct MenuButtonFollower: View {
    let down: CGFloat
    @State private var position = ScrollPosition(edge: .top)

    var body: some View {
        ScrollView {
            // Higher than the longest list.
            Color.clear.frame(width: 1, height: 200_000)
        }
        .scrollPosition($position)
        .disabled(true)
        .accessibilityHidden(true)
        .onAppear { if down > 0 { position.scrollTo(y: down) } }
        .onChange(of: down) {
            withAnimation(RowScroll.slide) { position.scrollTo(y: down) }
        }
    }
}

/// Hears the button for Back go down, before the system acts when it comes up.
struct BackPress: UIViewRepresentable {
    let action: () -> Void
    /// Instead of the system, for a press that nothing on the screen would hear. The system would leave the app.
    let whenLost: (() -> Void)?

    func makeCoordinator() -> Listener { Listener() }

    func makeUIView(context: Context) -> UIView {
        let view = Place()
        view.isUserInteractionEnabled = false
        view.listener = context.coordinator
        return view
    }

    func updateUIView(_: UIView, context: Context) {
        context.coordinator.action = action
        context.coordinator.whenLost = whenLost
    }

    static func dismantleUIView(_: UIView, coordinator: Listener) { coordinator.listen(in: nil) }

    private final class Place: UIView {
        weak var listener: Listener?

        override func didMoveToWindow() {
            super.didMoveToWindow()
            listener?.listen(in: window)
        }
    }

    @MainActor
    final class Listener: NSObject, UIGestureRecognizerDelegate {
        var action: () -> Void = {}
        var whenLost: (() -> Void)?
        private let press = UILongPressGestureRecognizer()
        private let lost = UITapGestureRecognizer()

        override init() {
            super.init()
            press.addTarget(self, action: #selector(heard))
            press.minimumPressDuration = 0
            press.cancelsTouchesInView = false
            lost.addTarget(self, action: #selector(caught))
            for recognizer in [press, lost] {
                recognizer.allowedPressTypes = [NSNumber(value: UIPress.PressType.menu.rawValue)]
                recognizer.delegate = self
            }
        }

        func listen(in window: UIWindow?) {
            for recognizer in [press, lost] {
                recognizer.view?.removeGestureRecognizer(recognizer)
                window?.addGestureRecognizer(recognizer)
            }
        }

        @objc private func heard(_ press: UIGestureRecognizer) {
            if press.state == .began { action() }
        }

        @objc private func caught() { whenLost?() }

        func gestureRecognizer(_ recognizer: UIGestureRecognizer, shouldReceive _: UIPress) -> Bool {
            guard recognizer === lost else { return true }
            guard whenLost != nil, let window = recognizer.view as? UIWindow else { return false }
            return isDeaf(window)
        }

        /// Nothing hears a press while nothing has the focus, or while what has it is on its way out. The choices of
        /// the filter keep it until they have closed, and by then they are no longer part of what is presented.
        private func isDeaf(_ window: UIWindow) -> Bool {
            guard let focused = UIFocusSystem.focusSystem(for: window)?.focusedItem else { return true }
            let root = window.rootViewController
            if let presented = root?.presentedViewController { return presented.isBeingDismissed }
            guard let view = focused as? UIView, let page = root?.view else { return false }
            return !view.isDescendant(of: page)
        }

        func gestureRecognizer(
            _: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith _: UIGestureRecognizer
        ) -> Bool { true }
    }
}
