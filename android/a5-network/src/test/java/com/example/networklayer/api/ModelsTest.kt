package com.example.networklayer.api

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {

    private val userJson = """{"id":1,"name":"Leanne Graham","username":"Bret","email":"Sincere@april.biz",
        "phone":"1-770-736-8031","website":"hildegard.org",
        "address":{"street":"Kulas Light","suite":"Apt. 556","city":"Gwenborough","zipcode":"92998-3874"},
        "company":{"name":"Romaguera-Crona","catchPhrase":"Multi-layered client-server neural-net","bs":"x"}}"""

    @Test fun post_parsesAllFields_andIgnoresExtraOnes() {
        val p = Post.from(JSONObject("""{"userId":3,"id":7,"title":"t","body":"b","extra":true}"""))
        assertEquals(Post(7, 3, "t", "b"), p)
    }

    @Test(expected = JSONException::class)
    fun post_missingField_failsLoudly() { Post.from(JSONObject("""{"id":1,"title":"t","body":"b"}""")) }

    @Test(expected = JSONException::class)
    fun post_wrongType_failsLoudly() { Post.from(JSONObject("""{"id":"one","userId":1,"title":"t","body":"b"}""")) }

    @Test fun user_parsesNestedObjects() {
        val u = User.from(JSONObject(userJson))
        assertEquals("Bret", u.username)
        assertEquals(Address("Kulas Light", "Gwenborough", "92998-3874"), u.address)
        assertEquals(Company("Romaguera-Crona", "Multi-layered client-server neural-net"), u.company)
    }

    @Test(expected = JSONException::class)
    fun user_missingNestedObject_fails() {
        User.from(JSONObject(userJson).apply { remove("address") })
    }

    @Test fun newPost_toJson_roundTrips_includingQuotesAndUnicode() {
        val o = JSONObject(NewPost(5, "He said \"hi\"", "नमस्ते\nline 2").toJson())
        assertEquals(5, o.getInt("userId"))
        assertEquals("He said \"hi\"", o.getString("title"))
        assertEquals("नमस्ते\nline 2", o.getString("body"))
        assertEquals(setOf("userId", "title", "body"), o.keySet())
    }

    @Test fun mapObjects_turnsAnArrayIntoATypedList() {
        val arr = JSONArray("""[{"userId":1,"id":1,"title":"a","body":""},{"userId":1,"id":2,"title":"b","body":""}]""")
        assertEquals(listOf("a", "b"), arr.mapObjects(Post::from).map { it.title })
        assertEquals(emptyList<Post>(), JSONArray("[]").mapObjects(Post::from))
    }

    @Test fun prettyJson_indentsObjectsAndArrays_andLeavesOtherTextAlone() {
        val pretty = prettyJson("""{"a":1,"b":{"c":[true]}}""")
        assertTrue("multi-line", pretty.lines().size > 3)
        assertTrue("same JSON", JSONObject(pretty).similar(JSONObject("""{"a":1,"b":{"c":[true]}}""")))
        assertEquals(listOf("[", "  1,", "  2", "]"), prettyJson(""" [1,2] """).lines())
        assertEquals("not json", prettyJson("not json"))
        assertEquals("{broken", prettyJson("{broken"))
    }
}
