import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// Where chat is on a TV, what else has to make room for it, and what its settings change. All in the measure of the
/// drawings, 960 by 540.
struct TVChatPlanTests {
    private func choices(_ change: (inout ChatChoices) -> Void = { _ in }) -> ChatChoices {
        var choices = ChatChoices()
        change(&choices)
        return choices
    }

    @Test func everyPlaceIsWhereItIsDrawn() {
        func frame(_ place: ChatChoices.Place, _ messages: Int) -> CGRect {
            choices {
                $0.place = place
                $0.messages = messages
            }.frame
        }
        #expect(frame(.right, 10) == CGRect(x: 638, y: 32, width: 298, height: 476))
        #expect(frame(.left, 10) == CGRect(x: 24, y: 32, width: 298, height: 476))
        #expect(frame(.topRight, 5) == CGRect(x: 638, y: 24, width: 298, height: 266))
        #expect(frame(.bottomRight, 5) == CGRect(x: 638, y: 250, width: 298, height: 266))
        #expect(frame(.topLeft, 5) == CGRect(x: 24, y: 24, width: 298, height: 266))
        #expect(frame(.bottomLeft, 5) == CGRect(x: 24, y: 250, width: 298, height: 266))
        #expect(frame(.bottom, 3) == CGRect(x: 24, y: 334, width: 560, height: 182))
        #expect(frame(.right, 7) == CGRect(x: 638, y: 158, width: 298, height: 350))
    }

    @Test func dockedChatMakesThePictureSmallerUnlessItIsOverIt() {
        var docked = choices { $0.isDocked = true }
        #expect(docked.frame == CGRect(x: 636, y: 0, width: 324, height: 540))
        #expect(docked.pictureBeside == CGRect(x: 0, y: 91.125, width: 636, height: 357.75))
        docked.dockedWidth = .wide
        #expect(docked.pictureBeside?.width == 540)
        docked.isDockedOver = true
        #expect(docked.pictureBeside == nil)
        #expect(choices().pictureBeside == nil)
    }

    @Test(arguments: ChatLook.Size.allCases, ChatChoices.Place.allCases)
    func theBoxNeverLeavesThePage(size: ChatLook.Size, place: ChatChoices.Place) {
        for count in ChatChoices.counts {
            for width in ChatChoices.Width.allCases {
                let frame = choices {
                    $0.text = size
                    $0.place = place
                    $0.messages = count
                    $0.width = width
                    $0.spot = CGPoint(x: 1, y: 1)
                }.frame
                #expect(CGRect(x: 23.9, y: 23.9, width: 912.2, height: 492.2).contains(frame))
            }
        }
    }

