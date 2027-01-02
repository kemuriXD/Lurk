import SwiftUI

/// How chat looks. Every change shows in the chat at once.
struct ChatSettingsPage: View {
    let chat: ChatModel
    /// Chat lies over the picture, which then shows through as much as one likes.
    let isOver: Bool
    let room: PanelRoom

    private static let sizes = ChatLook.Size.allCases
    /// So many percent from one step of the background to the next.
    private static let step = 5

    var body: some View {
        VStack(spacing: room.isSideways ? 8 : 16) {
            PanelTitle {
                PageTitle(text: "Chat settings")
            } left: {
            } right: {
                PanelButton(icon: .close, label: "Close", action: chat.panels.close)
            }
            ScrollView {
                VStack(spacing: room.isSideways ? 12 : 24) {
                    PanelGroup { sliders }
                    PanelGroup { options }
                }
                .padding(.bottom, room.bottom)
            }
            .scrollBounceBehavior(.basedOnSize)
            .plainEdges()
        }
        .padding(.leading, room.leading)
        .padding(.trailing, room.trailing)
        .padding(.top, room.top)
    }

    @ViewBuilder private var sliders: some View {
        let choices = chat.choices
        PanelSlider(
            text: "Text size", value: Self.index(choices.text), steps: 0...Self.sizes.count - 1,
            name: { Self.sizes[$0].label }, change: { chat.choose(.text(Self.sizes[$0])) },
            small: { Text("A").textStyle(Tokens.Text.Phone.number) },
            large: { Text("A").textStyle(TextToken(size: 22, weight: .medium, line: 1.3, tracking: 0)) })
        PanelLine(leading: 18)
        PanelSlider(
            text: "Emote size", value: Self.index(choices.emotes), steps: 0...Self.sizes.count - 1,
            name: { Self.sizes[$0].label }, change: { chat.choose(.emotes(Self.sizes[$0])) },
            small: { Icon(name: .smile, side: 16) }, large: { Icon(name: .smile, side: 23) })
        if isOver {
            PanelLine(leading: 18)
            PanelSlider(
                text: "Background", value: choices.background / Self.step, steps: 0...100 / Self.step,
                name: { "\($0 * Self.step)%" }, change: { chat.choose(.background($0 * Self.step)) },
                small: { Icon(name: .contrast, side: 16) }, large: { Icon(name: .contrast, side: 23) })
        }
    }

    @ViewBuilder private var options: some View {
        PanelSwitch(icon: .clock, text: "Show times", isOn: chat.choices.showsTimes) { chat.choose(.times($0)) }
        PanelLine()
        PanelAction(icon: .star, text: "Highlights", goesOn: true) { chat.panels.open(.highlights) }
        PanelLine()
        PanelAction(icon: .sync, text: "Reload emotes") {
            chat.reloadEmotes()
            chat.panels.close()
        }
    }

    private static func index(_ size: ChatLook.Size) -> Int { sizes.firstIndex(of: size) ?? 0 }
}

private struct PageTitle: View {
    let text: String
    @Environment(\.colors) private var colors

    var body: some View {
        Text(text).textStyle(Tokens.Text.Phone.name).foregroundStyle(colors.text).lineLimit(1)
    }
}

/// What stands out in chat, for the service the channel is on.
struct HighlightsPage: View {
    let chat: ChatModel
    let service: Service
    let room: PanelRoom
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: 8) {
            PanelTitle {
                HStack(spacing: 8) {
                    PageTitle(text: "Highlights")
                    PlatformLogo(service: service, side: 16)
                }
            } left: {
                if chat.panels.pages.count > 1 {
                    PanelButton(icon: .left, label: "Back", action: chat.panels.back)
                }
            } right: {
                PanelButton(icon: .close, label: "Close", action: chat.panels.close)
            }
            ScrollView {
                VStack(alignment: .leading, spacing: 6) {
                    group("Everywhere", ChatSwitch.everywhere)
                    group("Only on \(service.name)", ChatSwitch.only(on: service)).padding(.top, 16)
                }
                .padding(.top, 8)
                .padding(.bottom, room.bottom)
            }
            .scrollBounceBehavior(.basedOnSize)
            .plainEdges()
        }
        .padding(.leading, room.leading)
        .padding(.trailing, room.trailing)
        .padding(.top, room.top)
    }

    private func group(_ title: String, _ all: [ChatSwitch]) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).textStyle(PanelText.head).foregroundStyle(colors.textQuiet)
                .padding(.leading, 18)
                .accessibilityAddTraits(.isHeader)
            PanelGroup {
                ForEach(all, id: \.self) { highlight in
                    if highlight != all.first { PanelLine() }
                    PanelSwitch(
                        icon: highlight.icon, text: highlight.label, isOn: chat.choices.highlights.contains(highlight)
                    ) {
                        chat.choose(.highlight(highlight, $0))
                    }
                }
            }
        }
    }
}

extension ChatLook.Size {
    var label: String { rawValue.prefix(1) + rawValue.dropFirst().lowercased() }
}
