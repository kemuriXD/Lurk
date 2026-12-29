import LurkShared

/// One state of Spotlight in Swift's own values.
struct SpotlightSnapshot {
    struct Row: Identifiable {
        let id: String
        let title: String
        /// Empty while the row is on its way. One that has nobody live is left out.
        let channels: [StreamRowModel]
    }

    var page = LiveListPage.loading
    /// The big channel at the top.
    var picked: StreamRowModel?
    var rows: [Row] = []

    init() {}

    /// Every press on the remote brings a new state, with up to six rows of the same channels. What `before` has is
    /// taken from there.
    init(
        _ state: Lurk.feature.browse.SpotlightUiState, after before: SpotlightSnapshot = .init(),
        copy: (Lurk.core.model.Stream) -> StreamRowModel = { StreamRowModel($0) }
    ) {
        page = LiveListPage(state.page)
        let old = Dictionary(before.rows.map { ($0.id, $0.channels) }) { first, _ in first }
        rows = state.rows.map { row in
            let known = old[row.id] ?? []
            let channels = row.streams.enumerated().map { index, stream in
                if known.indices.contains(index), known[index].stream === stream { return known[index] }
                return copy(stream)
            }
            return Row(id: row.id, title: row.category ?? "Live now", channels: channels)
        }
        picked = state.picked.map { stream in
            rows.lazy.flatMap(\.channels).first { $0.stream === stream } ?? copy(stream)
        }
    }
}
