import LurkShared
import Observation

/// What can be open over a chat.
enum ChatPanel {
    case person(ChatAuthorModel)
    /// All that an archive has kept of the person under it.
    case history(ChatAuthorModel)
    case emote(ChatEmoteModel)
    case settings
    case highlights
}

/// The pages that are open over a chat, each on top of the one it was opened from.
@MainActor
@Observable
final class ChatPanels {
    private(set) var pages: [ChatPanel] = []
    /// The one whose card is open, as soon as the core has them.
    private(set) var person: ChatPersonModel?
    @ObservationIgnored private let feed: any ChatFeed
    @ObservationIgnored private var copies = ChatPersonCopies()

    init(feed: any ChatFeed) { self.feed = feed }

    func follow() async {
        await feed.followPerson { person in
            if person == nil { copies = ChatPersonCopies() }
            self.person = person.map { copies.copy($0) }
        }
    }

    func open(_ page: ChatPanel) {
        typealias Intent = Lurk.feature.chat.ChatPersonIntent
        switch page {
        case let .person(author):
            person = nil
            feed.send(Intent.Open(author: author.author))
        case .history: feed.send(Intent.OpenHistory.shared)
        case .emote, .settings, .highlights: break
        }
        pages.append(page)
    }

    func back() {
        typealias Intent = Lurk.feature.chat.ChatPersonIntent
        switch pages.popLast() {
        case .person: feed.send(Intent.Close.shared)
        case .history: feed.send(Intent.CloseHistory.shared)
        case .emote, .settings, .highlights, nil: break
        }
    }

    func close() {
        while !pages.isEmpty { back() }
    }

    // MARK: The history

    func askAgain() { feed.send(Lurk.feature.chat.ChatPersonIntent.OpenHistory.shared) }
    func loadMore() { feed.send(Lurk.feature.chat.ChatPersonIntent.LoadMoreHistory.shared) }
    func search(_ text: String) { feed.send(Lurk.feature.chat.ChatPersonIntent.SearchHistory(text: text)) }
}
