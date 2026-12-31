import SwiftUI

/// What the views of the TV app share about the focus.
struct TVFocus {
    let model: TVModel
    let state: FocusState<TVSpot?>.Binding
}

/// Something that can have the focus and be pressed. It looks the way its label draws it.
struct TVButton<Label: View>: View {
    let spot: TVSpot
    let focus: TVFocus
    /// Whether a part of the label is lifted by the system.
    var isLifted = false
    let action: () -> Void
    /// Told whether it has the focus.
    @ViewBuilder let label: (Bool) -> Label

    var body: some View {
        Button(action: action) { label(focus.model.focused == spot) }
            .buttonStyle(TVPressStyle())
            .focusEffectDisabled(!isLifted)
            .focused(focus.state, equals: spot)
            .disabled(!focus.model.canFocus(spot))
            // Without the line around what has the focus, which is drawn outside of it.
            .contentShape(.accessibility, Rectangle())
            .accessibilityIdentifier(spot.identifier)
    }
}

extension View {
    /// Controls that belong together: the focus goes to the nearest of them from anywhere beside the group.
    ///
    /// On tvOS 27 it has to be an accessibility container too. Otherwise the system may not tell VoiceOver, or
    /// anyone else, that one of them has the focus.
    func focusGroup() -> some View {
        accessibilityElement(children: .contain).focusSection()
    }

    /// Moves a list, or a row of it. For the focus it is at its end at once, and only its picture slides there.
    ///
    /// The system goes by where things are when a press comes. Halfway, Watch would be under the card that comes down
    /// to it, and a quick press up would find nothing and open the menu, or go back to that card.
    func slid(across: CGFloat = 0, down: CGFloat = 0) -> some View {
        let end = CGSize(width: across, height: down)
        return modifier(AtItsEnd(end: end)).modifier(
            SlidingPicture(now: end.animatableData, end: end).ignoredByLayout())
    }
}

/// Has nothing to animate.
private struct AtItsEnd: GeometryEffect {
    let end: CGSize

    func effectValue(size: CGSize) -> ProjectionTransform {
        ProjectionTransform(CGAffineTransform(translationX: end.width, y: end.height))
    }
}

private struct SlidingPicture: GeometryEffect {
    var now: CGSize.AnimatableData
    let end: CGSize

    var animatableData: CGSize.AnimatableData {
        get { now }
        set { now = newValue }
    }

    func effectValue(size: CGSize) -> ProjectionTransform {
        ProjectionTransform(CGAffineTransform(translationX: now.first - end.width, y: now.second - end.height))
    }
}

struct TVPressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(configuration.isPressed ? 0.8 : 1)
    }
}

extension TVSpot {
    /// The name of its picture among the places on the screen. Another channel's is another place.
    func place(of channel: String) -> String { "\(identifier) \(channel)" }

    var identifier: String {
        switch self {
        case .menuButton: "menu button"
        case .liveChannels: "live channels"
        case .filter: "filter"
        case .tryAgain: "try again"
        case let .card(id): "card \(id)"
        case .watch: "watch"
        case let .inRow(row, id): "\(row) \(id ?? "loading")"
        case .loading: "loading"
        case .answer: "answer"
        case .browse: "browse"
        }
    }
}
