import Testing

@testable import LurkApple

struct ListMessageTests {
    @Test func aPageOfChannelsSaysNothing() {
        #expect(ListMessage(.loading) == nil)
        #expect(ListMessage(.channels(notResponding: .kick)) == nil)
    }

    @Test func offlineOffersToTryAgain() throws {
        let message = try #require(ListMessage(.offline))
        #expect(message.title == "You're offline")
        #expect(message.text == "Lurk will load this page as soon as you have a connection.")
        #expect(message.button == "Try again")
        #expect(message.mark == nil)
    }

    @Test func aQuietServiceOffersTheOtherOne() throws {
        let message = try #require(ListMessage(.quiet(on: .kick, instead: .twitch)))
        #expect(message.title == "It's quiet on Kick right now")
        #expect(message.text == "Plenty of people are live on Twitch, though.")
        #expect(message.button == "Watch Twitch instead")
        #expect(message.mark == .twitch)
        #expect(ListMessage(.quiet(on: .kick, instead: nil))?.button == "Try again")
        #expect(ListMessage(.quiet(on: nil, instead: nil))?.title == "It's quiet right now")
    }

    @Test func namesTheServiceThatFailedOrBoth() {
        #expect(ListMessage(.notResponding(.kick))?.title == "Kick isn't responding")
        #expect(ListMessage(.notResponding(nil))?.title == "Twitch and Kick aren't responding")
    }
}
