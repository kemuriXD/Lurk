import XCTest

/// The app with made-up channels, and the finger of its viewer.
@MainActor
struct Finger {
    let app = XCUIApplication()

    /// `chat` is how many messages come in a second.
    init(chat: Int? = nil, file: StaticString = #filePath, line: UInt = #line) {
        XCUIDevice.shared.orientation = .portrait
        app.launchEnvironment["LURK_SAMPLE"] = "channels"
        app.launchEnvironment["LURK_STREAM"] = "keepsControls"
        if let chat { app.launchEnvironment["LURK_CHAT"] = String(chat) }
        app.launch()
        let isThere = wait { row(0).isHittable }
        XCTAssert(isThere, "There is no list", file: file, line: line)
    }

    /// What the button over the list says that it shows.
    var filter: XCUIElement { button(startingWith: "Show channels from ") }

    func row(_ index: Int) -> XCUIElement { button(startingWith: "Channel\(index), ") }

    /// The first channels of the list from the top, by their names.
    func firstRows(_ count: Int) -> [String] {
        guard let page = try? app.scrollViews.firstMatch.snapshot() else { return [] }
        var rows: [(name: String, top: CGFloat)] = []
        func look(in element: any XCUIElementSnapshot) {
            if element.elementType == .button, element.label.hasPrefix("Channel"),
                let name = element.label.split(separator: ",").first
            {
                rows.append((String(name), element.frame.minY))
            }
            element.children.forEach(look)
        }
        look(in: page)
        // A row is found more than once.
        let names = rows.sorted { $0.top < $1.top }.map(\.name)
        return Array(names.enumerated().filter { names.firstIndex(of: $1) == $0 }.map(\.element).prefix(count))
    }

    func choose(_ name: String) {
        filter.tap()
        let choice = app.collectionViews.buttons[name].firstMatch
        _ = wait { choice.isHittable }
        choice.tap()
    }

    /// Waits until `element` is twice in the same place.
    func standsStill(_ element: XCUIElement) -> Bool {
        var last = CGRect.null
        return wait {
            let before = last
            last = element.frame
            RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.3))
            return last == before
        }
    }

    func wait(for seconds: Double = 20, _ met: () -> Bool) -> Bool {
        let end = Date(timeIntervalSinceNow: seconds)
        while !met() {
            if Date() > end { return false }
            RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.05))
        }
        return true
    }

    private func button(startingWith start: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", start)).firstMatch
    }
}
