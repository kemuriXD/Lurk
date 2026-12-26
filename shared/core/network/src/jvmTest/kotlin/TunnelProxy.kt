package io.github.kemurixd.lurk.core.network

import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

private const val KEY_PASSWORD = "test-only"
private const val KEYTOOL_TIMEOUT_S = 30L

/**
 * An HTTP proxy on localhost that wants [login] on every request. It carries each CONNECT to [targetPort], whatever
 * host was asked for, and answers plain requests itself with a redirect to the same host over HTTPS.
 */
internal class TunnelProxy(
    private val login: String,
    private val targetPort: Int,
) : AutoCloseable {
    private val server = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))
    private val sockets = CopyOnWriteArrayList<Socket>()

    val port: Int = server.localPort

    /** The request line and `Proxy-Authorization` value of every request, in order of arrival. */
    val requests = CopyOnWriteArrayList<Pair<String, String?>>()

    init {
        inBackground { while (true) server.accept().let { inBackground { serve(it) } } }
    }

    /** Sockets are closed under these threads when a test ends, which is not a failure. */
    private fun inBackground(block: () -> Unit) = thread(isDaemon = true) { runCatching(block) }

    private fun serve(client: Socket) {
        sockets += client
        client.use {
            val input = client.getInputStream()
            val line = input.readHeaderLine()
            val headers = generateSequence { input.readHeaderLine().ifEmpty { null } }.toList()
            val sent = headers.firstOrNull { it.startsWith("Proxy-Authorization:", ignoreCase = true) }
            val authorization = sent?.substringAfter(':')?.trim()
            requests += line to authorization
            val url = line.split(' ')[1]
            when {
                authorization != login -> {
                    client.answer("407 Proxy Authentication Required", "Proxy-Authenticate: Basic realm=\"p\"")
                }

                line.startsWith("CONNECT ") -> {
                    client.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
                    tunnel(client)
                }

                else -> {
                    client.answer("302 Found", "Location: ${url.replaceFirst("http://", "https://")}")
                }
            }
        }
    }

    private fun tunnel(client: Socket) =
        Socket("127.0.0.1", targetPort).use { target ->
            sockets += target
            inBackground { client.getInputStream().copyTo(target.getOutputStream()) }
            target.getInputStream().copyTo(client.getOutputStream())
        }

    private fun Socket.answer(
        status: String,
        header: String,
    ) = getOutputStream()
        .write("HTTP/1.1 $status\r\n$header\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())

    /** Reads byte by byte, so nothing that belongs to the tunnel is swallowed. */
    private fun InputStream.readHeaderLine(): String =
        generateSequence { read().takeIf { it >= 0 && it != '\n'.code } }
            .map { it.toChar() }
            .joinToString("")
            .trimEnd('\r')

    override fun close() {
        server.close()
        sockets.forEach { it.close() }
    }
}

/** TLS for `target.example` with a key made on the spot by the JDK's own keytool. */
internal class TestTls {
    val trustManager: X509TrustManager
    val context: SSLContext

    init {
        val folder = Files.createTempDirectory("test-tls").toFile()
        try {
            val keys = KeyStore.getInstance(newKeyStore(folder), KEY_PASSWORD.toCharArray())
            val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            keyManagers.init(keys, KEY_PASSWORD.toCharArray())
            val trusted = KeyStore.getInstance(KeyStore.getDefaultType())
            trusted.load(null)
            trusted.setCertificateEntry("target", keys.getCertificate("target"))
            val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            trustManagers.init(trusted)
            trustManager = trustManagers.trustManagers.filterIsInstance<X509TrustManager>().first()
            context = SSLContext.getInstance("TLS")
            context.init(keyManagers.keyManagers, arrayOf(trustManager), null)
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun newKeyStore(folder: File): File {
        val file = File(folder, "keys.p12")
        val keytool = File(System.getProperty("java.home"), "bin/keytool").path
        val process =
            ProcessBuilder(
                listOf(keytool, "-genkeypair", "-alias", "target", "-keyalg", "EC", "-storetype", "PKCS12") +
                    listOf("-dname", "CN=target.example", "-ext", "san=dns:target.example") +
                    listOf("-keystore", file.path, "-storepass", KEY_PASSWORD),
            ).redirectErrorStream(true).redirectOutput(File(folder, "keytool.log")).start()
        check(process.waitFor(KEYTOOL_TIMEOUT_S, TimeUnit.SECONDS) && process.exitValue() == 0) {
            "keytool failed: " + File(folder, "keytool.log").readText()
        }
        return file
    }
}
