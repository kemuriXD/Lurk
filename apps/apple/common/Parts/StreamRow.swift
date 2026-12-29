import SwiftUI

/// One live channel of a list: picture, name, title, viewers and category. All text stays on one line.
struct StreamRow: View {
    let row: StreamRowModel
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 16) {
                Picture(address: row.picture, channel: row.id)
                    .frame(width: Tokens.Space.Phone.pictureWidth, height: Tokens.Space.Phone.pictureHeight)
                    .clipShape(RoundedRectangle(cornerRadius: Tokens.Space.Phone.pictureCorner))
                StreamLines(row: row)
            }
            .frame(minHeight: Tokens.Space.Phone.rowHeight)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressedStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(row.spoken)
        .accessibilityAddTraits(.isButton)
        .accessibilityAction(.default, action)
    }
}

/// The three lines beside the picture. Their heights are fixed by the text size alone, so that emoji or another
/// script can't make a row higher.
private struct StreamLines: View {
    let row: StreamRowModel
    @Environment(\.colors) private var colors
    @ScaledMetric(relativeTo: .body) private var nameLine = LineHeight.of(Tokens.Text.Phone.name)
    @ScaledMetric(relativeTo: .body) private var detailLine = LineHeight.of(Tokens.Text.Phone.detail)

    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 6) {
                Text(row.name).textStyle(Tokens.Text.Phone.name).foregroundStyle(colors.text)
                PlatformBadge(service: row.service)
            }
            .frame(height: nameLine)
            Text(row.title)
                .textStyle(Tokens.Text.Phone.detail)
                .foregroundStyle(colors.text)
                .frame(height: detailLine)
            HStack(spacing: 7) {
                HStack(spacing: 8) {
                    LiveDot(moving: true)
                    Text(row.viewers).textStyle(Tokens.Text.Phone.number).fixedSize()
                }
                if let category = row.category {
                    Text("·").textStyle(Tokens.Text.Phone.detail)
                    Text(category).textStyle(Tokens.Text.Phone.detail)
                }
            }
            .foregroundStyle(colors.textQuiet)
            .frame(height: detailLine)
        }
        .lineLimit(1)
        .truncationMode(.tail)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// How high a line of Geist is at the usual text size.
enum LineHeight {
    static func of(_ style: TextToken) -> CGFloat {
        style.size * (style.line ?? 1.3) * Geist.pointsPerUnit
    }
}

/// A plain button that only fades while it is held.
struct PressedStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(configuration.isPressed ? 0.6 : 1)
    }
}
