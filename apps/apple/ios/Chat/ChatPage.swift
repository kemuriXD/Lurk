import SwiftUI

/// Chat under the video: the messages, what stands above them, and the line to write in.
struct ChatPage: View {
    let chat: ChatModel
    /// What the device keeps at the bottom.
    let bottom: CGFloat
    /// How often the viewer has asked for the newest message.
    @State private var toEnd = 0
    /// How high everything above the messages is.
    @State private var top: CGFloat = 0
    @Environment(\.holdsStill) private var holdsStill
    @Environment(\.accessibilityReduceMotion) private var lessMotion

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                ChatList(chat: chat, margin: Tokens.Space.Phone.margin, edges: edges, toEnd: toEnd)
                    .reads(.chat)
                if let quiet { quiet }
            }
            .clipped()
            .overlay(alignment: .bottom) { below }
            .overlay(alignment: .top) { above }
            ChatComposer(bottom: bottom)
        }
        .frame(maxHeight: .infinity)
        .animation(holdsStill ? nil : .easeOut(duration: 0.2), value: chat.snapshot)
        .animation(holdsStill ? nil : .easeOut(duration: 0.2), value: chat.following.missed > 0)
        .animation(holdsStill ? nil : .easeOut(duration: 0.2), value: chat.dismissed)
    }

    private var edges: UIEdgeInsets {
        UIEdgeInsets(top: hasAbove ? top + 20 : 12, left: 0, bottom: chat.snapshot.rules == nil ? 16 : 48, right: 0)
    }

    private var hasAbove: Bool { chat.dismissed != nil || chat.showsTrouble || !chat.snapshot.notices.isEmpty }

    /// VoiceOver stops at a stack with nothing in it, so there is none then.
    @ViewBuilder private var above: some View {
        if hasAbove {
            VStack(spacing: 8) {
                if let dismissed = chat.dismissed {
                    DismissedBar(name: dismissed.name) { chat.undoDismiss() }.padding(.top, 4)
                }
                ChatNotices(chat: chat)
            }
            .padding(.horizontal, Tokens.Space.Phone.margin)
            .onGeometryChange(for: CGFloat.self, of: \.size.height) { top = $0 }
            .padding(.top, 8)
            .reads(.notices)
        }
    }

    @ViewBuilder private var below: some View {
        let isReconnecting = chat.snapshot.connection == .reconnecting
        if chat.following.missed > 0 || isReconnecting || chat.snapshot.rules != nil {
            VStack(spacing: 8) {
                if chat.following.missed > 0 {
                    ChatPill(icon: .toNewest, text: newMessages) { toEnd += 1 }
                }
                if isReconnecting { ReconnectingPill() }
                if let rules = chat.snapshot.rules {
                    ChatLine(icon: .people, text: rules, style: ChatText.rules, gap: 8).padding(.horizontal, 24)
                }
            }
            .padding(.bottom, 12)
            .reads(.newMessages)
        }
    }

    private var newMessages: String {
        chat.following.missed == 1 ? "1 new message" : "\(chat.following.missed) new messages"
    }

    /// What stands there while there is no message yet.
    private var quiet: AnyView? {
        guard !chat.hasRows else { return nil }
        switch chat.snapshot.connection {
        case .none, .reconnecting: return nil
        case .joining: return AnyView(ChatBeginning(icon: .sync, text: "Joining chat", isLively: true))
        case .cantConnect:
            return AnyView(ChatBeginning(icon: .alert, text: "Can't connect to chat. Trying again.", isLively: false))
        case .connected: return AnyView(QuietChat())
        }
    }
}

/// Where the first message is going to be.
private struct ChatBeginning: View {
    let icon: IconName
    let text: String
    /// Something is being done.
    let isLively: Bool
    @Environment(\.colors) private var colors

    var body: some View {
        ChatLine(icon: icon, text: text, style: ChatText.small, gap: 8, iconColour: isLively ? colors.accent : nil)
            .padding(.horizontal, Tokens.Space.Phone.margin)
            .padding(.bottom, 16)
            .frame(maxHeight: .infinity, alignment: .bottom)
    }
}

/// The line to write in. Both controls wait for their pages.
struct ChatComposer: View {
    let bottom: CGFloat
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 12) {
            Button {
            } label: {
                Text("Sign in to chat")
                    .textStyle(ChatText.message)
                    .foregroundStyle(colors.textQuiet)
                    .lineLimit(1)
                    .padding(.horizontal, 20)
                    .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
                    .contentShape(Capsule())
            }
            .buttonStyle(PressStyle(kind: .button))
            .later(.signIn)
            .lurkGlass(in: Capsule(), over: .page)
            Button {
            } label: {
                Icon(name: .more, side: 22)
                    .foregroundStyle(colors.text)
                    .frame(width: 52, height: 52)
                    .contentShape(Circle())
            }
            .buttonStyle(PressStyle(kind: .button))
            .accessibilityLabel("Chat settings")
            .later(.settings)
            .lurkGlass(in: Circle(), over: .page)
        }
        .padding(.horizontal, Tokens.Space.Phone.margin)
        .padding(.top, 12)
        .padding(.bottom, max(12, bottom - 4))
        .reads(.composer)
    }
}
