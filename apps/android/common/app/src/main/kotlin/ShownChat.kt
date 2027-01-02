package io.github.kemurixd.lurk.android.common.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.chat.ChatPerson
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.chat.ChatViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.compose.viewmodel.koinViewModel

/** What a screen needs of chat. It connects while [state] is collected. */
@Stable
class ShownChat(
    val state: StateFlow<ChatUiState>,
    val settings: StateFlow<ChatSettings>,
    val onIntent: (ChatIntent) -> Unit,
    /** The card about somebody, for as long as it is open. */
    val person: StateFlow<ChatPerson?> = MutableStateFlow(null),
)

/** Where screens get their chat from. Builds for measuring and tests put a made-up one in the place of the real one. */
fun interface ChatSource {
    @Composable
    fun chat(): ShownChat
}

internal object RealChat : ChatSource {
    @Composable
    override fun chat(): ShownChat {
        val model = koinViewModel<ChatViewModel>()
        return ShownChat(model.state, model.settings, model::onIntent, model.person)
    }
}
