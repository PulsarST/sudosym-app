package com.example.sudosym

import com.google.gson.annotations.SerializedName

data class UserDto(val id: String, val username: String,
                   @SerializedName("first_name") val firstName: String,
                   @SerializedName("second_name") val secondName: String,
                   val email: String)

data class RegisterRequest(val username: String,
                           @SerializedName("first_name") val firstName: String,
                           @SerializedName("second_name") val secondName: String,
                           val email: String, val password: String)

data class LoginRequest(val username: String, val password: String)
class LoginSessionDto(
    val id: String,
    @SerializedName("access_token") val accessToken: String?
)

data class CreateBotRequest(val username: String)
class OwnedBotDto(val id: String, val username: String, val token: String)
data class ChatDto(
    val id: String,
    val name: String,
    @SerializedName("bot_id") val botId: String? = null
)
data class CreateChatRequest(val name: String)
data class BotDto(val id: String, val username: String)

data class MessageDto(
    val id: String,
    @SerializedName("owner_id") val ownerId: String,
    @SerializedName("is_bot") val isBot: Boolean = false,
    @SerializedName("chat_id") val chatId: String,
    val content: String,
    @SerializedName("time_sended") val timeSended: String,
    @SerializedName("modified_time") val modifiedTime: String? = null
)
