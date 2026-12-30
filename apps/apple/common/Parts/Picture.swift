import SwiftUI

private struct PicturesKey: EnvironmentKey {
    static let defaultValue = Pictures()
}

extension EnvironmentValues {
    var pictures: Pictures {
        get { self[PicturesKey.self] }
        set { self[PicturesKey.self] = newValue }
    }

    /// What a movement goes by instead of its own time, for a test that looks at it on the way.
    @Entry var movement: Animation?
}

/// A channel's picture, filling the space it is given. Until it is there, and without one, `ground` shows.
struct Picture: View {
    let address: URL?
    /// Whose picture it is.
    var channel: String?
    /// nil: the surface.
    var ground: Color?
    @Environment(\.colors) private var colors
    @Environment(\.pictures) private var pictures
    @Environment(\.displayScale) private var scale
    @Environment(\.holdsStill) private var holdsStill
    @Environment(\.movement) private var movement
    @State private var loaded: Loaded?

    /// The picture last loaded here, and what it was asked for.
    private struct Loaded {
        let address: URL
        let channel: String?
        let picture: UIImage
    }

    var body: some View {
        GeometryReader { space in
            ZStack {
                ground ?? colors.surface
                if let picture = shown {
                    Image(uiImage: picture)
                        .resizable()
                        .scaledToFill()
                        .frame(width: space.size.width, height: space.size.height)
                        .clipped()
                        .transition(.opacity)
                }
            }
            // It fades in over the ground when it arrives. One that is here already is there at once.
            .animation(holdsStill ? nil : movement ?? .easeOut(duration: 0.15), value: shown != nil)
            .task(id: address) {
                guard let address else { return }
                let pixels = max(space.size.width, space.size.height) * scale
                if let picture = await pictures.load(address, for: channel, pixels: pixels) {
                    loaded = Loaded(address: address, channel: channel, picture: picture)
                }
            }
        }
        .accessibilityHidden(true)
    }

    /// The picture of the address in hand, or else the channel's one before it: a preview's address changes every few
    /// minutes. Never another channel's, which a row can be given.
    private var shown: UIImage? {
        guard let address else { return nil }
        if let loaded, loaded.address == address { return loaded.picture }
        if let picture = pictures.shown(address, for: channel) { return picture }
        guard let loaded, let channel, loaded.channel == channel else { return nil }
        return loaded.picture
    }
}
