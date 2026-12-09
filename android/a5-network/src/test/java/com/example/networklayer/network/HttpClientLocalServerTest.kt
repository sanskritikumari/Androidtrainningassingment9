package com.example.networklayer.network

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * The REAL HttpClient (HttpURLConnection) against a tiny local HTTP server on a ServerSocket:
 * request line, headers and body on the wire, status codes, timeouts and refused connections.
 */
class HttpClientLocalServerTest {

    private lateinit var server: ServerSocket
    private lateinit var base: String
    @Volatile private var seenRequestLine = ""
    @Volatile private var seenHeaders = mapOf<String, String>()
    @Volatile private var seenBody = ""

    private fun handle(socket: Socket) { socket.use { s ->
        val input = s.getInputStream().bufferedReader(Charsets.UTF_8)
        seenRequestLine = input.readLine() ?: return@use
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
            headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':').trim()
        }
        seenHeaders = headers
        val length = headers["content-length"]?.toInt() ?: 0
        // Content-Length counts UTF-8 BYTES, the reader returns chars: read until enough bytes arrived
        val received = StringBuilder(); var receivedBytes = 0
        while (receivedBytes < length) {
            val c = input.read(); if (c < 0) break
            received.append(c.toChar()); receivedBytes += c.toChar().toString().toByteArray(Charsets.UTF_8).size
        }
        seenBody = received.toString()
        val path = seenRequestLine.split(" ")[1].substringBefore('?')
        val (code, body) = when (path) {
            "/ok" -> 200 to """{"ok":true}"""
            "/created" -> 201 to seenBody
            "/missing" -> 404 to """{"error":"no such thing"}"""
            "/slow" -> { Thread.sleep(2_000); 200 to "{}" }
            else -> 500 to "oops"
        }
        val bytes = body.toByteArray(Charsets.UTF_8)
        s.getOutputStream().apply {
            write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nX-Test: yes\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(bytes); flush()
        }
    } }

    @Before fun start() {
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val c = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { runCatching { handle(c) } }
            }
        }
        base = "http://127.0.0.1:${server.localPort}"
    }

    @After fun stop() = server.close()

    @Test fun get_sendsMethodPathQueryAndAcceptHeader() {
        val r = HttpClient().execute(HttpRequest.Builder(base).get("ok").query("_limit", 3).build())
        assertEquals("GET /ok?_limit=3 HTTP/1.1", seenRequestLine)
        assertEquals("application/json", seenHeaders["accept"])
        assertEquals(200, r.code)
        assertEquals("""{"ok":true}""", r.body)
        assertEquals("yes", r.headers["X-Test"])
        assertTrue(r.durationMs >= 0)
    }

    @Test fun post_writesTheBodyWithContentTypeAndLength() {
        val json = """{"title":"नमस्ते"}"""
        val r = HttpClient().execute(HttpRequest.Builder(base).post("created", json).build())
        assertTrue(seenRequestLine.startsWith("POST /created "))
        assertEquals("application/json; charset=UTF-8", seenHeaders["content-type"])
        assertEquals(json.toByteArray().size.toString(), seenHeaders["content-length"])
        assertEquals(201, r.code)
        assertEquals(json, r.body)
    }

    @Test fun errorStatus_stillReturnsTheErrorBody() {
        val r = HttpClient().execute(HttpRequest.Builder(base).get("missing").build())
        assertEquals(404, r.code)
        assertEquals("""{"error":"no such thing"}""", r.body)
    }

    @Test fun slowServer_becomesTimeout() {
        try {
            HttpClient(readTimeoutMs = 300).execute(HttpRequest.Builder(base).get("slow").build())
            fail("expected a timeout")
        } catch (e: ApiError.Timeout) {
            assertTrue(e.message!!.startsWith("Timed out"))
        }
    }

    @Test fun nothingListening_becomesNetworkError() {
        val port = ServerSocket(0).use { it.localPort }            // free port, closed again
        try {
            HttpClient(connectTimeoutMs = 1_000).execute(HttpRequest.Builder("http://127.0.0.1:$port").get("x").build())
            fail("expected a network error")
        } catch (e: ApiError.Network) {
            assertTrue(e.message!!.contains("ConnectException"))
        }
    }

    @Test fun malformedUrl_becomesNetworkError() {
        try {
            HttpClient().execute(HttpRequest(HttpMethod.GET, "notaprotocol://x", emptyMap()))
            fail()
        } catch (e: ApiError.Network) {
            assertTrue(e.message!!.contains("MalformedURLException"))
        }
    }
}
