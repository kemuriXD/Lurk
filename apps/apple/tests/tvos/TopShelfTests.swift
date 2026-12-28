import TVServices
import Testing
import UIKit

/// The extension that fills the home screen above the dock. Its code is in these tests as well, with its pictures.
@MainActor
struct TopShelfTests {
    @Test func showsOnePictureAndNothingToReadOrPress() async throws {
        let content = try #require(await TopShelf().loadTopShelfContent() as? TVTopShelfCarouselContent)
        #expect(content.style == .actions)
        #expect(content.items.count == 1)
        let item = try #require(content.items.first)
        #expect(item.title == nil && item.contextTitle == nil && item.summary == nil)
        #expect(item.playAction == nil && item.displayAction == nil)
        #expect(item.previewVideoURL == nil)
        #expect(try pixels(item.imageURL(for: .screenScale1x)) == CGSize(width: 1920, height: 1080))
        #expect(try pixels(item.imageURL(for: .screenScale2x)) == CGSize(width: 3840, height: 2160))
    }

    @Test func isInTheAppWithItsPictures() throws {
        let folder = try #require(Bundle.main.builtInPlugInsURL)
        let shelf = try #require(Bundle(url: folder.appending(path: "LurkTopShelf.appex")))
        let app = try #require(Bundle.main.bundleIdentifier)
        #expect(shelf.bundleIdentifier == app + ".topshelf")
        for key in ["CFBundleShortVersionString", "CFBundleVersion"] {
            let version = try #require(shelf.object(forInfoDictionaryKey: key) as? String)
            #expect(version == Bundle.main.object(forInfoDictionaryKey: key) as? String)
        }
        let point = try #require(shelf.object(forInfoDictionaryKey: "NSExtension") as? [String: String])
        #expect(point["NSExtensionPointIdentifier"] == "com.apple.tv-top-shelf")
        #expect(point["NSExtensionPrincipalClass"] == "LurkTopShelf.TopShelf")

        for picture in TopShelf.pictures {
            #expect(shelf.url(forResource: picture, withExtension: "png") != nil, "\(picture) is missing")
        }
    }

    private func pixels(_ url: URL?) throws -> CGSize {
        let url = try #require(url)
        #expect(url.isFileURL)
        return try #require(UIImage(contentsOfFile: url.path)).size
    }
}
