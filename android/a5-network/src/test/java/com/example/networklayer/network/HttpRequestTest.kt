package com.example.networklayer.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/** Request building, response rules and error messages: pure Kotlin, no network. */
class HttpRequestTest {

    private val base = "https://api.example.com"

    @Test fun get_joinsBaseAndPath_withExactlyOneSlash() {
        listOf("https://api.example.com", "https://api.example.com/").forEach { b ->
            listOf("posts", "/posts").forEach { p ->
                assertEquals("https://api.example.com/posts", HttpRequest.Builder(b).get(p).build().url)
            }
        }
    }

    @Test fun query_isUrlEncoded_andKeepsInsertionOrder() {
        val r = HttpRequest.Builder(base).get("search").query("q", "milk & bread").query("limit", 5).query("lang", "हिं").build()
        assertEquals("https://api.example.com/search?q=milk+%26+bread&limit=5&lang=%E0%A4%B9%E0%A4%BF%E0%A4%82", r.url)
    }

    @Test fun sameQueryNameTwice_keepsTheLastValue() {
        assertEquals("$base/p?a=2", HttpRequest.Builder(base).get("p").query("a", 1).query("a", 2).build().url)
    }

    @Test fun get_defaults() {
        val r = HttpRequest.Builder(base).get("posts").build()
        assertEquals(HttpMethod.GET, r.method)
        assertEquals(mapOf("Accept" to "application/json"), r.headers)
        assertNull(r.body)
    }

    @Test fun post_setsBodyAndContentType_andCustomHeadersWin() {
        val r = HttpRequest.Builder(base).post("posts", """{"a":1}""").header("Authorization", "Bearer t").header("Accept", "text/plain").build()
        assertEquals(HttpMethod.POST, r.method)
        assertEquals("""{"a":1}""", r.body)
        assertEquals("application/json; charset=UTF-8", r.headers["Content-Type"])
        assertEquals("Bearer t", r.headers["Authorization"])
        assertEquals("text/plain", r.headers["Accept"])
    }

    @Test fun builtRequest_isImmutable_whenTheBuilderIsReused() {
        val b = HttpRequest.Builder(base).get("a")
        val first = b.build()
        b.header("X", "1").query("q", 1)
        assertEquals("$base/a", first.url)
        assertFalse(first.headers.containsKey("X"))
    }

    @Test fun isSuccessful_onlyFor2xx() {
        val req = HttpRequest.Builder(base).get("x").build()
        fun resp(code: Int) = HttpResponse(req, code, "", emptyMap(), 1)
        assertFalse(resp(199).isSuccessful)
        assertTrue(resp(200).isSuccessful)
        assertTrue(resp(201).isSuccessful)
        assertTrue(resp(299).isSuccessful)
        assertFalse(resp(304).isSuccessful)
        assertFalse(resp(404).isSuccessful)
        assertFalse(resp(500).isSuccessful)
    }

    @Test fun apiError_messages_describeTheProblem() {
        val req = HttpRequest.Builder(base).get("posts/9").build()
        assertEquals("HTTP 404 for GET https://api.example.com/posts/9",
            ApiError.Http(HttpResponse(req, 404, "{}", emptyMap(), 3)).message)
        assertEquals("Timed out: Read timed out", ApiError.Timeout(SocketTimeoutException("Read timed out")).message)
        assertEquals("Network error: IOException: offline", ApiError.Network(IOException("offline")).message)
        val parsing = ApiError.Parsing(IllegalStateException("bad"), "{oops")
        assertEquals("Could not parse JSON: bad", parsing.message)
        assertEquals("{oops", parsing.body)
    }
}
