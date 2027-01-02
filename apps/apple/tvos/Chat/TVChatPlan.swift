import CoreGraphics

/// The measures of chat on a TV. They are those of the drawings, where every page is 960 by 540.
enum TVChatPlan {
    static let page = CGSize(width: 960, height: 540)
    static let margin: CGFloat = 24
    /// Where a box at a side ends. With ten messages it is in the middle of the height then.
    static let sideBottom: CGFloat = 508
    /// One message of one line in the usual size, with the space after it.
    static let message: CGFloat = 42
    /// What a box needs besides its messages.
    static let aroundMessages: CGFloat = 56
    /// Where the buttons of the player begin, and where the name of the channel ends.
    static let controlsTop: CGFloat = 450
    static let channelBottom: CGFloat = 92
    /// A box that is lower has no room for much else.
    static let roomy = 7
}

/// Where chat is on a TV.
extension ChatChoices {
    static let counts = 3...11

    /// How many messages of one line fit at most. Large text takes more room.
    var mostMessages: Int {
        let room = TVChatPlan.page.height - 2 * TVChatPlan.margin - TVChatPlan.aroundMessages
        let fitting = Int(room / (TVChatPlan.message * text.factor))
        return min(max(fitting, Self.counts.lowerBound), Self.counts.upperBound)
    }

    var messagesShown: Int { min(messages, mostMessages) }

    var frame: CGRect {
        let page = TVChatPlan.page
        if isDocked {
            let width: CGFloat = [.narrow: 264, .wide: 420][dockedWidth] ?? 324
            return CGRect(x: page.width - width, y: 0, width: width, height: page.height)
        }
        let size = CGSize(
            width: boxWidth,
            height: TVChatPlan.aroundMessages + CGFloat(messagesShown) * TVChatPlan.message * text.factor
        )
        return CGRect(origin: origin(of: size), size: size)
    }

    private var boxWidth: CGFloat {
        switch (width, place == .bottom) {
        case (.narrow, false): 238
        case (.medium, false): 298
        case (.wide, false): 400
        case (.narrow, true): 440
        case (.medium, true): 560
        case (.wide, true): 720
        }
    }

    private func origin(of size: CGSize) -> CGPoint {
        let first = TVChatPlan.margin
        let right = TVChatPlan.page.width - first - size.width
        let lowest = TVChatPlan.page.height - first - size.height
        let atSide = max(first, TVChatPlan.sideBottom - size.height)
        return switch place {
        case .right: CGPoint(x: right, y: atSide)
        case .left: CGPoint(x: first, y: atSide)
        case .topRight: CGPoint(x: right, y: first)
        case .bottomRight: CGPoint(x: right, y: lowest)
        case .topLeft: CGPoint(x: first, y: first)
        case .bottomLeft, .bottom: CGPoint(x: first, y: lowest)
        case .free: CGPoint(x: first + spot.x * (right - first), y: first + spot.y * (lowest - first))
        }
    }

    /// Where the picture is while chat is beside it. nil: it has the whole page.
    var pictureBeside: CGRect? {
        guard isDocked, !isDockedOver else { return nil }
        let width = frame.minX
        let height = width * 9 / 16
        return CGRect(x: 0, y: (TVChatPlan.page.height - height) / 2, width: width, height: height)
    }

    /// Chat takes more of the left half, so what belongs beside it goes to the right.
    var isOnLeft: Bool { frame.midX < TVChatPlan.page.width / 2 }

    /// The lower edge of the box is the one that moves with its height.
    var growsDown: Bool {
        switch place {
        case .topRight, .topLeft: true
        case .free: spot.y < 0.5
        default: false
        }
    }

    /// There is room for a poll with all its answers above the messages.
    var isRoomy: Bool { isDocked || messagesShown >= TVChatPlan.roomy }

    /// The spot of a box that is put so much further right and down by hand, as far as the margins let it.
    func spot(right: CGFloat = 0, down: CGFloat = 0) -> CGPoint {
        var free = self
        free.isDocked = false
        // The box at the bottom is as wide as any other once it is taken from there.
        free.place = .free
        let now = frame.origin
        let size = free.frame.size
        func part(_ at: CGFloat, _ length: CGFloat, of page: CGFloat) -> CGFloat {
            min(1, max(0, (at - TVChatPlan.margin) / (page - 2 * TVChatPlan.margin - length)))
        }
        return CGPoint(
            x: part(now.x + right, size.width, of: TVChatPlan.page.width),
            y: part(now.y + down, size.height, of: TVChatPlan.page.height))
    }
}

/// How the page makes room for chat and the controls at once. All is as drawn unless they would meet.
struct TVChatRoom: Equatable {
    /// Where the buttons begin.
    var controls: CGFloat
    /// Where the channel begins.
    var channel: CGFloat
    /// How far chat goes up while the controls are there.
    var up: CGFloat = 0
    /// There is no room for both.
    var hidesChat = false

    static let start = Tokens.Space.TV.contentStart

    /// Chat is nowhere, or out of the way.
    init() {
        controls = Self.start
        channel = Self.start
    }

    /// With `buttons` as wide as their row gets.
    init(_ chat: ChatChoices, buttons: CGFloat) {
        self.init()
        let frame = chat.frame
        guard !chat.isDocked, frame.minX < Self.start + buttons else { return }
        let beside = frame.maxX + TVChatPlan.margin
        if frame.minY < TVChatPlan.channelBottom, frame.minX < TVChatPlan.page.width / 2 { channel = beside }
        let over = frame.maxY - TVChatPlan.controlsTop
        if over <= 0 { return }
        if beside + buttons <= TVChatPlan.page.width - TVChatPlan.margin {
            controls = beside
        } else if frame.minY - over >= TVChatPlan.margin {
            up = over
        } else {
            hidesChat = true
        }
    }
}
