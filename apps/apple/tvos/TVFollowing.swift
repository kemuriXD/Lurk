import SwiftUI

/// Following while signed out to both services.
struct TVFollowing: View {
    let focus: TVFocus

    var body: some View {
        ZStack(alignment: .topLeading) {
            TVHeader(title: "Following") {}
            TVMessage(
                title: "Your channels, in one place",
                text: "Sign in with your phone to see who you follow on Twitch and Kick. No typing on the remote."
            ) {
                TVPill(title: "Sign in with your phone", marks: [.twitch, .kick], isFocused: false)
                    .accessibilityElement(children: .combine)
                    .accessibilityAddTraits(.isButton)
                    .later(.signIn)
                TVButton(spot: .browse, focus: focus) {
                    focus.model.open(.browse)
                } label: {
                    TVPill(title: "Browse live channels", isFocused: $0)
                }
            }
        }
    }
}
