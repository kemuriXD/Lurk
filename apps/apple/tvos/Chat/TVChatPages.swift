import SwiftUI

/// What of the settings of chat is open. On the last two the arrows change chat itself.
enum TVChatPage: Hashable {
    case settings, position, background, text, highlights
    case move, size

    var isList: Bool { self != .move && self != .size }
}

/// One row of a page.
enum TVChatRow: Hashable {
    // What leads to another page
    case position, messages, width, background, text, highlights, byHand

    case overVideo, frosted
    case docked
    case place(ChatChoices.Place)
    /// In percent.
    case solid(Int)
    case textSize(ChatLook.Size)
    case highlight(ChatSwitch)

    var page: TVChatPage? {
        switch self {
        case .position: .position
        case .messages, .width: .size
        case .background: .background
        case .text: .text
        case .highlights: .highlights
        case .byHand: .move
        default: nil
        }
    }

    var isSwitch: Bool {
        switch self {
        case .overVideo, .frosted, .highlight: true
        default: false
        }
    }

    /// For tests to find it by.
    var identifier: String {
        switch self {
        case let .place(place): "place \(place.rawValue)"
        case let .solid(percent): "background \(percent)"
        case let .textSize(size): "text \(size.rawValue)"
        case let .highlight(highlight): "highlight \(highlight.rawValue)"
        default: "chat \(self)"
        }
    }
}

extension ChatChoices {
    /// Less than that lets too much through to read on a TV.
    static let leastOnTV = 40

    /// The rows of a page from top to bottom, in groups with a line between them.
    func rows(of page: TVChatPage, on service: Service?) -> [[TVChatRow]] {
        switch page {
        case .settings:
            // Beside the picture there is nothing behind chat that could be seen.
            let ground: [TVChatRow] = pictureBeside == nil ? [.background, .frosted] : []
            return [
                isDocked ? [.position, .overVideo, .width] : [.position, .messages, .width],
                ground + [.text, .highlights],
            ]
        case .position:
            return [[.docked], Place.allCases.filter { $0 != .free }.map(TVChatRow.place), [.byHand]]
        case .background:
            return [(Self.leastOnTV / 10...10).map { .solid($0 * 10) }]
        case .text:
            return [ChatLook.Size.allCases.filter { $0 != .smallest }.map(TVChatRow.textSize)]
        case .highlights:
            let only = service.map(ChatSwitch.only) ?? []
            return [ChatSwitch.everywhere, only].filter { !$0.isEmpty }.map { $0.map(TVChatRow.highlight) }
        case .move, .size: return []
        }
    }

    var backgroundOnTV: Int { max(Self.leastOnTV, background) }

    /// It is the one that counts now, of those that exclude each other.
    func isChosen(_ row: TVChatRow) -> Bool {
        switch row {
        case .docked: isDocked
        case let .place(place): !isDocked && self.place == place
        case .byHand: !isDocked && place == .free
        case let .solid(percent): backgroundOnTV / 10 == percent / 10
        case let .textSize(size): text == size
        default: false
        }
    }

    /// Whether a row that is a switch is on.
    func isOn(_ row: TVChatRow) -> Bool {
        switch row {
        case .overVideo: isDockedOver
        case .frosted: isFrosted
        case let .highlight(highlight): highlights.contains(highlight)
        default: false
        }
    }

    /// What is to change with a press on a row.
    func choose(_ row: TVChatRow) -> [ChatChoice] {
        switch row {
        case .frosted: [.frosted(!isFrosted)]
        case .docked: [.docked]
        case .overVideo: [.dockedOver(!isDockedOver)]
        case let .place(next):
            [.place(next)]
                + (next.usualMessages == place.usualMessages ? [] : next.usualMessages.map { [.messages($0)] } ?? [])
        case .byHand: [.spot(spot())]
        case let .solid(percent): [.background(percent)]
        case let .textSize(size): [.text(size)]
        case let .highlight(highlight): [.highlight(highlight, !highlights.contains(highlight))]
        default: []
        }
    }

    /// What an arrow changes on a page. nil where it goes no further that way.
    func step(_ way: MoveCommandDirection, on page: TVChatPage) -> ChatChoice? {
        if page == .move { return moved(way) }
        switch way {
        case .left: return wider(isOnLeft ? -1 : 1)
        case .right: return wider(isOnLeft ? 1 : -1)
        case .up: return higher(growsDown ? -1 : 1)
        case .down: return higher(growsDown ? 1 : -1)
        @unknown default: return nil
        }
    }

    /// How far one press moves the box.
    private static let pace: CGFloat = 24

    private func moved(_ way: MoveCommandDirection) -> ChatChoice? {
        let next =
            switch way {
            case .up: spot(down: -Self.pace)
            case .down: spot(down: Self.pace)
            case .left: spot(right: -Self.pace)
            case .right: spot(right: Self.pace)
            @unknown default: spot()
            }
        return next == spot() ? nil : .spot(next)
    }

    private func wider(_ by: Int) -> ChatChoice? {
        let all = Width.allCases
        guard let now = all.firstIndex(of: isDocked ? dockedWidth : width), all.indices.contains(now + by) else {
            return nil
        }
        return isDocked ? .dockedWidth(all[now + by]) : .width(all[now + by])
    }

    private func higher(_ by: Int) -> ChatChoice? {
        let next = messagesShown + by
        return !isDocked && next >= Self.counts.lowerBound && next <= mostMessages ? .messages(next) : nil
    }
}

extension ChatChoices.Place {
    /// How high the box gets when it comes from a place where it has another height. Put somewhere by hand it keeps
    /// its own.
    fileprivate var usualMessages: Int? {
        switch self {
        case .right, .left: 10
        case .bottom: 3
        case .free: nil
        default: 5
        }
    }
}
