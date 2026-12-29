import SwiftUI
import UIKit

extension View {
    /// A page under the system's title: large on one line with the account button, small in the middle once the page
    /// is scrolled. What is used rarely sits high.
    func titled(_ title: String) -> some View {
        modifier(Titled(title: title))
    }
}

private struct Titled: ViewModifier {
    let title: String
    @Environment(\.roomForBar) private var roomForBar
    @Environment(\.colorScheme) private var scheme
    @Environment(\.asksForSolid) private var asksForSolid

    private var barsAreWrong: Bool { SystemBars.areWrong(lessTransparency: asksForSolid) }

    /// From 26 the system lays it on glass itself.
    @ToolbarContentBuilder private var account: some ToolbarContent {
        if #available(iOS 26, *) {
            ToolbarItem(placement: .topBarTrailing) { AccountButton(isOnGlass: !barsAreWrong) }
                .sharedBackgroundVisibility(barsAreWrong ? .hidden : .automatic)
        } else {
            ToolbarItem(placement: .topBarTrailing) { AccountButton(isOnGlass: false) }
        }
    }

    func body(content: Content) -> some View {
        NavigationStack {
            content
                .safeAreaPadding(.bottom, roomForBar)
                .navigationTitle(title)
                .toolbarTitleDisplayMode(.inlineLarge)
                .toolbarColorScheme(barsAreWrong ? scheme : nil, for: .navigationBar)
                .toolbar { account }
        }
    }
}

/// 26 draws its bars for a light page when less transparency is set, whatever the page and the phone are: white
/// buttons, and a black title on our dark ground. 27 doesn't.
enum SystemBars {
    static func areWrong(lessTransparency: Bool) -> Bool {
        if #available(iOS 27, *) { return false }
        if #available(iOS 26, *) { return lessTransparency }
        return false
    }
}

private struct AccountButton: View {
    let isOnGlass: Bool
    @Environment(\.colors) private var colors

    private static let side: CGFloat = 44

    var body: some View {
        if isOnGlass {
            button(side: 22)
        } else {
            button(side: Self.side).lurkGlass(in: Circle(), over: .page)
        }
    }

    private func button(side: CGFloat) -> some View {
        Button {
        } label: {
            Icon(name: .person, side: 22)
                .foregroundStyle(colors.text)
                .frame(width: side, height: side)
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityLabel("Account")
        .later(.signIn)
    }
}

/// The system draws the title and the names in its bar. This gives them Lurk's letters.
@MainActor
enum BarLetters {
    static func use() {
        let bar = UINavigationBar.appearance()
        bar.scrollEdgeAppearance = look { $0.configureWithTransparentBackground() }
        bar.standardAppearance = look {
            // From 26 the list fades out under the title by itself.
            $0.configureWithTransparentBackground()
            if #unavailable(iOS 26) { $0.backgroundEffect = UIBlurEffect(style: .systemUltraThinMaterial) }
        }
        UITabBarItem.appearance().setTitleTextAttributes(
            attributes(TextToken(size: 11, weight: .medium, line: nil, tracking: 0)), for: .normal
        )
    }

    private static func look(_ ground: (UINavigationBarAppearance) -> Void) -> UINavigationBarAppearance {
        let look = UINavigationBarAppearance()
        ground(look)
        look.titleTextAttributes = attributes(TextToken(size: 17, weight: .semibold, line: nil, tracking: 0))
        look.largeTitleTextAttributes = attributes(Tokens.Text.Phone.page)
        // The system starts the title a little left of everything else on the page.
        let line = NSMutableParagraphStyle()
        line.firstLineHeadIndent = Tokens.Space.Phone.margin - 16
        look.largeTitleTextAttributes[.paragraphStyle] = line
        return look
    }

    private static func attributes(_ style: TextToken) -> [NSAttributedString.Key: Any] {
        let font = UIFont(name: Geist.name(style.weight), size: style.size)
        return [.font: font ?? .systemFont(ofSize: style.size), .kern: style.size * style.tracking]
    }
}

/// Browse's two pages. Only live channels exist so far, so the other half can't be chosen.
struct PageSwitch: UIViewRepresentable {
    static let height: CGFloat = 34

    func makeUIView(context _: Context) -> UISegmentedControl {
        let control = UISegmentedControl(items: ["Categories", "Live channels"])
        control.selectedSegmentIndex = 1
        control.setEnabled(false, forSegmentAt: 0)
        control.setContentHuggingPriority(.defaultLow, for: .horizontal)
        return control
    }

    func updateUIView(_ control: UISegmentedControl, context: Context) {
        let colors = context.environment.colors
        let font = UIFont(name: Geist.name(.medium), size: 14) ?? .systemFont(ofSize: 14)
        control.setTitleTextAttributes([.font: font, .foregroundColor: UIColor(colors.text)], for: .normal)
        control.setTitleTextAttributes(
            [.font: font, .foregroundColor: UIColor(colors.text.opacity(0.4))], for: .disabled
        )
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UISegmentedControl, context _: Context) -> CGSize? {
        CGSize(width: proposal.width ?? uiView.intrinsicContentSize.width, height: Self.height)
    }
}
