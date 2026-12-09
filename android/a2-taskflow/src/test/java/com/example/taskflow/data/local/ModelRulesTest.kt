package com.example.taskflow.data.local

import com.example.taskflow.data.remote.TodoApi
import com.example.taskflow.data.remote.TodoDto
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure rules of the data model: no Android needed. */
class ModelRulesTest {

    @Test fun priority_fromLevel_mapsEveryLevel_andFallsBackToMedium() {
        assertEquals(Priority.LOW, Priority.fromLevel(0))
        assertEquals(Priority.MEDIUM, Priority.fromLevel(1))
        assertEquals(Priority.HIGH, Priority.fromLevel(2))
        assertEquals(Priority.MEDIUM, Priority.fromLevel(7))      // unknown value stored by a future version
        assertEquals(Priority.MEDIUM, Priority.fromLevel(-1))
    }

    @Test fun converters_roundTripEveryPriority() {
        val c = Converters()
        Priority.entries.forEach { assertEquals(it, c.toPriority(c.fromPriority(it))) }
        assertEquals(listOf(0, 1, 2), Priority.entries.map(c::fromPriority))
    }

    /** TaskDao's SQL uses 0/1/2 for the filter, and the repository passes filter.ordinal. */
    @Test fun taskFilter_ordinals_matchTheSqlContract() {
        assertEquals(0, TaskFilter.ALL.ordinal)
        assertEquals(1, TaskFilter.PENDING.ordinal)
        assertEquals(2, TaskFilter.DONE.ordinal)
        assertEquals(listOf("All", "Pending", "Done"), TaskFilter.entries.map { it.label })
    }

    @Test fun task_defaults() {
        val t = Task(title = "x")
        assertEquals(0L, t.id); assertEquals("", t.description); assertEquals(false, t.isDone)
        assertEquals(Priority.MEDIUM, t.priority); assertEquals(null, t.remoteId)
    }

    @Test fun todoDto_decodesTheApiJson() {
        val json = """[{"userId":1,"id":3,"title":"fugiat veniam minus","completed":false},
                       {"userId":2,"id":4,"title":"et porro tempora","completed":true}]"""
        val list = Json.decodeFromString<List<TodoDto>>(json)
        assertEquals(listOf(TodoDto(3, 1, "fugiat veniam minus", false), TodoDto(4, 2, "et porro tempora", true)), list)
        assertEquals("https://jsonplaceholder.typicode.com/", TodoApi.BASE_URL)
    }
}
