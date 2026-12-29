import SwiftUI

/// Following while signed out to both services.
struct FollowingScreen: View {
    let edges: PhoneEdges
    let browse: () -> Void
    @ScaledMetric(relativeTo: .body) private var headerHeight: CGFloat = 60

    var body: some View {
        ZStack(alignment: .top) {
            PageHeader(title: "Following")
                .padding(.top, edges.top)
            CentredMessage {
                PageMessage(
                    title: "Your channels, in one place",
                    text: "Sign in to see who you follow on Twitch and Kick. You can watch without an account."
                ) {
                    MessageButton(title: "Sign in with Twitch", look: .twitch, mark: .twitch, isWide: true) {}
                        .later(.signIn)
                    MessageButton(title: "Sign in with Kick", look: .kick, mark: .kick, isWide: true) {}
                        .later(.signIn)
                    MessageButton(title: "Browse live channels", look: .quiet, isWide: true, action: browse)
                }
            }
            .padding(.vertical, edges.top + headerHeight)
        }
    }
}
