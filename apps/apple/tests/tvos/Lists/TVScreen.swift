import SwiftUI
import UIKit

@testable import LurkApple

/// A page of the TV app in a window of its own.
@MainActor
struct TVScreen {
    static let size = CGSize(width: 1920, height: 1080)

    let window: UIWindow

    init(_ view: some View) throws {
        window = try testWindow()
        window.frame = CGRect(origin: .zero, size: Self.size)
        let host = UIHostingController(rootView: view.lurkTheme())
        host.safeAreaRegions = []
        window.rootViewController = host
        window.makeKeyAndVisible()
        window.layoutIfNeeded()
    }

    func compare(_ name: String, testName: String, file: StaticString = #filePath) {
        comparePicture(window.picture(scale: 1), name, testName: testName, file: file)
    }

    func close() {
        window.isHidden = true
        window.rootViewController = nil
    }
}

extension TVModel {
    convenience init(
        _ feed: FakeFeed, spotlight: FakeSpotlight? = nil, flight: PreviewFlight? = nil,
        now: @escaping () -> ContinuousClock.Instant = { .now }
    ) {
        self.init(
            live: LiveModel(feed: feed), spotlight: spotlight ?? FakeSpotlight(spotlightState([])), flight: flight,
            now: now
        )
    }
}
