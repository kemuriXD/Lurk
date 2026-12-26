package io.github.kemurixd.lurk.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProxyEndpointTest {
    private fun valid(input: String): ProxyEndpoint = (ProxyEndpoint.parse(input) as ProxyParseResult.Valid).endpoint

    private fun invalid(input: String): ProxyParseError = (ProxyEndpoint.parse(input) as ProxyParseResult.Invalid).error

    @Test
    fun parsesHttpProxyWithDecodedCredentials() {
        assertEquals(
            ProxyEndpoint.Http("proxy.example", 8080, ProxyCredentials("u", "p@ss")),
            valid("http://u:p%40ss@proxy.example:8080"),
        )
    }

    @Test
    fun socksSchemesAreUnknown() {
        assertEquals(ProxyParseError.UNKNOWN_SCHEME, invalid("socks5h://proxy.example:1080"))
        assertEquals(ProxyParseError.UNKNOWN_SCHEME, invalid("socks5://proxy.example:1080"))
    }

    @Test
    fun parsesTemplates() {
        val https = valid("https://lol.example/playlist/{channel}.m3u8")
        assertEquals(ProxyEndpoint.UrlTemplate("https://lol.example/playlist/{channel}.m3u8"), https)
        assertEquals("lol.example", https.label)
        assertTrue(valid("http://lol.example/p/{channel}") is ProxyEndpoint.UrlTemplate)
    }

    @Test
    fun dollarChannelIsATemplateToo() {
        val https = valid("https://lol.example/playlist/\$channel.m3u8")
        assertEquals(ProxyEndpoint.UrlTemplate("https://lol.example/playlist/\$channel.m3u8"), https)
        assertTrue(valid("http://lol.example/p/\$channel") is ProxyEndpoint.UrlTemplate)
        assertTrue(valid("https://lol.example:8443/p/\$channel") is ProxyEndpoint.UrlTemplate)
        assertTrue(valid("https://lol.example:8443/p/{channel}") is ProxyEndpoint.UrlTemplate)
    }

    @Test
    fun expandReplacesBothPlaceholdersAndEncodesTheLogin() {
        assertEquals(
            "https://x.example/a/some_user.m3u8",
            ProxyEndpoint.UrlTemplate("https://x.example/a/{channel}.m3u8").expand("some_user"),
        )
        assertEquals(
            "https://x.example/a/some_user.m3u8?c=some_user",
            ProxyEndpoint.UrlTemplate("https://x.example/a/\$channel.m3u8?c={channel}").expand("some_user"),
        )
        assertEquals(
            "https://x.example/a/a%20b%2Fc",
            ProxyEndpoint.UrlTemplate("https://x.example/a/\$channel").expand("a b/c"),
        )
        assertTrue(ProxyEndpoint.UrlTemplate.hasPlaceholder("x/\$channel"))
        assertTrue(ProxyEndpoint.UrlTemplate.hasPlaceholder("x/{channel}"))
        assertFalse(ProxyEndpoint.UrlTemplate.hasPlaceholder("x/channel"))
    }

    @Test
    fun trimsInput() {
        assertEquals(ProxyEndpoint.Http("proxy.example", 8080), valid("  http://proxy.example:8080 "))
    }

    @Test
    fun rejectsBadInput() {
        assertEquals(ProxyParseError.TLS_PROXY_UNSUPPORTED, invalid("https://proxy.example:443"))
        assertEquals(ProxyParseError.UNKNOWN_SCHEME, invalid("ftp://x:1"))
        assertEquals(ProxyParseError.BAD_PORT, invalid("http://proxy.example"))
        assertEquals(ProxyParseError.BAD_PORT, invalid("http://proxy.example:70000"))
        assertEquals(ProxyParseError.BAD_PORT, invalid("http://proxy.example:0"))
        assertEquals(ProxyParseError.BAD_HOST, invalid("http://:8080"))
        assertEquals(ProxyParseError.EMPTY, invalid("   "))
    }

    @Test
    fun addressWithoutASchemeIsAnHttpProxy() {
        assertEquals(ProxyEndpoint.Http("203.0.113.5", 8080), valid("203.0.113.5:8080"))
        assertEquals(ProxyEndpoint.Http("proxy.example", 8080), valid("  proxy.example:8080 "))
        assertEquals(
            ProxyEndpoint.Http("203.0.113.5", 8080, ProxyCredentials("user1", "hunter2")),
            valid("user1:hunter2@203.0.113.5:8080"),
        )
    }

    @Test
    fun passwordWithoutASchemeKeepsItsSeparators() {
        listOf("p/x", "p?x", "p#x", "p:x", "p@x", "p://x", "p/?#:@x").forEach { password ->
            assertEquals(
                ProxyEndpoint.Http("proxy.example", 8080, ProxyCredentials("user1", password)),
                valid("user1:$password@proxy.example:8080"),
                password,
            )
        }
    }

    @Test
    fun passwordWithoutASchemeIsPercentDecoded() {
        assertEquals(
            ProxyEndpoint.Http("proxy.example", 8080, ProxyCredentials("user1", "p@ss")),
            valid("user1:p%40ss@proxy.example:8080"),
        )
    }

    @Test
    fun passwordKeepsAPercentSignThatStartsNoEscape() {
        listOf("%+1", "%-5", "%", "%4", "%zz", "100%+1x").forEach { password ->
            assertEquals(
                ProxyEndpoint.Http("proxy.example", 8080, ProxyCredentials("user1", password)),
                valid("user1:$password@proxy.example:8080"),
                password,
            )
        }
    }

    @Test
    fun templateWithoutASchemeIsNotGuessed() {
        assertEquals(ProxyParseError.UNKNOWN_SCHEME, invalid("lol.example/playlist/{channel}.m3u8"))
        assertEquals(ProxyParseError.UNKNOWN_SCHEME, invalid("lol.example:8443/p/\$channel"))
    }

    @Test
    fun rejectsBadAddressWithoutAScheme() {
        assertEquals(ProxyParseError.BAD_PORT, invalid("proxy.example"))
        assertEquals(ProxyParseError.BAD_PORT, invalid("user1:hunter2@proxy.example"))
        assertEquals(ProxyParseError.BAD_PORT, invalid("proxy.example:70000"))
        assertEquals(ProxyParseError.BAD_HOST, invalid(":8080"))
        assertEquals(ProxyParseError.BAD_HOST, invalid("://proxy.example:8080"))
    }

    @Test
    fun hostWithAColonIsRejected() {
        listOf(
            "203.0.113.5:8080:user1:1234",
            "http://203.0.113.5:8080:user1:1234",
            "proxy.example:8080:user1:1234",
            "203.0.113.5:8080:user1:hunter2",
        ).forEach { assertEquals(ProxyParseError.BAD_HOST, invalid(it), it) }
    }

    @Test
    fun addressBeforeTheLoginIsRejected() {
        listOf(
            "203.0.113.5:8080@user1:1234",
            "http://203.0.113.5:8080@user1:1234",
            "203.0.113.5:8080@user.name:1234",
            "203.0.113.5:8080@user1:p@ss:1234",
            "[2001:db8::1]:8080@user1:1234",
            "localhost:8080@user1:1234",
            "proxy.example:8080@user1:1234",
        ).forEach { assertEquals(ProxyParseError.BAD_HOST, invalid(it), it) }
    }

    @Test
    fun loginThatLooksLikeAnAddressIsKept() {
        listOf(
            Triple("user1", "1234", "proxy"),
            Triple("user1", "1234", "localhost"),
            Triple("user.name", "1234", "proxy.example"),
            Triple("user.name", "1234", "203.0.113.5"),
            Triple("user.name", "1234", "localhost"),
            Triple("user.name", "1234", "[2001:db8::1]"),
            Triple("user.name", "hunter2", "proxy"),
            Triple("user.name", "70000", "proxy"),
            Triple("user.name", "a:1234", "proxy"),
            Triple("203.0.113.7", "1234", "203.0.113.5"),
            Triple("203.0.113.7", "hunter2", "proxy.example"),
        ).forEach { (username, password, host) ->
            assertEquals(
                ProxyEndpoint.Http(host, 8080, ProxyCredentials(username, password)),
                valid("$username:$password@$host:8080"),
                "$username:$password@$host",
            )
        }
    }

    @Test
    fun anEscapedLoginIsNeverTakenForAnAddress() {
        assertEquals(
            ProxyEndpoint.Http("proxy", 8080, ProxyCredentials("user.name", "1234")),
            valid("user.name:%31234@proxy:8080"),
        )
    }

    @Test
    fun bracketedIpv6HostKeepsItsColons() {
        val expected = ProxyEndpoint.Http("[2001:db8::1]", 8080)
        assertEquals(expected, valid("[2001:db8::1]:8080"))
        assertEquals(expected, valid("http://[2001:db8::1]:8080"))
    }

    @Test
    fun labelIsHostAndPort() {
        assertEquals("proxy.example:8080", ProxyEndpoint.Http("proxy.example", 8080).label)
    }

    @Test
    fun credentialsNeverInToString() {
        val endpoint = ProxyEndpoint.Http("proxy.example", 8080, ProxyCredentials("user1", "hunter2"))
        val texts =
            listOf(
                endpoint.toString(),
                ProxySettings(ProxyMode.ALWAYS, listOf(endpoint)).toString(),
                ProxyCredentials("user1", "hunter2").toString(),
            )
        texts.forEach {
            assertFalse(it.contains("user1"), it)
            assertFalse(it.contains("hunter2"), it)
        }
        assertEquals("Http(proxy.example:8080)", endpoint.toString())
    }

    @Test
    fun templateToStringShowsHostOnly() {
        assertEquals(
            "UrlTemplate(lol.example)",
            ProxyEndpoint.UrlTemplate("https://lol.example/secret-key/{channel}.m3u8").toString(),
        )
    }
}
