import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The bar under the lists and what stands around it: the system's own where it has glass, ours before that.
@MainActor
struct PhoneTabsTests {
    private let phone = PhoneModel(live: LiveModel(feed: FakeFeed(liveState(sampleStreams(30)))))

    private func shown(
        size: CGSize = Screen.size, top: CGFloat = 62, bottom: CGFloat = 34, textSize: DynamicTypeSize = .large
    ) async throws -> Screen {
        phone.openingEnded()
        let page = PhoneRoot(model: phone).environment(\.holdsStill, true).environment(\.dynamicTypeSize, textSize)
        let screen = try Screen(page, size: size, top: top, bottom: bottom)
        await settle(until: { phone.live.snapshot.rows.count == 30 })
        await screen.rest()
        return screen
    }

    @Test func theBarIsWhereItIsDrawn() async throws {
        let screen = try await shown()
        defer { screen.close() }
        let following = try screen.control("Following").frame
        let browse = try screen.control("Browse", isButton: true).frame
        let search = try screen.control("Search").frame
        // The system puts its own bar a little higher on some phones.
        let allowed: CGFloat = OurBar.isUsed ? 1 : 4
        for tab in [following, browse] {
            #expect(abs(tab.width - 94) <= 1 && abs(tab.height - 54) <= 1, "\(tab)")
            #expect(abs(tab.minY - 798) <= allowed, "\(tab)")
        }
        #expect(abs(following.minX - 25) <= 1)
        #expect(abs(browse.minX - 119) <= (OurBar.isUsed ? 1 : 8))
        #expect(abs(search.midX - 350) <= 1 && abs(search.midY - 825) <= allowed, "\(search)")
    }

    /// The system's own can't be read then: it is drawn for a light page.
    @Test(.enabled(if: OurBar.isUsedForSolid)) func withLessTransparencyOn26TheBarIsOurs() async throws {
        phone.openingEnded()
        let screen = try Screen(PhoneRoot(model: phone).environment(\.glassLook, .solid))
        defer { screen.close() }
        await settle(until: { screen.has("Following") }, for: 20)
        await screen.rest()
        let following = try screen.control("Following").frame
        #expect(abs(following.minY - 798) <= 1, "\(following)")
        #expect(screen.views(UITabBar.self).isEmpty)
    }

    @Test func theFilterStandsOverTheEndOfTheBar() async throws {
        let screen = try await shown()
        defer { screen.close() }
        let button = try screen.filterButton()
        let frame = button.convert(button.bounds, to: screen.window)
        #expect(abs(frame.maxX - 381) <= 1, "\(frame)")
        let bar = try screen.control("Following").frame.insetBy(dx: 0, dy: -4)
        #expect(abs(bar.minY - 12 - 20 - frame.midY) <= 1, "\(frame) \(bar)")
        #expect(frame.height >= 44)
    }

    /// The system's bar takes no presses from a test like this one.
    @Test(.enabled(if: OurBar.isUsed)) func theTabsLeadToTheirPages() async throws {
        let screen = try await shown()
        defer { screen.close() }
        #expect(try screen.control("Following").press())
        await settle(until: { phone.tab == .following })
        #expect(phone.tab == .following)
        #expect(try screen.control("Browse", isButton: true).press())
        await settle(until: { phone.tab == .browse })
        #expect(phone.tab == .browse)
        _ = try screen.control("Search").press()
        await settle(for: 0.3)
        #expect(phone.tab == .browse)
    }

    /// Categories come later: a tap on that half changes nothing.
    @Test func liveChannelsStaysChosen() async throws {
        let screen = try await shown()
        defer { screen.close() }
        let choice = try #require(screen.views(UISegmentedControl.self).first)
        #expect(choice.selectedSegmentIndex == 1)
        #expect(!choice.isEnabledForSegment(at: 0))
        #expect(choice.titleForSegment(at: 0) == "Categories")
        let frame = choice.superview?.convert(choice.alignmentRect(forFrame: choice.frame), to: screen.window) ?? .zero
        #expect(abs(frame.height - 34) <= 0.5)
        #expect(abs(frame.minX - 20) <= 0.5 && abs(frame.width - 362) <= 0.5, "\(frame)")
    }

    @Test func theListRunsUnderTheBarAndEndsAboveIt() async throws {
        let screen = try await shown()
        defer { screen.close() }
        let list = try screen.list()
        #expect(list.convert(list.bounds, to: screen.window).maxY == Screen.size.height)
        // The end is only known once the rows before it have been made.
        for _ in 0..<4 {
            try await screen.scroll(to: list.contentSize.height + list.adjustedContentInset.bottom - list.bounds.height)
        }
        let last = try #require(screen.controls().first { $0.label.contains("Channel29") })
        let button = try screen.filterButton()
        #expect(last.frame.maxY <= button.convert(button.bounds, to: screen.window).minY)
    }

    /// At the largest size, and on the smallest phone.
    @Test(arguments: [DynamicTypeSize.large, .accessibility5])
    func everythingTakesAFingerAndNothingOverlaps(textSize: DynamicTypeSize) async throws {
        let small = CGSize(width: 375, height: 667)
        let screen = try await shown(size: small, top: 20, bottom: 0, textSize: textSize)
        defer { screen.close() }
        let filter = try screen.filterButton()
        var frames = try ["Following", "Browse", "Search"].map { name in
            try screen.control(name, isButton: name == "Browse").frame
        }
        frames.append(filter.convert(filter.bounds, to: screen.window))
        for frame in frames {
            #expect(frame.width >= 44 && frame.height >= 44, "\(frame)")
            #expect(CGRect(origin: .zero, size: small).contains(frame), "\(frame)")
        }
        for (index, one) in frames.enumerated() {
            for other in frames[(index + 1)...] {
                let shared = one.intersection(other)
                #expect(shared.isNull || shared.width <= 8 || shared.height < 3, "\(one) \(other)")
            }
        }
    }
}

private enum OurBar {
    static var isUsedForSolid: Bool { SystemBars.areWrong(lessTransparency: true) }

    static var isUsed: Bool {
        if #available(iOS 26, *) { false } else { true }
    }
}

extension Screen {
    func control(
        _ label: String, isButton: Bool = false, _ location: SourceLocation = #_sourceLocation
    ) throws -> Control {
        try #require(
            controls().first { $0.label == label && (!isButton || $0.isButton) }, "No \(label)",
            sourceLocation: location
        )
    }
}
