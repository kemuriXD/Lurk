import SwiftUI
import UIKit

/// The one button that says which services the list shows, and the system's menu that opens from it.
struct FilterMenu: View {
    let model: LiveModel
    @Environment(\.colors) private var colors

    /// How high it is drawn. A finger may land on more than that.
    private static let height: CGFloat = 40

    var body: some View {
        MenuButton(
            chosen: model.snapshot.filter, isOpen: model.isChoosingFilter, colour: UIColor(colors.text),
            tint: UIColor(colors.accent)
        ) {
            model.choose($0)
        } opened: {
            if model.isChoosingFilter != $0 { model.isChoosingFilter = $0 }
        }
        .frame(height: Tokens.Space.Phone.touch)
        .fixedSize(horizontal: true, vertical: false)
        .background {
            Color.clear
                .frame(height: Self.height)
                .lurkGlass(in: Capsule(), over: .page)
        }
        .padding(.vertical, (Self.height - Tokens.Space.Phone.touch) / 2)
        // It keeps its size like the bar under it.
        .dynamicTypeSize(.large)
    }
}

/// SwiftUI's own menu can't be opened or closed by the app, and doesn't say when it is.
private struct MenuButton: UIViewRepresentable {
    let chosen: ChannelFilter
    let isOpen: Bool
    let colour: UIColor
    let tint: UIColor
    let choose: (ChannelFilter) -> Void
    let opened: (Bool) -> Void

    func makeUIView(context _: Context) -> Button {
        let button = Button(configuration: .plain())
        button.showsMenuAsPrimaryAction = true
        // All stays the nearest to the finger, wherever the menu opens.
        button.preferredMenuElementOrder = .fixed
        return button
    }

    func updateUIView(_ button: Button, context _: Context) {
        button.opened = opened
        button.tintColor = tint
        button.show(chosen, colour: colour, choose: choose)
        button.open(isOpen)
    }

    static func dismantleUIView(_ button: Button, coordinator _: ()) {
        button.open(false)
    }

    final class Button: UIButton {
        var opened: (Bool) -> Void = { _ in }
        private var shown: ChannelFilter?
        private var isOpen = false

        func show(_ filter: ChannelFilter, colour: UIColor, choose: @escaping (ChannelFilter) -> Void) {
            var look = UIButton.Configuration.plain()
            look.title = filter.shortName
            look.image = UIImage(named: IconName.filter.rawValue)?.resized(to: 19).withRenderingMode(.alwaysTemplate)
            look.imagePadding = 8
            look.contentInsets = NSDirectionalEdgeInsets(top: 0, leading: 15, bottom: 0, trailing: 16)
            look.baseForegroundColor = colour
            look.background.backgroundColor = .clear
            look.titleTextAttributesTransformer = UIConfigurationTextAttributesTransformer { attributes in
                var attributes = attributes
                attributes.font = UIFont(name: Geist.name(.medium), size: 15)
                return attributes
            }
            configuration = look
            accessibilityLabel = "Show channels from \(filter.longName)"
            guard filter != shown else { return }
            shown = filter
            menu = UIMenu(
                options: .singleSelection,
                children: ChannelFilter.allCases.reversed().map { choice in
                    UIAction(title: choice.shortName, state: choice == filter ? .on : .off) { _ in choose(choice) }
                }
            )
        }

        func open(_ isOpen: Bool) {
            guard isOpen != self.isOpen, window != nil else { return }
            self.isOpen = isOpen
            if isOpen { performPrimaryAction() } else { contextMenuInteraction?.dismissMenu() }
        }

        override func contextMenuInteraction(
            _ interaction: UIContextMenuInteraction, willDisplayMenuFor configuration: UIContextMenuConfiguration,
            animator: (any UIContextMenuInteractionAnimating)?
        ) {
            super.contextMenuInteraction(interaction, willDisplayMenuFor: configuration, animator: animator)
            isOpen = true
            opened(true)
        }

        override func contextMenuInteraction(
            _ interaction: UIContextMenuInteraction, willEndFor configuration: UIContextMenuConfiguration,
            animator: (any UIContextMenuInteractionAnimating)?
        ) {
            super.contextMenuInteraction(interaction, willEndFor: configuration, animator: animator)
            isOpen = false
            opened(false)
        }
    }
}

extension UIImage {
    /// The same picture with this many points to each side.
    func resized(to side: CGFloat) -> UIImage {
        let size = CGSize(width: side, height: side)
        return UIGraphicsImageRenderer(size: size).image { _ in draw(in: CGRect(origin: .zero, size: size)) }
    }
}
