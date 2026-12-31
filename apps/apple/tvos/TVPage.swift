import CoreGraphics

/// What a press up leads to.
enum Above: Equatable {
    case spot(TVSpot)
    case menu
}

/// A page of the TV app, as `TVModel` needs it: where the focus is on it, and how far it has moved. Each page keeps
/// that for itself, so that it is as it was when the viewer comes back to it.
@MainActor
protocol TVPage: AnyObject {
    /// Where the focus stands on the page, or comes back to.
    var spot: TVSpot { get }
    /// How far it has moved up, and the menu's button with it.
    var down: CGFloat { get }
    /// Whether the menu is what comes to the left of the focus.
    var isBesideMenu: Bool { get }
    /// What the system may not find above the focus, although it is there.
    var above: Above? { get }
    /// Told whenever the page has something else to show.
    var didChange: () -> Void { get set }

    /// Whether the page has this to focus now.
    func has(_ spot: TVSpot) -> Bool
    /// Whether the next press may lead there from what has the focus.
    func canFocus(_ spot: TVSpot, from focused: TVSpot?) -> Bool
    /// `byViewer`: with a press, and not because it was put there.
    func focusMoved(to spot: TVSpot, byViewer: Bool)
    /// As if the page had not been opened yet.
    func startOver()
    /// Loads and refreshes what the page shows, until cancelled.
    func follow() async
}

/// Following while signed out: one button, and nothing to load.
@MainActor
final class FollowingPage: TVPage {
    let spot = TVSpot.browse
    let down: CGFloat = 0
    let above: Above? = nil
    let isBesideMenu = true
    var didChange: () -> Void = {}

    func has(_ spot: TVSpot) -> Bool { spot == self.spot }
    func canFocus(_ spot: TVSpot, from focused: TVSpot?) -> Bool { true }
    func focusMoved(to spot: TVSpot, byViewer: Bool) {}
    func startOver() {}
    func follow() async {}
}
