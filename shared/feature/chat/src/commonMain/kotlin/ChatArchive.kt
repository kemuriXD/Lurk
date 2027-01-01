package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ArchivePage
import io.github.kemurixd.lurk.chat.ArchiveParser
import io.github.kemurixd.lurk.chat.ArchiveSubject
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.model.Platform
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** A month that the archive has something from. */
internal data class ArchiveMonth(
    val year: Int,
    val month: Int,
)

/**
 * The public archives that keep what people write. They are run by others, and get to know who is asked for and who
 * asks, so nothing here runs before the viewer wants it. All of it throws a [LurkException].
 */
internal class ChatArchive(
    http: HttpClient,
    private val config: StateFlow<RemoteConfig>,
) {
    /** Names and numbers go to the archive that was chosen and nowhere else. */
    private val http = http.config { followRedirects = false }

    /** The months with messages of [subject], newest first. */
    suspend fun months(subject: ArchiveSubject): List<ArchiveMonth> {
        val body = ask("${baseOf(subject)}/list?channelid=${subject.channelId}&userid=${subject.personId}")
        val reply =
            try {
                json.decodeFromString<MonthsReply>(body)
            } catch (_: SerializationException) {
                throw LurkException(LurkError.SchemaChanged)
            }
        return reply.months
            .mapNotNull { ArchiveMonth(it.year.toIntOrNull() ?: return@mapNotNull null, it.month.toIntOrNull() ?: 0) }
            .filter { it.month in 1..MONTHS }
            .distinct()
            .sortedWith(compareByDescending<ArchiveMonth> { it.year }.thenByDescending { it.month })
    }

    /** At most [PAGE] messages of [month], newest first, after the newest [skip]. */
    suspend fun page(
        subject: ArchiveSubject,
        month: ArchiveMonth,
        skip: Int,
    ): ArchivePage {
        val path = "channelid/${subject.channelId}/userid/${subject.personId}/${month.year}/${month.month}"
        val body = ask("${baseOf(subject)}/$path?json=1&reverse=1&limit=$PAGE&offset=$skip")
        return ArchiveParser.parse(body, subject) ?: throw LurkException(LurkError.SchemaChanged)
    }

    private fun baseOf(subject: ArchiveSubject): String =
        when (subject.platform) {
            Platform.TWITCH -> config.value.archives.twitch
            Platform.KICK -> config.value.archives.kick
        }

    private suspend fun ask(url: String): String {
        val response = http.get(url)
        if (response.status.value !in SUCCESS) throw LurkException(LurkError.Http(response.status.value))
        return response.bodyAsText()
    }

    @Serializable
    private class MonthsReply(
        @SerialName("availableLogs") val months: List<MonthReply> = emptyList(),
    )

    @Serializable
    private class MonthReply(
        val year: String,
        val month: String,
    )

    companion object {
        const val PAGE = 500
        private const val MONTHS = 12
        private val SUCCESS = 200..299
        private val json = Json { ignoreUnknownKeys = true }
    }
}
