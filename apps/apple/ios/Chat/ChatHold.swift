import UIKit

/// What can be done with a line or a notice that is held.
@MainActor
struct ChatHold: Identifiable {
    let title: String
    let icon: IconName
    let act: () -> Void
    /// The app can do it already.
    var isReady = true

    nonisolated var id: String { title }

    /// For a row of the chat. nil for the quiet lines.
    static func menu(_ row: ChatRowModel, _ chat: ChatModel) -> UIMenu? {
        let actions = actions(row, chat).map { action in
            UIAction(
                title: action.title,
                image: UIImage(named: action.icon.rawValue)?.resized(to: 22)
                    .withRenderingMode(.alwaysTemplate), attributes: action.isReady ? [] : .disabled
            ) { _ in action.act() }
        }
        return actions.isEmpty ? nil : UIMenu(children: actions)
    }

    static func actions(_ row: ChatRowModel, _ chat: ChatModel) -> [ChatHold] {
        guard !row.isLine else { return [] }
        if let highlight = row.highlight, row.author == nil || !highlight.isOfAPerson {
            return ofNotice(row.id, nil, highlight, chat)
        }
        guard !row.deleted else { return row.author.map { ofPerson($0, chat) } ?? [] }
        return [
            ChatHold(title: "Reply", icon: .reply, act: {}, isReady: ComingLater.signIn.isReady),
            ChatHold(title: "Copy message", icon: .copy) { UIPasteboard.general.string = row.words },
        ] + (row.author.map { ofPerson($0, chat) } ?? [])
    }

    private static func ofPerson(_ author: ChatAuthorModel, _ chat: ChatModel) -> [ChatHold] {
        [
            ChatHold(title: "About \(author.name)", icon: .person) { chat.panels.open(.person(author)) },
            ChatHold(title: "Hide messages from \(author.name)", icon: .eyeOff) { chat.hide(author) },
        ]
    }

    static func ofNotice(
        _ id: String, _ kind: ChatNoticeModel.Kind?, _ highlight: ChatSwitch, _ chat: ChatModel
    ) -> [ChatHold] {
        [
            ChatHold(title: "Dismiss", icon: .close) { chat.dismiss(id, kind) },
            ChatHold(title: "Turn off \(highlight.inSentence)", icon: .eyeOff) {
                chat.choose(.highlight(highlight, false))
            },
            ChatHold(title: "All highlights", icon: .star) { chat.panels.open(.highlights) },
        ]
    }
}
