import SwiftUI

/// An emote that was tapped, large, with its name and where it comes from.
struct EmotePage: View {
    let chat: ChatModel
    let emote: ChatEmoteModel
    let channel: String
    let room: PanelRoom
    @Environment(\.colors) private var colors
    @Environment(\.openURL) private var openURL
    private let looks = ChatLooks()

    init(chat: ChatModel, emote: ChatEmoteModel, channel: String, room: PanelRoom) {
        self.chat = chat
        self.emote = emote
        self.channel = channel
        self.room = room
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 5) {
                LargeEmote(emote: emote, look: looks.look(chat.look), clock: chat.clock)
                    .frame(height: 96)
                    .padding(.bottom, 12)
                Text(emote.name).textStyle(ChatText.title).foregroundStyle(colors.text)
                Text(emote.origin(channel)).textStyle(ChatText.small).foregroundStyle(colors.textQuiet)
            }
            .multilineTextAlignment(.center)
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)
            .frame(maxWidth: .infinity)
            .padding(.top, room.isSideways ? 18 : 26)
            .padding(.bottom, room.isSideways ? 22 : 30)
            PanelGroup {
                PanelAction(icon: .copy, text: "Copy name") {
                    UIPasteboard.general.string = emote.name
                    chat.panels.close()
                }
                if let site = emote.site {
                    PanelLine()
                    PanelAction(icon: .open, text: "Open on \(site.name)") { openURL(site.address) }
                }
            }
            .padding(.bottom, room.bottom)
        }
        .scrollBounceBehavior(.basedOnSize)
        .plainEdges()
        .overlay(alignment: .top) {
            HStack {
                if chat.panels.pages.count > 1 {
                    PanelButton(icon: .left, label: "Back", action: chat.panels.back)
                }
                Spacer()
                PanelButton(icon: .close, label: "Close", action: chat.panels.close)
            }
            .padding(.top, room.top)
        }
        .padding(.leading, room.leading)
        .padding(.trailing, room.trailing)
    }
}
