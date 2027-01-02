import XCTest

/// The app with made-up channels, and the remote that its viewer holds.
@MainActor
struct Remote {
    let app = XCUIApplication()
    /// Where the app counts how often the system's menu took the focus.
    private let menus = FileManager.default.temporaryDirectory.appending(path: "menus-\(UUID().uuidString)").path

    /// Starts the app in one of the ways that `SampleFeed.Start` has, and waits until `spot` has the focus. `stream` is
    /// what becomes of a stream that is opened, from `SampleWatch.Start`.
    init(
        _ start: String, on spot: String, stream: String = "waits", file: StaticString = #filePath, line: UInt = #line
    ) {
        app.launchEnvironment["LURK_SAMPLE"] = start
        app.launchEnvironment["LURK_STREAM"] = stream
        app.launchEnvironment["LURK_MENUS"] = menus
        app.launch()
        expect(spot, file: file, line: line)
    }

    /// The app opens on Browse. Spotlight is at the top of the menu.
    static func spotlight(_ start: String = "channels", on spot: String = "watch") -> Remote {
        let first = ["loading": "loading", "offline": "answer", "quiet": "answer"][start] ?? card(0)
        let remote = Remote(start, on: first)
        remote.press(.left, toMenu: "Browse")
        remote.press(.up, toMenu: "Following")
        remote.press(.up, toMenu: "Spotlight")
        remote.press(.select, to: spot)
        return remote
    }

    func press(_ button: XCUIRemote.Button, times: Int = 1) {
        for _ in 0..<times { XCUIRemote.shared.press(button) }
    }

    /// Presses once and waits until the focus is on `spot`.
    func press(_ button: XCUIRemote.Button, to spot: String, file: StaticString = #filePath, line: UInt = #line) {
        press(button)
        expect(spot, file: file, line: line)
    }

    /// Presses once and waits until the system's menu is open, with the focus on the row of `place`.
    func press(_ button: XCUIRemote.Button, toMenu place: String, file: StaticString = #filePath, line: UInt = #line) {
        let before = menusOpened
        press(button)
        // Select opens the choices of the filter, which don't close by themselves.
        expectMenu(on: place, after: button == .select ? nil : (button, before), file: file, line: line)
    }

    /// Presses once and waits no longer than until the focus is in the menu, on `place`. The app's own count says so
    /// first: a look at the page can take longer than the menu stays open. On tvOS 18 the rows of the menu are no
    /// cells, so the app can't tell them from its page, and only a look does.
    func pressIntoMenu(
        _ button: XCUIRemote.Button, on place: String, file: StaticString = #filePath, line: UInt = #line
    ) {
        let before = menusOpened
        press(button)
        let isIn = wait(for: 60) {
            if #available(tvOS 27, *) { return menusOpened > before }
            return focusedNames.contains { !$0.isSpot && $0.name == place }
        }
        XCTAssert(isIn, "The press is lost, the focus is on “\(focused)”", file: file, line: line)
    }

    private var menusOpened: Int { (try? String(contentsOfFile: menus, encoding: .utf8))?.count ?? 0 }

    /// The choices of the filter take no press while they still grow.
    ///
    /// tvOS closes its menu after 8 seconds without a press, and on a busy machine one look at the app can take longer
    /// than that. The press is made once more then, but only if the app has counted that the menu had the focus since:
    /// one that was lost is a fault of the app, however long the look took.
    func expectMenu(
        on place: String, after pressed: (button: XCUIRemote.Button, menusBefore: Int)? = nil,
        file: StaticString = #filePath, line: UInt = #line
    ) {
        var row: CGRect?
        var looks: [TimeInterval] = []
        var hasClosed = false
        func look(menusBefore: Int?) -> Bool {
            // Before the look, which may show the page as it was before the menu came.
            let hasOpened = menusBefore.map { menusOpened > $0 } ?? false
            let start = Date()
            let before = row
            let found = focusedNames
            looks.append(-start.timeIntervalSinceNow)
            row = found.first { !$0.isSpot && $0.name == place }?.frame
            hasClosed = hasOpened && found.contains(where: \.isSpot)
            return hasClosed || (row != nil && row == before)
        }
        func isThere(menusBefore: Int?) -> Bool {
            let isDone = wait { look(menusBefore: menusBefore) }
            // A row that only the last look has found may still grow, so it gets one more.
            return (isDone || (row != nil && look(menusBefore: menusBefore))) && !hasClosed
        }
        var isOpen = isThere(menusBefore: pressed?.menusBefore)
        if hasClosed, let pressed {
            let before = menusOpened
            press(pressed.button)
            isOpen = isThere(menusBefore: before)
        }
        XCTAssert(
            isOpen,
            """
            The focus is on “\(focused)”, not on “\(place)” in the menu. It has opened \(menusOpened) times, \
            \(pressed?.menusBefore ?? 0) of them before the press. The first look took \(looks.first ?? 0) s, the \
            longest \(looks.max() ?? 0) s.
            """, file: file, line: line)
    }

