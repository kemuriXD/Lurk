import Observation
import SwiftUI

/// Chat on a TV: a button of the player hides it and shows it again, and held down opens its settings.
@MainActor
@Observable
final class TVChatModel {
    let chat: ChatModel
    var isOn = true {
        didSet { if !isOn { closeSettings() } }
    }
    /// The pages that are open, each with the row that had the focus last.
    private var open: [(page: TVChatPage, row: TVChatRow?)] = []
    /// Each service has highlights of its own.
    private(set) var service: Service?

    init(chat: ChatModel) { self.chat = chat }

    var choices: ChatChoices { chat.choices }

    /// What has the remote. nil while the settings are closed.
    var page: TVChatPage? { open.last?.page }
    var rows: [[TVChatRow]] { page.map { choices.rows(of: $0, on: service) } ?? [] }

    /// Where the focus is to be.
    var row: TVChatRow? {
        let all = rows.joined()
        return all.first { $0 == open.last?.row } ?? all.first
    }

    func openSettings(on service: Service?) {
        guard isOn else { return }
        self.service = service
        open = []
        show(.settings)
    }

    func closeSettings() { if !open.isEmpty { open = [] } }

    private func show(_ page: TVChatPage) {
        let rows = choices.rows(of: page, on: service).joined()
        open.append((page, rows.first(where: choices.isChosen)))
    }

    /// Closes the page on top. Returns false when there is none.
    func back() -> Bool { open.popLast() != nil }

    func reached(_ row: TVChatRow) { if !open.isEmpty { open[open.count - 1].row = row } }

    func press(_ row: TVChatRow) {
        reached(row)
        choices.choose(row).forEach(chat.choose)
        if let page = row.page { show(page) }
    }

    /// The arrows change chat itself.
    func move(_ way: MoveCommandDirection) {
        if let page, !page.isList, let choice = choices.step(way, on: page) { chat.choose(choice) }
    }

    /// From the place of the box to its size, and back from there.
    func turnPage() {
        if page == .move { show(.size) } else { _ = back() }
    }

    /// Those that there is room for, from top to bottom.
    var notices: [ChatNoticeModel] {
        let all = chat.snapshot.notices
        return choices.isRoomy ? all : Array(all.prefix(1))
    }

    func dismiss(_ id: String) { chat.dismiss(id) }
}
