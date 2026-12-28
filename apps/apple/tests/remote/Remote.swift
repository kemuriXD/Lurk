import XCTest

/// The app with made-up channels, and the remote that its viewer holds.
@MainActor
struct Remote {
    let app = XCUIApplication()

    /// Starts the app in one of the ways that `SampleFeed.Start` has, and waits until `spot` has the focus. `stream` is
    /// what becomes of a stream that is opened, from `SampleWatch.Start`.
    init(
        _ start: String, on spot: String, stream: String = "waits", file: StaticString = #filePath, line: UInt = #line
    ) {
        app.launchEnvironment["LURK_SAMPLE"] = start
        app.launchEnvironment["LURK_STREAM"] = stream
        app.launch()
        expect(spot, file: file, line: line)
    }

    func press(_ button: XCUIRemote.Button, times: Int = 1) {
        for _ in 0..<times { XCUIRemote.shared.press(button) }
    }

    /// Presses once and waits until the focus is on `spot`.
    func press(_ button: XCUIRemote.Button, to spot: String, file: StaticString = #filePath, line: UInt = #line) {
        press(button)
        expect(spot, file: file, line: line)
    }

    func spot(_ name: String) -> XCUIElement {
        app.descendants(matching: .any).matching(identifier: name).firstMatch
    }

    /// What has the focus now.
    var focused: String {
        app.descendants(matching: .any).matching(NSPredicate(format: "hasFocus == true")).allElementsBoundByIndex
            .map(\.identifier).filter { !$0.isEmpty }.joined(separator: ", ")
    }

    /// Waits for as long as a busy machine may need. What is asked for is where things come to rest.
    func expect(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let isThere = wait { spot(name).exists && spot(name).hasFocus }
        XCTAssert(isThere, "The focus is on “\(focused)”, not on “\(name)”", file: file, line: line)
    }

    func expectTop(of name: String, at top: CGFloat, file: StaticString = #filePath, line: UInt = #line) {
        let isThere = wait { abs(spot(name).frame.minY - top) < 0.5 }
        XCTAssert(isThere, "\(name) is at \(spot(name).frame.minY), not at \(top)", file: file, line: line)
    }

    func wait(_ met: () -> Bool) -> Bool {
        let end = Date(timeIntervalSinceNow: 20)
        while !met() {
            if Date() > end { return false }
            RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.05))
        }
        return true
    }
}

/// The card of the sample channel at a place in the list of both services.
func card(_ index: Int) -> String {
    "card \(index % 3 == 2 ? "KICK" : "TWITCH"):channel\(index)"
}
