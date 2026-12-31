import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Every page fades out behind the bar, whether a list stands there or not.
@MainActor
struct FadeTests {
    @Test(arguments: [PhoneModel.Tab.browse, .following], [false, true])
    func thePageGetsDarkTowardsItsEnd(on tab: PhoneModel.Tab, whileLoading: Bool) async throws {
        let page: Browse.LivePage = whileLoading ? Browse.LivePage.Loading.shared : Browse.LivePage.Offline.shared
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed(liveState(page: page))))
        phone.openingEnded()
        phone.tab = tab
        let screen = try Screen(PhoneRoot(model: phone).environment(\.holdsStill, true))
        defer { screen.close() }
        // Beside the bar and everything else.
        await settle(until: { (try? red(of: screen.image(), down: 868)).map { $0 <= 4 } ?? false }, for: 20)
        let image = screen.image()
        #expect(try red(of: image, down: 700) == 14)
        #expect((8...10).contains(try red(of: image, down: 772)))
        #expect(try red(of: image, down: 868) <= 4)
    }

    private func red(of image: UIImage, down place: CGFloat) throws -> UInt8 {
        let spot = CGRect(x: 6 * image.scale, y: place * image.scale, width: 1, height: 1)
        let part = try #require(image.cgImage?.cropping(to: spot))
        var pixel = [UInt8](repeating: 0, count: 4)
        let context = CGContext(
            data: &pixel, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        )
        context?.draw(part, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        return pixel[0]
    }
}
