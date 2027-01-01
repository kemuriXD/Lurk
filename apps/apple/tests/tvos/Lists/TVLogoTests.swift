import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The logos of the services on the TV: how high they are, and their colours with the focus and without. The screen has
/// two points to each of the drawing.
@MainActor
struct TVLogoTests {
    @Test(arguments: [(false, UIColor.twitchOnDark), (true, UIColor.kickOnDark)])
    func onACard(kick: Bool, colour: UIColor) throws {
        let row = StreamRowModel(sampleStream("PixelHarbor", kick: kick, category: "Sandbox Worlds"))
        let card = TVCard(row: row, isFocused: false, now: RunningTime.stillAt, place: "card")
        #expect(try seen(card).areAlmost([colour: 36]))
    }

    @Test func aButtonForBothHasOneBesideTheOther() throws {
        let pill = TVPill(title: "Sign in with your phone", marks: [.twitch, .kick], isFocused: false)
        #expect(try seen(pill).areAlmost([.twitchOnDark: 44, .kickOnDark: 44]))
    }

    @Test(arguments: [
        (Service.twitch, false, UIColor.twitchOnDark), (Service.twitch, true, UIColor.twitchOnLight),
        (Service.kick, false, UIColor.kickOnDark), (Service.kick, true, UIColor.kickOnLight),
    ])
    func theyAreDarkerOnTheWhiteOfTheFocus(service: Service, isFocused: Bool, colour: UIColor) throws {
        #expect(Set(try seen(TVPill(title: "Watch instead", marks: [service], isFocused: isFocused)).keys) == [colour])
    }

    @Test func whileWatching() throws {
        let channel = TVWatchChannel(channel: WatchedChannel(sampleStream()))
        #expect(try seen(channel).areAlmost([.twitchOnDark: 36]))
    }

    private func seen(_ part: some View) throws -> [UIColor: CGFloat] {
        let page = part.padding(40).background(.black).environment(\.holdsStill, true)
        return logos(in: try picture(of: page, size: CGSize(width: 1200, height: 600), scale: 1))
    }
}
