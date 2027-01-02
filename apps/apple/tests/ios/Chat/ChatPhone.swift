import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The phone app with a stream open and its chat under it.
@MainActor
struct ChatPhone {
    let feed = FakeWatchFeed()
    let chat: FakeChatFeed
    let phone: PhoneModel
    let screen: Screen
    private let folder = OwnFolder()
    private static let video = UIColor(red: 0.25, green: 0.45, blue: 0.2, alpha: 1)

    init(
        look: GlassLook? = nil, light: Bool = false, textSize: DynamicTypeSize = .large,
        size: CGSize = WatchPage.upright, sideways: Lurk.core.model.SidewaysChat = .BESIDE
    ) async throws {
        chat = FakeChatFeed(choices: SampleChoices(sideways: sideways))
        let pictures = Pictures { _ in await plainPicture(width: 396, height: 222, colour: Self.video) }
        let stream = sampleStream(
            title: "Christmas giveaway stream", viewers: 4200, picture: "https://pictures.example/preview.png",
            startedAt: RunningTime.stillAt.addingTimeInterval(-13572))
        if let preview = stream.thumbnailUrl.flatMap(URL.init(string:)) {
            _ = await pictures.load(preview, pixels: 396)
        }
        let store = EmoteStore(files: EmoteFiles(folder: folder.url) { try SampleFiles.data($0) })
        phone = PhoneModel(
            live: LiveModel(feed: FakeFeed()),
            watch: WatchModel(feed: feed, player: LurkPlayer(engine: FakeEngine())),
            chat: ChatModel(feed: chat, clock: EmoteClock(store: store, reduceMotion: false)),
            flight: PreviewFlight(atOnce: true))
        phone.openingEnded()
        let isUpright = size.height > size.width
        screen = try Screen(
            PhoneRoot(model: phone)
                .environment(\.holdsStill, true)
                .environment(\.glassLook, look)
                .environment(\.pictures, pictures)
                .environment(\.dynamicTypeSize, textSize)
                .environment(\.locale, Locale(identifier: "en_GB"))
                .environment(\.timeZone, .gmt), size: size, top: isUpright ? 62 : 0, bottom: isUpright ? 34 : 20,
            sides: isUpright || size.width < 700 ? 0 : 62, light: light)
        phone.live.onWatch(stream)
        await settle(until: { [self] in feed.isFollowed })
        feed.push(watchState(stream, .STARTING, controls: false))
    }

    /// Shows a chat, and waits until all of it is drawn.
    func show(_ state: Lurk.feature.chat.ChatUiState) async {
        await settle(until: { chat.isFollowed })
        chat.push(state)
        await settle(until: {
            phone.chat.snapshot == ChatSnapshot(state) && screen.window.hasDrawn(state)
        })
        await screen.rest()
    }

    /// The stream plays, with one plain colour as its picture.
    func play(controls: Bool = true) async {
        let picture = CALayer()
        picture.contents = UIImage(data: await plainPicture(width: 160, height: 90, colour: Self.video))?.cgImage
        picture.contentsGravity = .resizeAspect
        phone.watch.player.screen.put(picture, behind: nil)
        feed.push(watchState(feed.current.stream, controls: controls))
        await settle(until: {
            phone.watch.snapshot?.stage == .playing && phone.watch.snapshot?.hasControlsUp == controls
        })
        await screen.rest()
    }

    var list: ChatListView? { screen.window.chatList }

    func turn(_ size: CGSize) async {
        screen.window.frame = CGRect(origin: .zero, size: size)
        screen.window.layoutIfNeeded()
        await screen.rest()
    }

    func labels() -> [String] { screen.controls().map(\.label) }
    func close() { screen.close() }
}
