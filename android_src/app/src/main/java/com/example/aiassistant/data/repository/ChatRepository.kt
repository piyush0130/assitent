package com.example.aiassistant.data.repository

import com.example.aiassistant.data.local.dao.ChatDao
import com.example.aiassistant.data.local.entity.ChatMessage
import com.example.aiassistant.data.remote.api.GeminiApiService
import com.example.aiassistant.data.remote.model.Content
import com.example.aiassistant.data.remote.model.GeminiRequest
import com.example.aiassistant.data.remote.model.Part
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class ChatRepository(
    private val chatDao: ChatDao,
    private val apiService: GeminiApiService,
    private val apiKey: String
) {
    val messages: Flow<List<ChatMessage>> = chatDao.getAllMessages()

    suspend fun sendMessage(userMessage: String, history: List<ChatMessage>) {
        // 1. Save user message locally
        val userEntity = ChatMessage(role = "user", content = userMessage)
        chatDao.insertMessage(userEntity)

        // 2. Prepare API request with history
        val contents = mutableListOf<Content>()
        
        // Add System Prompt
        val systemPrompt = """
            You are a helpful Android AI Assistant. 
            You can perform these actions by outputting the exact commands below:
            - Call: [CALL: number]
            - Search Google: [SEARCH: query]
            - WhatsApp: [WHATSAPP: number|message]
            - Open App: [OPEN: package_name] (e.g., com.whatsapp)
            - Set Alarm: [ALARM: message|hour|minute]
            
            Example: "Call mom" -> "[CALL: 9876543210]" (if you know the number or ask for it).
            If you don't need a tool, just reply normally.
        """.trimIndent()
        
        contents.add(Content(role = "user", parts = listOf(Part(text = systemPrompt))))
        contents.add(Content(role = "model", parts = listOf(Part(text = "Understood. I am ready to help and execute commands."))))

        // Add history
        history.forEach {
            contents.add(Content(role = if (it.role == "model") "model" else "user", parts = listOf(Part(text = it.content))))
        }
        
        // Add current message
        contents.add(Content(role = "user", parts = listOf(Part(text = userMessage))))

        // 3. Call API
        try {
            val response = apiService.generateContent(
                apiKey = apiKey,
                request = GeminiRequest(contents = contents)
            )

            val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                ?: "Sorry, I didn't understand that."

            // 4. Save model response locally
            val modelEntity = ChatMessage(role = "model", content = responseText)
            chatDao.insertMessage(modelEntity)

        } catch (e: Exception) {
            e.printStackTrace()
            // Save error message
            val errorEntity = ChatMessage(role = "model", content = "Error: ${e.localizedMessage}")
            chatDao.insertMessage(errorEntity)
        }
    }
}
