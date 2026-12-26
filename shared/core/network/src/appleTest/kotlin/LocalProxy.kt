package io.github.kemurixd.lurk.core.network

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.ServerSocket
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.copyTo
import io.ktor.utils.io.readByte
import io.ktor.utils.io.readLine
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import kotlin.io.encoding.Base64

private const val TIMEOUT_MS = 20_000L

/** One request head as the proxy received it. */
internal data class SeenRequest(
    val line: String,
    val authorization: String?,
)

/**
 * A one-request-per-connection HTTP proxy on localhost. It answers plain requests itself with "ok" and accepts CONNECT
 * without dialling anywhere. With [accepts] set, any other `Proxy-Authorization` value gets a 407, except in requests
 * for [openHost], which need no login. With [silent] set it reads requests and never answers. With
 * [tunnelPort] set, tunnels lead to that port on localhost, whatever host was asked for.
 */
internal class LocalProxy private constructor(
    private val accepts: String?,
    private val openHost: String?,
    private val silent: Boolean,
    private val tunnelPort: Int?,
    private val selector: SelectorManager,
    private val server: ServerSocket,
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    val port: Int = (server.localAddress as InetSocketAddress).port

    /** How many clients have connected, whether or not they sent anything. */
    val connections = MutableStateFlow(0)

    /** Every request head, in order of arrival. */
    val requests = Channel<SeenRequest>(Channel.UNLIMITED)

    /** The first byte sent through an accepted tunnel. */
    val firstTunnelByte = CompletableDeferred<Byte>()

    private fun start() {
        scope.launch {
            while (true) {
                val socket = server.accept()
                connections.update { it + 1 }
                launch {
                    try {
                        serve(socket)
                    } catch (_: IOException) {
                        // The client hung up, which it may do at any point.
                    } finally {
                        socket.close()
                    }
                }
            }
        }
    }

    private suspend fun serve(socket: Socket) {
        val input = socket.openReadChannel()
        val output = socket.openWriteChannel(autoFlush = true)
        val request = readHead(input) ?: return
        requests.send(request)
        if (silent) awaitCancellation()
        val needsLogin = openHost == null || openHost !in request.line
        when {
            needsLogin && accepts != null && request.authorization != accepts -> {
                output.writeStringUtf8(CHALLENGE)
            }

            request.line.startsWith("CONNECT ") -> {
                output.writeStringUtf8("HTTP/1.1 200 Connection established\r\n\r\n")
                if (tunnelPort == null) {
                    firstTunnelByte.complete(input.readByte())
                } else {
                    tunnel(input, output, tunnelPort)
                }
            }

            else -> {
                output.writeStringUtf8(OK)
            }
        }
        output.flushAndClose()
    }

    private suspend fun tunnel(
        input: ByteReadChannel,
        output: ByteWriteChannel,
        port: Int,
    ) = aSocket(selector).tcp().connect("127.0.0.1", port).use { target ->
        coroutineScope {
            val upstream =
                launch {
                    // Closing the target once the client is done ends the other direction as well.
                    target.use { input.copyTo(it.openWriteChannel(autoFlush = true)) }
                }
            target.openReadChannel().copyTo(output)
            upstream.cancel()
        }
    }

    private suspend fun readHead(input: ByteReadChannel): SeenRequest? {
        val line = input.readLine() ?: return null
        var authorization: String? = null
        while (true) {
            val header = input.readLine().orEmpty()
            if (header.isEmpty()) return SeenRequest(line, authorization)
            if (header.startsWith("Proxy-Authorization:", ignoreCase = true)) {
                authorization = header.substringAfter(':').trim()
            }
        }
    }

    fun close() {
        scope.cancel()
        server.close()
        selector.close()
    }

    companion object {
        private const val OK =
            "HTTP/1.1 200 OK\r\nCache-Control: max-age=600\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"

        private const val CHALLENGE =
            "HTTP/1.1 407 Proxy Authentication Required\r\n" +
                "Proxy-Authenticate: Basic realm=\"p\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"

        suspend fun start(
            accepts: String? = null,
            openHost: String? = null,
            silent: Boolean = false,
            tunnelPort: Int? = null,
        ): LocalProxy {
            val selector = SelectorManager(Dispatchers.Default)
            val server = aSocket(selector).tcp().bind("127.0.0.1", 0)
            return LocalProxy(accepts, openHost, silent, tunnelPort, selector, server).also { it.start() }
        }
    }
}

internal fun basic(
    user: String,
    pass: String,
) = "Basic " + Base64.encode("$user:$pass".encodeToByteArray())

/** Runs [block] against a fresh local proxy that is always shut down afterwards. */
internal fun withProxy(
    accepts: String? = null,
    openHost: String? = null,
    silent: Boolean = false,
    tunnelPort: Int? = null,
    block: suspend (LocalProxy) -> Unit,
) = runBlocking {
    val proxy = LocalProxy.start(accepts, openHost, silent, tunnelPort)
    try {
        withTimeout(TIMEOUT_MS) { block(proxy) }
    } finally {
        proxy.close()
    }
}
