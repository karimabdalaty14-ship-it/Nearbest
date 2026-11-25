package com.example.data.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

/**
 * Firebase AI Logic integration for Nearbest Assistant.
 * Uses Gemini 3.8 Flash via App Check (no API key required).
 */
class NearbestAiRepository {

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "You are the official Nearbest local discovery and trust advisor. " +
                        "Help users discover trusted local businesses, understand how Bayesian rating works, " +
                        "compare two places objectively using verified buyer reviews, and explain Nearbest's " +
                        "purchase-verification rules (single-use invoice or owner QR token). " +
                        "Never invent fake shops, fake scores, or unverified claims. " +
                        "Respond concisely in the same language the user writes in (Arabic, English, etc.)."
                )
            }
        )
    }

    fun streamAssistantReply(
        history: List<Pair<String, String>>,
        userMessage: String,
        placesContextSummary: String
    ): Flow<String> = flow {
        val chatHistory = history.map { (role, text) ->
            content(role) { text(text) }
        }
        val chat = model.startChat(history = chatHistory)
        val prompt = buildString {
            if (placesContextSummary.isNotBlank()) {
                appendLine("Current live Nearbest listings context:")
                appendLine(placesContextSummary)
                appendLine()
            }
            append(userMessage)
        }

        withTimeout(60_000L) {
            chat.sendMessageStream(prompt).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    emit(part)
                }
            }
        }
    }
}
