import SwiftUI
import UIKit

/// Lies on the whole screen, and keeps its content laid out as it last was upright while the screen is sideways: the
/// same size, the same room at the edges and the same bars. Otherwise a list would move with each step of the turn,
/// and a large title would come back small.
struct StaysUpright<Content: View>: UIViewControllerRepresentable {
    @ViewBuilder let content: Content

    func makeUIViewController(context: Context) -> UprightController {
        UprightController(inside(context))
    }

    func updateUIViewController(_ controller: UprightController, context: Context) {
        controller.host.rootView = inside(context)
        controller.host.overrideUserInterfaceStyle = context.environment.colorScheme == .light ? .light : .dark
    }

    /// What the app hands down, one by one: with all of the system's own values, VoiceOver finds nothing in here.
    private func inside(_ context: Context) -> AnyView {
        let given = context.environment
        return AnyView(
            content
                .environment(\.colors, given.colors)
                .environment(\.places, given.places)
                .environment(\.pictures, given.pictures)
                .environment(\.movement, given.movement)
                .environment(\.holdsStill, given.holdsStill)
                .environment(\.glassLook, given.glassLook)
                .environment(\.dynamicTypeSize, given.dynamicTypeSize)
        )
    }
}

final class UprightController: UIViewController {
    let host: UprightHost
    private var isLaidOut = false

    init(_ content: AnyView) {
        host = UprightHost(rootView: content)
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) { fatalError("Only made in code") }

    override func viewDidLoad() {
        super.viewDidLoad()
        host.view.backgroundColor = .clear
        host.traitOverrides.verticalSizeClass = .regular
        host.traitOverrides.horizontalSizeClass = .compact
        addChild(host)
        view.addSubview(host.view)
        host.didMove(toParent: self)
    }

    override func viewSafeAreaInsetsDidChange() {
        super.viewSafeAreaInsetsDidChange()
        follow()
    }

    override func viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        follow()
    }

    /// On the way the edges and the size change one after the other. Only what belongs together is taken over.
    private func follow() {
        let edges = view.safeAreaInsets
        let size = view.bounds.size
        let isTurned = view.window?.windowScene?.interfaceOrientation.isLandscape ?? false
        let isUpright = size.height > size.width && edges.left == 0 && edges.right == 0 && !isTurned
        if isUpright || !isLaidOut {
            host.edges = edges
            host.view.frame = view.bounds
            isLaidOut = isLaidOut || !view.bounds.isEmpty
        } else {
            // Clear of the camera: room at an edge can be added to what the device takes, but not taken away.
            host.view.frame.origin.x = edges.left
        }
    }
}

/// Keeps as much of its sides free as it is told, whatever the device takes.
final class UprightHost: UIHostingController<AnyView> {
    var edges = UIEdgeInsets.zero {
        didSet { if edges != oldValue { keepEdges() } }
    }

    override func viewSafeAreaInsetsDidChange() {
        super.viewSafeAreaInsetsDidChange()
        keepEdges()
    }

    private func keepEdges() {
        let all = view.safeAreaInsets
        let more = additionalSafeAreaInsets
        let wanted = UIEdgeInsets(
            top: max(0, edges.top - all.top + more.top), left: 0,
            bottom: max(0, edges.bottom - all.bottom + more.bottom), right: 0
        )
        if wanted != more { additionalSafeAreaInsets = wanted }
    }
}
