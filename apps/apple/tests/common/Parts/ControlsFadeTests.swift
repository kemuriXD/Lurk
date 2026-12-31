import Testing

@testable import LurkApple

struct ControlsFadeTests {
    @Test func theControlsComeFasterThanTheyGo() {
        #expect(ControlsFade.time(showing: true) == 0.15)
        #expect(ControlsFade.time(showing: false) == 0.25)
    }
}