    @Test func aBoxThatIsTakenByHandStaysWhereItIsAndStopsAtTheMargins() throws {
        var free = choices { $0.messages = 5 }
        let before = free.frame
        guard case let .spot(spot)? = free.choose(.byHand).first else { return #expect(Bool(false)) }
        free.place = .free
        free.spot = spot
        #expect(abs(free.frame.minX - before.minX) < 0.01 && abs(free.frame.minY - before.minY) < 0.01)
        guard case let .spot(up)? = free.step(.up, on: .move) else { return #expect(Bool(false)) }
        #expect(free.step(.right, on: .move) == nil)
        free.spot = up
        #expect(abs(free.frame.minY - before.minY + 24) < 0.01)
        for _ in 0..<40 {
            guard case let .spot(next)? = free.step(.left, on: .move) else { break }
            free.spot = next
        }
        #expect(free.frame.minX == 24)
    }

    // MARK: Around it

    @Test func theButtonsGoOutOfTheWayOfTheBoxOrTheBoxOfThem() {
        func room(_ place: ChatChoices.Place, _ messages: Int, _ width: ChatChoices.Width = .medium) -> TVChatRoom {
            TVChatRoom(
                choices {
                    $0.place = place
                    $0.messages = messages
                    $0.width = width
                }, buttons: 430)
        }
        #expect(room(.right, 10) == TVChatRoom())
        #expect(room(.right, 10, .wide) == TVChatRoom())
        #expect(room(.topLeft, 5).controls == 40)
        #expect(room(.topLeft, 5).channel == 346)
        #expect(room(.left, 10).controls == 346)
        #expect(room(.left, 10).channel == 346)
        #expect(room(.bottomLeft, 5).controls == 346)
        #expect(room(.bottomLeft, 5).channel == 40)
        #expect(room(.bottom, 3).up == 66)
        #expect(room(.bottom, 11).hidesChat)
    }

    /// The layer over a blurred picture follows the background that is chosen, and is the drawn one where it starts.
    @Test func moreBackgroundHidesMoreOfABlurredPictureToo() {
        func overBlur(_ strength: Double) -> Double {
            var ground = ChatModel.Ground()
            ground.strength = strength
            return ground.overBlur
        }
        #expect(abs(overBlur(0.7) - 0.62) < 0.001)
        #expect(overBlur(1) == 1)
        #expect(overBlur(0.9) > overBlur(0.8) && overBlur(0.6) < overBlur(0.7))
    }

    // MARK: Its settings

    private func rows(_ choices: ChatChoices, _ page: TVChatPage) -> [[TVChatRow]] { choices.rows(of: page, on: .kick) }

    @Test func theSettingsAreThoseThatFitWhereChatIs() {
        #expect(
            rows(choices(), .settings) == [
                [.position, .messages, .width], [.background, .frosted, .text, .highlights],
            ])
        #expect(
            rows(choices { $0.isDocked = true }, .settings) == [
                [.position, .overVideo, .width], [.text, .highlights],
            ])
        let over = choices {
            $0.isDocked = true
            $0.isDockedOver = true
        }
        #expect(rows(over, .settings)[1] == [.background, .frosted, .text, .highlights])
        #expect(over.choose(.overVideo) == [.dockedOver(false)])
        #expect(rows(choices(), .position).map(\.count) == [1, 7, 1])
        #expect(
            rows(choices(), .highlights) == [
                ChatSwitch.everywhere.map(TVChatRow.highlight), ChatSwitch.only(on: .kick).map(TVChatRow.highlight),
            ])
        #expect(rows(choices(), .background).joined().map { $0 } == [40, 50, 60, 70, 80, 90, 100].map(TVChatRow.solid))
    }

    @Test func aPlaceOfAnotherKindHasTheHeightItIsDrawnWith() {
        #expect(choices().choose(.place(.left)) == [.place(.left)])
        #expect(choices().choose(.place(.topLeft)) == [.place(.topLeft), .messages(5)])
        #expect(choices { $0.place = .topRight }.choose(.place(.bottom)) == [.place(.bottom), .messages(3)])
    }

    @Test func oneOfThoseThatExcludeEachOtherIsChosen() {
        #expect(choices().isChosen(.place(.right)))
        let docked = choices { $0.isDocked = true }
        #expect(docked.isChosen(.docked) && !docked.isChosen(.place(.right)))
        // Phones go lower than that.
        #expect(choices { $0.background = 15 }.isChosen(.solid(40)))
        #expect(choices { $0.background = 75 }.isChosen(.solid(70)))
    }

    @Test func theArrowsMoveTheEdgeTheyPointAt() {
        let right = choices { $0.messages = 7 }
        #expect(right.step(.up, on: .size) == .messages(8))
        #expect(right.step(.down, on: .size) == .messages(6))
        #expect(right.step(.left, on: .size) == .width(.wide))
        #expect(right.step(.right, on: .size) == .width(.narrow))
        let topLeft = choices {
            $0.place = .topLeft
            $0.messages = 3
        }
        #expect(topLeft.step(.up, on: .size) == nil)
        #expect(topLeft.step(.down, on: .size) == .messages(4))
        #expect(topLeft.step(.right, on: .size) == .width(.wide))
        let docked = choices {
            $0.isDocked = true
            $0.dockedWidth = .wide
        }
        #expect(docked.step(.up, on: .size) == nil && docked.step(.left, on: .size) == nil)
        #expect(docked.step(.right, on: .size) == .dockedWidth(.medium))
    }

    @Test func largeTextLeavesRoomForFewer() {
        var large = choices { $0.messages = 11 }
        #expect(large.messagesShown == 10)
        large.text = .largest
        #expect(large.messagesShown == 7)
        #expect(large.step(.up, on: .size) == nil)
        #expect(large.step(.down, on: .size) == .messages(6))
    }
}
