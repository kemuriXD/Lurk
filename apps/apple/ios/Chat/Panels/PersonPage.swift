import SwiftUI

/// Where a page is, and how much it keeps free.
struct PanelRoom: Equatable {
    var isSideways = false
    var leading: CGFloat = 16
    var trailing: CGFloat = 16
    var top: CGFloat = 16
    var bottom: CGFloat = 16
}

/// Who somebody is, and what they wrote since the viewer joined.
struct PersonPage: View {
    let chat: ChatModel
    let author: ChatAuthorModel
    let room: PanelRoom
    @State private var shelf = ChatRowShelf()
    @Environment(\.colors) private var colors
    @Environment(\.colorScheme) private var scheme
    private let looks = ChatLooks()

    init(chat: ChatModel, author: ChatAuthorModel, room: PanelRoom) {
        self.chat = chat
        self.author = author
        self.room = room
    }

    var body: some View {
        VStack(spacing: 0) {
            head.padding(.leading, 4)
            actions.padding(.top, room.isSideways ? 12 : 20)
            section.padding(.top, room.isSideways ? 8 : 10)
            ScrollView {
                LazyVStack(spacing: 14) {
                    ForEach(chat.panels.person?.rows ?? []) { PanelChatRow(row: $0, chat: chat, shelf: shelf) }
                }
                .padding(.horizontal, 4)
                .padding(.bottom, room.bottom)
            }
        }
        .padding(.leading, room.leading)
        .padding(.trailing, room.trailing)
        .padding(.top, room.top + 2)
    }

    private var head: some View {
        HStack(alignment: .top, spacing: 14) {
            HStack(spacing: 14) {
                Avatar(address: chat.panels.person?.picture, channel: author.channel, side: 60)
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 8) {
                        Text(author.name).textStyle(PanelText.name)
                            .foregroundStyle(Color(cgColor: ChatColours.colour(name)))
                            .lineLimit(1)
                        Badges(badges: author.badges, look: looks.look(chat.look), clock: chat.clock)
                    }
                    if let role = author.role {
                        Text(role).textStyle(ChatText.small).foregroundStyle(colors.textQuiet)
                    }
                }
                .frame(minHeight: 60)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)
            PanelButton(icon: .close, label: "Close", action: chat.panels.close)
        }
    }

    private var name: UInt32 { scheme == .light ? author.color.onLight : author.color.onDark }

    private var actions: some View {
        HStack(spacing: room.isSideways ? 7 : 8) {
            PanelPill(text: "Mention", icon: .at, isNarrow: room.isSideways) {}.later(.signIn)
            PanelPill(text: "Channel", icon: .person, isNarrow: room.isSideways) {}.later(.channelPage)
            if chat.panels.person?.isHidden == true {
                PanelPill(text: "Show", icon: .eyeOff, isNarrow: room.isSideways) { chat.showAgain(author.id) }
            } else {
                PanelPill(text: "Hide", icon: .eyeOff, isNarrow: room.isSideways) { chat.hide(author) }
            }
        }
    }

    private var section: some View {
        HStack {
            Text("Messages since you joined").textStyle(Tokens.Text.Phone.number).foregroundStyle(colors.textQuiet)
                .lineLimit(2)
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityAddTraits(.isHeader)
            Button {
                chat.panels.open(.history(author))
            } label: {
                HStack(spacing: 2) {
                    Text(room.isSideways ? "History" : "Full history").textStyle(PanelText.head).fixedSize()
                    Icon(name: .right, side: 16)
                }
                .foregroundStyle(colors.accent)
                .frame(minWidth: 48, minHeight: 40)
                .contentShape(Rectangle())
            }
            .buttonStyle(PressStyle(kind: .button))
            .accessibilityLabel("Full history")
        }
        .padding(.leading, 4)
    }
}

/// A line of somebody's, with its time and without their name. Everything on the page is theirs.
struct PanelChatRow: View {
    let row: ChatRowModel
    let chat: ChatModel
    let shelf: ChatRowShelf
    @Environment(\.openURL) private var openURL
    private let looks = ChatLooks()

    init(row: ChatRowModel, chat: ChatModel, shelf: ChatRowShelf) {
        self.row = row
        self.chat = chat
        self.shelf = shelf
    }

    var body: some View {
        let look = look
        ChatRowView(row: row, look: look, shelf: shelf, clock: chat.clock) { hit in
            switch hit {
            case let .link(url): openURL(url)
            case let .emote(emote):
                if emote.isBlurred(look) || emote.isStill(look) {
                    chat.reveal(emote.id)
                } else {
                    chat.panels.open(.emote(emote))
                }
            case .person, .mention: break
            }
        }
        .contextMenu {
            Button {
                UIPasteboard.general.string = row.words
            } label: {
                Label("Copy message", image: IconName.copy.rawValue)
            }
        }
    }

    private var look: ChatLook {
        var look = looks.look(chat.look)
        look.showsTimes = true
        look.showsNames = false
        return look
    }
}

private struct Badges: UIViewRepresentable {
    let badges: [ChatBadgeModel]
    let look: ChatLook
    let clock: EmoteClock

    private static let side: CGFloat = 17
    private static let step: CGFloat = 21

    func makeUIView(context _: Context) -> UIView { UIView() }

    func updateUIView(_ view: UIView, context _: Context) {
        let tools = ChatTools(look, width: 100)
        let size = CGSize(width: Self.side, height: Self.side)
        let pictures = badges.compactMap { $0.picture?.spot(size, tools) }
        Self.dismantleUIView(view, coordinator: ())
        for (index, picture) in pictures.enumerated() {
            let layer = EmoteLayer()
            view.layer.addSublayer(layer)
            let place = CGPoint(x: CGFloat(index) * Self.step, y: 0)
            layer.show(picture.key, [], at: CGRect(origin: place, size: size), clock: clock)
        }
    }

    func sizeThatFits(_: ProposedViewSize, uiView _: UIView, context _: Context) -> CGSize? {
        let count = badges.filter { $0.picture != nil }.count
        return CGSize(width: max(0, CGFloat(count) * Self.step - Self.step + Self.side), height: Self.side)
    }

    static func dismantleUIView(_ view: UIView, coordinator _: ()) {
        for layer in view.layer.sublayers ?? [] {
            (layer as? EmoteLayer)?.clear()
            layer.removeFromSuperlayer()
        }
    }
}
