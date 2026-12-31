import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Keeps as much of each side free as another device would, whatever this one keeps.
final class EdgedHost: UIHostingController<AnyView> {
    var wanted = UIEdgeInsets.zero

    override func viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        guard let own = view.window?.safeAreaInsets else { return }
        let more = UIEdgeInsets(
            top: wanted.top - own.top, left: wanted.left - own.left, bottom: wanted.bottom - own.bottom,
            right: wanted.right - own.right
        )
        if additionalSafeAreaInsets != more { additionalSafeAreaInsets = more }
    }
}

/// A page of the phone app in a window of its own, at the size and edges of the drawings.
@MainActor
struct Screen {
    static let size = CGSize(width: 402, height: 874)

    let window: UIWindow
    private let host: EdgedHost

    init(
        _ view: some View, size: CGSize = Screen.size, top: CGFloat = 62, bottom: CGFloat = 34, sides: CGFloat = 0,
        light: Bool = false
    ) throws {
        Accessibility.turnOn()
        window = try testWindow()
        window.frame = CGRect(origin: .zero, size: size)
        host = EdgedHost(rootView: AnyView(view.lurkTheme(light: light)))
        host.wanted = UIEdgeInsets(top: top, left: sides, bottom: bottom, right: sides)
        window.rootViewController = host
        window.isHidden = false
        window.layoutIfNeeded()
    }

    /// Drawn at twice the size of its points on every device.
    func image() -> UIImage { window.picture(scale: 2) }

    func compare(_ name: String, testName: String, file: StaticString = #filePath) {
        comparePicture(window.pictureAtRest(scale: 2), name, testName: testName, file: file)
    }

    /// One of the system's menus is open, and no longer on its way.
    var showsMenu: Bool { host.presentedViewController.map { !$0.isBeingPresented } ?? false }

    func close() {
        window.isHidden = true
        window.rootViewController = nil
    }

    /// The list on screen: the tallest scroll view that can be seen.
    func list() throws -> UIScrollView {
        var found: [UIScrollView] = []
        func search(_ view: UIView) {
            if let scroll = view as? UIScrollView { found.append(scroll) }
            view.subviews.forEach(search)
        }
        search(window)
        return try #require(found.max { $0.contentSize.height < $1.contentSize.height })
    }

    /// Where the first row's picture stands at this moment.
    func firstPicture() throws -> CGFloat {
        let size = CGSize(width: Tokens.Space.Phone.pictureWidth, height: Tokens.Space.Phone.pictureHeight)
        var found: [CGFloat] = []
        func search(_ layer: CALayer) {
            if layer.bounds.size == size { found.append(layer.convert(layer.bounds, to: window.layer).minY) }
            layer.sublayers?.forEach(search)
        }
        search(window.layer)
        return try #require(found.min())
    }

    func scroll(to offset: CGFloat) async throws {
        try list().setContentOffset(CGPoint(x: 0, y: offset), animated: false)
        await settle(for: 0.3)
    }
}

extension UIScrollView {
    /// Its first row stands right under the title.
    var isAtTop: Bool { abs(contentOffset.y + adjustedContentInset.top) < 0.5 }
}
