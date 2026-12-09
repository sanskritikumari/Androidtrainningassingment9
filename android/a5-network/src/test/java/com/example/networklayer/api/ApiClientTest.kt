package com.example.networklayer.api

import com.example.networklayer.network.ApiError
import com.example.networklayer.network.HttpClient
import com.example.networklayer.network.HttpMethod
import com.example.networklayer.network.HttpRequest
import com.example.networklayer.network.HttpResponse
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** ApiClient's rules with a MOCKED HttpClient: which request it sends, and how it maps every answer. */
class ApiClientTest {

    private val http = mockk<HttpClient>()
    private val direct = java.util.concurrent.Executor { it.run() }
    private val api = ApiClient("https://fake.test", http, worker = direct, callbackExecutor = direct)
    private val sent = slot<HttpRequest>()

    private fun answer(code: Int, body: String) {
        every { http.execute(capture(sent)) } answers { HttpResponse(firstArg(), code, body, emptyMap(), 5) }
    }

    private fun <T> result(call: ((ApiResult<T>) -> Unit) -> Unit): ApiResult<T> {
        var r: ApiResult<T>? = null
        call { r = it }
        return r!!
    }

    @Test fun getPosts_sendsGetWithLimit_andParsesTheList() {
        answer(200, """[{"userId":1,"id":1,"title":"a","body":"x"},{"userId":1,"id":2,"title":"b","body":"y"}]""")
        val r = result<List<Post>> { api.getPosts(limit = 2, callback = it) }
        assertEquals(HttpMethod.GET, sent.captured.method)
        assertEquals("https://fake.test/posts?_limit=2", sent.captured.url)
        assertTrue(r.isSuccess)
        assertEquals(listOf(1, 2), r.value!!.map { it.id })
        assertEquals(200, r.response!!.code)
    }

    @Test fun getPost_and_getUsers_hitTheRightPaths() {
        answer(200, """{"userId":1,"id":3,"title":"t","body":"b"}""")
        assertEquals(3, result<Post> { api.getPost(3, it) }.value!!.id)
        assertEquals("https://fake.test/posts/3", sent.captured.url)
        answer(200, "[]")
        assertEquals(emptyList<User>(), result<List<User>> { api.getUsers(it) }.value)
        assertEquals("https://fake.test/users", sent.captured.url)
    }

    @Test fun createPost_sendsJsonBody() {
        answer(201, """{"userId":7,"id":101,"title":"Hello","body":"World"}""")
        val r = result<Post> { api.createPost(NewPost(7, "Hello", "World"), it) }
        assertEquals(HttpMethod.POST, sent.captured.method)
        assertEquals("https://fake.test/posts", sent.captured.url)
        val body = org.json.JSONObject(sent.captured.body!!)
        assertEquals(listOf(7, "Hello", "World"), listOf(body.getInt("userId"), body.getString("title"), body.getString("body")))
        assertEquals(101, r.value!!.id)
    }

    @Test fun non2xx_becomesHttpError_withTheResponseKept() {
        answer(404, """{"error":"not found"}""")
        val r = result<Post> { api.getPost(999, it) }
        val e = r.error as ApiError.Http
        assertEquals(404, e.response.code)
        assertNull(r.value)
        assertEquals(404, r.response!!.code)
    }

    @Test fun badJson_becomesParsingError_withTheRawBody() {
        answer(200, """{"id": 1, "title": """)
        val r = result<Post> { api.getPost(1, it) }
        assertEquals("""{"id": 1, "title": """, (r.error as ApiError.Parsing).body)
    }

    @Test fun validJsonOfTheWrongShape_isAlsoAParsingError() {
        answer(200, """{"id": 1}""")
        assertTrue(result<Post> { api.getPost(1, it) }.error is ApiError.Parsing)
    }

    @Test fun transportFailure_hasNoResponse() {
        every { http.execute(any()) } throws ApiError.Network(IOException("unreachable"))
        val r = result<List<Post>> { api.getPosts(callback = it) }
        assertTrue(r.error is ApiError.Network)
        assertNull(r.response)
    }

    @Test fun enqueue_worksOnTheWorker_andCallsBackOnTheCallbackExecutor() {
        answer(200, "[]")
        val worker = Executors.newSingleThreadExecutor { Thread(it, "net-worker") }
        val ui = Executors.newSingleThreadExecutor { Thread(it, "fake-main") }
        var httpThread = ""; var callbackThread = ""
        every { http.execute(any()) } answers {
            httpThread = Thread.currentThread().name
            HttpResponse(firstArg(), 200, "[]", emptyMap(), 1)
        }
        val done = CountDownLatch(1)
        ApiClient("https://fake.test", http, worker, ui).getPosts { callbackThread = Thread.currentThread().name; done.countDown() }
        assertTrue(done.await(5, TimeUnit.SECONDS))
        assertEquals("net-worker", httpThread)            // blocking I/O never on the caller
        assertEquals("fake-main", callbackThread)         // result delivered where the UI wants it
        verify(exactly = 1) { http.execute(any()) }
        worker.shutdown(); ui.shutdown()
    }
}
