package io.github.kemurixd.lurk.core.network

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout
import platform.CoreFoundation.CFArrayGetCount
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFArrayRefVar
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringCreateWithCString
import platform.CoreFoundation.kCFStringEncodingUTF8
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Network._nw_parameters_configure_protocol_default_configuration
import platform.Network.nw_connection_cancel
import platform.Network.nw_connection_receive
import platform.Network.nw_connection_send
import platform.Network.nw_connection_set_queue
import platform.Network.nw_connection_start
import platform.Network.nw_connection_t
import platform.Network.nw_content_context_create
import platform.Network.nw_interface_type_loopback
import platform.Network.nw_listener_cancel
import platform.Network.nw_listener_create_with_port
import platform.Network.nw_listener_get_port
import platform.Network.nw_listener_set_new_connection_handler
import platform.Network.nw_listener_set_queue
import platform.Network.nw_listener_set_state_changed_handler
import platform.Network.nw_listener_start
import platform.Network.nw_listener_state_failed
import platform.Network.nw_listener_state_ready
import platform.Network.nw_parameters_create_secure_tcp
import platform.Network.nw_parameters_set_required_interface_type
import platform.Network.nw_tls_copy_sec_protocol_options
import platform.Security.SecIdentityRef
import platform.Security.SecPKCS12Import
import platform.Security.errSecSuccess
import platform.Security.kSecImportExportPassphrase
import platform.Security.kSecImportItemIdentity
import platform.Security.sec_identity_create
import platform.Security.sec_protocol_options_set_local_identity
import platform.darwin.dispatch_data_apply
import platform.darwin.dispatch_data_create
import platform.darwin.dispatch_data_t
import platform.darwin.dispatch_queue_create
import kotlin.io.encoding.Base64

private const val START_TIMEOUT_MS = 5_000L
private const val MAX_READ_BYTES = 65_536
private const val HEAD_END = "\r\n\r\n"

/** Not a secret: it only unlocks the throwaway key below. */
private const val TEST_ONLY_PASSPHRASE = "test-only"

/** TEST ONLY. A self-signed certificate for `target.example` and its key, made for these tests. Expires in 2126. */
private const val TEST_ONLY_IDENTITY =
    "MIIDugIBAzCCA4AGCSqGSIb3DQEHAaCCA3EEggNtMIIDaTCCAl8GCSqGSIb3DQEHBqCCAlAwggJMAgEAMIICRQYJKoZIhvcNAQcB" +
        "MBwGCiqGSIb3DQEMAQMwDgQIsagyO3mbO8cCAggAgIICGAg+pzR+OCKHJO/HuqK8JumsrZO76eVR4HHJULh2OadUF5ROR/O4JXys" +
        "1N31P/WwRAKhYumMooVwiEoz/X/LMPCCrJZHCi2MezDoz8pqlSQMvpy/8mK4RGEdmmQrC9fhQ5tqYXvMQGujVxnb090QWfeuvKXP" +
        "w4VLU8d6ukUeJymQ/RVW90wJKk/W9yvsQYktxr2zFErrFC1OO/wayKUbZ+T7edndQIlgE3zi/6bLn7dwMJ7LalCyq3/iKd4UF5mx" +
        "0AXzM15n89D2mQ9D4jQKLBmdWQO70uwO5W3vEuG3dfYloNYlcfpGlqh7JPPZppHs3MSrAti1d1yzT8NxP7Bcm51vmMQjg4JCt/Be" +
        "WaUJvyRgBAcU5n2d4LJFuIDO+F02KLxFrJ21d4mbd0aSYu8w33cxhm6xech1QWJJLaX7NByq4Q5DAiiFR9b6X8HQkXsU+2o5ox5N" +
        "mmSw1Aro10fe+O5mZOBzt7CDs0PIdcXO364gzIsaJVqioz4b4ea1u6rjlWH79gxOL2oQkPhi3Z6sUpT/Q3J0v8uRyCFsn9/ACynM" +
        "TBClimZjQDNMnqdlU9gH61Yqs5ERnRZoO1jSKF247yhsclhjmgiWG4TR5G95sJTr5QhPCDI6772Lq6Hk8dFvf6JT8fw18fzOQBxn" +
        "yf+X57VcH1zif+suzF0rQgWpoX+dwM2GUroJ/6T4n5xtvYKtSeG5n5D9gASoMIIBAgYJKoZIhvcNAQcBoIH0BIHxMIHuMIHrBgsq" +
        "hkiG9w0BDAoBAqCBtDCBsTAcBgoqhkiG9w0BDAEDMA4ECFaDKRrS9tLwAgIIAASBkMYNF2LE9ss8q6kemnGpXFc7X3pUrnBmFh5Y" +
        "JGTSMh+ySnzVdVL1uLY0mhhyB7DZHxqPAhmNd3a3IZanFgi6LVxYgrUkxYQ2ToNmIGakNdiGd6vMQqhWXqz8UYBBvx2BjQi4sH7f" +
        "XoNh0Nh5kdjG3wC0aPjYSTM5xBnO/ixaj0ojmXCgWulyqx4EOSPYcUQJXDElMCMGCSqGSIb3DQEJFTEWBBRZOsYT7iaLJdJVlC/J" +
        "rPX4KLVj6jAxMCEwCQYFKw4DAhoFAAQUWas7lelIvtmOI4sWZxDRIfPhxO4ECKx3xcP2oRBVAgIIAA=="

