import SwiftUI

extension EnvironmentValues {
    /// Set for the page of a stream while its preview is on the way. The page then has no picture and no ground of
    /// its own.
    @Entry var flight: FlightLook?
}

struct FlightLook: Equatable {
    /// How much there is of everything but the picture.
    let page: Double
    /// Whether the preview goes back to its card.
    let isLeaving: Bool
}

/// The preview on its way, and the page of the stream around it.
struct FlightLayer<Page: View, Shade: View>: View {
    let flight: PreviewFlight
    /// Where the page has its video.
    let video: CGRect
    /// How round the card's picture is.
    let corner: CGFloat
    @ViewBuilder let page: Page
    /// What darkens the picture for what lies on it. It goes with the picture, and the page leaves it out on the way.
    @ViewBuilder let shade: Shade

    var body: some View {
        FlightTime(flight: flight) { look in
            ZStack(alignment: .topLeading) {
                if flight.isFlying {
                    let place = look.frame(over: video)
                    FlyingPreview(flight: flight)
                        .overlay { shade.opacity(look.page) }
                        .frame(width: place.width, height: place.height)
                        .clipShape(RoundedRectangle(cornerRadius: look.corner(of: corner)))
                        .offset(x: place.minX, y: place.minY)
                        .opacity(look.preview)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
                // What can't be seen at all takes no press either, and one on the way counts.
                page.environment(
                    \.flight,
                    flight.isFlying ? FlightLook(page: max(0.02, look.page), isLeaving: !flight.isOpen) : nil
                )
            }
            // The page can be empty, and the preview alone is smaller than the screen.
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

extension View {
    /// Goes away behind the preview of a stream, and comes back with it. Nothing of it is drawn under a stream.
    func fades(behind flight: PreviewFlight) -> some View {
        FlightTime(flight: flight) { look in
            // As one: otherwise what lies behind something else shines through it.
            // The system gives the focus to nothing that can't be seen at all, and on the way back it is due here.
            compositingGroup().opacity(flight.isFlying && !flight.isOpen ? max(0.02, look.list) : look.list)
        }
    }
}

/// Draws its content anew with every frame while the preview is on the way, and otherwise only when something changes.
private struct FlightTime<Content: View>: View {
    let flight: PreviewFlight
    @ViewBuilder let content: (PreviewFlight.Look) -> Content

    var body: some View {
        TimelineView(.animation(paused: !flight.isFlying)) { time in
            // At rest the time stands still as well, at some moment on the way.
            content(flight.isFlying ? flight.look(drawnAt: time.date) : flight.look(at: .distantFuture))
        }
    }
}

/// The picture that the list showed. On the way back the last one of the video lies over it, if there was one.
private struct FlyingPreview: View {
    let flight: PreviewFlight

    var body: some View {
        ZStack {
            Picture(address: flight.picture, channel: flight.channel)
            if !flight.isOpen, flight.hasVideo, let player = flight.player { PlayerSurface(player: player) }
        }
    }
}
