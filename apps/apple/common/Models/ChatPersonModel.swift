import Foundation
import LurkShared

/// The card about somebody in the chat, copied from the core once for each state.
struct ChatPersonModel {
    let author: ChatAuthorModel
    let picture: URL?
    /// What they wrote since the viewer joined, newest first.
    let rows: [ChatRowModel]
    let isHidden: Bool
    let history: ChatHistoryModel?
}

/// What a public archive has kept of somebody in this channel.
struct ChatHistoryModel {
    /// The names are those of the core's `ChatHistoryState`.
    enum State: String, CaseIterable {
        case loading = "LOADING"
        case ready = "READY"
        case nothingKept = "NOTHING_KEPT"
        case cantLoad = "CANT_LOAD"
    }

    struct Day: Identifiable {
        let start: Date
        let rows: [ChatRowModel]
        var id: Date { start }
    }

    let state: State
    /// The same archive, for a browser.
    let website: URL?
    /// Newest first.
    let days: [Day]
    let search: String
    /// There may be older ones, also when there is no day yet.
    let hasMore: Bool
    let isLoadingMore: Bool
    let moreFailed: Bool

    /// There is nothing to show, and nothing more to ask for.
    var isEmpty: Bool { state == .nothingKept || state == .ready && days.isEmpty && search.isEmpty && !hasMore }
    /// Older ones are asked for as soon as the end is on screen. A search could go on for years that way, and so waits.
    var asksByItself: Bool { hasMore && !isLoadingMore && !moreFailed && search.isEmpty }
}

/// Makes the copies. A row that was there already isn't copied again.
struct ChatPersonCopies {
    private var written = ChatRows()
    private var kept = ChatRows()

    mutating func copy(_ person: Lurk.feature.chat.ChatPerson) -> ChatPersonModel {
        written.show(person.rows)
        return ChatPersonModel(
            author: ChatAuthorModel(person.author), picture: person.pictureUrl.flatMap { URL(string: $0) },
            rows: written.models, isHidden: person.hidden, history: person.history.map { copy($0) })
    }

    private mutating func copy(_ history: Lurk.feature.chat.ChatHistory) -> ChatHistoryModel {
        kept.show(history.days.flatMap(\.rows))
        var left = kept.models[...]
        let days = history.days.map { day in
            let rows = Array(left.prefix(day.rows.count))
            left = left.dropFirst(day.rows.count)
            return ChatHistoryModel.Day(
                start: Date(timeIntervalSince1970: Double(day.start.toEpochMilliseconds()) / 1000), rows: rows)
        }
        return ChatHistoryModel(
            state: ChatHistoryModel.State(rawValue: apple.stateOf(history: history)) ?? .loading,
            website: URL(string: history.website), days: days, search: history.search, hasMore: history.hasMore,
            isLoadingMore: history.loadingMore, moreFailed: history.moreFailed)
    }
}

extension ChatAuthorModel {
    /// What their badges say about them here, the most telling one. nil for everybody else.
    var role: String? {
        let roles = [
            ("broadcaster", "Runs this channel"), ("moderator", "Moderator here"), ("vip", "VIP here"),
            ("founder", "Subscriber here"), ("subscriber", "Subscriber here"),
        ]
        return roles.first { role in badges.contains { $0.id == role.0 } }?.1
    }
}

extension ChatEmoteModel {
    private var maker: String { ["SEVENTV": "7TV", "TWITCH": "Twitch", "KICK": "Kick"][provider] ?? provider }

    /// Where it comes from.
    func origin(_ channel: String) -> String {
        switch scope {
        case "PERSONAL": "\(maker) emote of their own"
        case "GLOBAL": "\(maker) emote for every channel"
        default: "\(maker) emote on \(channel)’s channel"
        }
    }

    /// Its own page and what that is called. Twitch and Kick have none for theirs.
    var site: (name: String, address: URL)? {
        let pages = [
            "SEVENTV": "https://7tv.app/emotes/", "BTTV": "https://betterttv.com/emotes/",
            "FFZ": "https://www.frankerfacez.com/emoticon/",
        ]
        guard let page = pages[provider], let address = URL(string: page)?.appending(path: id) else { return nil }
        return (maker, address)
    }
}