/** An HTTPS site on localhost that gives [answer], a complete HTTP response, to every request. */
@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
internal class TlsSite private constructor(
    private val answer: String,
) {
    /** Every request head as the site read it, after TLS. */
    val heads = MutableStateFlow(emptyList<String>())

    private val queue = dispatch_queue_create("tls-site", null)
    private val port = CompletableDeferred<Int>()

    private val listener =
        run {
            val identity = sec_identity_create(testOnlyIdentity())
            val parameters =
                nw_parameters_create_secure_tcp(
                    { tls -> sec_protocol_options_set_local_identity(nw_tls_copy_sec_protocol_options(tls), identity) },
                    _nw_parameters_configure_protocol_default_configuration,
                )
            nw_parameters_set_required_interface_type(parameters, nw_interface_type_loopback)
            checkNotNull(nw_listener_create_with_port("0", parameters)) { "no listener" }
        }

    private fun start() {
        nw_listener_set_queue(listener, queue)
        nw_listener_set_state_changed_handler(listener) { state, error ->
            if (state == nw_listener_state_ready) port.complete(nw_listener_get_port(listener).toInt())
            if (state == nw_listener_state_failed) port.completeExceptionally(IllegalStateException("$error"))
        }
        nw_listener_set_new_connection_handler(listener) { connection ->
            nw_connection_set_queue(connection, queue)
            nw_connection_start(connection)
            serve(connection, "")
        }
        nw_listener_start(listener)
    }

    /** [pending] is what has arrived of the next request head. */
    private fun serve(
        connection: nw_connection_t,
        pending: String,
    ) {
        nw_connection_receive(connection, 1.convert(), MAX_READ_BYTES.convert()) { content, _, isComplete, error ->
            var rest = pending + content.text()
            while (HEAD_END in rest) {
                val head = rest.substringBefore(HEAD_END)
                rest = rest.substringAfter(HEAD_END)
                heads.update { it + head }
                // The system's default context would end the process: Kotlin takes it for a block it cannot convert.
                nw_connection_send(connection, answer.toDispatchData(), nw_content_context_create("answer"), true) {}
            }
            if (isComplete || error != null) nw_connection_cancel(connection) else serve(connection, rest)
        }
    }

    fun close() = nw_listener_cancel(listener)

    companion object {
        /** Runs [block] with a running site and its port, and always stops the site afterwards. */
        suspend fun <T> use(
            answer: String,
            block: suspend (TlsSite, Int) -> T,
        ): T {
            val site = TlsSite(answer)
            site.start()
            return try {
                block(site, withTimeout(START_TIMEOUT_MS) { site.port.await() })
            } finally {
                site.close()
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
private fun dispatch_data_t.text(): String {
    val text = StringBuilder()
    if (this != null) {
        dispatch_data_apply(this) { _, _, buffer, size ->
            // Request heads are plain ASCII, so a chunk never splits a character.
            text.append(buffer!!.readBytes(size.convert()).decodeToString())
            true
        }
    }
    return text.toString()
}

@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
private fun String.toDispatchData(): dispatch_data_t {
    val bytes = encodeToByteArray()
    // Without a destructor the bytes are copied.
    return bytes.usePinned { dispatch_data_create(it.addressOf(0), bytes.size.convert(), null, null) }
}

@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
private fun testOnlyIdentity(): SecIdentityRef =
    memScoped {
        val bytes = Base64.decode(TEST_ONLY_IDENTITY).toUByteArray()
        val file = bytes.usePinned { CFDataCreate(null, it.addressOf(0), bytes.size.convert()) }
        val passphrase = CFStringCreateWithCString(null, TEST_ONLY_PASSPHRASE, kCFStringEncodingUTF8)
        val options =
            CFDictionaryCreateMutable(
                null,
                1.convert(),
                kCFTypeDictionaryKeyCallBacks.ptr,
                kCFTypeDictionaryValueCallBacks.ptr,
            )
        CFDictionaryAddValue(options, kSecImportExportPassphrase, passphrase)
        val items = alloc<CFArrayRefVar>()
        val status = SecPKCS12Import(file, options, items.ptr)
        listOf(options, passphrase, file).forEach { CFRelease(it) }
        check(status == errSecSuccess && CFArrayGetCount(items.value) > 0) { "test identity not imported: $status" }
        // The array is left alone on purpose, since it owns the identity.
        val item: CFDictionaryRef = CFArrayGetValueAtIndex(items.value, 0)!!.reinterpret()
        CFDictionaryGetValue(item, kSecImportItemIdentity)!!.reinterpret()
    }
