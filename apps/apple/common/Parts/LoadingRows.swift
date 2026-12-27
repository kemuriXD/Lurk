import SwiftUI

/// The shape of the list while its first page is on the way.
struct LoadingRows: View {
    /// The three widths of the lines go round.
    private static let widths: [(CGFloat, CGFloat, CGFloat)] = [(120, 200, 80), (108, 188, 68), (96, 176, 56)]
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: Tokens.Space.Phone.rowStep - Tokens.Space.Phone.rowHeight) {
            ForEach(0..<8, id: \.self) { index in
                row(Self.widths[index % Self.widths.count])
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Loading")
    }

    private func row(_ widths: (CGFloat, CGFloat, CGFloat)) -> some View {
        HStack(spacing: 16) {
            RoundedRectangle(cornerRadius: Tokens.Space.Phone.pictureCorner)
                .fill(colors.surface)
                .frame(width: Tokens.Space.Phone.pictureWidth, height: Tokens.Space.Phone.pictureHeight)
            VStack(alignment: .leading, spacing: 10) {
                line(widths.0, height: 12, colour: colors.surfaceHigh)
                line(widths.1, height: 10, colour: colors.surface)
                line(widths.2, height: 10, colour: colors.surface)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func line(_ width: CGFloat, height: CGFloat, colour: Color) -> some View {
        RoundedRectangle(cornerRadius: 5).fill(colour).frame(maxWidth: width).frame(height: height)
    }
}
