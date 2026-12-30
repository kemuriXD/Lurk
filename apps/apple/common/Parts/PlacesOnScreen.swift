import SwiftUI

/// Where the pictures of the lists are. Each is only looked for when somebody asks, so that a list that scrolls has
/// nothing to do for it.
@MainActor
final class PlacesOnScreen {
    private struct Mark { weak var view: UIView? }

    private var marks: [String: Mark] = [:]

    /// In the window. nil when it isn't on the screen.
    func frame(of name: String) -> CGRect? {
        guard let view = marks[name]?.view, let window = view.window else { return nil }
        let frame = view.convert(view.bounds, to: window)
        return !frame.isEmpty && window.bounds.intersects(frame) ? frame : nil
    }

    fileprivate func put(_ view: UIView, for name: String) { marks[name] = Mark(view: view) }

    fileprivate func remove(_ view: UIView, for name: String) {
        if marks[name]?.view === view { marks[name] = nil }
    }
}

extension EnvironmentValues {
    @Entry var places: PlacesOnScreen?
}

extension View {
    /// Can be found by `name` from now on.
    func placed(_ name: String) -> some View { background { PlaceMark(name: name) } }
}

private struct PlaceMark: UIViewRepresentable {
    let name: String

    /// The name is kept with the view: a list gives its rows other channels.
    @MainActor
    final class Holder {
        var name: String?
        weak var places: PlacesOnScreen?
    }

    func makeCoordinator() -> Holder { Holder() }

    func makeUIView(context _: Context) -> UIView {
        let view = UIView()
        view.isUserInteractionEnabled = false
        return view
    }

    func updateUIView(_ view: UIView, context: Context) {
        let holder = context.coordinator
        guard let places = context.environment.places, holder.name != name else { return }
        if let old = holder.name { places.remove(view, for: old) }
        holder.name = name
        holder.places = places
        places.put(view, for: name)
    }

    static func dismantleUIView(_ view: UIView, coordinator: Holder) {
        if let name = coordinator.name { coordinator.places?.remove(view, for: name) }
    }
}
