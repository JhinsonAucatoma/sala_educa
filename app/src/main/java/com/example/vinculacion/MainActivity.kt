package com.example.vinculacion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.example.vinculacion.data.SalaAiService
import com.example.vinculacion.data.SalaStrings
import com.example.vinculacion.data.WordContextExplanation
import com.example.vinculacion.ui.screens.*

/**
 * Estado compartido entre las pantallas del flujo de aprendizaje de SALA.
 */
data class SalaSharedState(
    val capturedParagraph: String,
    val selectedWord: String,
    val currentExplanation: WordContextExplanation?,
    val selectedLanguage: String,
    val autonomyProgress: Float,
    val onParagraphCaptured: (String) -> Unit,
    val onWordSelected: (String) -> Unit,
    val onLanguageSelected: (String) -> Unit,
    val onEvaluationCompleted: (correctAnswers: Int, totalQuestions: Int) -> Unit
)

val LocalSalaSharedState = compositionLocalOf<SalaSharedState> {
    error("LocalSalaSharedState no ha sido provisto.")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var currentScreen by remember { mutableStateOf("home") }
            var selectedLanguage by remember { mutableStateOf("Español") }
            var capturedParagraph by remember { mutableStateOf(SalaStrings.defaultParagraphFor("Español")) }
            var selectedWord by remember { mutableStateOf(SalaStrings.defaultWordFor("Español")) }
            var currentExplanation by remember { mutableStateOf<WordContextExplanation?>(null) }
            var autonomyProgress by remember { mutableFloatStateOf(0.65f) }

            // Actualiza automáticamente la explicación contextual cuando cambia el párrafo,
            // la palabra seleccionada o el idioma, con protección try-catch.
            LaunchedEffect(capturedParagraph, selectedWord, selectedLanguage) {
                currentExplanation = try {
                    SalaAiService.explainWordInContext(
                        word = selectedWord,
                        paragraph = capturedParagraph,
                        language = selectedLanguage
                    )
                } catch (_: Exception) {
                    null
                }
            }

            val sharedState = remember(
                capturedParagraph,
                selectedWord,
                currentExplanation,
                selectedLanguage,
                autonomyProgress
            ) {
                SalaSharedState(
                    capturedParagraph = capturedParagraph,
                    selectedWord = selectedWord,
                    currentExplanation = currentExplanation,
                    selectedLanguage = selectedLanguage,
                    autonomyProgress = autonomyProgress,
                    onParagraphCaptured = { newParagraph ->
                        val cleaned = newParagraph.trim()
                        if (cleaned.isNotEmpty()) {
                            capturedParagraph = cleaned
                            val matchingSample = SalaStrings.forLanguage(selectedLanguage)
                                .sampleParagraphs
                                .firstOrNull { it.text.trim() == cleaned }
                            selectedWord = matchingSample?.highlightWord ?: cleaned
                                .split(Regex("\\s+"))
                                .map { SalaAiService.cleanWord(it) }
                                .firstOrNull { it.length >= 4 }
                                ?: SalaStrings.defaultWordFor(selectedLanguage)
                        }
                    },
                    onWordSelected = { newWord ->
                        val cleaned = SalaAiService.cleanWord(newWord)
                        if (cleaned.isNotEmpty()) {
                            selectedWord = cleaned
                        }
                    },
                    onLanguageSelected = { newLanguage ->
                        if (newLanguage.isNotBlank()) {
                            val wasSample = SalaStrings.isBuiltInSample(capturedParagraph)
                            selectedLanguage = newLanguage
                            if (wasSample) {
                                capturedParagraph = SalaStrings.defaultParagraphFor(newLanguage)
                                selectedWord = SalaStrings.defaultWordFor(newLanguage)
                            }
                        }
                    },
                    onEvaluationCompleted = { correctAnswers, totalQuestions ->
                        if (totalQuestions > 0) {
                            val scoreRatio = correctAnswers.toFloat() / totalQuestions.toFloat()
                            val delta = if (scoreRatio >= 0.6f) 0.08f else 0.03f
                            autonomyProgress = (autonomyProgress + delta).coerceIn(0.15f, 1.0f)
                        }
                    }
                )
            }

            CompositionLocalProvider(LocalSalaSharedState provides sharedState) {
                when (currentScreen) {
                    "home" -> HomeScreen(
                        onNavigateToScanner = { currentScreen = "scanner" },
                        onNavigateToAssistedReading = { currentScreen = "reading" }
                    )
                    "scanner" -> ScannerScreen(
                        onNavigateBack = { currentScreen = "home" },
                        onConfirmScan = { currentScreen = "reading" }
                    )
                    "reading" -> AssistedReadingScreen(
                        onNavigateBack = { currentScreen = "home" },
                        onNavigateToGlossary = { currentScreen = "glossary" }
                    )
                    "glossary" -> VisualGlossaryScreen(
                        onNavigateBack = { currentScreen = "reading" },
                        onNavigateToEvaluation = { currentScreen = "evaluation" }
                    )
                    "evaluation" -> EvaluationScreen(
                        onNavigateBack = { currentScreen = "glossary" },
                        onNavigateHome = { currentScreen = "home" }
                    )
                }
            }
        }
    }
}
