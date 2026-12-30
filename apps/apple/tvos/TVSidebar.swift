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
        .onReceive(NotificationCenter.default.publisher(for: UIFocusSystem.didUpdateNotification)) { news in
            let context = news.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext
            if context?.nextFocusedItem != nil { model.focusFound() }
        }
        .modifier(MenuTop())
    }
}

/// The account and the time above the rows, to be read only. Before tvOS 27 the menu has no room for them.
private struct MenuTop: ViewModifier {
    func body(content: Content) -> some View {
        if #available(tvOS 27, *) {
            content.tabViewSidebarHeader { AccountAndTime() }
        } else {
            content
        }
    }
}

private struct AccountAndTime: View {
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 0) {
            Icon(name: .person, side: CGFloat(15).onTV)
                .frame(width: CGFloat(26).onTV, height: CGFloat(26).onTV)
                .background(.white.opacity(0.12), in: Circle())
            Text("Sign in").later(.signIn).padding(.leading, CGFloat(3).onTV)
            Spacer(minLength: 0)
            TimelineView(.everyMinute) {
                Text($0.date, format: .dateTime.hour().minute()).foregroundStyle(colors.textQuiet)
            }
        }
        .foregroundStyle(colors.text)
        // As in the system's rows.
        .font(.system(size: 25, weight: .medium))
        .lineLimit(1)
        // In line with the icons and names of the system's rows, and no further from the first than that is from the
        // next. The system keeps more room than this below what it is given.
        .padding(.leading, CGFloat(3.5).onTV)
        .padding(.trailing, CGFloat(8).onTV)
        .padding(.top, CGFloat(7).onTV)
        .padding(.bottom, CGFloat(-20).onTV)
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

    func makeCoordinator() -> Listener { Listener() }

    func makeUIView(context: Context) -> UIView {
        let view = Place()
        view.isUserInteractionEnabled = false
        view.listener = context.coordinator
        return view
    }

    func updateUIView(_: UIView, context: Context) { context.coordinator.action = action }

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
        private var press: UILongPressGestureRecognizer?

        func listen(in window: UIWindow?) {
            if let press { press.view?.removeGestureRecognizer(press) }
            press = nil
            guard let window else { return }
            let press = UILongPressGestureRecognizer(target: self, action: #selector(heard))
            press.minimumPressDuration = 0
            press.allowedPressTypes = [NSNumber(value: UIPress.PressType.menu.rawValue)]
            press.cancelsTouchesInView = false
            press.delegate = self
            window.addGestureRecognizer(press)
            self.press = press
        }

        @objc private func heard(_ press: UIGestureRecognizer) {
            if press.state == .began { action() }
        }

        func gestureRecognizer(
            _: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith _: UIGestureRecognizer
        ) -> Bool { true }
    }
}
