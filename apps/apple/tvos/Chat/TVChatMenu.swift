import SwiftUI

/// The settings of chat, on the other side of the page, so that what they change is seen at once.
struct TVChatMenu: View {
    let focus: WatchFocus
    @Environment(\.colors) private var colors

    private static let shape = RoundedRectangle(cornerRadius: CGFloat(28).onTV)
    private static let title = TextToken(size: 26, weight: .bold, line: 1.3, tracking: -0.02)
    private static let width: CGFloat = 352
    private static let most: CGFloat = 492

    private var chat: TVChatModel { focus.remote.chat }

    var body: some View {
        if let page = chat.page, page.isList {
            VStack(alignment: .leading, spacing: 0) {
                title(of: page)
                ScrollView {
                    list(page).padding(.horizontal, CGFloat(13).onTV).padding(.bottom, CGFloat(14).onTV)
                }
                .scrollBounceBehavior(.basedOnSize)
                .scrollIndicators(.hidden)
                .plainEdges()
                .frame(height: (height(page) - 68).onTV)
            }
            // Each page starts at its own top.
            .id(page)
            .frame(width: Self.width.onTV, alignment: .leading)
            .background { TVChatGround(ground: ChatModel.Ground(), shape: Self.shape) }
            .clipShape(Self.shape)
            .padding(.leading, start.onTV)
            .padding(.top, TVChatPlan.margin.onTV)
            .accessibilityElement(children: .contain)
            .accessibilityLabel(page.title)
        }
    }

    private var start: CGFloat {
        chat.choices.isOnLeft ? TVChatPlan.page.width - TVChatPlan.margin - Self.width : TVChatPlan.margin
    }

    private func title(of page: TVChatPage) -> some View {
        HStack(spacing: CGFloat(10).onTV) {
            Text(page.title).textStyle(Self.title).foregroundStyle(colors.onVideo)
                .lineLimit(1)
                .accessibilityAddTraits(.isHeader)
            if page == .highlights, let service = chat.service {
                PlatformLogo(service: service, side: CGFloat(20).onTV)
            }
        }
        .padding(.leading, CGFloat(29).onTV)
        .frame(height: CGFloat(34).onTV)
        .padding(.top, CGFloat(18).onTV)
        .padding(.bottom, CGFloat(16).onTV)
    }

    private func list(_ page: TVChatPage) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(chat.rows.enumerated()), id: \.offset) { index, group in
                if index > 0 {
                    Rectangle().fill(.white.opacity(0.14)).frame(height: CGFloat(1).onTV)
                        .padding(.horizontal, CGFloat(16).onTV)
                        .padding(.vertical, (TVChatPage.aroundLine / 2).onTV)
                }
                if page == .highlights { head(index) }
                VStack(spacing: TVChatPage.gap.onTV) {
                    ForEach(group, id: \.self) { row in
                        WatchButton(spot: .setting(row), focus: focus) {
                            TVChatMenuRow(
                                row: row, choices: chat.choices, isFocused: focus.remote.spot == .setting(row)
                            )
                            .frame(height: page.rowHeight.onTV)
                        }
                        .accessibilityLabel(row.label)
                        .accessibilityValue(row.spoken(chat.choices))
                        .accessibilityAddTraits(chat.choices.isChosen(row) ? .isSelected : [])
                    }
                }
            }
        }
        .focusGroup()
    }

    private func head(_ index: Int) -> some View {
        Text(index == 0 ? "Everywhere" : "Only on \(chat.service?.name ?? "")")
            .textStyle(ChatText.head)
            .foregroundStyle(colors.onVideoQuiet)
            .padding(.leading, CGFloat(16).onTV)
            .frame(height: TVChatPage.head.onTV, alignment: .top)
            .accessibilityAddTraits(.isHeader)
    }

    private func height(_ page: TVChatPage) -> CGFloat {
        let groups = chat.rows
        let heads = page == .highlights ? CGFloat(groups.count) * TVChatPage.head : 0
        let rows = groups.reduce(0) { $0 + CGFloat($1.count) * (page.rowHeight + TVChatPage.gap) - TVChatPage.gap }
        let lines = CGFloat(groups.count - 1) * (TVChatPage.aroundLine + 1)
        return min(Self.most, 68 + heads + rows + lines + 14)
    }
}

extension TVChatPage {
    fileprivate static let gap: CGFloat = 2
    fileprivate static let aroundLine: CGFloat = 14
    fileprivate static let head: CGFloat = 24

    fileprivate var rowHeight: CGFloat {
        switch self {
        case .settings: 52
        case .highlights: 42
        default: 40
        }
    }

    fileprivate var title: String {
        switch self {
        case .settings, .move, .size: "Chat settings"
        case .position: "Position"
        case .background: "Background"
        case .text: "Text size"
        case .highlights: "Highlights"
        }
    }
}

