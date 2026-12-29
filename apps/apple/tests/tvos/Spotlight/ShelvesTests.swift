import Testing

@testable import LurkApple

/// Rows of cards, one of which is in its place.
struct ShelvesTests {
    private func shelves(_ sizes: Int...) -> Shelves {
        var shelves = Shelves()
        shelves.update(rows(sizes))
        return shelves
    }

    /// Rows "a", "b" and so on, with cards "0", "1" and so on.
    private func rows(_ sizes: [Int]) -> [Shelves.Content] {
        zip("abcdefgh", sizes).map { .init(id: String($0), cards: (0..<$1).map(String.init)) }
    }

    @Test func oneStepIsOneRowOfTheDrawing() {
        #expect(Shelves.step == 412)
        #expect(Shelves.column == 408)
    }

    @Test func aRowMovesOnlyWhenItsNextCardIsNotWhollyInView() {
        var shelves = shelves(20)
        let firsts = [1, 2, 3, 4, 5, 4, 3, 2, 1, 0].map { card in
            shelves.focus(row: "a", card: String(card))
            return shelves.rows[0].first
        }
        #expect(firsts == [0, 0, 0, 1, 2, 2, 2, 2, 1, 0])
    }

    @Test func eachRowKeepsItsPlace() {
        var shelves = shelves(20, 20)
        shelves.focus(row: "a", card: "6")
        shelves.focus(row: "b", card: "0")
        #expect(shelves.row == 1)
        #expect(shelves.rows[0].focusedID == "6")
        #expect(shelves.rows[0].first == 3)
    }

    @Test func aNewOrderKeepsTheFocusOnItsCardAndItsRow() {
        var shelves = shelves(20, 20, 20)
        shelves.focus(row: "b", card: "6")
        var new = rows([20, 20, 20])
        new[1] = .init(id: "b", cards: (0..<20).reversed().map(String.init))
        new.swapAt(1, 2)
        shelves.update(new)
        #expect(shelves.row == 2)
        #expect(shelves.current?.focusedID == "6")
        #expect(shelves.current?.first == 10)
        #expect(shelves.leapt)
    }

    @Test func whatHasGoneLeavesItsPlaceToTheNext() {
        var shelves = shelves(5, 5, 5)
        shelves.focus(row: "c", card: "4")
        shelves.update([rows([5])[0], .init(id: "b", cards: ["0", "1"])])
        #expect(shelves.current?.id == "b")
        shelves.focus(row: "b", card: "1")
        shelves.update([.init(id: "b", cards: ["0"])])
        #expect(shelves.row == 0)
        #expect(shelves.current?.focusedID == "0")
        shelves.update([])
        #expect(shelves.current == nil)
    }

    @Test func aRowThatArrivesStartsAtItsFirstCard() {
        var shelves = shelves(3, 0)
        shelves.focus(row: "b", card: nil)
        #expect(shelves.row == 1)
        #expect(shelves.current?.focusedID == nil)
        shelves.update(rows([3, 6]))
        #expect(shelves.current?.focusedID == "0")
        #expect(!shelves.leapt)
        #expect(shelves.current?.heir == "0")
        var new = rows([3, 6])
        new[1] = .init(id: "b", cards: ["1", "0"])
        shelves.update(new)
        #expect(shelves.current?.heir == "0")
    }

    @Test func drawsWhatIsInViewAndWhatIsNextToIt() {
        var shelves = shelves(20, 20, 20, 20, 20, 20)
        #expect(shelves.drawn == [0, 1, 2])
        #expect(shelves.rows[0].drawn == 0..<7)
        shelves.focus(row: "a", card: "9")
        #expect(shelves.rows[0].drawn == 4..<13)
        shelves.focus(row: "f", card: "0")
        #expect(shelves.drawn == [3, 4, 5])
    }

    /// The card that had the focus stays until the focus has left it, or the system would pick another.
    @Test func backAtTheFirstRowTheOldOneIsDrawnUntilTheFocusHasLeftIt() {
        var shelves = shelves(20, 20, 20, 20, 20, 20)
        shelves.focus(row: "a", card: "2")
        shelves.focus(row: "f", card: "0")
        shelves.leapToFirstRow()
        #expect(shelves.row == 0)
        #expect(shelves.leapt)
        #expect(shelves.drawn == [0, 1, 2, 5])
        shelves.focus(row: "a", card: "2")
        #expect(shelves.drawn == [0, 1, 2])
    }

    @Test func aRowThatNobodyHasEnteredStartsAtItsFirstCardInAnyOrder() {
        var shelves = shelves(20, 20)
        shelves.focus(row: "a", card: "0")
        let reversed = rows([20, 20]).map { Shelves.Content(id: $0.id, cards: $0.cards.reversed()) }
        shelves.update(reversed)
        #expect(shelves.rows.map(\.index) == [19, 0])
        shelves.startOver()
        shelves.update(rows([20, 20]))
        #expect(shelves.rows.map(\.index) == [0, 0])
        #expect(shelves.rows.map(\.first) == [0, 0])
    }

    @Test func startsOverAtTheFirstCardOfEveryRow() {
        var shelves = shelves(20, 20)
        shelves.focus(row: "a", card: "9")
        shelves.focus(row: "b", card: "9")
        shelves.startOver()
        #expect(shelves.row == 0)
        #expect(shelves.rows.map(\.index) == [0, 0])
        #expect(shelves.rows.map(\.first) == [0, 0])
    }
}
