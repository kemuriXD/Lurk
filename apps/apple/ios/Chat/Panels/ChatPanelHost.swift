import SwiftUI

/// The page on top of those that are open over chat.
struct ChatPanelPage: View {
    let chat: ChatModel
    let channel: WatchedChannel
    let isOver: Bool
    let room: PanelRoom

    var body: some View {
        switch chat.panels.pages.last {
        case let .person(author): PersonPage(chat: chat, author: author, room: room)
        case let .history(author):
            HistoryPage(chat: chat, author: author, channel: channel.name, room: room)
        case let .emote(emote): EmotePage(chat: chat, emote: emote, channel: channel.name, room: room)
        case .settings: ChatSettingsPage(chat: chat, isOver: isOver, room: room)
        case .highlights: HighlightsPage(chat: chat, service: channel.service, room: room)
        case nil: EmptyView()
        }
    }
}

extension View {
    /// On an upright phone what opens over chat is the system's sheet.
    func chatSheet(_ chat: ChatModel, _ channel: WatchedChannel, isUpright: Bool) -> some View {
        modifier(ChatSheet(chat: chat, channel: channel, isUpright: isUpright))
    }
}

private struct ChatSheet: ViewModifier {
    let chat: ChatModel
    let channel: WatchedChannel
    let isUpright: Bool
    @State private var detent = PresentationDetent.large
    @Environment(\.colors) private var colors
    @Environment(\.dynamicTypeSize) private var textSize

    func body(content: Content) -> some View {
        content.sheet(isPresented: isPresented) {
            ChatPanelPage(chat: chat, channel: channel, isOver: false, room: PanelRoom())
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                .environment(\.colors, colors)
                .environment(\.dynamicTypeSize, textSize)
                .presentationDetents(detents, selection: $detent)
                .presentationDragIndicator(.visible)
                .presentationBackground { PanelGround() }
                .onChange(of: height, initial: true) { detent = height }
        }
    }

    /// A turned phone takes the sheet away too, and what is open goes on beside the picture.
    private var isPresented: Binding<Bool> {
        Binding(
            get: { isUpright && !chat.panels.pages.isEmpty },
            set: { if !$0, isUpright { chat.panels.close() } })
    }

    private var detents: Set<PresentationDetent> {
        // Larger text needs more room than is drawn.
        if case .person = chat.panels.pages.last { return [height, .large] }
        return textSize > .xLarge ? [height, .large] : [height]
    }

    private var height: PresentationDetent { ChatSheetHeight.of(chat.panels, channel).map { .height($0) } ?? .large }
}

/// As high as what is on a sheet, without the edge of the screen. nil: all of it.
@MainActor
enum ChatSheetHeight {
    private static let person: CGFloat = 332
    private static let emote: CGFloat = 338
    private static let settings: CGFloat = 460
    private static let highlights: CGFloat = 588
    /// What the system adds below.
    private static let edge: CGFloat = 28

    static func of(_ panels: ChatPanels, _ channel: WatchedChannel) -> CGFloat? {
        switch panels.pages.last {
        case .person: person
        case .emote: emote
        case .settings: settings
        case .highlights where channel.service == .kick: highlights
        case .highlights, .history, nil: nil
        }
    }

    /// Where it begins on a screen that is so high.
    static func top(_ panels: ChatPanels, _ channel: WatchedChannel, on screen: CGFloat) -> CGFloat? {
        of(panels, channel).map { screen - $0 - edge }
    }
}

/// What lies behind a page, and lets a little through where the viewer hasn't asked for less of that.
private struct PanelGround: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.asksForSolid) private var asksForSolid

    var body: some View {
        let colour = scheme == .light ? Color.white : Color(.sRGB, red: 0x1B / 255, green: 0x1D / 255, blue: 0x21 / 255)
        if asksForSolid {
            colour
        } else {
            Rectangle().fill(.ultraThinMaterial).overlay(colour.opacity(0.9))
        }
    }
}

/// Sideways it has the whole column of chat, or for the settings of a chat over the picture the other side, so that one
/// sees what changes.
struct ChatPanelColumn: View {
    let chat: ChatModel
    let channel: WatchedChannel
    let column: ChatColumn
    let screen: CGSize
    let insets: EdgeInsets
    let cameraIsRight: Bool
    @Environment(\.colorScheme) private var scheme

    /// The narrowest a page can be.
    private static let least: CGFloat = 300

    /// How wide a page beside the picture is. It can be wider than chat.
    static func width(_ column: ChatColumn) -> CGFloat { max(least, column.width) }

    /// It opens at the left.
    static func isLeft(_ panels: ChatPanels, _ column: ChatColumn?) -> Bool {
        guard column?.isOver == true else { return false }
        return switch panels.pages.last {
        case .settings, .highlights: true
        default: false
        }
    }

    var body: some View {
        let isLeft = Self.isLeft(chat.panels, column)
        let leading = isLeft ? max(16, insets.leading) : 16
        let width = isLeft ? leading + 330 : Self.width(column)
        ChatPanelPage(
            chat: chat, channel: channel, isOver: column.isOver,
            room: PanelRoom(
                isSideways: true, leading: leading, trailing: isLeft || !cameraIsRight ? 16 : max(16, insets.trailing),
                top: 14, bottom: max(16, insets.bottom))
        )
        .frame(width: width, height: screen.height, alignment: .top)
        .background(ground)
        .offset(x: isLeft ? 0 : screen.width - width)
    }

    private var ground: Color {
        scheme == .light ? .white : Color(.sRGB, red: 0x17 / 255, green: 0x18 / 255, blue: 0x1B / 255)
    }
}
