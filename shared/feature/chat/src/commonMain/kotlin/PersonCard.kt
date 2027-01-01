package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ArchiveSubject
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Channel
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.HiddenPerson
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.datetime.TimeZone

/** The card about one person in the chat of [feed]. It closes with the stream. Called from the main thread only. */
@Suppress("LongParameterList")
internal class PersonCard(
    private val feed: ChatFeed,
    private val platforms: List<StreamingPlatform>,
    private val archive: ChatArchive,
    private val choices: ChatChoices,
    dispatchers: DispatcherProvider,
    scope: CoroutineScope,
    private val zone: TimeZone,
) {
    private val background = scope + dispatchers.default

    /** [scope] has everything that is loaded for it, and ends when it closes. */
    private class Opened(
        val author: ChatAuthor,
        val chat: OpenChat,
        val channel: ChannelRef,
        val scope: CoroutineScope,
        val profile: Deferred<Channel?>,
    ) {
        val picture = MutableStateFlow<String?>(null)
        val history = MutableStateFlow<PersonHistory?>(null)
    }

    private val opened = MutableStateFlow<Opened?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ChatPerson?> =
        opened
            .flatMapLatest { it?.let(::shown) ?: flowOf(null) }
            .stateIn(background, SharingStarted.Eagerly, null)

    init {
        background.launch {
            feed.open.collect { chat -> if (opened.value?.chat !== chat) close() }
        }
    }

    /** Does nothing while no chat is open. */
    fun open(author: ChatAuthor) {
        val chat = feed.open.value ?: return
        close()
        val platform = platforms.first { it.id == chat.ref.platform }
        val channel = ChannelRef(platform.id, author.channelLogin)
        val own = CoroutineScope(background.coroutineContext + SupervisorJob(background.coroutineContext.job))
        val profile = own.async { (platform.channel(channel) as? Outcome.Success)?.value }
        val card = Opened(author, chat, channel, own, profile)
        own.launch { card.picture.value = profile.await()?.avatarUrl }
        feed.person.value = author
        opened.value = card
    }

    fun close() {
        val card = opened.value ?: return
        card.scope.cancel()
        opened.value = null
        feed.person.value = null
    }

    fun hide(author: ChatAuthor) {
        val platform =
            feed.open.value
                ?.ref
                ?.platform ?: return
        choices.hide(HiddenPerson(platform, author.id, author.login))
    }

    /** The first that asks an archive for anything. Once more tries again when that failed. */
    fun openHistory() {
        val card = opened.value ?: return
        card.history.value?.tryAgain()
        if (card.history.value != null) return
        val own = CoroutineScope(card.scope.coroutineContext + SupervisorJob(card.scope.coroutineContext.job))
        card.history.value =
            PersonHistory(archive, { card.subject() }, card.chat.rowsOf, websiteFor(card.chat.ref), zone, own)
    }

    fun closeHistory() {
        val card = opened.value ?: return
        card.history.value?.stop()
        card.history.value = null
    }

    fun loadMore() {
        opened.value
            ?.history
            ?.value
            ?.loadMore()
    }

    fun search(text: String) {
        opened.value
            ?.history
            ?.value
            ?.search(text)
    }

    /** Some of Kick's notices only name people, without their number. */
    private suspend fun Opened.subject(): ArchiveSubject? {
        val person = if (author.hasNumber) author.id else profile.await()?.userId
        val channel = chat.userId
        return if (person == null || channel == null) null else ArchiveSubject(chat.ref.platform, channel, person)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun shown(card: Opened): Flow<ChatPerson> {
        val history = card.history.flatMapLatest { it?.state ?: flowOf(null) }
        return combine(feed.personRows, card.picture, choices.hiddenPeople, history) { rows, picture, hidden, past ->
            ChatPerson(
                author = card.author,
                channel = card.channel,
                pictureUrl = picture,
                rows = rows,
                hidden = hidden.on(card.chat.ref.platform).has(card.author),
                history = past,
            )
        }
    }
}
