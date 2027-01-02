import SwiftUI

/// All that a public archive has kept of somebody in this channel.
struct HistoryPage: View {
    let chat: ChatModel
    let author: ChatAuthorModel
    let channel: String
    let room: PanelRoom
    @State private var shelf = ChatRowShelf()
    /// Its own, as what comes back from the core can be a letter behind.
    @State private var search = ""
    @Environment(\.openURL) private var openURL

    var body: some View {
        VStack(spacing: 0) {
            title
            if let history, !history.isEmpty, history.state == .ready {
                list(history)
            } else {
                message.padding(.top, room.isSideways ? 44 : 150)
                Spacer(minLength: 0)
            }
        }
        .padding(.leading, room.leading)
        .padding(.trailing, room.trailing)
        .padding(.top, room.top)
    }

    private var history: ChatHistoryModel? { chat.panels.person?.history }

    private var title: some View {
        PanelTitle {
            HistoryTitle(name: author.name, channel: channel)
        } left: {
            PanelButton(icon: .left, label: "Back", action: chat.panels.back)
        } right: {
            if let site = history?.website {
                PanelButton(icon: .open, label: "Open in the browser") { openURL(site) }
            }
        }
    }

    @ViewBuilder private var message: some View {
        if history?.state == .cantLoad {
            PanelMessage(
                icon: .chat, title: "Couldn’t get their messages", text: "The site that keeps them isn’t answering."
            ) {
                VStack(spacing: 10) {
                    PanelPill(text: "Try again", isMain: true, action: chat.panels.askAgain)
                    if let site = history?.website {
                        PanelPill(text: "Open Lurkology", icon: .open) { openURL(site) }
                    }
                }
                .padding(.top, 8)
            }
        } else if history?.isEmpty == true {
            PanelMessage(
                icon: .chat, title: "Nothing kept for \(author.name)",
                text: "People can ask the sites that keep chat to leave them out."
            ) {}
        } else {
            PanelMessage(icon: .sync, title: "Getting their messages", isLively: true) {}
        }
    }

    private func list(_ history: ChatHistoryModel) -> some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 14) {
                ForEach(history.days) { day in
                    DayTitle(start: day.start)
                    ForEach(day.rows) { PanelChatRow(row: $0, chat: chat, shelf: shelf) }
                }
                if history.days.isEmpty { DayTitle(text: "No message with that so far") }
                if history.hasMore { Older(history: history, ask: chat.panels.loadMore) }
            }
            .padding(.horizontal, 4)
            .padding(.top, 8)
            .padding(.bottom, 12)
        }
        .plainEdges()
        .mask { fade.ignoresSafeArea() }
        .scrollDismissesKeyboard(.interactively)
        .safeAreaInset(edge: .bottom) {
            SearchField(text: $search, hint: "Search their messages")
                .padding(.bottom, room.isSideways ? 10 : 8)
        }
        .onChange(of: search) { chat.panels.search(search) }
    }

    /// The messages end before the field that lies over them.
    private var fade: some View {
        VStack(spacing: 0) {
            Color.black
            LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom).frame(height: 40)
            Color.clear.frame(height: room.isSideways ? 44 : 50)
        }
    }
}

private struct HistoryTitle: View {
    let name: String
    let channel: String
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: 1) {
            Text("\(name)’s messages").textStyle(Tokens.Text.Phone.name).foregroundStyle(colors.text)
            Text("On \(channel)’s channel")
                .textStyle(TextToken(size: 13, weight: .regular, line: 1.3, tracking: 0))
                .foregroundStyle(colors.textQuiet)
        }
        .lineLimit(1)
        .accessibilityElement(children: .combine)
    }
}

private struct DayTitle: View {
    private let start: Date?
    private let text: String?
    @Environment(\.colors) private var colors
    @Environment(\.locale) private var locale
    @Environment(\.timeZone) private var timeZone
    @Environment(\.today) private var today

    init(start: Date) {
        self.start = start
        text = nil
    }

    init(text: String) {
        self.text = text
        start = nil
    }

    var body: some View {
        Text(text ?? start.map(name) ?? "")
            .textStyle(Tokens.Text.Phone.number)
            .foregroundStyle(colors.textQuiet)
            .padding(.top, 4)
            .accessibilityAddTraits(.isHeader)
    }

    /// With the year where that isn't this one.
    private func name(_ day: Date) -> String {
        var calendar = Calendar.current
        calendar.timeZone = timeZone
        let today = today ?? .now
        if calendar.isDate(day, inSameDayAs: today) { return "Today" }
        var style = Date.FormatStyle(locale: locale, timeZone: timeZone).weekday(.wide).day().month(.wide)
        if !calendar.isDate(day, equalTo: today, toGranularity: .year) { style = style.year() }
        return day.formatted(style)
    }
}

extension EnvironmentValues {
    /// Set to have another day than this one.
    @Entry var today: Date?
}

/// Gets the older ones when it comes into view, or waits for a press.
private struct Older: View {
    let history: ChatHistoryModel
    let ask: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        ZStack {
            if history.isLoadingMore || history.asksByItself {
                Text("Getting their messages").textStyle(ChatText.small).foregroundStyle(colors.textQuiet)
            } else {
                PanelPill(text: history.moreFailed ? "Try again" : "Look in older messages", action: ask)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 60)
        // A page can come without a message that fits, and then the end is still on screen.
        .task(id: Reason(isDue: history.asksByItself, days: history.days.count, last: history.days.last?.rows.count)) {
            if history.asksByItself { ask() }
        }
    }

    private struct Reason: Equatable {
        let isDue: Bool
        let days: Int
        let last: Int?
    }
}

private struct SearchField: View {
    @Binding var text: String
    let hint: String
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 10) {
            Icon(name: .search, side: 20).foregroundStyle(colors.textQuiet)
            TextField(hint, text: $text, prompt: Text(hint).foregroundStyle(colors.textQuiet))
                .textStyle(PanelText.row)
                .foregroundStyle(colors.text)
                .tint(colors.accent)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .submitLabel(.search)
            if !text.isEmpty {
                Button {
                    text = ""
                } label: {
                    Icon(name: .close, side: 18).foregroundStyle(colors.textQuiet)
                        .fingerSized(drawn: CGSize(width: 18, height: 18))
                }
                .buttonStyle(PressStyle(kind: .button))
                .drawn(CGSize(width: 18, height: 18))
                .accessibilityLabel("Clear")
            }
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 48)
        .lurkGlass(in: Capsule(), over: .page)
    }
}
