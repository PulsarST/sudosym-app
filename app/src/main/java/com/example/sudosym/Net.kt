package com.example.sudosym

// Net.kt
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

interface Api {
    // Слэш в конце обязателен: роуты в FastAPI объявлены как "/"
    @GET("health")
    suspend fun health(): Response<okhttp3.ResponseBody>
    @POST("users/") suspend fun register(@Body r: RegisterRequest): UserDto
    @POST("users/login") suspend fun login(@Body r: LoginRequest): LoginSessionDto
    @GET("users/me/bots")
    suspend fun myBots(@Header("Authorization") authorization: String): List<OwnedBotDto>
    @POST("users/me/bots")
    suspend fun createBot(
        @Header("Authorization") authorization: String,
        @Body request: CreateBotRequest
    ): OwnedBotDto
    @GET("users/{id}") suspend fun user(@Path("id") id: String): UserDto
    @GET("users/{id}/chats")
    suspend fun myChats(
        @Path("id") id: String,
        @Header("Authorization") authorization: String?
    ): List<ChatDto>
    @POST("chats/") suspend fun createChat(@Body r: CreateChatRequest): ChatDto
    @POST("chats/{chatId}/users/{userId}")
    suspend fun addUser(@Path("chatId") chatId: String, @Path("userId") userId: String): Response<Unit>
    @GET("messages/chat/{chatId}")
    suspend fun history(
        @Path("chatId") chatId: String,
        @Query("limit") limit: Int,
        @Query("latest") latest: Boolean,
        @Query("after_time") afterTime: String?,
        @Query("after_id") afterId: String?,
        @Header("Authorization") authorization: String?
    ): List<MessageDto>
    @GET("bots/{id}") suspend fun bot(@Path("id") id: String): BotDto

    @GET("users/by-username/{username}")
    suspend fun userByUsername(@Path("username") username: String): UserDto
}

object Net {
    val baseUrl = BuildConfig.BACKEND_URL.toHttpUrl()
    val http = OkHttpClient.Builder()
        .proxy(java.net.Proxy.NO_PROXY)
        // Пинг держит WebSocket живым и помогает вовремя заметить разрыв
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    val api: Api by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(http)
            .addConverterFactory(GsonConverterFactory.create())
            .build().create(Api::class.java)
    }
}
