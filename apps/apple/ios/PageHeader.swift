import SwiftUI

/// A page's title and the account picture. What is used rarely sits high.
struct PageHeader: View {
    let title: String
    @Environment(\.colors) private var colors

    var body: some View {
        HStack {
            Text(title)
                .textStyle(Tokens.Text.Phone.page)
                .foregroundStyle(colors.text)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            account
        }
        .padding(.horizontal, Tokens.Space.Phone.margin)
        .padding(.vertical, 10)
        .frame(minHeight: 60)
    }

    private var account: some View {
        Button {
        } label: {
            Icon(name: .person, side: 25)
                .foregroundStyle(colors.text)
                .frame(width: 40, height: 40)
                .background(colors.surfaceHigh, in: Circle())
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityLabel("Account")
        .later(.signIn)
    }
}

/// Browse's two pages. Only live channels exist so far.
struct PageTabs: View {
    var body: some View {
        HStack(alignment: .top, spacing: 28) {
            PageTab(title: "Categories", isChosen: false).later(.categories)
            PageTab(title: "Live channels", isChosen: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.leading, Tokens.Space.Phone.margin)
        .padding(.top, 8)
        .padding(.bottom, 20)
    }
}

private struct PageTab: View {
    let title: String
    let isChosen: Bool
    @Environment(\.colors) private var colors

    var body: some View {
        Text(title)
            .textStyle(isChosen ? Tokens.Text.Phone.name : Tokens.Text.Phone.tab)
            .foregroundStyle(isChosen ? colors.text : colors.textQuiet)
            .lineLimit(1)
            .padding(.bottom, 11)
            .overlay(alignment: .bottom) {
                RoundedRectangle(cornerRadius: 2)
                    .fill(isChosen ? colors.accent : .clear)
                    .frame(width: 44, height: 3)
            }
            .accessibilityAddTraits(isChosen ? [.isSelected, .isButton] : .isButton)
    }
}
