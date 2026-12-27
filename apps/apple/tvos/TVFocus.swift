import SwiftUI

/// What the views of the TV app share about the focus.
struct TVFocus {
    let model: TVModel
    let state: FocusState<TVSpot?>.Binding
}

/// Something that can have the focus and be pressed. It looks the way its label draws it: the system's own lift, shine
/// and movement are off.
struct TVButton<Label: View>: View {
    let spot: TVSpot
    let focus: TVFocus
    let action: () -> Void
    /// Told whether it has the focus.
    @ViewBuilder let label: (Bool) -> Label

    var body: some View {
        Button(action: action) { label(focus.model.focused == spot) }
            .buttonStyle(TVPressStyle())
            .focusEffectDisabled()
            .focused(focus.state, equals: spot)
            .disabled(!focus.model.canFocus(spot))
            // Without the line around what has the focus, which is drawn outside of it.
            .contentShape(.accessibility, Rectangle())
            .accessibilityIdentifier(spot.identifier)
    }
}

private struct TVPressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(configuration.isPressed ? 0.8 : 1)
    }
}

extension TVSpot {
    var identifier: String {
        switch self {
        case let .menu(place): "menu \(place.name)"
        case .liveChannels: "live channels"
        case let .filter(filter): "filter \(filter.shortName)"
        case let .card(id): "card \(id)"
        case .loading: "loading"
        case .answer: "answer"
        case .browse: "browse"
        }
    }
}
