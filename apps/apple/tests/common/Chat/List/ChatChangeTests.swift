import Testing

@testable import LurkApple

struct ChatChangeTests {
    /// "a1" and "a2" are the same row before and after a change.
    private func change(_ old: String, _ new: String) -> ChatChange {
        let rows = [old, new].map { $0.split(separator: " ").map(String.init) }
        return ChatChange(from: rows[0], to: rows[1], id: { String($0.first ?? " ") }, same: { $0 == $1 })
    }

    @Test func whatComesAndGoesIsToldStepByStep() {
        #expect(change("a1 b1", "a1 b1") == .nothing)
        #expect(change("", "") == .nothing)
        #expect(change("a1 b1", "a1 b1 c1 d1") == .step(gone: 0, new: 2, changed: []))
        #expect(change("a1 b1 c1", "c1 d1") == .step(gone: 2, new: 1, changed: []))
        #expect(change("a1 b1 c1", "a1 b2 c1") == .step(gone: 0, new: 0, changed: [1]))
        #expect(change("a1 b1 c1", "b1 c2 d1") == .step(gone: 1, new: 1, changed: [1]))
    }

    @Test func otherRowsAreAllNew() {
        #expect(change("", "a1") == .everything)
        #expect(change("a1 b1", "") == .everything)
        #expect(change("a1 b1", "c1 d1") == .everything)
        #expect(change("a1 b1 c1", "a1 c1") == .everything)
        #expect(change("a1 c1", "a1 b1 c1") == .everything)
        #expect(change("a1 b1 c1", "a1 b1") == .everything)
    }
}
