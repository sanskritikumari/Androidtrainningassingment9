package com.example.taskflow.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * CONCEPT: Retrofit REST client + kotlinx.serialization DTO.
 * Uses the free public test API https://jsonplaceholder.typicode.com/todos
 */
interface TodoApi {
    @GET("todos")
    suspend fun getTodos(@Query("_limit") limit: Int = 10): List<TodoDto>

    companion object {
        const val BASE_URL = "https://jsonplaceholder.typicode.com/"
    }
}

@Serializable
data class TodoDto(
    val id: Long,
    val userId: Long,
    val title: String,
    val completed: Boolean
)
