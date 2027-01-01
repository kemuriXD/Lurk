package io.github.kemurixd.lurk.core.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RemoteConfigValidatorTest {
    @Test
    fun validConfigHasNoErrors() {
        assertEquals(emptyList(), RemoteConfigValidator.errors(validConfig()))
    }

    @Test
    fun badHashNamesTheQuery() {
        val base = validConfig()
        val config = base.copy(twitch = base.twitch.copy(persistedQueries = mapOf("BrokenQuery" to "xyz")))
        val errors = RemoteConfigValidator.errors(config)
        assertEquals(1, errors.size)
        assertTrue("BrokenQuery" in errors.single(), errors.single())
    }

    @Test
    fun emptyOrBlankDiscoveryClientIdsAreErrors() {
        val base = validConfig()
        val empty = base.copy(twitch = base.twitch.copy(gqlDiscoveryClientIds = emptyList()))
        val blank = base.copy(twitch = base.twitch.copy(gqlDiscoveryClientIds = listOf("kd1", " ")))
        assertEquals(1, RemoteConfigValidator.errors(empty).size)
        assertEquals(1, RemoteConfigValidator.errors(blank).size)
    }

    @Test
    fun newerSchemaIsAnError() {
        assertEquals(1, RemoteConfigValidator.errors(validConfig().copy(schemaVersion = 3)).size)
    }

    @Test
    fun templateWithoutPlaceholderIsAnError() {
        val base = validConfig()
        val config = base.copy(kick = base.kick.copy(publicChannelTemplates = listOf("chatroom")))
        assertEquals(1, RemoteConfigValidator.errors(config).size)
    }

    @Test
    fun blankClientIdEmptyAdCuesAndNonHttpsUrlsAreErrors() {
        val base = validConfig()
        val config =
            base.copy(
                twitch =
                    base.twitch.copy(
                        gqlClientId = " ",
                        adCueClasses = emptyList(),
                        recentMessagesUrl = "http://recent.example.test/{channel}",
                    ),
                kick = base.kick.copy(apiBase = "http://kick.example.test/", webApiBase = "ftp://x"),
            )
        assertEquals(5, RemoteConfigValidator.errors(config).size)
    }

    @Test
    fun nonHttpsSearchApiBaseIsAnError() {
        val base = validConfig()
        val config = base.copy(kick = base.kick.copy(searchApiBase = "http://search.example.test/"))
        assertEquals(listOf("kick.searchApiBase does not start with https://"), RemoteConfigValidator.errors(config))
    }

    @Test
    fun sevenTvTimesMustBePositive() {
        val base = validConfig()
        val config = base.copy(emotes = base.emotes.copy(sevenTv = SevenTvConfig(timeoutMs = 0, hedgeAfterMs = -1)))
        assertEquals(
            listOf("emotes.sevenTv.timeoutMs is not positive", "emotes.sevenTv.hedgeAfterMs is not positive"),
            RemoteConfigValidator.errors(config),
        )
    }

    @Test
    fun nonHttpsSiteBaseIsAnError() {
        val base = validConfig()
        val config = base.copy(kick = base.kick.copy(siteBase = "http://kick.example.test/"))
        assertEquals(listOf("kick.siteBase does not start with https://"), RemoteConfigValidator.errors(config))
    }
}
