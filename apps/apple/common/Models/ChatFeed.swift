import LurkShared

/// The core's chat, as the model needs it.
@MainActor
protocol ChatFeed {
    /// Hands over every state, until the task that asks is cancelled. The core is connected only meanwhile.
    func follow(_ receive: (Lurk.feature.chat.ChatUiState) -> Void) async
    func followSettings(_ receive: (Lurk.core.model.ChatSettings) -> Void) async
    /// Hands over the person whose card is open, and nil while none is.
    func followPerson(_ receive: (Lurk.feature.chat.ChatPerson?) -> Void) async
    func send(_ intent: any Lurk.feature.chat.ChatIntent)
}

struct CoreChatFeed: ChatFeed {
    let chat: Lurk.feature.chat.ChatViewModel

    func follow(_ receive: (Lurk.feature.chat.ChatUiState) -> Void) async {
        do {
            for try await state in chat.state.asAsyncSequence() { receive(state) }
        } catch {
            // It ends only when the core is closed.
        }
    }

    func followSettings(_ receive: (Lurk.core.model.ChatSettings) -> Void) async {
        do {
            for try await settings in chat.settings.asAsyncSequence() { receive(settings) }
        } catch {
            // As above.
        }
    }

    func followPerson(_ receive: (Lurk.feature.chat.ChatPerson?) -> Void) async {
        do {
            for try await person in chat.person.asAsyncSequence() { receive(person) }
        } catch {
            // As above.
        }
    }

    func send(_ intent: any Lurk.feature.chat.ChatIntent) { chat.onIntent(intent: intent) }
}
