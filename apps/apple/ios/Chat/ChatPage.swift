import SwiftUI

/// Chat under, beside or over the video: the messages, what stands above them, and the line to write in.
struct ChatPage: View {
    let chat: ChatModel
    let room: ChatRoom
    /// Where a sheet over the page begins, from the top of the screen. Nothing of chat is cut off by it.
    var cover: CGFloat?
    /// How often the viewer has asked for the newest message.
    @State private var toEnd = 0
    /// How high everything above the messages is.
    @State private var top: CGFloat = 0
    @Environment(\.holdsStill) private var holdsStill
    @Environment(\.accessibilityReduceMotion) private var lessMotion

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                ChatList(
                    chat: chat, margin: room.leading, edges: edges, toEnd: toEnd, isOverVideo: room.isOverVideo,
                    cover: cover, menu: { ChatHold.menu($0, chat) }
                )
                .padding(.trailing, room.trailing - room.leading)
                .reads(.chat)
                if let quiet { quiet.padding(.leading, room.leading).padding(.trailing, room.trailing) }
            }
            .clipped()
            .overlay(alignment: .bottom) { below.opacity(cover == nil ? 1 : 0) }
            .overlay(alignment: .top) { above }
            if let composer = room.composer {
                ChatComposer(shape: composer) { chat.panels.open(.settings) }
                    .padding(.leading, room.leading)
                    .padding(.trailing, room.trailing)
                    .opacity(cover == nil ? 1 : 0)
            }
        }
        .frame(maxHeight: .infinity)
        .animation(holdsStill ? nil : .easeOut(duration: 0.2), value: chat.snapshot)
        .animation(holdsStill ? nil : .easeOut(duration: 0.2), value: chat.following.missed > 0)
        .animation(holdsStill ? nil : .easeOut(duration: 0.2), value: chat.note)
    }

    private var edges: UIEdgeInsets {
        UIEdgeInsets(
            top: hasAbove ? top + room.noticeTop + 12 : 12, left: 0,
            bottom: room.bottom + (chat.snapshot.rules == nil ? 0 : 32), right: 0)
    }

    private var hasAbove: Bool { chat.note != nil || chat.showsTrouble || !chat.snapshot.notices.isEmpty }

    /// VoiceOver stops at a stack with nothing in it, so there is none then.
    @ViewBuilder private var above: some View {
        if hasAbove {
            VStack(spacing: 8) {
                if let note = chat.note {
                    NoteBar(note: note, undo: chat.undo).padding(.top, 4)
                }
                ChatNotices(chat: chat)
            }
            .padding(.leading, room.leading)
            .padding(.trailing, room.trailing)
            .onGeometryChange(for: CGFloat.self, of: \.size.height) { top = $0 }
            .padding(.top, room.noticeTop)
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
                    ChatLine(icon: .people, text: rules, style: ChatText.rules, gap: 8).padding(.horizontal, 4)
                }
            }
            .padding(.leading, room.leading)
            .padding(.trailing, room.trailing)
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
            .padding(.bottom, 16)
            .frame(maxHeight: .infinity, alignment: .bottom)
    }
}

/// The line to write in. Signing in comes later.
struct ChatComposer: View {
    let shape: ChatRoom.Composer
    let openSettings: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: shape.gap) {
            Button {
            } label: {
                Text("Sign in to chat")
                    .textStyle(shape.side > 48 ? ChatText.message : Tokens.Text.Phone.body)
                    .foregroundStyle(colors.textQuiet)
                    .lineLimit(1)
                    .padding(.horizontal, shape.inside)
                    .frame(maxWidth: .infinity, minHeight: shape.side, alignment: .leading)
                    .contentShape(Capsule())
            }
            .buttonStyle(PressStyle(kind: .button))
            .later(.signIn)
            .lurkGlass(in: Capsule(), over: .page)
            Button(action: openSettings) {
                Icon(name: .more, side: 22)
                    .foregroundStyle(colors.text)
                    .frame(width: shape.side, height: shape.side)
                    .contentShape(Circle())
            }
            .buttonStyle(PressStyle(kind: .button))
            .accessibilityLabel("Chat settings")
            .lurkGlass(in: Circle(), over: .page)
        }
        .padding(.top, shape.top)
        .padding(.bottom, shape.bottom)
        .reads(.composer)
    }
}
