import Observation
import SwiftUI

/// Chat over the picture, which a button of the player hides and shows again.
@MainActor
@Observable
final class TVChatModel {
    let chat: ChatModel
    var isOn = true

    init(chat: ChatModel) { self.chat = chat }
}

/// The box in the place where it starts. It is only looked at: the remote never goes into it.
struct TVChatBox: View {
    let chat: ChatModel

    private let shape = RoundedRectangle(cornerRadius: CGFloat(20).onTV)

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
            FromYourPhone()
        }
        .padding(.horizontal, CGFloat(18).onTV)
        .padding(.top, CGFloat(14).onTV)
        .padding(.bottom, CGFloat(10).onTV)
        .frame(width: CGFloat(298).onTV, height: CGFloat(476).onTV)
        .background { TVChatGround(ground: chat.ground, shape: shape) }
        .clipShape(shape)
        .padding(.leading, CGFloat(638).onTV)
        .padding(.top, CGFloat(32).onTV)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Chat")
    }

    @ViewBuilder private var above: some View {
        if chat.snapshot.sevenTvFails || !chat.snapshot.notices.isEmpty {
            VStack(spacing: CGFloat(8).onTV) {
                if chat.snapshot.sevenTvFails {
                    TVNoticeHead(icon: .smile) { Text("7TV isn't responding") }.tvNotice()
                }
                ForEach(chat.snapshot.notices) { TVNotice(notice: $0) }
            }
            .padding(.top, CGFloat(4).onTV)
        }
    }
}

/// By itself, so that it isn't drawn again with every message.
private struct TVChatGround: View {
    let ground: ChatModel.Ground
    let shape: RoundedRectangle
    @Environment(\.asksForSolid) private var asksForSolid

    private static let fill = Color(.sRGB, red: 0x16 / 255, green: 0x18 / 255, blue: 0x1C / 255)

    private static let least = 0.4

    var body: some View {
        if asksForSolid {
            shape.fill(Self.fill).overlay { edge(0.28) }
        } else if ground.isFrosted {
            shape.fill(Self.fill.opacity(0.62)).background(.ultraThinMaterial, in: shape).overlay { edge(0.16) }
        } else {
            shape.fill(Self.fill.opacity(max(Self.least, ground.strength))).overlay { edge(0.16) }
        }
    }

    private func edge(_ strength: Double) -> some View {
        shape.strokeBorder(.white.opacity(strength), lineWidth: CGFloat(1).onTV)
    }
}

private struct TVNotice: View {
    let notice: ChatNoticeModel
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(8).onTV) {
            TVNoticeHead(icon: notice.icon) { NoticeTitle(notice: notice) }
            if !notice.text.isEmpty {
                // Nobody can scroll to the rest, and chat needs room too.
                Text(notice.text).textStyle(ChatText.message).foregroundStyle(colors.text).lineLimit(5)
            }
            AnswerBars(notice: notice)
        }
        .tvNotice()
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
