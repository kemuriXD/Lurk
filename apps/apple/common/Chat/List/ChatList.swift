import SwiftUI

/// The messages of a chat in a page. `edges` is what it keeps free above the first and below the last one.
struct ChatList: View {
    let chat: ChatModel
    let margin: CGFloat
    let edges: UIEdgeInsets
    /// Goes up each time the viewer asks for the newest message.
    var toEnd = 0
    var isOverVideo = ChatLook().isOverVideo
    @Environment(\.colorScheme) private var scheme
    @Environment(\.displayScale) private var scale
    @Environment(\.holdsStill) private var holdsStill
    @Environment(\.locale) private var locale
    @Environment(\.timeZone) private var timeZone
    @Environment(\.openURL) private var openURL
    /// The text size that the viewer has for all apps, as a factor.
    @ScaledMetric(relativeTo: .body) private var system: CGFloat = 1

    var body: some View {
        Held(
            chat: chat, rows: chat.rows, look: look, margin: margin, edges: edges, toEnd: toEnd,
            holdsStill: holdsStill, open: { openURL($0) })
    }

    private var look: ChatLook {
        var look = chat.look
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
    let holdsStill: Bool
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
        return view
    }

    func updateUIView(_ view: ChatListView, context: Context) {
        chat.clock.pause(.still, holdsStill)
        view.edges = edges
        view.onLink = open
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
