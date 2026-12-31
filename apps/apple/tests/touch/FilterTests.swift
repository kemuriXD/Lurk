import XCTest

/// A choice in the menu changes the button and the list, every time.
@MainActor
final class FilterTests: XCTestCase {
    /// Only a touch in the running app brings out a view that misses a change, and not each time.
    func testTheButtonAndTheListFollowEveryChoice() {
        let finger = Finger()
        let lists = [
            "All": (says: "Twitch and Kick", rows: ["Channel0", "Channel1", "Channel2"]),
            "Twitch": (says: "Twitch", rows: ["Channel0", "Channel1", "Channel3"]),
            "Kick": (says: "Kick", rows: ["Channel2", "Channel5", "Channel8"]),
        ]
        var wrong: [String] = []
        for turn in 0..<30 {
            let choice = ["Twitch", "Kick", "All", "Kick", "Twitch", "All"][turn % 6]
            finger.choose(choice)
            let isRight = finger.wait(for: 3) {
                finger.filter.label == "Show channels from \(lists[choice]?.says ?? "")"
                    && finger.firstRows(3) == lists[choice]?.rows
            }
            if !isRight { wrong.append("\(turn) \(choice): \(finger.filter.label), \(finger.firstRows(3))") }
        }
        XCTAssertEqual(wrong, [])
    }
}
