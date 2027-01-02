import SwiftUI

/// What stands above the chat: trouble with 7TV, pins, a poll, a prediction and a Hype Train. Rows go on under them.
struct ChatNotices: View {
    let chat: ChatModel

    var body: some View {
        // With large text or many of them there can be more than fits.
        ViewThatFits(in: .vertical) {
            cards
            ScrollView { cards }.scrollIndicators(.hidden)
        }
    }

    private var cards: some View {
        VStack(spacing: 8) {
            if chat.showsTrouble {
                TroubleCard(reload: chat.reloadEmotes, close: chat.hideTrouble)
            }
            ForEach(chat.snapshot.notices) { notice in
                NoticeCard(
                    notice: notice, isOpen: chat.isOpen(notice), toggle: { chat.toggle(notice) },
                    close: { chat.dismiss(notice) }
                )
                .contentShape(.contextMenuPreview, RoundedRectangle(cornerRadius: 22))
                .contextMenu { NoticeActions(chat: chat, id: notice.id, kind: notice.kind) }
            }
        }
    }
}

/// What can be done with a notice that is held, as with one among the messages.
private struct NoticeActions: View {
    let chat: ChatModel
    let id: String
    let kind: ChatNoticeModel.Kind

    var body: some View {
        ForEach(ChatHold.ofNotice(id, kind, kind.highlight, chat)) { action in
            Button(action: action.act) {
                Label(action.title, image: action.icon.rawValue)
            }
        }
    }
}

extension View {
    fileprivate func noticeCard(bottom: CGFloat) -> some View { modifier(Card(bottom: bottom)) }
}

/// Glass with so much of a colour in it that the messages behind it don't get in the way of its text.
private struct Card: ViewModifier {
    let bottom: CGFloat
    @Environment(\.colorScheme) private var scheme

    private static let dark = Color(.sRGB, red: 0x20 / 255, green: 0x22 / 255, blue: 0x26 / 255)

    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: 22)
        content
            .padding(.horizontal, 14)
            .padding(.top, 12)
            .padding(.bottom, bottom)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background((scheme == .light ? .white : Self.dark).opacity(0.94), in: shape)
            .lurkGlass(in: shape, over: .page)
            .transition(.opacity)
    }
}

private struct TroubleCard: View {
    let reload: () -> Void
    let close: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 12) {
            Icon(name: .smile, side: 18).foregroundStyle(colors.textQuiet)
            Text("7TV isn't responding. Trying again.")
                .textStyle(Tokens.Text.Phone.number)
                .foregroundStyle(colors.textQuiet)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: reload) {
                Text("Reload")
                    .textStyle(TextToken(size: 14, weight: .semibold, line: 1.3, tracking: 0))
                    .foregroundStyle(colors.accent)
                    .fixedSize()
                    .fingerSized(drawn: CGSize(width: 46, height: 20))
            }
            .buttonStyle(PressStyle(kind: .button))
            .drawn(CGSize(width: 46, height: 20))
            CardButton(icon: .close, label: "Dismiss", action: close)
        }
        .frame(minHeight: 38)
        .noticeCard(bottom: 12)
    }
}

/// One of the small marks at the right of a card.
private struct CardButton: View {
    let icon: IconName
    let label: String
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            Icon(name: icon, side: 20)
                .foregroundStyle(colors.textQuiet)
                .fingerSized(drawn: CGSize(width: 32, height: 20))
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(CGSize(width: 20, height: 20))
        .accessibilityLabel(label)
    }
}

private struct NoticeCard: View {
    let notice: ChatNoticeModel
    let isOpen: Bool
    let toggle: () -> Void
    let close: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            head
            if !notice.text.isEmpty, isOpen || notice.kind == .pin {
                Text(notice.text)
                    .textStyle(ChatText.message)
                    .foregroundStyle(colors.text)
                    .lineLimit(isOpen ? nil : 1)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if isOpen {
                AnswerBars(notice: notice)
            }
        }
        .noticeCard(bottom: notice.kind == .pin && !isOpen ? 12 : 14)
    }

    private var head: some View {
        HStack(spacing: 12) {
            Icon(name: notice.icon, side: 18).foregroundStyle(colors.textQuiet)
            NoticeTitle(notice: notice)
                .textStyle(Tokens.Text.Phone.number)
                .foregroundStyle(colors.textQuiet)
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)
            CardButton(icon: isOpen ? .fold : .unfold, label: isOpen ? "Show less" : "Show all", action: toggle)
            CardButton(icon: .close, label: "Dismiss", action: close)
        }
    }
}
