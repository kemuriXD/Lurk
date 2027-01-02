/// Says what was just sent away.
struct ChatNote: Equatable {
    enum Subject: Equatable {
        /// nil for a line of the chat.
        case notice(ChatNoticeModel.Kind?)
        case person(String)
    }

    let id: String
    let subject: Subject

    var text: String {
        switch subject {
        case let .notice(kind): "\(kind?.name ?? "Notice") dismissed"
        case let .person(name): "Messages from \(name) hidden"
        }
    }

    var icon: IconName {
        switch subject {
        case let .notice(kind): kind?.icon ?? .close
        case .person: .eyeOff
        }
    }
}
