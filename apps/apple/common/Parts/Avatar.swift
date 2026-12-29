import SwiftUI

/// A channel's profile picture in a circle. A channel without one shows a person.
struct Avatar: View {
    let address: URL?
    /// Whose picture it is.
    let channel: String
    let side: CGFloat
    @Environment(\.colors) private var colors

    var body: some View {
        ZStack {
            if let address {
                Picture(address: address, channel: "avatar \(channel)")
            } else {
                colors.surface
                Icon(name: .person, side: side / 2).foregroundStyle(colors.textQuiet)
            }
        }
        .frame(width: side, height: side)
        .clipShape(Circle())
    }
}
