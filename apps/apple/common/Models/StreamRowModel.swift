import Foundation
import LurkShared

/// One channel of a list, copied from the core once so that drawing it asks the core nothing.
struct StreamRowModel: Identifiable {
    let id: String
    let name: String
    let title: String
    let category: String?
    let viewers: String
    let service: Service
    let picture: URL?
    let avatar: URL?
    let startedAt: Date?
    /// What VoiceOver says for the whole row.
    let spoken: String
    /// What a tap hands on. Views don't read it.
    let stream: Lurk.core.model.Stream

    init(_ stream: Lurk.core.model.Stream) {
        let count = stream.viewers
        id = Lurk.feature.common.getKey(stream)
        name = stream.displayName
        title = stream.title
        category = stream.category?.name
        viewers = Lurk.feature.common.formatViewers(count: count)
        service = Service(stream.channel.platform)
        picture = stream.thumbnailUrl.flatMap { $0.isEmpty ? nil : URL(string: $0) }
        avatar = stream.avatarUrl.flatMap { $0.isEmpty ? nil : URL(string: $0) }
        startedAt = stream.startedAt.map { Date(timeIntervalSince1970: Double($0.toEpochMilliseconds()) / 1000) }
        let parts = [name, service.name, category, Lurk.feature.common.spokenViewers(count: count), title]
        spoken = parts.compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: ", ")
        self.stream = stream
    }
}
