import SwiftUI

/// One live channel of a TV list: its picture with the viewers and the running time on it, and under it whose it is
/// and what is on. Everything stands where it is drawn, whatever the names are.
struct TVCard: View {
    let row: StreamRowModel
    let isFocused: Bool
    let now: Date
    /// Its picture's name among the places on the screen.
    let place: String
    var size = CGSize(width: Tokens.Space.TV.pictureWidth.onTV, height: Tokens.Space.TV.pictureHeight.onTV)
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// As the system has it, which lifts the picture with it.
    @Environment(\.isFocused) private var hasFocus
    @Environment(\.colors) private var colors

    private enum Size {
        static let corner = Tokens.Space.TV.pictureCorner.onTV
        static let inset = CGFloat(7).onTV
        static let line = CGFloat(3).onTV
        /// How far the system lifts a picture out to each side, whatever its size. It keeps its shape.
        static var lift: CGFloat {
            if #available(tvOS 26, *) { CGFloat(10.5).onTV } else { CGFloat(15).onTV }
        }
    }

    private var drop: CGFloat { Self.drop(of: size, hasFocus: hasFocus, lessMotion: reduceMotion) }

    /// How far the lower edge of a picture comes down as the system lifts it.
    static func drop(of size: CGSize, hasFocus: Bool, lessMotion: Bool) -> CGFloat {
        hasFocus && !lessMotion ? Size.lift * size.height / size.width : 0
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(9).onTV) {
            // The system lifts it, or where nothing may move, a line goes around it.
            picture
                .hoverEffect(.highlight, isEnabled: !reduceMotion)
                .brightness(isFocused && reduceMotion ? 0.15 : 0)
                .overlay { if isFocused && reduceMotion { outline } }
            HStack(spacing: CGFloat(9).onTV) {
                Avatar(address: row.avatar, channel: row.id, side: CGFloat(34).onTV)
                about
            }
            .frame(height: CGFloat(36).onTV)
            .offset(y: drop)
            // The system takes longer to let a picture down than to lift it.
            .animation(.easeOut(duration: hasFocus ? 0.18 : 0.4), value: drop)
        }
        .frame(width: size.width)
    }

    private var picture: some View {
        Picture(address: row.picture, channel: row.id)
            .frame(width: size.width, height: size.height)
            .clipShape(RoundedRectangle(cornerRadius: Size.corner))
            .placed(place)
            .overlay(alignment: .bottom) { numbers }
    }

    /// Outside of the picture, so that it covers nothing.
    private var outline: some View {
        RoundedRectangle(cornerRadius: Size.corner + Size.line)
            .strokeBorder(.white, lineWidth: Size.line)
            .padding(-Size.line)
    }

    private var numbers: some View {
        HStack(spacing: 0) {
            HStack(spacing: CGFloat(8).onTV) {
                LiveDot(moving: true, side: CGFloat(7).onTV)
                Text(row.viewers).textStyle(Tokens.Text.TV.number)
            }
            .numberLabel(colors)
            Spacer(minLength: Size.inset)
            if let start = row.startedAt {
                ShortRunningTime(startedAt: start, now: now, style: Tokens.Text.TV.number).numberLabel(colors)
            }
        }
        .foregroundStyle(colors.onVideo)
        .padding(Size.inset)
    }

    private var about: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: CGFloat(6).onTV) {
                Text(row.name).textStyle(Tokens.Text.TV.name).foregroundStyle(colors.text)
                PlatformLogo(service: row.service, side: CGFloat(18).onTV)
            }
            .frame(height: CGFloat(19).onTV)
            Text(row.category ?? "")
                .textStyle(Tokens.Text.TV.detail)
                .foregroundStyle(colors.textQuiet)
                .frame(height: CGFloat(17).onTV)
        }
        .lineLimit(1)
        .truncationMode(.tail)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

extension View {
    /// A number on a picture, on a dark label of its own.
    fileprivate func numberLabel(_ colors: ColorTokens) -> some View {
        lineLimit(1)
            .fixedSize()
            .padding(.horizontal, CGFloat(7).onTV)
            .frame(height: CGFloat(21).onTV)
            .background(colors.videoLabel, in: RoundedRectangle(cornerRadius: CGFloat(6).onTV))
    }
}
