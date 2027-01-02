import SwiftUI

/// The box, or the side of the page that chat is docked at. The messages are only looked at. What stands above them can
/// be dismissed.
struct TVChatBox: View {
    let tv: TVChatModel
    /// nil where there is no remote.
    var focus: WatchFocus?

    private var chat: ChatModel { tv.chat }
    private var choices: ChatChoices { tv.choices }

    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: choices.isDocked ? 0 : CGFloat(20).onTV) }

    var body: some View {
        VStack(spacing: CGFloat(12).onTV) {
            VStack(spacing: CGFloat(14).onTV) {
                above
                ZStack {
                    ChatList(chat: chat, margin: 0, edges: .zero)
                    if !chat.hasRows { TVQuietChat(connection: chat.snapshot.connection) }
                }
                .clipped()
            }
            // Next to the newest message, which is where one looks.
            if chat.snapshot.connection == .reconnecting { ReconnectingPill() }
            // A low box has no room for it below a notice with its button.
            if choices.isRoomy || focus?.remote.isOnNotice != true { FromYourPhone() }
        }
        .padding(.horizontal, CGFloat(choices.isDocked ? 24 : 18).onTV)
        .padding(.top, CGFloat(14).onTV)
        .padding(.bottom, CGFloat(choices.isDocked ? 22 : 10).onTV)
        .frame(width: choices.frame.width.onTV, height: choices.frame.height.onTV)
        .background {
            if choices.pictureBeside == nil {
                TVChatGround(ground: chat.ground, shape: shape, hasEdge: !choices.isDocked)
            } else {
                Self.solid
            }
        }
        .clipShape(shape)
        .at(choices.frame)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Chat")
    }

    private static let solid = Color(.sRGB, red: 0x0E / 255, green: 0x0F / 255, blue: 0x11 / 255)

    @ViewBuilder private var above: some View {
        let notices = tv.notices
        let hasTrouble = chat.snapshot.sevenTvFails && (choices.isRoomy || notices.isEmpty)
        if hasTrouble || !notices.isEmpty {
            VStack(spacing: CGFloat(8).onTV) {
                if hasTrouble {
                    TVNoticeHead(icon: .smile) { Text("7TV isn't responding") }.tvNotice()
                }
                ForEach(notices) { TVNotice(notice: $0, isOpen: choices.isRoomy, focus: focus) }
            }
            .padding(.top, CGFloat(4).onTV)
        }
    }
}

/// By itself, so that it isn't drawn again with every message.
struct TVChatGround: View {
    let ground: ChatModel.Ground
    let shape: RoundedRectangle
    var hasEdge = true
    @Environment(\.asksForSolid) private var asksForSolid

    private static let fill = Color(.sRGB, red: 0x16 / 255, green: 0x18 / 255, blue: 0x1C / 255)

    private static let least = 0.4

    var body: some View {
        if asksForSolid {
            shape.fill(Self.fill).overlay { edge(0.28) }
        } else if ground.isFrosted {
            shape.fill(Self.fill.opacity(max(Self.least, ground.overBlur))).background(.ultraThinMaterial, in: shape)
                .overlay { edge(0.16) }
        } else {
            shape.fill(Self.fill.opacity(max(Self.least, ground.strength))).overlay { edge(0.16) }
        }
    }

    @ViewBuilder private func edge(_ strength: Double) -> some View {
        if hasEdge { shape.strokeBorder(.white.opacity(strength), lineWidth: CGFloat(1).onTV) }
    }
}

private struct TVNotice: View {
    let notice: ChatNoticeModel
    /// All of it, and not only its first line.
    let isOpen: Bool
    let focus: WatchFocus?
    @Environment(\.colors) private var colors

    var body: some View {
        let spot = WatchSpot.notice(notice.id)
        VStack(alignment: .leading, spacing: CGFloat(8).onTV) {
            TVNoticeHead(icon: notice.icon) { NoticeTitle(notice: notice) }
            if !notice.text.isEmpty {
                // Nobody can scroll to the rest, and chat needs room too.
                Text(notice.text).textStyle(ChatText.message).foregroundStyle(colors.text).lineLimit(isOpen ? 5 : 1)
            }
            if isOpen { AnswerBars(notice: notice) }
            if let focus, focus.remote.spot == spot {
                WatchButton(spot: spot, focus: focus) { DismissLabel() }.accessibilityLabel("Dismiss")
            }
        }
        .tvNotice()
    }
}

private struct DismissLabel: View {
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(8).onTV) {
            Icon(name: .close, side: CGFloat(18).onTV)
            Text("Dismiss").textStyle(Tokens.Text.TV.button)
        }
        .foregroundStyle(colors.onText)
        .padding(.leading, CGFloat(14).onTV)
        .padding(.trailing, CGFloat(18).onTV)
        .frame(height: CGFloat(36).onTV)
        .background(colors.text, in: Capsule())
    }
}

private struct TVNoticeHead<Title: View>: View {
    let icon: IconName
    @ViewBuilder let title: Title
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(8).onTV) {
            Icon(name: icon, side: CGFloat(18).onTV)
            title.textStyle(ChatText.head).lineLimit(1)
        }
        .foregroundStyle(colors.textQuiet)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

extension View {
    fileprivate func tvNotice() -> some View {
        padding(.horizontal, CGFloat(14).onTV)
            .padding(.vertical, CGFloat(12).onTV)
            .background(.white.opacity(0.1), in: RoundedRectangle(cornerRadius: CGFloat(16).onTV))
    }
}

/// What stands there while there is no message yet.
private struct TVQuietChat: View {
    let connection: ChatSnapshot.Connection
    @Environment(\.colors) private var colors

    var body: some View {
        switch connection {
        case .none, .reconnecting: EmptyView()
        case .joining: line(.sync, "Joining chat")
        case .cantConnect: line(.alert, "Can't connect to chat. Trying again.")
        case .connected: QuietChat(colour: colors.onVideoQuiet)
        }
    }

    private func line(_ icon: IconName, _ text: String) -> some View {
        ChatLine(icon: icon, text: text, style: ChatText.small, gap: 8, colour: colors.onVideo)
            .frame(maxHeight: .infinity, alignment: .bottom)
    }
}

/// Nobody writes with a remote.
private struct FromYourPhone: View {
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(7).onTV) {
            Icon(name: .phone, side: CGFloat(17).onTV)
            Text("Chat from your phone").textStyle(ChatText.head).lineLimit(1)
        }
        .foregroundStyle(colors.onVideoQuiet)
        .frame(maxWidth: .infinity)
        .frame(height: CGFloat(34).onTV)
        .background(.white.opacity(0.1), in: Capsule())
        .accessibilityElement(children: .combine)
    }
}
