package com.example.vinculacion.data

import android.content.Context
import com.google.ai.client.generativeai.GenerativeModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [DRAFT] AI Service connection for Gemini API and OCR.
 * Edit API key and prompts here when connecting to production.
 */
object AiServiceDraft {

    // TODO: Replace with your actual Gemini API Key or load from BuildConfig/Local.properties
    private const val API_KEY_PLACEHOLDER = "AIzaSy_YOUR_API_KEY_HERE"
    private const val MODEL_NAME = "gemini-2.5-flash"

    /**
     * Draft function to explain a word using Gemini AI.
     */
    suspend fun explainWord(word: String, contextText: String): String = withContext(Dispatchers.IO) {
        try {
            // TODO: Uncomment once API key is provided
            /*
            val generativeModel = GenerativeModel(
                modelName = MODEL_NAME,
                apiKey = API_KEY_PLACEHOLDER
            )
            val prompt = "Explica de forma sencilla (apta para niños) qué significa '$word' en este contexto: '$contexto'."
            val response = generativeModel.generateContent(prompt)
            return@withContext response.text ?: "Explicación no disponible."
            */

            // Mock response for draft/demo mode
            return@withContext "Una decisión es $word cuando todas las personas están de acuerdo y van en la misma dirección."
        } catch (e: Exception) {
            "Error al conectar con la IA: ${e.localizedMessage}"
        }
    }

    /**
     * Draft function to simplify text for "Lectura Adaptada".
     */
    suspend fun simplifyText(originalText: String): String = withContext(Dispatchers.IO) {
        try {
            // TODO: Implement Gemini simplification call here
            return@withContext "En una reunión de Atenas, todas las personas estuvieron de acuerdo y votaron a favor de una nueva regla para convivir mejor."
        } catch (e: Exception) {
            originalText
        }
    }
}
