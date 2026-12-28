import TVServices

/// Fills the home screen above the dock while Lurk is focused: the logo, and nothing that leads anywhere. tvOS puts a
/// mirror image under the app's own picture, so that one can't have the logo in the middle. A full screen one can.
final class TopShelf: TVTopShelfContentProvider {
    static let pictures = ["Top Shelf 1x", "Top Shelf 2x"]

    override func loadTopShelfContent(completionHandler: @escaping ((any TVTopShelfContent)?) -> Void) {
        let logo = TVTopShelfCarouselItem(identifier: "logo")
        for (picture, scale) in zip(Self.pictures, [TVTopShelfItem.ImageTraits.screenScale1x, .screenScale2x]) {
            logo.setImageURL(Bundle(for: Self.self).url(forResource: picture, withExtension: "png"), for: scale)
        }
        completionHandler(TVTopShelfCarouselContent(style: .actions, items: [logo]))
    }
}
