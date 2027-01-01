import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// A service's logo stands alone in its colour, which depends on what it stands on.
@MainActor
struct LogoTests {
    private static let size = CGSize(width: 402, height: 160)

    @Test(arguments: [
        (false, false, UIColor.twitchOnDark), (true, false, UIColor.kickOnDark),
        (false, true, UIColor.twitchOnLight),
        (true, true, UIColor.kickOnLight),
    ])
    func inARow(kick: Bool, light: Bool, colour: UIColor) throws {
        let row = StreamRowModel(sampleStream("PixelHarbor", kick: kick))
        let seen = try picture(of: page(StreamRow(row: row) {}), size: Self.size, light: light)
        #expect(logos(in: seen).areAlmost([colour: 18]), "\(logos(in: seen))")
    }

    @Test(arguments: [(false, UIColor.twitchOnDark), (true, UIColor.twitchOnLight)])
    func underTheVideo(light: Bool, colour: UIColor) throws {
        let channel = WatchedChannel(sampleStream())
        let seen = try picture(of: page(ChannelBar(channel: channel, isOver: false)), size: Self.size, light: light)
        #expect(logos(in: seen).areAlmost([colour: 18]), "\(logos(in: seen))")
    }

    /// The button is white while the page is dark, and the other way round.
    @Test(arguments: [
        (Service.kick, false, UIColor.kickOnLight), (Service.twitch, false, UIColor.twitchOnLight),
        (Service.twitch, true, UIColor.twitchOnDark),
    ])
    func onTheMainButton(service: Service, light: Bool, colour: UIColor) throws {
        let button = MessageButton(title: "Watch instead", mark: service) {}
        let seen = try picture(of: page(button), size: Self.size, light: light)
        #expect(Set(logos(in: seen).keys) == [colour])
    }

    private func page(_ part: some View) -> some View { OnPage(part: part) }

    private struct OnPage<Part: View>: View {
        let part: Part
        @Environment(\.colors) private var colors

        var body: some View {
            part.frame(maxWidth: .infinity, maxHeight: .infinity).background(colors.background)
                .environment(\.holdsStill, true)
        }
    }
}