    func expectToLeaveTheApp(file: StaticString = #filePath, line: UInt = #line) {
        XCTAssert(wait { app.state != .runningForeground }, "The app is still there", file: file, line: line)
    }

    func spot(_ name: String) -> XCUIElement {
        app.descendants(matching: .any).matching(identifier: name).firstMatch
    }

    /// What has the focus now.
    var focused: String { focusedNames.map(\.name).filter { !$0.isEmpty }.joined(separator: ", ") }

    /// A row of the system's menu has its name only further inside.
    private func name(in element: any XCUIElementSnapshot) -> String {
        element.label.isEmpty ? element.children.lazy.map { name(in: $0) }.first { !$0.isEmpty } ?? "" : element.label
    }

    /// The spot the focus is on, or inside of. What isn't one of the app's has only a name.
    private struct Focused {
        let name: String
        let isSpot: Bool
        let frame: CGRect
    }

    private var focusedNames: [Focused] {
        guard let page = try? app.snapshot() else { return [] }
        var found: [Focused] = []
        func look(in element: any XCUIElementSnapshot, spot: String) {
            let spot = element.identifier.isEmpty ? spot : element.identifier
            if element.hasFocus {
                let name = spot.isEmpty ? name(in: element) : spot
                found.append(Focused(name: name, isSpot: !spot.isEmpty, frame: element.frame))
            }
            element.children.forEach { look(in: $0, spot: spot) }
        }
        look(in: page, spot: "")
        return found
    }

    /// Waits for as long as a busy machine may need. What is asked for is where things come to rest.
    func expect(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let isThere = wait { focusedNames.contains { $0.isSpot && $0.name == name } }
        XCTAssert(isThere, "The focus is on “\(focused)”, not on “\(name)”", file: file, line: line)
    }

    func expectTop(of name: String, at top: CGFloat, file: StaticString = #filePath, line: UInt = #line) {
        let isThere = wait { abs(spot(name).frame.minY - top) < 0.5 }
        XCTAssert(isThere, "\(name) is at \(spot(name).frame.minY), not at \(top)", file: file, line: line)
    }

    /// Whether it can be seen: what isn't drawn has a place and the focus all the same. The line around the card with
    /// the focus and its text are white, on a page that is almost black.
    func expectDrawn(_ name: String, file: StaticString = #filePath, line: UInt = #line) {
        let isThere = wait { brightest(in: spot(name).screenshot().image) > 200 }
        XCTAssert(isThere, "\(name) can't be seen", file: file, line: line)
    }

    private func brightest(in image: UIImage) -> UInt8 {
        guard let image = image.cgImage else { return 0 }
        var grey = [UInt8](repeating: 0, count: image.width * image.height)
        let size = CGRect(x: 0, y: 0, width: image.width, height: image.height)
        CGContext(
            data: &grey, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width,
            space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue
        )?.draw(image, in: size)
        return grey.max() ?? 0
    }

    /// The last look begins after the time is up: one look at a busy machine can take all of it, and shows only what
    /// was there before.
    func wait(for seconds: Double = 20, _ met: () -> Bool) -> Bool {
        let end = Date(timeIntervalSinceNow: seconds)
        while true {
            let isLast = Date() > end
            if met() { return true }
            if isLast { return false }
            RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.05))
        }
    }
}

/// The card of the sample channel at a place in the list of both services.
func card(_ index: Int) -> String {
    "card \(index % 3 == 2 ? "KICK" : "TWITCH"):channel\(index)"
}
