import SwiftUI

/// A line around chat while the arrows move it or change its size, and what they do.
struct TVChatPlacing: View {
    let focus: WatchFocus

    private static let arrow: CGFloat = 40
    private static let gap: CGFloat = 10
    private static let edge: CGFloat = 3

    private var chat: TVChatModel { focus.remote.chat }

    var body: some View {
        if let page = chat.page, !page.isList {
            let frame = chat.choices.frame
            ZStack(alignment: .topLeading) {
                WatchButton(spot: .placing, focus: focus) { Color.clear }
                    .accessibilityLabel(Self.hints(page, chat.choices).joined(separator: ". "))
                outline(frame)
                ForEach([MoveCommandDirection.up, .down, .left, .right], id: \.self) { way in
                    // An arrow that does nothing more isn't there.
                    if chat.choices.step(way, on: page) != nil, let at = place(of: way, on: page, frame) {
                        Arrow(way: way).frame(width: Self.arrow.onTV, height: Self.arrow.onTV).at(at)
                    }
                }
                Hints(lines: Self.hints(page, chat.choices))
                    .padding(TVChatPlan.margin.onTV)
                    .frame(
                        width: TVWatch.size.width, height: TVWatch.size.height,
                        alignment: chat.choices.isOnLeft ? .bottomTrailing : .bottomLeading)
            }
        }
    }

    @ViewBuilder private func outline(_ frame: CGRect) -> some View {
        if chat.choices.isDocked {
            Rectangle().fill(Tokens.dark.accent)
                .at(CGRect(x: frame.minX - Self.edge / 2, y: 0, width: Self.edge, height: frame.height))
        } else {
            RoundedRectangle(cornerRadius: CGFloat(20).onTV)
                .strokeBorder(Tokens.dark.accent, lineWidth: CGFloat(2.5).onTV)
                .at(frame)
        }
    }

    /// Next to the edge that moves. Chat that is docked has both arrows next to its only one.
    private func place(of way: MoveCommandDirection, on page: TVChatPage, _ frame: CGRect) -> CGRect? {
        let isMoving = page == .move
        let choices = chat.choices
        let before = frame.minX - Self.gap - Self.arrow
        let hasBoth = choices.isDocked && choices.step(.right, on: page) != nil
        var at = CGPoint(x: frame.midX - Self.arrow / 2, y: frame.midY - Self.arrow / 2)
        switch way {
        case .up:
            guard isMoving || !choices.growsDown else { return nil }
            at.y = frame.minY - Self.gap - Self.arrow
        case .down:
            guard isMoving || choices.growsDown else { return nil }
            at.y = frame.maxY + Self.gap
        case .left:
            guard isMoving || !choices.isOnLeft else { return nil }
            at.x = hasBoth ? before - Self.arrow - Self.gap / 2 : before
        case .right:
            guard isMoving || choices.isDocked || choices.isOnLeft else { return nil }
            at.x = choices.isDocked ? before : frame.maxX + Self.gap
        @unknown default: return nil
        }
        return CGRect(origin: at, size: CGSize(width: Self.arrow, height: Self.arrow))
    }

    /// What is being changed, and then what each key does.
    private static func hints(_ page: TVChatPage, _ choices: ChatChoices) -> [String] {
        let wider = "Left and right for wider or narrower"
        let done = "Press Back when it looks right"
        if page == .move { return ["Move chat with the arrows", "Click to change its size", done] }
        if choices.isDocked {
            let width =
                switch choices.dockedWidth {
                case .narrow: "Narrow, the least"
                case .medium: "Medium width"
                case .wide: "Wide, the most"
                }
            return [width, wider, done]
        }
        return ["\(choices.messagesShown) messages", "Up and down for more or fewer", wider, done]
    }
}

extension CGRect {
    var onTV: CGRect { CGRect(x: minX.onTV, y: minY.onTV, width: width.onTV, height: height.onTV) }
}

extension View {
    /// Puts it somewhere on the page, in the measure of the drawings.
    func at(_ frame: CGRect) -> some View {
        self.frame(width: frame.width.onTV, height: frame.height.onTV)
            .padding(.leading, frame.minX.onTV)
            .padding(.top, frame.minY.onTV)
    }
}

private struct Arrow: View {
    let way: MoveCommandDirection

    private var icon: IconName {
        switch way {
        case .up: .up
        case .down: .down
        case .left: .left
        default: .right
        }
    }

    var body: some View {
        Icon(name: icon, side: CGFloat(24).onTV)
            .foregroundStyle(Tokens.dark.accent)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Tokens.dark.background.opacity(0.8), in: Circle())
            .accessibilityHidden(true)
    }
}

private struct Hints: View {
    let lines: [String]
    @Environment(\.colors) private var colors

    private let shape = RoundedRectangle(cornerRadius: CGFloat(20).onTV)

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(10).onTV) {
            Text(lines.first ?? "").textStyle(Tokens.Text.TV.section).foregroundStyle(colors.onVideo)
            ForEach(lines.dropFirst(), id: \.self) {
                Text($0).textStyle(Tokens.Text.TV.watchingTitle).foregroundStyle(colors.onVideoQuiet)
            }
        }
        .lineLimit(1)
        .padding(.horizontal, CGFloat(21).onTV)
        .padding(.vertical, CGFloat(19).onTV)
        .background { TVChatGround(ground: ChatModel.Ground(), shape: shape) }
        .accessibilityHidden(true)
        // Nobody presses anything for it to change, so it is read out by itself.
        .onChange(of: lines, initial: true) { _, lines in
            AccessibilityNotification.Announcement(lines.joined(separator: ". ")).post()
        }
    }
}
