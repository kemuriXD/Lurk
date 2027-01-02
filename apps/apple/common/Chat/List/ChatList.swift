import SwiftUI

/// The messages of a chat in a page. `edges` is what it keeps free above the first and below the last one.
struct ChatList: View {
    let chat: ChatModel
    let margin: CGFloat
    let edges: UIEdgeInsets
    /// Goes up each time the viewer asks for the newest message.
    private let toEnd: Int
    private let isOverVideo: Bool
    private let cover: CGFloat?
    /// What can be done with a row that is held.
    private let menu: (ChatRowModel) -> UIMenu?
    private var looks = ChatLooks()
    @Environment(\.holdsStill) private var holdsStill
    @Environment(\.openURL) private var openURL

    init(
        chat: ChatModel, margin: CGFloat, edges: UIEdgeInsets, toEnd: Int = 0,
        isOverVideo: Bool = ChatLook().isOverVideo, cover: CGFloat? = nil,
        menu: @escaping (ChatRowModel) -> UIMenu? = { _ in nil }
    ) {
        self.chat = chat
        self.margin = margin
        self.edges = edges
        self.toEnd = toEnd
        self.isOverVideo = isOverVideo
        self.cover = cover
        self.menu = menu
    }

    var body: some View {
        Held(
            chat: chat, rows: chat.rows, look: looks.look(chat.look, isOverVideo: isOverVideo), margin: margin,
            edges: edges, toEnd: toEnd, cover: cover,
            holdsStill: holdsStill, menu: menu, open: { openURL($0) })
    }
}

/// Puts together how rows look where they are.
struct ChatLooks: DynamicProperty {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.displayScale) private var scale
    @Environment(\.locale) private var locale
    @Environment(\.timeZone) private var timeZone
    /// The text size that the viewer has for all apps, as a factor.
    @ScaledMetric(relativeTo: .body) private var system: CGFloat = 1

    /// `chosen` has what the viewer has set for chat.
    func look(_ chosen: ChatLook, isOverVideo: Bool = ChatLook().isOverVideo) -> ChatLook {
        var look = chosen
        look.isLight = scheme == .light
        look.isOverVideo = isOverVideo
        look.system = system
        look.scale = scale
        look.locale = locale
        look.timeZone = timeZone
        return look
    }
}

private struct Held: UIViewRepresentable {
    let chat: ChatModel
    let rows: [ChatRowModel]
    let look: ChatLook
    let margin: CGFloat
    let edges: UIEdgeInsets
    let toEnd: Int
    let cover: CGFloat?
    let holdsStill: Bool
    let menu: (ChatRowModel) -> UIMenu?
    let open: (URL) -> Void

    final class Coordinator {
        var toEnd = 0
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> ChatListView {
        let view = ChatListView(clock: chat.clock, margin: margin)
        context.coordinator.toEnd = toEnd
        // A change of the list can come while the page is being drawn.
        view.onFollowing = { [chat] following in Task { @MainActor in chat.following = following } }
        view.onReveal = { [chat] in chat.reveal($0) }
        view.onPerson = { [chat] in chat.panels.open(.person($0)) }
        view.onEmote = { [chat] in chat.panels.open(.emote($0)) }
        return view
    }

    func updateUIView(_ view: ChatListView, context: Context) {
        chat.clock.pause(.still, holdsStill)
        view.edges = edges
        view.cover = cover
        view.onLink = open
        view.menu = menu
        view.show(rows, look)
        if context.coordinator.toEnd != toEnd {
            context.coordinator.toEnd = toEnd
            view.toEnd()
        }
    }

    /// It has no size of its own, and takes what there is.
    func sizeThatFits(_ size: ProposedViewSize, uiView _: ChatListView, context _: Context) -> CGSize? {
        size.replacingUnspecifiedDimensions()
    }
}
