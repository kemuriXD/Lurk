import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// A page of the phone app in a window of its own, at the size and edges of the drawings.
@MainActor
struct Screen {
    static let size = CGSize(width: 402, height: 874)

    let window: UIWindow

    init(
        _ view: some View, size: CGSize = Screen.size, top: CGFloat = 62, bottom: CGFloat = 34, sides: CGFloat = 0,
        light: Bool = false
    ) throws {
        Accessibility.turnOn()
        window = try testWindow()
        window.frame = CGRect(origin: .zero, size: size)
        let edges = EdgeInsets(top: top, leading: sides, bottom: bottom, trailing: sides)
        let host = UIHostingController(rootView: view.environment(\.screenInsets, edges).lurkTheme(light: light))
        host.safeAreaRegions = []
        window.rootViewController = host
        window.isHidden = false
        window.layoutIfNeeded()
    }

    /// Drawn at twice the size of its points on every device.
    func image() -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 2
        format.preferredRange = .standard
        return UIGraphicsImageRenderer(size: window.bounds.size, format: format).image { _ in
            window.drawHierarchy(in: window.bounds, afterScreenUpdates: true)
        }
    }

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

    func scroll(to offset: CGFloat) async throws {
        try list().setContentOffset(CGPoint(x: 0, y: offset), animated: false)
        await settle(for: 0.3)
    }
}
