import SwiftUI
import UIKit

extension View {
    /// Cuts a text's box to its capitals and its last baseline. The drawings measure the gaps of a message from the
    /// letters themselves.
    func toLetters(_ style: TextToken) -> some View {
        modifier(LetterBox(style: style))
    }
}

private struct LetterBox: ViewModifier {
    let style: TextToken
    @ScaledMetric(relativeTo: .body) private var scale: CGFloat = 1

    func body(content: Content) -> some View {
        let size = style.size * Geist.pointsPerUnit * scale
        let font = UIFont(name: Geist.name(style.weight), size: size) ?? .systemFont(ofSize: size)
        content
            .padding(.top, font.capHeight - font.ascender)
            .padding(.bottom, font.descender)
    }
}
