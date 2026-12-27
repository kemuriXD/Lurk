import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// What VoiceOver finds on a screen, in its order.
@MainActor
struct Control {
    let label: String
    let value: String?
    let frame: CGRect
    let isButton: Bool
    private let element: NSObject

    init(_ element: NSObject) {
        self.element = element
        label = element.accessibilityLabel ?? ""
        value = element.accessibilityValue
        frame = element.accessibilityFrame
        isButton = element.accessibilityTraits.contains(.button)
    }

    /// A double tap with VoiceOver, which does what a tap does.
    func press() -> Bool { element.accessibilityActivate() }
}

extension Screen {
    func controls() -> [Control] {
        var found: [Control] = []
        func search(_ thing: NSObject) {
            if thing.accessibilityElementsHidden { return }
            if thing.isAccessibilityElement {
                found.append(Control(thing))
            } else if let parts = thing.accessibilityElements {
                parts.compactMap { $0 as? NSObject }.forEach(search)
            } else if let view = thing as? UIView, !view.isHidden, view.alpha > 0 {
                view.subviews.forEach(search)
            }
        }
        search(window)
        return found
    }

    func press(_ label: String, _ location: SourceLocation = #_sourceLocation) throws {
        let control = try #require(
            controls().first { $0.label == label }, "No \(label) in \(controls().map(\.label))",
            sourceLocation: location
        )
        #expect(control.press(), sourceLocation: location)
    }
}

/// SwiftUI describes its pages to VoiceOver only while something listens, and only those made after it began to.
enum Accessibility {
    static func turnOn() { _ = isOn }

    private static let isOn: Bool = {
        typealias Switch = @convention(c) (Int32) -> Void
        let library = dlopen("/usr/lib/libAccessibility.dylib", RTLD_NOW)
        guard let symbol = dlsym(library, "_AXSSetAutomationEnabled") else { return false }
        unsafeBitCast(symbol, to: Switch.self)(1)
        return true
    }()
}
