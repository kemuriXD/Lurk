import Testing

@testable import LurkApple

struct RowScrollRuleTests {
    private func grid(_ count: Int, on index: Int = 0) -> RowScroll {
        var grid = RowScroll()
        grid.update(ids(count))
        grid.focus("\(index)")
        return grid
    }

    private func ids(_ count: Int) -> [String] { (0..<count).map(String.init) }

    @Test func oneStepIsOneRowOfTheDrawing() {
        #expect(RowScroll.step == 350)
    }

    @Test func theRowWithTheFocusIsUnderTheHeader() {
        #expect(grid(120).top == 0)
        #expect(grid(120, on: 3).top == 0)
        #expect(grid(120, on: 4).top == 1)
        #expect(grid(120, on: 83).top == 20)
    }

    @Test func atTheEndTheLastRowHasOneAboveIt() {
        #expect(grid(120, on: 119).top == 28)
        #expect(grid(120, on: 115).top == 28)
        #expect(grid(118, on: 117).top == 28)
        #expect(grid(3, on: 2).top == 0)
    }

    @Test func drawsWhatIsOnTheScreenAndTheRowsAroundIt() {
        #expect(grid(120).drawn == Array(0..<16))
        #expect(grid(120, on: 40).drawn == Array(32..<56))
        #expect(RowScroll().drawn.isEmpty)
    }

    @Test func aNewListKeepsTheFocusOnItsCard() {
        var grid = grid(40, on: 21)
        grid.update(["new"] + ids(40))
        #expect(grid.focusedID == "21")
        #expect(grid.index == 22)
        #expect(grid.top == 5)
        grid.update(["a", "b"] + ids(40))
        #expect(grid.focusedID == "21")
        #expect(grid.index == 23)
        grid.update(["a", "b", "c"] + ids(40))
        #expect(grid.top == 6)
        #expect(grid.leapt)
    }

    @Test func anotherListStartsAtItsFirstCardUntilTheViewerHasMoved() {
        var grid = grid(120, on: 81)
        grid.startOver()
        grid.update((0..<8).map { "new \($0)" } + ids(120))
        #expect(grid.focusedID == "new 0")
        #expect(grid.top == 0)
        grid.focus("new 0")
        grid.update(["newer"] + grid.ids)
        #expect(grid.focusedID == "new 0")
        #expect(grid.index == 1)
    }

    @Test func whenTheCardHasGoneTheOneInItsPlaceTakesOver() {
        var grid = grid(40, on: 21)
        grid.update(ids(40).filter { $0 != "21" })
        #expect(grid.focusedID == "22")
        #expect(grid.top == 5)
        grid.update(ids(6))
        #expect(grid.focusedID == "5")
        #expect(grid.top == 0)
        grid.update([])
        #expect(grid.focusedID == nil)
        #expect(grid.index == 0)
    }

    @Test func longerListsDoNotMoveIt() {
        var grid = grid(40, on: 38)
        #expect(grid.top == 8)
        grid.update(ids(80))
        #expect(grid.top == 8)
        grid.focus("42")
        #expect(grid.top == 10)
    }

    @Test func aLeapToTheTopKeepsTheOldCardUntilTheFocusHasLeft() {
        var grid = grid(120, on: 81)
        grid.leapToFirstRow()
        #expect(grid.top == 0)
        #expect(grid.focusedID == "1")
        #expect(grid.leapt)
        #expect(grid.drawn == Array(0..<16) + Array(80..<84))
        grid.focus("1")
        #expect(grid.drawn == Array(0..<16))
    }

    @Test func isNearTheEndThreeRowsBeforeIt() {
        #expect(!grid(40, on: 27).isNearEnd)
        #expect(grid(40, on: 28).isNearEnd)
    }
}
