import SwiftUI

private struct PicturesKey: EnvironmentKey {
    static let defaultValue = Pictures()
}

extension EnvironmentValues {
    var pictures: Pictures {
        get { self[PicturesKey.self] }
        set { self[PicturesKey.self] = newValue }
    }
}

/// A channel's picture, filling the space it is given. Until it is there, and without one, the surface shows.
struct Picture: View {
    let address: URL?
    @Environment(\.colors) private var colors
    @Environment(\.pictures) private var pictures
    @Environment(\.displayScale) private var scale
    @State private var loaded: (URL, UIImage)?

    var body: some View {
        GeometryReader { space in
            ZStack {
                colors.surface
                if let picture = shown {
                    Image(uiImage: picture)
                        .resizable()
                        .scaledToFill()
                        .frame(width: space.size.width, height: space.size.height)
                        .clipped()
                }
            }
            .task(id: address) {
                guard let address else { return }
                let pixels = max(space.size.width, space.size.height) * scale
                if let picture = await pictures.load(address, pixels: pixels) { loaded = (address, picture) }
            }
        }
        .accessibilityHidden(true)
    }

    /// Only ever the picture of the address in hand: a row can be given another channel.
    private var shown: UIImage? {
        guard let address else { return nil }
        if let loaded, loaded.0 == address { return loaded.1 }
        return pictures.cached(address)
    }
}