private struct TVChatMenuRow: View {
    let row: TVChatRow
    let choices: ChatChoices
    let isFocused: Bool
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 0) {
            if let icon = row.icon(choices) {
                Icon(name: icon, side: CGFloat(22).onTV).padding(.trailing, CGFloat(12).onTV)
            }
            Text(row.label).textStyle(Tokens.Text.TV.menu).lineLimit(1)
            Spacer(minLength: CGFloat(12).onTV)
            if let value = row.value(choices) {
                Text(value).textStyle(Tokens.Text.TV.time).lineLimit(1).fixedSize()
                    .foregroundStyle(quiet)
                    .padding(.trailing, CGFloat(12).onTV)
            }
            if row.isSwitch {
                TVSwitch(isOn: choices.isOn(row), isOnWhite: isFocused)
            } else if choices.isChosen(row), row != .byHand {
                Icon(name: .check, side: CGFloat(20).onTV)
            } else if row.page != nil, row != .byHand {
                Icon(name: .right, side: CGFloat(20).onTV).foregroundStyle(quiet)
            }
        }
        .foregroundStyle(isFocused ? colors.onText : colors.onVideo)
        .padding(.horizontal, CGFloat(16).onTV)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background { if isFocused { Capsule().fill(colors.text) } }
    }

    private var quiet: Color { isFocused ? colors.onText.opacity(0.62) : colors.onVideoQuiet }
}

/// Only drawn: the whole row is pressed.
private struct TVSwitch: View {
    let isOn: Bool
    let isOnWhite: Bool

    var body: some View {
        Capsule()
            .fill(isOn ? Tokens.dark.accent : isOnWhite ? Color.black.opacity(0.18) : Color.white.opacity(0.2))
            .frame(width: CGFloat(62).onTV, height: CGFloat(28).onTV)
            .overlay(alignment: isOn ? .trailing : .leading) {
                Capsule().fill(.white)
                    .frame(width: CGFloat(38).onTV, height: CGFloat(24).onTV)
                    .padding(CGFloat(2).onTV)
            }
    }
}

// MARK: - What the rows say

extension TVChatRow {
    private static let names: [TVChatRow: (String, IconName)] = [
        .position: ("Position", .atRight), .messages: ("Messages shown", .lines), .width: ("Width", .width),
        .background: ("Background", .background), .text: ("Text size", .textSize), .highlights: ("Highlights", .star),
        .byHand: ("Place it yourself", .byHand), .overVideo: ("Over the video", .atRight),
        .frosted: ("Frosted", .frosted), .docked: ("Docked", .docked),
    ]

    fileprivate var label: String {
        switch self {
        case let .place(place): place.label
        case let .solid(percent): "\(percent)%"
        case let .textSize(size): size.label
        case let .highlight(highlight): highlight.label
        default: Self.names[self]?.0 ?? ""
        }
    }

    /// What is chosen on the page it leads to.
    fileprivate func value(_ choices: ChatChoices) -> String? {
        switch self {
        case .position: choices.isDocked ? "Docked" : choices.place == .free ? "Your own" : choices.place.label
        case .messages: "\(choices.messagesShown)"
        case .width: (choices.isDocked ? choices.dockedWidth : choices.width).label
        case .background: "\(choices.backgroundOnTV)%"
        case .text: choices.text.label
        default: nil
        }
    }

    fileprivate func spoken(_ choices: ChatChoices) -> String {
        isSwitch ? (choices.isOn(self) ? "On" : "Off") : value(choices) ?? ""
    }

    /// That of the position shows where chat is.
    fileprivate func icon(_ choices: ChatChoices) -> IconName? {
        switch self {
        case .position: choices.isDocked ? .docked : choices.place.icon
        case let .place(place): place.icon
        case let .highlight(highlight): highlight.icon
        default: Self.names[self]?.1
        }
    }
}

extension ChatChoices.Place {
    fileprivate var label: String {
        switch self {
        case .right: "Right side"
        case .left: "Left side"
        case .topRight: "Top right, small"
        case .bottomRight: "Bottom right, small"
        case .topLeft: "Top left, small"
        case .bottomLeft: "Bottom left, small"
        case .bottom: "Wide, along the bottom"
        case .free: "Place it yourself"
        }
    }

    fileprivate var icon: IconName {
        switch self {
        case .right: .atRight
        case .left: .atLeft
        case .topRight: .atTopRight
        case .bottomRight: .atBottomRight
        case .topLeft: .atTopLeft
        case .bottomLeft: .atBottomLeft
        case .bottom: .alongBottom
        case .free: .byHand
        }
    }
}

extension ChatChoices.Width {
    var label: String { rawValue.prefix(1) + rawValue.dropFirst().lowercased() }
}
