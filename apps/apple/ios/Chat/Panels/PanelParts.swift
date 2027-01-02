import SwiftUI

/// The sizes of text that only what opens over chat has.
enum PanelText {
    static let row = TextToken(size: 17, weight: .regular, line: 1.3, tracking: 0)
    static let name = TextToken(size: 21, weight: .semibold, line: 1.3, tracking: 0)
    static let head = TextToken(size: 15, weight: .medium, line: 1.3, tracking: 0)
}

extension View {
    /// What scrolls keeps its edge: nothing lies over it that it would have to be blurred for.
    @ViewBuilder func plainEdges() -> some View {
        if #available(iOS 26, *) { scrollEdgeEffectHidden(true, for: .all) } else { self }
    }
}

/// A round button at the top of a page.
struct PanelButton: View {
    let icon: IconName
    let label: String
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            Icon(name: icon, side: 20)
                .foregroundStyle(colors.text)
                .frame(width: 44, height: 44)
                .lurkGlass(in: Circle(), over: .page)
                .fingerSized(drawn: CGSize(width: 44, height: 44))
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(CGSize(width: 44, height: 44))
        .accessibilityLabel(label)
    }
}

/// The title of a page between its two buttons.
struct PanelTitle<Title: View, Left: View, Right: View>: View {
    @ViewBuilder let title: Title
    @ViewBuilder let left: Left
    @ViewBuilder let right: Right

    var body: some View {
        HStack(spacing: 8) {
            // Both sides are as wide as a button, so the title is in the middle.
            ZStack { left }.frame(minWidth: 44)
            title.frame(maxWidth: .infinity).accessibilityAddTraits(.isHeader)
            ZStack { right }.frame(minWidth: 44)
        }
        .frame(minHeight: 44)
    }
}

/// Rows that belong together, on one card.
struct PanelGroup<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: 0) { content }
            .background(colors.text.opacity(0.07), in: RoundedRectangle(cornerRadius: 26))
    }
}

struct PanelLine: View {
    var leading: CGFloat = 54
    @Environment(\.colors) private var colors

    var body: some View {
        colors.text.opacity(0.1).frame(height: 1).padding(.leading, leading).padding(.trailing, 18)
    }
}

/// An icon, a few words and what stands at the end.
struct PanelRow<End: View>: View {
    let icon: IconName
    let text: String
    @ViewBuilder let end: End
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 14) {
            Icon(name: icon, side: 22)
            Text(text).textStyle(PanelText.row).frame(maxWidth: .infinity, alignment: .leading)
            end
        }
        .foregroundStyle(colors.text)
        .padding(.leading, 18)
        .padding(.trailing, 16)
        .padding(.vertical, 10)
        .frame(minHeight: 52)
        .contentShape(Rectangle())
    }
}

struct PanelAction: View {
    let icon: IconName
    let text: String
    /// It leads to another page.
    var goesOn = false
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            PanelRow(icon: icon, text: text) {
                if goesOn { Icon(name: .right, side: 18).foregroundStyle(colors.textQuiet) }
            }
        }
        .buttonStyle(PressStyle(kind: .row))
    }
}

struct PanelSwitch: View {
    let icon: IconName
    let text: String
    let isOn: Bool
    let change: (Bool) -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Toggle(isOn: Binding(get: { isOn }, set: change)) {
            HStack(spacing: 14) {
                Icon(name: icon, side: 22)
                Text(text).textStyle(PanelText.row)
            }
            .foregroundStyle(colors.text)
        }
        .tint(colors.accent)
        .padding(.leading, 18)
        .padding(.trailing, 16)
        .padding(.vertical, 8)
        .frame(minHeight: 52)
    }
}

/// The system's slider for a few steps. The thumb goes with the finger, and to the step when it is let go.
struct PanelSlider<Small: View, Large: View>: View {
    let text: String
    let value: Int
    let steps: ClosedRange<Int>
    let name: (Int) -> String
    let change: (Int) -> Void
    @ViewBuilder let small: Small
    @ViewBuilder let large: Large
    @State private var held: Double?
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: 8) {
            HStack {
                Text(text).foregroundStyle(colors.text).frame(maxWidth: .infinity, alignment: .leading)
                Text(name(value)).foregroundStyle(colors.textQuiet)
            }
            .textStyle(PanelText.row)
            .accessibilityHidden(true)
            HStack(spacing: 12) {
                small.frame(width: 20).accessibilityHidden(true)
                Slider(
                    value: Binding(get: { held ?? Double(value) }, set: move),
                    in: Double(steps.lowerBound)...Double(steps.upperBound)
                ) {
                    Text(text)
                } onEditingChanged: {
                    if !$0 { held = nil }
                }
                .tint(colors.accent)
                .accessibilityValue(name(value))
                .accessibilityAdjustableAction { way in
                    change((value + (way == .increment ? 1 : -1)).clamped(to: steps))
                }
                large.frame(width: 24).accessibilityHidden(true)
            }
            .foregroundStyle(colors.textQuiet)
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 12)
        .sensoryFeedback(.selection, trigger: value)
    }

    private func move(_ place: Double) {
        held = place
        let step = Int(place.rounded())
        if step != value { change(step) }
    }
}

extension Int {
    fileprivate func clamped(to limits: ClosedRange<Int>) -> Int {
        Swift.min(Swift.max(self, limits.lowerBound), limits.upperBound)
    }
}

/// A page that has nothing to show says why.
struct PanelMessage<Buttons: View>: View {
    let icon: IconName
    let title: String
    var text: String?
    var isLively = false
    @ViewBuilder let buttons: Buttons
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: 12) {
            Icon(name: icon, side: 34).foregroundStyle(isLively ? colors.accent : colors.textQuiet)
            Text(title).textStyle(Tokens.Text.Phone.sheet).foregroundStyle(colors.text)
            if let text {
                Text(text).textStyle(Tokens.Text.Phone.body).foregroundStyle(colors.textQuiet)
                    .frame(maxWidth: 300)
            }
            buttons
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .contain)
    }
}

/// A button with a few words, on a card of its own.
struct PanelPill: View {
    let text: String
    var icon: IconName?
    var isMain = false
    /// Narrower words where three stand beside each other.
    var isNarrow = false
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            HStack(spacing: isNarrow ? 6 : 8) {
                if let icon { Icon(name: icon, side: isNarrow ? 16 : 18) }
                Text(text)
                    .textStyle(isNarrow ? Tokens.Text.Phone.number : Tokens.Text.Phone.filter)
                    .lineLimit(1)
                    .minimumScaleFactor(0.5)
            }
            .foregroundStyle(isMain ? colors.onText : colors.text)
            .padding(.horizontal, isNarrow ? 8 : 16)
            .frame(maxWidth: isMain || icon == .open ? nil : .infinity, minHeight: isNarrow ? 44 : 46)
            .background(isMain ? colors.text : colors.text.opacity(0.1), in: Capsule())
            .fingerSized(drawn: CGSize(width: 110, height: 46))
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(CGSize(width: 110, height: 46))
    }
}
