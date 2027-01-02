import Foundation
import LurkShared

/// What stands around the messages of a chat, copied from the core once for each state. Like the rows, no enum
/// crosses over (KT-92451).
struct ChatSnapshot: Equatable {
    /// The names are those of the core's `ChatConnection`.
    enum Connection: String, CaseIterable {
        case none = "NONE"
        case joining = "JOINING"
        case connected = "CONNECTED"
        case reconnecting = "RECONNECTING"
        case cantConnect = "CANT_CONNECT"
    }

    /// The same as that of the stream it belongs to. nil while none is open.
    var channel: String?
    var connection = Connection.none
    var notices: [ChatNoticeModel] = []
    /// Who may write, in one line. nil when everybody may at any time.
    var rules: String?
    /// 7TV has trouble, so emotes may be missing.
    var sevenTvFails = false

    init() {}

    init(_ state: Lurk.feature.chat.ChatUiState) {
        channel = state.channel.map { Lurk.feature.common.getKey($0) }
        connection = Connection(rawValue: apple.connectionOf(chat: state)) ?? .none
        notices = state.notices.compactMap(ChatNoticeModel.init)
        rules = Self.words(state.rules)
        sevenTvFails = state.emotes.sevenTvTrouble != nil
    }

    private static func words(_ rules: Lurk.feature.chat.ChatRules) -> String? {
        var all: [String] = []
        if rules.emotesOnly { all.append("emotes only") }
        if rules.subscribersOnly { all.append("subscribers only") }
        if rules.followersOnlyMinutes != nil { all.append("followers only") }
        if rules.slowSeconds > 0 { all.append("slow mode \(rules.slowSeconds) s") }
        let line = all.joined(separator: ", ")
        return line.isEmpty ? nil : line.prefix(1).uppercased() + line.dropFirst()
    }
}

/// Something that stands above the chat: a pin, a poll, a prediction or a Hype Train.
struct ChatNoticeModel: Identifiable, Equatable {
    enum Kind: Equatable {
        case pin, poll, prediction, train
    }

    /// Something to vote or bet on, or how far a Hype Train is. `percent` is nil until the picture has got there.
    struct Answer: Identifiable, Equatable {
        let id: String
        let title: String
        let percent: Int?
        var won = false
    }

    let id: String
    let kind: Kind
    /// What it is, such as "Pinned by softserve" or "Poll".
    let title: String
    let text: String
    let answers: [Answer]
    /// When voting or betting ends. nil when it has, or when nobody knows.
    let endsAt: Date?

    init?(_ notice: any Lurk.feature.chat.ChatNotice) {
        id = notice.id
        var end = notice.endsAt.map { Date(timeIntervalSince1970: Double($0.toEpochMilliseconds()) / 1000) }
        switch notice {
        case let pin as Lurk.feature.chat.ChatNotice.Pin:
            kind = .pin
            title = pin.by.map { "Pinned by \($0)" } ?? "Pinned message"
            text = ChatRowModel(pin.row).words
            answers = []
            // Nobody waits for that one.
            end = nil
        case let poll as Lurk.feature.chat.ChatNotice.Poll:
            kind = .poll
            title = poll.isOver ? "Poll ended" : "Poll"
            text = poll.title
            answers = poll.choices.map {
                Answer(id: $0.id, title: $0.title, percent: $0.percent.map(Int.init), won: $0.won)
            }
            if poll.isOver { end = nil }
        case let prediction as Lurk.feature.chat.ChatNotice.Prediction:
            kind = .prediction
            let state = apple.stateOf(prediction: prediction)
            title = Self.predictionTitles[state] ?? "Prediction"
            text = prediction.title
            answers = prediction.outcomes.map {
                Answer(id: $0.id, title: $0.title, percent: $0.percent.map(Int.init), won: $0.won)
            }
            if state != "OPEN" { end = nil }
        case let train as Lurk.feature.chat.ChatNotice.HypeTrain:
            kind = .train
            title = "Hype Train"
            text = ""
            answers = [Answer(id: "level", title: "Level \(train.level)", percent: Int(train.percent))]
        default: return nil
        }
        endsAt = end
    }

    private static let predictionTitles = [
        "LOCKED": "Prediction closed", "RESOLVED": "Prediction ended", "CANCELLED": "Prediction cancelled",
    ]
}

extension ChatNoticeModel.Kind {
    var name: String {
        switch self {
        case .pin: "Pinned message"
        case .poll: "Poll"
        case .prediction: "Prediction"
        case .train: "Hype Train"
        }
    }

    /// What keeps notices like this one away.
    var highlight: ChatSwitch {
        switch self {
        case .pin: .pinnedMessages
        case .poll, .prediction: .pollsAndPredictions
        case .train: .hypeTrains
        }
    }
}

extension ChatRowModel {
    /// Its message as text, with the names of the emotes.
    var words: String {
        let all = pieces.map { piece in
            switch piece {
            case let .text(text), let .mention(text, _, _), let .link(text, _), let .cheer(text, _, _, _): text
            case let .emote(emote): emote.name
            }
        }
        return all.joined().trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
