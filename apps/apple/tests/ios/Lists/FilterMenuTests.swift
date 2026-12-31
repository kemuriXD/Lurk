import Testing
import UIKit

@testable import LurkApple

/// The one button over the list, and the system's menu that opens from it.
@MainActor
struct FilterMenuTests {
    private let feed = FakeFeed(liveState(sampleStreams(30)))

    private func shown() async throws -> (PhoneModel, Screen) {
        let phone = PhoneModel(live: LiveModel(feed: feed))
        phone.openingEnded()
        let screen = try Screen(PhoneRoot(model: phone).environment(\.holdsStill, true))
        await settle(until: { phone.live.snapshot.rows.count == 30 })
        await screen.rest()
        return (phone, screen)
    }

    private func choices(_ button: UIButton) throws -> [UIAction] {
        try #require(button.menu).children.compactMap { $0 as? UIAction }
    }

    @Test func choosingInTheMenuChangesTheList() async throws {
        let (phone, screen) = try await shown()
        defer { screen.close() }
        let button = try screen.filterButton()
        // The nearest to the finger comes last, and is what is chosen at the start.
        #expect(button.preferredMenuElementOrder == .fixed)
        #expect(try choices(button).map(\.title) == ["Kick", "Twitch", "All"])
        #expect(try choices(button).map(\.state) == [.off, .off, .on])
        try await screen.scroll(to: 600)
        try choices(button)[0].performWithSender(button, target: nil)
        await settle(until: { !feed.asked.isEmpty })
        #expect(feed.asked == ["filter KICK"])
        #expect(phone.live.returnsToTop == 1)
    }

    @Test func theButtonSaysWhatIsChosen() async throws {
        let (phone, screen) = try await shown()
        defer { screen.close() }
        #expect(screen.controls().contains { $0.label == "Show channels from Twitch and Kick" })
        #expect(try screen.filterButton().configuration?.title == "All")
        feed.push(liveState(sampleStreams(5), filter: .KICK))
        await settle(until: { phone.live.snapshot.filter == .kick })
        await settle(until: { screen.has("Show channels from Kick") }, for: 20)
        let button = try screen.filterButton()
        #expect(button.configuration?.title == "Kick")
        #expect(try choices(button).map(\.state) == [.on, .off, .off])
        #expect(screen.controls().contains { $0.label == "Show channels from Kick" })
    }

    @Test func theMenuClosesWhenThePageChanges() async throws {
        let (phone, screen) = try await shown()
        defer { screen.close() }
        let button = try screen.filterButton()
        phone.live.isChoosingFilter = true
        await settle(until: { button.isHeld })
        #expect(button.isHeld)
        phone.tab = .following
        await settle(until: { !button.isHeld })
        #expect(!button.isHeld)
        #expect(!phone.live.isChoosingFilter)
    }

    @Test func thereIsNoButtonWhereThereIsNothingToChoose() async throws {
        let phone = PhoneModel(
            live: LiveModel(feed: FakeFeed(liveState(page: Browse.LivePage.NotResponding(platform: nil)))))
        phone.openingEnded()
        let screen = try Screen(PhoneRoot(model: phone))
        defer { screen.close() }
        await settle(for: 0.5)
        #expect(screen.views(UIButton.self).allSatisfy { $0.menu == nil })
    }
}

extension Screen {
    /// Every view of the window that is a `Kind`.
    func views<Kind: UIView>(_ kind: Kind.Type) -> [Kind] {
        func search(_ view: UIView) -> [Kind] {
            (view as? Kind).map { [$0] } ?? view.subviews.flatMap(search)
        }
        return search(window)
    }

    func filterButton() throws -> UIButton {
        try #require(views(UIButton.self).first { $0.menu != nil }, "No button with a menu")
    }
}
