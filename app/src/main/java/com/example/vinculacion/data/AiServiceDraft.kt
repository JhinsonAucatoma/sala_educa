package com.example.vinculacion.data

import com.google.ai.client.generativeai.GenerativeModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * Tipos de escena visual para dibujar gráficos contrastantes en Compose/Canvas.
 */
enum class VisualSceneType {
    UNANIMOUS_GROUP,
    DIVIDED_GROUP,
    ASSEMBLY_MEETING,
    SOLO_PERSON,
    LAW_RULES_ORDER,
    CHAOS_NO_RULES,
    HARMONY_COEXISTENCE,
    CONFLICT_ARGUMENT,
    VOTE_BALLOT,
    NO_PARTICIPATION,
    CITIZEN_COMMUNITY,
    ISOLATED_INDIVIDUAL,
    HISTORIC_CITY,
    MODERN_UNKNOWN,
    POSITIVE_EXAMPLE,
    NEGATIVE_EXAMPLE
}

/**
 * Explicación contextual detallada de una palabra dentro de un párrafo capturado.
 */
data class WordContextExplanation(
    val word: String,
    val exactSentence: String,
    val simpleDefinition: String,
    val contextualMeaning: String,
    val exampleSentence: String,
    val memoryTip: String,
    val ttsScript: String,
    val synonyms: List<String> = emptyList(),
    val language: String = "Español",
    val isFromGemini: Boolean = false
)

/**
 * Escenario individual dentro de un contraste visual ("SÍ cumple" vs "NO cumple").
 */
data class VisualContrastScenario(
    val badge: String,
    val title: String,
    val subtitle: String,
    val visualDescription: String,
    val sceneType: VisualSceneType,
    val keyElements: List<String> = emptyList()
)

/**
 * Par de escenarios contrastantes para reforzar la comprensión visual del glosario.
 */
data class VisualContrastData(
    val word: String,
    val title: String,
    val summary: String,
    val positiveScenario: VisualContrastScenario,
    val negativeScenario: VisualContrastScenario,
    val memoryTip: String,
    val ttsContrastScript: String,
    val isFromGemini: Boolean = false
)

/**
 * Opción visual seleccionable dentro de una pregunta de evaluación.
 */
data class EvaluationVisualOption(
    val id: String,
    val label: String,
    val caption: String,
    val visualDescription: String,
    val sceneType: VisualSceneType,
    val isCorrect: Boolean
)

/**
 * Pregunta multimodal ligada a una palabra seleccionada del párrafo.
 */
data class EvaluationQuestion(
    val id: Int,
    val word: String,
    val prompt: String,
    val contextHint: String,
    val visualOptions: List<EvaluationVisualOption>,
    val responseSuggestions: List<String>,
    val expectedKeywords: List<String>,
    val ttsQuestionScript: String,
    val feedbackCorrect: String,
    val feedbackNeedsReview: String
)

/**
 * Resultado de evaluar la selección visual y la respuesta escrita o hablada del estudiante.
 */
data class EvaluationFeedback(
    val isCorrect: Boolean,
    val imageCorrect: Boolean,
    val explanationQuality: String,
    val message: String,
    val ttsFeedback: String
)

/**
 * Servicio principal de IA y comprensión contextual de SALA.
 * Soporta Gemini API cuando se configura una API Key válida y cuenta con un motor
 * contextual offline inteligente en 4 idiomas (ES/EN/PT/IT) para cualquier párrafo y palabra.
 */
object SalaAiService {

    const val DEFAULT_PARAGRAPH =
        "Durante la asamblea ciudadana de Atenas, todos los miembros votaron de forma unánime a favor de la nueva ley de convivencia."
    const val DEFAULT_WORD = "unánime"

    private const val MODEL_NAME = "gemini-2.5-flash"
    private val DIACRITICS_REGEX = Regex("\\p{Mn}+")

    @Volatile
    var geminiApiKey: String = ""

    fun isGeminiConfigured(): Boolean {
        val key = geminiApiKey.trim()
        return key.isNotEmpty() && !key.startsWith("AIzaSy_YOUR")
    }

    /**
     * Limpia signos de puntuación alrededor de una palabra pulsada.
     */
    fun cleanWord(raw: String): String {
        return raw.trim().trim { ch -> !ch.isLetterOrDigit() && ch != '-' }
    }

    /**
     * Extrae la oración exacta del párrafo donde aparece la palabra seleccionada.
     */
    fun extractSentenceWithWord(word: String, paragraph: String): String {
        return try {
            val trimmedParagraph = paragraph.trim()
            if (trimmedParagraph.isEmpty()) return ""
            val targetNorm = normalizeKey(word)
            if (targetNorm.isEmpty()) return trimmedParagraph

            val sentences = trimmedParagraph
                .split(Regex("(?<=[.!?])\\s+|\\n+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val exactMatch = sentences.firstOrNull { sentence ->
                sentence.split(Regex("\\s+")).any { token ->
                    normalizeKey(token) == targetNorm
                }
            }
            if (exactMatch != null) return exactMatch

            val partialMatch = sentences.firstOrNull { sentence ->
                normalizeKey(sentence).contains(targetNorm)
            }
            partialMatch ?: trimmedParagraph
        } catch (_: Exception) {
            paragraph.trim()
        }
    }

    /**
     * Explica a detalle una palabra según el contexto exacto del párrafo y genera
     * un guion claro para lectura en voz alta (TTS).
     */
    suspend fun explainWordInContext(
        word: String,
        paragraph: String,
        language: String = "Español"
    ): WordContextExplanation = withContext(Dispatchers.IO) {
        val safeWord = cleanWord(word).ifEmpty { SalaStrings.defaultWordFor(language) }
        val safeParagraph = paragraph.trim().ifEmpty { SalaStrings.defaultParagraphFor(language) }
        val exactSentence = extractSentenceWithWord(safeWord, safeParagraph)

        if (isGeminiConfigured()) {
            try {
                val prompt = buildString {
                    append("Act as an inclusive school reading tutor. ")
                    append("Reply ONLY with valid JSON in language '$language'. ")
                    append("Explain the word '$safeWord' in this paragraph: \"$safeParagraph\". ")
                    append("Exact sentence: \"$exactSentence\". ")
                    append("Required JSON: {")
                    append("\"simpleDefinition\":\"clear kid-friendly definition\",")
                    append("\"contextualMeaning\":\"what this word means inside that exact sentence\",")
                    append("\"exampleSentence\":\"everyday school example using the word\",")
                    append("\"memoryTip\":\"short memory tip\",")
                    append("\"ttsScript\":\"warm 3-sentence narration script to read aloud\",")
                    append("\"synonyms\":[\"syn1\",\"syn2\"]}")
                }
                val rawResponse = generateWithGemini(prompt)
                val json = rawResponse?.let { extractJsonObject(it) }
                if (json != null) {
                    val fb = buildFallbackExplanation(safeWord, exactSentence, language)
                    return@withContext WordContextExplanation(
                        word = safeWord,
                        exactSentence = exactSentence,
                        simpleDefinition = json.optString("simpleDefinition").ifBlank { fb.simpleDefinition },
                        contextualMeaning = json.optString("contextualMeaning").ifBlank { fb.contextualMeaning },
                        exampleSentence = json.optString("exampleSentence").ifBlank { fb.exampleSentence },
                        memoryTip = json.optString("memoryTip").ifBlank { fb.memoryTip },
                        ttsScript = json.optString("ttsScript").ifBlank { fb.ttsScript },
                        synonyms = json.optJSONArray("synonyms").toStringList(),
                        language = language,
                        isFromGemini = true
                    )
                }
            } catch (_: Exception) {
                // Fallback automático
            }
        }

        try {
            buildFallbackExplanation(safeWord, exactSentence, language)
        } catch (_: Exception) {
            WordContextExplanation(
                word = safeWord,
                exactSentence = exactSentence,
                simpleDefinition = safeWord,
                contextualMeaning = exactSentence,
                exampleSentence = exactSentence,
                memoryTip = safeWord,
                ttsScript = "$safeWord. $exactSentence",
                language = language,
                isFromGemini = false
            )
        }
    }

    /**
     * Genera escenarios contrastantes ("SÍ cumple" vs "NO cumple") con descripciones
     * visuales detalladas para representar la palabra gráficamente.
     */
    suspend fun generateVisualContrast(
        word: String,
        paragraph: String,
        language: String = "Español"
    ): VisualContrastData = withContext(Dispatchers.IO) {
        val safeWord = cleanWord(word).ifEmpty { SalaStrings.defaultWordFor(language) }
        val safeParagraph = paragraph.trim().ifEmpty { SalaStrings.defaultParagraphFor(language) }
        val exactSentence = extractSentenceWithWord(safeWord, safeParagraph)
        val fallback = try {
            buildFallbackContrast(safeWord, exactSentence, language)
        } catch (_: Exception) {
            buildGenericContrast(safeWord, exactSentence, language)
        }

        if (isGeminiConfigured()) {
            try {
                val prompt = buildString {
                    append("You are a visual learning designer for students. ")
                    append("Reply ONLY with valid JSON in language '$language'. ")
                    append("Create a visual contrast between a scene that DOES match '$safeWord' ")
                    append("and one that DOES NOT, based on: \"$safeParagraph\". ")
                    append("Required JSON: {")
                    append("\"summary\":\"1-sentence summary\",")
                    append("\"positiveTitle\":\"short positive scene title\",")
                    append("\"positiveSubtitle\":\"short contrast note\",")
                    append("\"positiveVisualDescription\":\"concrete visual description\",")
                    append("\"negativeTitle\":\"short negative scene title\",")
                    append("\"negativeSubtitle\":\"short contrast note\",")
                    append("\"negativeVisualDescription\":\"concrete opposite visual description\",")
                    append("\"memoryTip\":\"visual memory tip\"}")
                }
                val rawResponse = generateWithGemini(prompt)
                val json = rawResponse?.let { extractJsonObject(it) }
                if (json != null) {
                    val summary = json.optString("summary").ifBlank { fallback.summary }
                    val positiveTitle = json.optString("positiveTitle").ifBlank { fallback.positiveScenario.title }
                    val negativeTitle = json.optString("negativeTitle").ifBlank { fallback.negativeScenario.title }
                    val memoryTip = json.optString("memoryTip").ifBlank { fallback.memoryTip }
                    return@withContext fallback.copy(
                        summary = summary,
                        positiveScenario = fallback.positiveScenario.copy(
                            title = positiveTitle,
                            subtitle = json.optString("positiveSubtitle").ifBlank { fallback.positiveScenario.subtitle },
                            visualDescription = json.optString("positiveVisualDescription")
                                .ifBlank { fallback.positiveScenario.visualDescription }
                        ),
                        negativeScenario = fallback.negativeScenario.copy(
                            title = negativeTitle,
                            subtitle = json.optString("negativeSubtitle").ifBlank { fallback.negativeScenario.subtitle },
                            visualDescription = json.optString("negativeVisualDescription")
                                .ifBlank { fallback.negativeScenario.visualDescription }
                        ),
                        memoryTip = memoryTip,
                        ttsContrastScript = "$summary $positiveTitle. $negativeTitle. $memoryTip",
                        isFromGemini = true
                    )
                }
            } catch (_: Exception) {
                // Fallback automático
            }
        }

        fallback
    }

    /**
     * Genera al menos 3 preguntas distintas sobre la palabra seleccionada en el párrafo,
     * permitiendo girar/cambiar de pregunta, cada una con 2 opciones visuales contrastantes
     * y sugerencias de respuesta.
     */
    suspend fun generateQuestionsForWord(
        word: String,
        paragraph: String,
        language: String = "Español"
    ): List<EvaluationQuestion> = withContext(Dispatchers.IO) {
        val safeWord = cleanWord(word).ifEmpty { SalaStrings.defaultWordFor(language) }
        val safeParagraph = paragraph.trim().ifEmpty { SalaStrings.defaultParagraphFor(language) }
        val exactSentence = extractSentenceWithWord(safeWord, safeParagraph)
        val contrast = try {
            buildFallbackContrast(safeWord, exactSentence, language)
        } catch (_: Exception) {
            buildGenericContrast(safeWord, exactSentence, language)
        }
        val fallbackQuestions = buildFallbackQuestions(safeWord, exactSentence, contrast, language)

        if (isGeminiConfigured()) {
            try {
                val prompt = buildString {
                    append("Create 3 distinct school questions in '$language' about the word '$safeWord' ")
                    append("from the paragraph: \"$safeParagraph\". ")
                    append("Reply ONLY with a JSON Array of 3 objects: ")
                    append("[{\"prompt\":\"question\",\"contextHint\":\"short hint\",")
                    append("\"suggestions\":[\"s1\",\"s2\",\"s3\"],\"keywords\":[\"k1\",\"k2\"]}]")
                }
                val rawResponse = generateWithGemini(prompt)
                val array = rawResponse?.let { extractJsonArray(it) }
                if (array != null && array.length() >= 3) {
                    val generated = mutableListOf<EvaluationQuestion>()
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val base = fallbackQuestions[index % fallbackQuestions.size]
                        val qPrompt = item.optString("prompt").ifBlank { base.prompt }
                        generated.add(
                            base.copy(
                                id = index + 1,
                                prompt = qPrompt,
                                contextHint = item.optString("contextHint").ifBlank { base.contextHint },
                                responseSuggestions = item.optJSONArray("suggestions").toStringList()
                                    .ifEmpty { base.responseSuggestions },
                                expectedKeywords = item.optJSONArray("keywords").toStringList()
                                    .ifEmpty { base.expectedKeywords },
                                ttsQuestionScript = qPrompt
                            )
                        )
                    }
                    if (generated.size >= 3) return@withContext generated
                }
            } catch (_: Exception) {
                // Fallback automático
            }
        }

        fallbackQuestions
    }

    /**
     * Simplifica un párrafo completo para la tarjeta de "Lectura Adaptada".
     */
    suspend fun simplifyText(
        originalText: String,
        language: String = "Español"
    ): String = withContext(Dispatchers.IO) {
        val safeText = originalText.trim().ifEmpty { SalaStrings.defaultParagraphFor(language) }

        if (isGeminiConfigured()) {
            try {
                val prompt = "Rewrite this text in a brief, simple, kid-friendly version in '$language'. " +
                    "Reply with only the simplified text:\n\"$safeText\""
                val response = generateWithGemini(prompt)?.trim()
                if (!response.isNullOrBlank()) return@withContext response
            } catch (_: Exception) {
                // Fallback automático
            }
        }

        val norm = normalizeKey(safeText)
        val lang = SalaStrings.languageCode(language)

        if ((norm.contains("atenas") || norm.contains("athens") || norm.contains("atene")) &&
            (norm.contains("unanime") || norm.contains("unanimously"))
        ) {
            return@withContext when (lang) {
                "en" -> "In a meeting in Athens, everyone agreed and voted together in favor of a new rule to live better together."
                "pt" -> "Em uma reunião em Atenas, todas as pessoas concordaram e votaram a favor de uma nova regra para conviver melhor."
                "it" -> "In una riunione ad Atene, tutte le persone sono state d'accordo e hanno votato a favore di una nuova regola per convivere meglio."
                else -> "En una reunión de Atenas, todas las personas estuvieron de acuerdo y votaron a favor de una nueva regla para convivir mejor."
            }
        }

        val prefix = when (lang) {
            "en" -> "Main idea: "
            "pt" -> "Ideia principal: "
            "it" -> "Idea principale: "
            else -> "Idea principal: "
        }
        "$prefix$safeText"
    }

    /**
     * Evalúa la combinación de imagen seleccionada + explicación escrita/hablada del estudiante.
     */
    suspend fun evaluateStudentAnswer(
        question: EvaluationQuestion,
        selectedOptionId: String?,
        answerText: String,
        language: String = "Español"
    ): EvaluationFeedback = withContext(Dispatchers.IO) {
        val lang = SalaStrings.languageCode(language)
        val selectedOption = question.visualOptions.firstOrNull { it.id == selectedOptionId }
        val imageCorrect = selectedOption?.isCorrect == true
        val cleanedAnswer = answerText.trim()
        val normalizedAnswer = normalizeKey(cleanedAnswer)

        val matchedKeywords = question.expectedKeywords.count { keyword ->
            normalizedAnswer.contains(normalizeKey(keyword))
        }
        val hasMeaningfulText = cleanedAnswer.length >= 6
        val explanationSolid = matchedKeywords >= 1 || cleanedAnswer.split(Regex("\\s+")).size >= 4

        when {
            selectedOption == null -> when (lang) {
                "en" -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "Select image",
                    message = "First select one of the two contrasting images to answer.",
                    ttsFeedback = "First tap one of the two images to choose the matching scene."
                )
                "pt" -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "Falta imagem",
                    message = "Primeiro selecione uma das duas imagens contrastantes para responder.",
                    ttsFeedback = "Primeiro toque em uma das duas imagens para escolher a cena correta."
                )
                "it" -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "Manca immagine",
                    message = "Prima seleziona una delle due immagini a contrasto per rispondere.",
                    ttsFeedback = "Prima tocca una delle due immagini per scegliere la scena corretta."
                )
                else -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "Falta imagen",
                    message = "Primero selecciona una de las dos imágenes contrastantes para responder.",
                    ttsFeedback = "Primero toca una de las dos imágenes para elegir la escena que corresponde."
                )
            }

            imageCorrect && hasMeaningfulText && explanationSolid -> when (lang) {
                "en" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Excellent",
                    message = "${question.feedbackCorrect} Your explanation connects the scene well with “${question.word}”.",
                    ttsFeedback = "Excellent work! ${question.feedbackCorrect}"
                )
                "pt" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Excelente",
                    message = "${question.feedbackCorrect} Sua explicação conecta muito bem a cena com «${question.word}».",
                    ttsFeedback = "Excelente trabalho! ${question.feedbackCorrect}"
                )
                "it" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Eccellente",
                    message = "${question.feedbackCorrect} La tua spiegazione collega bene la scena con «${question.word}».",
                    ttsFeedback = "Ottimo lavoro! ${question.feedbackCorrect}"
                )
                else -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Excelente",
                    message = "${question.feedbackCorrect} Tu explicación conecta muy bien la escena con «${question.word}».",
                    ttsFeedback = "¡Excelente trabajo! ${question.feedbackCorrect}"
                )
            }

            imageCorrect && !hasMeaningfulText -> when (lang) {
                "en" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Correct image",
                    message = "You picked the right image! You can also add a short explanation by voice, typing, or suggestion.",
                    ttsFeedback = "Well done! You picked the correct image."
                )
                "pt" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Imagem correta",
                    message = "Você escolheu a imagem correta! Você pode adicionar uma breve explicação por voz, texto ou sugestão.",
                    ttsFeedback = "Muito bem! Você escolheu a imagem correta."
                )
                "it" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Immagine corretta",
                    message = "Hai scelto l'immagine giusta! Puoi anche aggiungere una breve spiegazione a voce, testo o suggerimento.",
                    ttsFeedback = "Molto bene! Hai scelto l'immagine corretta."
                )
                else -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Imagen correcta",
                    message = "Elegiste la imagen correcta. Puedes agregar una breve explicación usando voz, texto o una sugerencia.",
                    ttsFeedback = "¡Muy bien! Elegiste la imagen correcta."
                )
            }

            imageCorrect -> when (lang) {
                "en" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Good",
                    message = "${question.feedbackCorrect} Nice start on your explanation.",
                    ttsFeedback = "Good job! ${question.feedbackCorrect}"
                )
                "pt" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Boa",
                    message = "${question.feedbackCorrect} Bom começo na sua explicação.",
                    ttsFeedback = "Bom trabalho! ${question.feedbackCorrect}"
                )
                "it" -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Buona",
                    message = "${question.feedbackCorrect} Buon inizio nella tua spiegazione.",
                    ttsFeedback = "Ben fatto! ${question.feedbackCorrect}"
                )
                else -> EvaluationFeedback(
                    isCorrect = true,
                    imageCorrect = true,
                    explanationQuality = "Buena",
                    message = "${question.feedbackCorrect} Buen inicio en tu explicación.",
                    ttsFeedback = "¡Bien hecho! ${question.feedbackCorrect}"
                )
            }

            else -> when (lang) {
                "en" -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "In progress",
                    message = question.feedbackNeedsReview,
                    ttsFeedback = "Nice try. ${question.feedbackNeedsReview}"
                )
                "pt" -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "Em progresso",
                    message = question.feedbackNeedsReview,
                    ttsFeedback = "Boa tentativa. ${question.feedbackNeedsReview}"
                )
                "it" -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "In corso",
                    message = question.feedbackNeedsReview,
                    ttsFeedback = "Buon tentativo. ${question.feedbackNeedsReview}"
                )
                else -> EvaluationFeedback(
                    isCorrect = false,
                    imageCorrect = false,
                    explanationQuality = "En proceso",
                    message = question.feedbackNeedsReview,
                    ttsFeedback = "Buen intento. ${question.feedbackNeedsReview}"
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Motor contextual integrado multilingüe (ES / EN / PT / IT)
    // -------------------------------------------------------------------------

    private data class ConceptSpec(
        val positiveScene: VisualSceneType,
        val negativeScene: VisualSceneType,
        val es: ConceptTexts,
        val en: ConceptTexts,
        val pt: ConceptTexts,
        val it: ConceptTexts,
        val keywords: List<String>
    ) {
        fun forLang(langCode: String): ConceptTexts = when (langCode) {
            "en" -> en
            "pt" -> pt
            "it" -> it
            else -> es
        }
    }

    private data class ConceptTexts(
        val simpleDefinition: String,
        val contextualTemplate: String,
        val exampleSentence: String,
        val memoryTip: String,
        val positiveBadge: String,
        val positiveTitle: String,
        val positiveSubtitle: String,
        val positiveVisualDescription: String,
        val negativeBadge: String,
        val negativeTitle: String,
        val negativeSubtitle: String,
        val negativeVisualDescription: String
    )

    private val unanimousConcept = ConceptSpec(
        positiveScene = VisualSceneType.UNANIMOUS_GROUP,
        negativeScene = VisualSceneType.DIVIDED_GROUP,
        es = ConceptTexts(
            simpleDefinition = "Significa que todas las personas de un grupo están totalmente de acuerdo, sin que nadie vote diferente.",
            contextualTemplate = "En esta oración indica que todos los asistentes decidieron exactamente lo mismo a favor de la propuesta.",
            exampleSentence = "El curso eligió de forma unánime jugar fútbol en el recreo porque nadie propuso otra opción.",
            memoryTip = "“Unánime” empieza parecido a “uno”: muchas personas formando una sola decisión.",
            positiveBadge = "SÍ ES UNÁNIME",
            positiveTitle = "Todos votan igual",
            positiveSubtitle = "5 de acuerdo · 0 en desacuerdo",
            positiveVisualDescription = "Cinco personas levantan la mano al mismo tiempo mostrando acuerdo total.",
            negativeBadge = "NO ES UNÁNIME",
            negativeTitle = "Opiniones divididas",
            negativeSubtitle = "2 a favor · 3 en contra",
            negativeVisualDescription = "Dos personas levantan la mano a favor y tres muestran desacuerdo."
        ),
        en = ConceptTexts(
            simpleDefinition = "It means everyone in a group completely agrees, with nobody voting differently.",
            contextualTemplate = "In this sentence, it shows that all participants made the exact same choice in favor of the proposal.",
            exampleSentence = "The class unanimously chose to play soccer at recess because everyone agreed.",
            memoryTip = "“Unanimous” starts like “uni” (one): many people forming one single decision.",
            positiveBadge = "YES · UNANIMOUS",
            positiveTitle = "Everyone votes the same",
            positiveSubtitle = "5 agree · 0 disagree",
            positiveVisualDescription = "Five people raise their hands at the same time showing complete agreement.",
            negativeBadge = "NOT UNANIMOUS",
            negativeTitle = "Divided opinions",
            negativeSubtitle = "2 in favor · 3 against",
            negativeVisualDescription = "Two people raise their hands in favor while three show disagreement."
        ),
        pt = ConceptTexts(
            simpleDefinition = "Significa que todas as pessoas de um grupo estão totalmente de acordo, sem ninguém votar diferente.",
            contextualTemplate = "Nesta frase indica que todos os participantes decidiram exatamente o mesmo a favor da proposta.",
            exampleSentence = "A turma escolheu de forma unânime jogar futebol no recreio porque todos concordaram.",
            memoryTip = "“Unânime” lembra “um”: várias pessoas formando uma única decisão.",
            positiveBadge = "SIM · UNÂNIME",
            positiveTitle = "Todos votam igual",
            positiveSubtitle = "5 a favor · 0 contra",
            positiveVisualDescription = "Cinco pessoas levantam a mão ao mesmo tempo mostrando acordo total.",
            negativeBadge = "NÃO É UNÂNIME",
            negativeTitle = "Opiniões divididas",
            negativeSubtitle = "2 a favor · 3 contra",
            negativeVisualDescription = "Duas pessoas levantam a mão a favor e três mostram desacordo."
        ),
        it = ConceptTexts(
            simpleDefinition = "Significa che tutte le persone di un gruppo sono completamente d'accordo, senza voti contrari.",
            contextualTemplate = "In questa frase indica che tutti i partecipanti hanno scelto esattamente la stessa cosa.",
            exampleSentence = "La classe ha deciso in modo unanime di fare la gita al museo perché tutti erano d'accordo.",
            memoryTip = "“Unanime” inizia come “uno”: tante persone che formano una sola decisione.",
            positiveBadge = "SÌ · UNANIME",
            positiveTitle = "Tutti votano uguale",
            positiveSubtitle = "5 d'accordo · 0 contrari",
            positiveVisualDescription = "Cinque persone alzano la mano insieme mostrando pieno accordo.",
            negativeBadge = "NON UNANIME",
            negativeTitle = "Opinioni divise",
            negativeSubtitle = "2 a favore · 3 contrari",
            negativeVisualDescription = "Due persone alzano la mano a favore mentre tre non sono d'accordo."
        ),
        keywords = listOf("todos", "acuerdo", "igual", "everyone", "agree", "same", "all", "tutti", "accordo", "concord")
    )

    private val assemblyConcept = ConceptSpec(
        positiveScene = VisualSceneType.ASSEMBLY_MEETING,
        negativeScene = VisualSceneType.SOLO_PERSON,
        es = ConceptTexts(
            simpleDefinition = "Es una reunión donde las personas de una comunidad se juntan para conversar y tomar decisiones.",
            contextualTemplate = "Señala el espacio de encuentro donde las personas dialogaron para votar una norma.",
            exampleSentence = "En la asamblea escolar decidimos cómo cuidar el patio del colegio.",
            memoryTip = "Piensa en un grupo reunido alrededor de un espacio común decidiendo juntos.",
            positiveBadge = "SÍ ES ASAMBLEA",
            positiveTitle = "Reunión participativa",
            positiveSubtitle = "Todos escuchan y opinan",
            positiveVisualDescription = "Varias personas reunidas conversando y levantando la mano para participar.",
            negativeBadge = "NO ES ASAMBLEA",
            negativeTitle = "Decisión en solitario",
            negativeSubtitle = "Una persona sin consultar",
            negativeVisualDescription = "Una sola persona aislada decide sin reunirse ni escuchar al grupo."
        ),
        en = ConceptTexts(
            simpleDefinition = "A gathering where members of a community meet to discuss ideas and make decisions together.",
            contextualTemplate = "It refers to the meeting space where citizens came together to vote on a shared rule.",
            exampleSentence = "At the school assembly we decided how to take care of the playground.",
            memoryTip = "Picture a circle of people talking and deciding together.",
            positiveBadge = "YES · ASSEMBLY",
            positiveTitle = "Group meeting",
            positiveSubtitle = "Everyone listens and speaks",
            positiveVisualDescription = "Several people gathered around a table sharing ideas and participating.",
            negativeBadge = "NOT AN ASSEMBLY",
            negativeTitle = "Deciding alone",
            negativeSubtitle = "One person without asking",
            negativeVisualDescription = "One isolated person making a decision without meeting the rest of the group."
        ),
        pt = ConceptTexts(
            simpleDefinition = "É uma reunião em que as pessoas de uma comunidade se juntam para conversar e decidir juntas.",
            contextualTemplate = "Mostra o encontro onde os participantes dialogaram para votar uma regra comum.",
            exampleSentence = "Na assembleia escolar decidimos como cuidar do pátio da escola.",
            memoryTip = "Imagine várias pessoas reunidas conversando e decidindo juntas.",
            positiveBadge = "SIM · ASSEMBLEIA",
            positiveTitle = "Reunião participativa",
            positiveSubtitle = "Todos ouvem e opinam",
            positiveVisualDescription = "Várias pessoas reunidas ao redor de um espaço comum conversando juntas.",
            negativeBadge = "NÃO É ASSEMBLEIA",
            negativeTitle = "Decisão sozinha",
            negativeSubtitle = "Uma pessoa sem consultar",
            negativeVisualDescription = "Uma única pessoa isolada decidindo sem ouvir o restante do grupo."
        ),
        it = ConceptTexts(
            simpleDefinition = "È una riunione in cui le persone di una comunità si incontrano per discutere e decidere insieme.",
            contextualTemplate = "Indica l'incontro in cui i partecipanti hanno dialogato per votare una regola comune.",
            exampleSentence = "Nell'assemblea scolastica abbiamo deciso come tenere pulito il cortile.",
            memoryTip = "Pensa a un gruppo di persone riunite che ascoltano e decidono insieme.",
            positiveBadge = "SÌ · ASSEMBLEA",
            positiveTitle = "Riunione partecipativa",
            positiveSubtitle = "Tutti ascoltano e parlano",
            positiveVisualDescription = "Più persone riunite intorno a un tavolo che dialogano e partecipano.",
            negativeBadge = "NON ASSEMBLEA",
            negativeTitle = "Decisione da soli",
            negativeSubtitle = "Una persona senza chiedere",
            negativeVisualDescription = "Una sola persona isolata che decide senza confrontarsi con il gruppo."
        ),
        keywords = listOf("reunion", "grupo", "juntos", "meeting", "together", "group", "riunione", "insieme")
    )

    private val lawConcept = ConceptSpec(
        positiveScene = VisualSceneType.LAW_RULES_ORDER,
        negativeScene = VisualSceneType.CHAOS_NO_RULES,
        es = ConceptTexts(
            simpleDefinition = "Es una norma o regla oficial creada para organizar la sociedad y proteger a todas las personas.",
            contextualTemplate = "Representa la regla aprobada por la comunidad para vivir con orden y respeto.",
            exampleSentence = "La ley de tránsito indica que debemos detenernos cuando el semáforo está en rojo.",
            memoryTip = "Una ley es como las reglas de un juego: ayudan a que todos participen de forma justa.",
            positiveBadge = "SÍ ES UNA LEY",
            positiveTitle = "Reglas claras y justas",
            positiveSubtitle = "Orden y equilibrio",
            positiveVisualDescription = "Una balanza equilibrada junto a un documento con normas claras.",
            negativeBadge = "SIN LEY",
            negativeTitle = "Desorden sin reglas",
            negativeSubtitle = "Sin acuerdos ni equilibrio",
            negativeVisualDescription = "Una balanza inclinada y señales cruzadas que muestran desorden."
        ),
        en = ConceptTexts(
            simpleDefinition = "An official rule created to organize society and protect everyone fairly.",
            contextualTemplate = "It represents the shared rule approved so the community can live with order and respect.",
            exampleSentence = "Traffic law says we must stop when the traffic light turns red.",
            memoryTip = "A law is like game rules: it keeps everything fair and balanced.",
            positiveBadge = "YES · LAW",
            positiveTitle = "Clear and fair rules",
            positiveSubtitle = "Order and balance",
            positiveVisualDescription = "A balanced justice scale next to a neat document with clear rules.",
            negativeBadge = "NO LAW",
            negativeTitle = "Chaos without rules",
            negativeSubtitle = "No order or balance",
            negativeVisualDescription = "A tilted scale and crossed marks showing disorder without rules."
        ),
        pt = ConceptTexts(
            simpleDefinition = "É uma norma ou regra oficial criada para organizar a sociedade e proteger todas as pessoas.",
            contextualTemplate = "Representa a regra aprovada pela comunidade para viver com ordem e respeito.",
            exampleSentence = "A lei de trânsito determina parar quando o semáforo fica vermelho.",
            memoryTip = "Uma lei é como as regras de um jogo: garante justiça e equilíbrio para todos.",
            positiveBadge = "SIM · LEI",
            positiveTitle = "Regras claras e justas",
            positiveSubtitle = "Ordem e equilíbrio",
            positiveVisualDescription = "Uma balança equilibrada ao lado de um documento com regras claras.",
            negativeBadge = "SEM LEI",
            negativeTitle = "Desordem sem regras",
            negativeSubtitle = "Sem acordos nem equilíbrio",
            negativeVisualDescription = "Uma balança inclinada e sinais de desordem sem regras."
        ),
        it = ConceptTexts(
            simpleDefinition = "È una norma ufficiale creata per organizzare la società e proteggere tutte le persone.",
            contextualTemplate = "Rappresenta la regola approvata dalla comunità per vivere con ordine e rispetto.",
            exampleSentence = "La legge stradale stabilisce di fermarsi con il semaforo rosso.",
            memoryTip = "Una legge è come le regole di un gioco: mantiene equilibrio e giustizia.",
            positiveBadge = "SÌ · LEGGE",
            positiveTitle = "Regole chiare e giuste",
            positiveSubtitle = "Ordine ed equilibrio",
            positiveVisualDescription = "Una bilancia in equilibrio accanto a un documento con norme chiare.",
            negativeBadge = "SENZA LEGGE",
            negativeTitle = "Disordine senza regole",
            negativeSubtitle = "Senza accordi né equilibrio",
            negativeVisualDescription = "Una bilancia inclinata e segni di caos senza regole condivise."
        ),
        keywords = listOf("regla", "norma", "orden", "rule", "order", "fair", "balance", "regola", "ordine")
    )

    private val coexistenceConcept = ConceptSpec(
        positiveScene = VisualSceneType.HARMONY_COEXISTENCE,
        negativeScene = VisualSceneType.CONFLICT_ARGUMENT,
        es = ConceptTexts(
            simpleDefinition = "Es la forma en que las personas viven y comparten juntas con respeto, diálogo y armonía.",
            contextualTemplate = "Indica que el propósito de la norma era mejorar el trato diario entre todos.",
            exampleSentence = "Escuchar sin interrumpir mejora la convivencia en el aula.",
            memoryTip = "“Con-vivencia” significa vivir con otros de manera amable y respetuosa.",
            positiveBadge = "BUENA CONVIVENCIA",
            positiveTitle = "Respeto y armonía",
            positiveSubtitle = "Comparten y se escuchan",
            positiveVisualDescription = "Dos estudiantes sonriendo conectados por un arco verde de armonía.",
            negativeBadge = "MALA CONVIVENCIA",
            negativeTitle = "Conflicto sin diálogo",
            negativeSubtitle = "Discusión y tensión",
            negativeVisualDescription = "Dos personas separadas por un rayo rojo de discusión sin escucharse."
        ),
        en = ConceptTexts(
            simpleDefinition = "Living and sharing together peacefully with respect, listening, and harmony.",
            contextualTemplate = "It shows that the new rule aimed to help everyone get along better every day.",
            exampleSentence = "Listening without interrupting improves classroom coexistence.",
            memoryTip = "“Co-existence” means existing together in harmony.",
            positiveBadge = "GOOD COEXISTENCE",
            positiveTitle = "Respect and harmony",
            positiveSubtitle = "Sharing and listening",
            positiveVisualDescription = "Two smiling students connected by a bright green arc of harmony.",
            negativeBadge = "POOR COEXISTENCE",
            negativeTitle = "Conflict without dialogue",
            negativeSubtitle = "Arguing and tension",
            negativeVisualDescription = "Two people separated by a red lightning bolt showing conflict."
        ),
        pt = ConceptTexts(
            simpleDefinition = "É a forma como as pessoas vivem e compartilham juntas com respeito, diálogo e harmonia.",
            contextualTemplate = "Indica que a regra foi criada para melhorar o relacionamento diário entre todos.",
            exampleSentence = "Ouvir sem interromper melhora a convivência na sala de aula.",
            memoryTip = "“Com-vivência” significa viver com outras pessoas em harmonia.",
            positiveBadge = "BOA CONVIVÊNCIA",
            positiveTitle = "Respeito e harmonia",
            positiveSubtitle = "Compartilham e se ouvem",
            positiveVisualDescription = "Dois estudantes sorrindo conectados por um arco verde de harmonia.",
            negativeBadge = "MÁ CONVIVÊNCIA",
            negativeTitle = "Conflito sem diálogo",
            negativeSubtitle = "Discussão e tensão",
            negativeVisualDescription = "Duas pessoas separadas por um raio vermelho de discussão."
        ),
        it = ConceptTexts(
            simpleDefinition = "È il modo in cui le persone vivono e condividono insieme con rispetto, dialogo e armonia.",
            contextualTemplate = "Indica che la nuova regola serviva a migliorare il rispetto quotidiano tra tutti.",
            exampleSentence = "Ascoltare senza interrompere migliora la convivenza in classe.",
            memoryTip = "“Con-vivenza” significa vivere insieme agli altri in armonia.",
            positiveBadge = "BUONA CONVIVENZA",
            positiveTitle = "Rispetto e armonia",
            positiveSubtitle = "Condivisione e ascolto",
            positiveVisualDescription = "Due studenti sorridenti uniti da un arco verde di armonia.",
            negativeBadge = "CATTIVA CONVIVENZA",
            negativeTitle = "Conflitto senza dialogo",
            negativeSubtitle = "Litigio e tensione",
            negativeVisualDescription = "Due persone divise da un fulmine rosso di discussione."
        ),
        keywords = listOf("respeto", "armonia", "respect", "harmony", "peace", "rispetto", "armonia", "respeito")
    )

    private val democracyConcept = ConceptSpec(
        positiveScene = VisualSceneType.VOTE_BALLOT,
        negativeScene = VisualSceneType.NO_PARTICIPATION,
        es = ConceptTexts(
            simpleDefinition = "Es una forma de organizarse donde las personas participan y eligen mediante el voto.",
            contextualTemplate = "Se relaciona con escuchar las propuestas de todos y decidir en conjunto.",
            exampleSentence = "Practicamos la democracia cuando votamos para elegir al representante del curso.",
            memoryTip = "“Demo” (pueblo) + “cracia” (poder): el poder de decidir es de todos.",
            positiveBadge = "SÍ ES DEMOCRACIA",
            positiveTitle = "Todos participan y votan",
            positiveSubtitle = "Voto libre y diálogo",
            positiveVisualDescription = "Personas depositando su voto en una urna comunitaria.",
            negativeBadge = "NO ES DEMOCRACIA",
            negativeTitle = "Sin participación",
            negativeSubtitle = "Urna cerrada y vacía",
            negativeVisualDescription = "Una urna cerrada con una X roja donde nadie puede opinar ni votar."
        ),
        en = ConceptTexts(
            simpleDefinition = "A way of organizing a community where everyone can participate and choose by voting.",
            contextualTemplate = "It highlights listening to every voice and making shared decisions fairly.",
            exampleSentence = "We practice democracy when we vote to choose our class representative.",
            memoryTip = "“Democracy” means people power: everyone has a voice and a vote.",
            positiveBadge = "YES · DEMOCRACY",
            positiveTitle = "Everyone participates",
            positiveSubtitle = "Free vote and dialogue",
            positiveVisualDescription = "People placing ballots into a community ballot box together.",
            negativeBadge = "NOT DEMOCRACY",
            negativeTitle = "No participation",
            negativeSubtitle = "Closed empty ballot box",
            negativeVisualDescription = "A closed empty ballot box with a red X where nobody gets a voice."
        ),
        pt = ConceptTexts(
            simpleDefinition = "É uma forma de organização em que as pessoas participam e escolhem por meio do voto.",
            contextualTemplate = "Mostra que todos podem opinar e decidir juntos sobre as normas.",
            exampleSentence = "Praticamos a democracia quando votamos para escolher o representante da turma.",
            memoryTip = "Democracia significa poder do povo: todos têm voz e voto.",
            positiveBadge = "SIM · DEMOCRACIA",
            positiveTitle = "Todos participam e votam",
            positiveSubtitle = "Voto livre e diálogo",
            positiveVisualDescription = "Pessoas depositando seus votos em uma urna comunitária.",
            negativeBadge = "NÃO É DEMOCRACIA",
            negativeTitle = "Sem participação",
            negativeSubtitle = "Urna fechada e vazia",
            negativeVisualDescription = "Uma urna fechada com X vermelho onde ninguém pode votar."
        ),
        it = ConceptTexts(
            simpleDefinition = "È un modo di organizzarsi in cui le persone partecipano e scelgono attraverso il voto.",
            contextualTemplate = "Evidenzia l'ascolto delle proposte di tutti e la scelta condivisa.",
            exampleSentence = "Pratichiamo la democrazia quando votiamo il rappresentante di classe.",
            memoryTip = "Democrazia significa potere del popolo: tutti hanno voce e voto.",
            positiveBadge = "SÌ · DEMOCRAZIA",
            positiveTitle = "Tutti partecipano",
            positiveSubtitle = "Voto libero e dialogo",
            positiveVisualDescription = "Persone che inseriscono le schede in un'urna condivisa.",
            negativeBadge = "NON DEMOCRAZIA",
            negativeTitle = "Nessuna partecipazione",
            negativeSubtitle = "Urna chiusa e vuota",
            negativeVisualDescription = "Un'urna vuota con una X rossa dove nessuno può votare."
        ),
        keywords = listOf("voto", "participa", "vote", "ballot", "people", "pueblo", "povo", "popolo")
    )

    private val athensConcept = ConceptSpec(
        positiveScene = VisualSceneType.HISTORIC_CITY,
        negativeScene = VisualSceneType.MODERN_UNKNOWN,
        es = ConceptTexts(
            simpleDefinition = "Es una ciudad histórica de Grecia reconocida como la cuna de la democracia y las asambleas.",
            contextualTemplate = "Ubica el lugar histórico donde se reunieron los ciudadanos para votar la ley.",
            exampleSentence = "En la antigua Atenas los ciudadanos debatían leyes en la plaza pública.",
            memoryTip = "Recuerda un templo con columnas clásicas en la antigua Grecia.",
            positiveBadge = "SÍ ES ATENAS",
            positiveTitle = "Ciudad histórica griega",
            positiveSubtitle = "Columnas y plaza pública",
            positiveVisualDescription = "Un templo griego con frontón y columnas clásicas sobre escalones.",
            negativeBadge = "NO ES ATENAS",
            negativeTitle = "Lugar sin referencia",
            negativeSubtitle = "Sin contexto histórico",
            negativeVisualDescription = "Un espacio vacío sin arquitectura clásica ni referencia histórica."
        ),
        en = ConceptTexts(
            simpleDefinition = "A historic Greek city famous as the birthplace of democracy and citizen assemblies.",
            contextualTemplate = "It names the historic place where the citizens gathered to vote on the law.",
            exampleSentence = "In ancient Athens, citizens debated laws in the public square.",
            memoryTip = "Picture a classical Greek temple with tall columns.",
            positiveBadge = "YES · ATHENS",
            positiveTitle = "Historic Greek city",
            positiveSubtitle = "Columns and public square",
            positiveVisualDescription = "A classical Greek temple with a triangular roof and tall columns.",
            negativeBadge = "NOT ATHENS",
            negativeTitle = "Unknown place",
            negativeSubtitle = "No historic context",
            negativeVisualDescription = "An empty dashed frame with no classical architecture or history."
        ),
        pt = ConceptTexts(
            simpleDefinition = "É uma cidade histórica da Grécia famosa por ser o berço da democracia e das assembleias.",
            contextualTemplate = "Indica o lugar histórico onde os cidadãos se reuniram para votar a lei.",
            exampleSentence = "Na antiga Atenas, os cidadãos debatiam leis na praça pública.",
            memoryTip = "Lembre de um templo clássico com colunas na Grécia antiga.",
            positiveBadge = "SIM · ATENAS",
            positiveTitle = "Cidade histórica grega",
            positiveSubtitle = "Colunas e praça pública",
            positiveVisualDescription = "Um templo grego clássico com colunas sobre degraus.",
            negativeBadge = "NÃO É ATENAS",
            negativeTitle = "Lugar sem referência",
            negativeSubtitle = "Sem contexto histórico",
            negativeVisualDescription = "Um quadro vazio sem arquitetura clássica ou referência histórica."
        ),
        it = ConceptTexts(
            simpleDefinition = "È una città storica della Grecia celebre come culla della democrazia e delle assemblee.",
            contextualTemplate = "Indica il luogo storico in cui i cittadini si riunivano per votare la legge.",
            exampleSentence = "Nell'antica Atene i cittadini discutevano le leggi nella piazza pubblica.",
            memoryTip = "Ricorda un tempio greco classico con alte colonne.",
            positiveBadge = "SÌ · ATENE",
            positiveTitle = "Città storica greca",
            positiveSubtitle = "Colonne e piazza pubblica",
            positiveVisualDescription = "Un tempio greco classico con colonne e gradini.",
            negativeBadge = "NON ATENE",
            negativeTitle = "Luogo senza riferimento",
            negativeSubtitle = "Senza contesto storico",
            negativeVisualDescription = "Uno spazio vuoto senza architettura classica né riferimento storico."
        ),
        keywords = listOf("grecia", "greece", "ciudad", "city", "templo", "temple", "historia", "historic", "citta")
    )

    private val communityConcept = ConceptSpec(
        positiveScene = VisualSceneType.CITIZEN_COMMUNITY,
        negativeScene = VisualSceneType.ISOLATED_INDIVIDUAL,
        es = ConceptTexts(
            simpleDefinition = "Se refiere a las personas que forman parte activa de una comunidad, equipo o ciudad.",
            contextualTemplate = "Señala a los integrantes que participaron juntos en la decisión del párrafo.",
            exampleSentence = "Todos los miembros de la comunidad colaboraron para mejorar el parque.",
            memoryTip = "Personas unidas dentro de una misma ciudad o equipo.",
            positiveBadge = "SÍ · COMUNIDAD",
            positiveTitle = "Integrantes participando",
            positiveSubtitle = "Unidos en su comunidad",
            positiveVisualDescription = "Cuatro personas unidas frente a su comunidad levantando la mano.",
            negativeBadge = "SIN PARTICIPAR",
            negativeTitle = "Persona aislada",
            negativeSubtitle = "Apartada del grupo",
            negativeVisualDescription = "Una persona sola separada por una barrera del resto de la comunidad."
        ),
        en = ConceptTexts(
            simpleDefinition = "People who actively belong to and participate in a community, group, or city.",
            contextualTemplate = "It refers to the active members taking part together in the reading.",
            exampleSentence = "All members of the community worked together to clean the park.",
            memoryTip = "Think of people standing together as part of the same city or team.",
            positiveBadge = "YES · COMMUNITY",
            positiveTitle = "Active members",
            positiveSubtitle = "United in community",
            positiveVisualDescription = "Four people standing together in front of city buildings raising their hands.",
            negativeBadge = "ISOLATED",
            negativeTitle = "Left outside",
            negativeSubtitle = "Separated from the group",
            negativeVisualDescription = "One person separated by a barrier away from the rest of the community."
        ),
        pt = ConceptTexts(
            simpleDefinition = "Refere-se às pessoas que fazem parte ativa de uma comunidade, equipe ou cidade.",
            contextualTemplate = "Indica os integrantes que participaram juntos na decisão descrita no texto.",
            exampleSentence = "Todos os membros da comunidade ajudaram a cuidar do parque.",
            memoryTip = "Pessoas unidas como parte da mesma cidade ou equipe.",
            positiveBadge = "SIM · COMUNIDADE",
            positiveTitle = "Integrantes participando",
            positiveSubtitle = "Unidos na comunidade",
            positiveVisualDescription = "Quatro pessoas unidas em frente à comunidade participando juntas.",
            negativeBadge = "SEM PARTICIPAR",
            negativeTitle = "Pessoa isolada",
            negativeSubtitle = "Separada do grupo",
            negativeVisualDescription = "Uma pessoa sozinha separada por uma barreira da comunidade."
        ),
        it = ConceptTexts(
            simpleDefinition = "Indica le persone che fanno parte attiva di una comunità, gruppo o città.",
            contextualTemplate = "Si riferisce ai membri che hanno partecipato insieme alla decisione nel testo.",
            exampleSentence = "Tutti i membri della comunità hanno collaborato per curare il parco.",
            memoryTip = "Persone unite dentro la stessa città o squadra.",
            positiveBadge = "SÌ · COMUNITÀ",
            positiveTitle = "Membri partecipi",
            positiveSubtitle = "Uniti nella comunità",
            positiveVisualDescription = "Quattro persone unite davanti alla comunità che partecipano insieme.",
            negativeBadge = "ISOLATO",
            negativeTitle = "Persona isolata",
            negativeSubtitle = "Lontana dal gruppo",
            negativeVisualDescription = "Una persona sola separata da una barriera dal resto della comunità."
        ),
        keywords = listOf("comunidad", "grupo", "miembros", "community", "members", "citizens", "comunita", "membri")
    )

    private fun findConcept(word: String): ConceptSpec? {
        return when (normalizeKey(word)) {
            "unanime", "unanimously", "unanimous" -> unanimousConcept
            "asamblea", "assembly", "assembleia", "assemblea" -> assemblyConcept
            "ley", "leyes", "law", "laws", "lei", "leis", "legge", "leggi", "norma", "rule", "regola" -> lawConcept
            "convivencia", "convivir", "coexistence", "convivenza" -> coexistenceConcept
            "democracia", "democracy", "democrazia", "votaron", "votar", "voted", "vote", "voto", "votaram", "votato" -> democracyConcept
            "atenas", "athens", "atene" -> athensConcept
            "ciudadana", "ciudadano", "ciudadanos", "citizen", "citizens", "cidada", "cittadina",
            "miembros", "miembro", "members", "member", "membros", "membri" -> communityConcept
            else -> null
        }
    }

    private fun buildFallbackExplanation(
        word: String,
        exactSentence: String,
        language: String
    ): WordContextExplanation {
        val lang = SalaStrings.languageCode(language)
        val concept = findConcept(word)
        if (concept != null) {
            val t = concept.forLang(lang)
            val tts = when (lang) {
                "en" -> "The selected word is $word. In the text it appears in: $exactSentence. ${t.simpleDefinition} ${t.contextualTemplate} Example: ${t.exampleSentence}"
                "pt" -> "A palavra selecionada é $word. No parágrafo ela aparece em: $exactSentence. ${t.simpleDefinition} ${t.contextualTemplate} Exemplo: ${t.exampleSentence}"
                "it" -> "La parola selezionata è $word. Nel testo compare in: $exactSentence. ${t.simpleDefinition} ${t.contextualTemplate} Esempio: ${t.exampleSentence}"
                else -> "La palabra seleccionada es $word. En el párrafo aparece en: $exactSentence. ${t.simpleDefinition} ${t.contextualTemplate} Por ejemplo: ${t.exampleSentence}"
            }
            return WordContextExplanation(
                word = word,
                exactSentence = exactSentence,
                simpleDefinition = t.simpleDefinition,
                contextualMeaning = t.contextualTemplate,
                exampleSentence = t.exampleSentence,
                memoryTip = t.memoryTip,
                ttsScript = tts,
                language = language,
                isFromGemini = false
            )
        }

        val neighbors = extractNeighborPhrase(word, exactSentence)
        return when (lang) {
            "en" -> WordContextExplanation(
                word = word,
                exactSentence = exactSentence,
                simpleDefinition = "In this school text, “$word” is a key word that helps explain the main idea clearly.",
                contextualMeaning = "Inside “$exactSentence”, the word “$word” connects directly with “$neighbors” to complete the meaning.",
                exampleSentence = "You can use “$word” when explaining this topic in your own words.",
                memoryTip = "Look at the neighboring words (“$neighbors”) to remember how “$word” is used.",
                ttsScript = "Let's explore the word $word. It appears in the sentence: $exactSentence. " +
                    "Here, $word connects with $neighbors to complete the main idea.",
                language = language,
                isFromGemini = false
            )

            "pt" -> WordContextExplanation(
                word = word,
                exactSentence = exactSentence,
                simpleDefinition = "Neste texto escolar, «$word» é uma palavra-chave que ajuda a explicar a ideia principal com clareza.",
                contextualMeaning = "Na frase «$exactSentence», a palavra «$word» se conecta diretamente com «$neighbors» para completar o sentido.",
                exampleSentence = "Podemos usar «$word» ao explicar este tema com nossas próprias palavras.",
                memoryTip = "Observe as palavras vizinhas («$neighbors») para lembrar como «$word» é usada.",
                ttsScript = "Vamos entender a palavra $word. Ela aparece na frase: $exactSentence. " +
                    "Neste contexto, $word se liga a $neighbors para completar a ideia principal.",
                language = language,
                isFromGemini = false
            )

            "it" -> WordContextExplanation(
                word = word,
                exactSentence = exactSentence,
                simpleDefinition = "In questo testo scolastico, «$word» è una parola chiave che aiuta a chiarire l'idea principale.",
                contextualMeaning = "Nella frase «$exactSentence», la parola «$word» si collega direttamente a «$neighbors» per completare il significato.",
                exampleSentence = "Possiamo usare «$word» quando raccontiamo questo argomento con parole nostre.",
                memoryTip = "Osserva le parole vicine («$neighbors») per ricordare come si usa «$word».",
                ttsScript = "Scopriamo insieme la parola $word. Nel testo compare nella frase: $exactSentence. " +
                    "Qui $word si collega a $neighbors per chiarire l'idea principale.",
                language = language,
                isFromGemini = false
            )

            else -> WordContextExplanation(
                word = word,
                exactSentence = exactSentence,
                simpleDefinition = "En este texto escolar, «$word» es una palabra clave que ayuda a precisar la idea principal.",
                contextualMeaning = "Dentro de la oración «$exactSentence», «$word» se conecta directamente con «$neighbors» para completar lo que ocurre.",
                exampleSentence = "Podemos usar «$word» al explicar este párrafo con nuestras propias palabras.",
                memoryTip = "Fíjate siempre en las palabras vecinas («$neighbors»): te dan la pista del sentido de «$word».",
                ttsScript = "Vamos a comprender la palabra $word. En el párrafo aparece en la oración: $exactSentence. " +
                    "Aquí $word se conecta con $neighbors para completar la idea principal.",
                language = language,
                isFromGemini = false
            )
        }
    }

    private fun buildFallbackContrast(
        word: String,
        exactSentence: String,
        language: String
    ): VisualContrastData {
        val lang = SalaStrings.languageCode(language)
        val concept = findConcept(word) ?: return buildGenericContrast(word, exactSentence, language)
        val t = concept.forLang(lang)
        val title = when (lang) {
            "en" -> "What does “$word” mean?"
            "pt" -> "O que significa «$word»?"
            "it" -> "Cosa significa «$word»?"
            else -> "¿Qué significa «$word»?"
        }
        val tts = when (lang) {
            "en" -> "Compare the two scenes for $word. ${t.simpleDefinition} Matching scene: ${t.positiveTitle}. Opposite scene: ${t.negativeTitle}. Tip: ${t.memoryTip}"
            "pt" -> "Compare as duas cenas para $word. ${t.simpleDefinition} Cena que cumpre: ${t.positiveTitle}. Cena oposta: ${t.negativeTitle}. Dica: ${t.memoryTip}"
            "it" -> "Confronta le due scene per $word. ${t.simpleDefinition} Scena corretta: ${t.positiveTitle}. Scena opposta: ${t.negativeTitle}. Consiglio: ${t.memoryTip}"
            else -> "Compara las dos imágenes para entender $word. ${t.simpleDefinition} En la escena que sí cumple: ${t.positiveTitle}. En la escena que no cumple: ${t.negativeTitle}. Pista: ${t.memoryTip}"
        }
        return VisualContrastData(
            word = word,
            title = title,
            summary = t.simpleDefinition,
            positiveScenario = VisualContrastScenario(
                badge = t.positiveBadge,
                title = t.positiveTitle,
                subtitle = t.positiveSubtitle,
                visualDescription = t.positiveVisualDescription,
                sceneType = concept.positiveScene,
                keyElements = concept.keywords.take(3)
            ),
            negativeScenario = VisualContrastScenario(
                badge = t.negativeBadge,
                title = t.negativeTitle,
                subtitle = t.negativeSubtitle,
                visualDescription = t.negativeVisualDescription,
                sceneType = concept.negativeScene,
                keyElements = listOf("contrast")
            ),
            memoryTip = t.memoryTip,
            ttsContrastScript = tts,
            isFromGemini = false
        )
    }

    private fun buildGenericContrast(
        word: String,
        exactSentence: String,
        language: String
    ): VisualContrastData {
        val lang = SalaStrings.languageCode(language)
        val neighbors = extractNeighborPhrase(word, exactSentence)
        val upper = word.uppercase(Locale.ROOT)
        return when (lang) {
            "en" -> VisualContrastData(
                word = word,
                title = "What does “$word” mean?",
                summary = "Compare when the idea of “$word” matches “$neighbors” and when the opposite happens.",
                positiveScenario = VisualContrastScenario(
                    badge = "MATCHES · $upper",
                    title = "Matches “$word”",
                    subtitle = "Fits: “$neighbors”",
                    visualDescription = "A clear, harmonious scene showing “$word” in action as described in the text.",
                    sceneType = VisualSceneType.POSITIVE_EXAMPLE
                ),
                negativeScenario = VisualContrastScenario(
                    badge = "OPPOSITE · $upper",
                    title = "Does not match “$word”",
                    subtitle = "Shows the opposite case",
                    visualDescription = "A contrasting scene where the meaning of “$word” is missing or broken.",
                    sceneType = VisualSceneType.NEGATIVE_EXAMPLE
                ),
                memoryTip = "Connect “$word” with the green scene matching “$neighbors”.",
                ttsContrastScript = "Let's compare the meaning of $word. The green scene shows when it matches the reading, and the red scene shows the opposite."
            )

            "pt" -> VisualContrastData(
                word = word,
                title = "O que significa «$word»?",
                summary = "Compare quando a ideia de «$word» corresponde a «$neighbors» e quando acontece o oposto.",
                positiveScenario = VisualContrastScenario(
                    badge = "SIM · $upper",
                    title = "Reflete «$word»",
                    subtitle = "Combina com: «$neighbors»",
                    visualDescription = "Cena clara em verde que representa corretamente «$word» no texto.",
                    sceneType = VisualSceneType.POSITIVE_EXAMPLE
                ),
                negativeScenario = VisualContrastScenario(
                    badge = "NÃO · $upper",
                    title = "Não reflete «$word»",
                    subtitle = "Mostra o caso oposto",
                    visualDescription = "Cena em vermelho que mostra o contrário do sentido de «$word».",
                    sceneType = VisualSceneType.NEGATIVE_EXAMPLE
                ),
                memoryTip = "Relacione «$word» com a cena verde ligada a «$neighbors».",
                ttsContrastScript = "Vamos comparar o significado de $word. A cena verde mostra quando cumpre a leitura e a vermelha mostra o oposto."
            )

            "it" -> VisualContrastData(
                word = word,
                title = "Cosa significa «$word»?",
                summary = "Confronta quando l'idea di «$word» corrisponde a «$neighbors» e quando accade l'opposto.",
                positiveScenario = VisualContrastScenario(
                    badge = "SÌ · $upper",
                    title = "Riflette «$word»",
                    subtitle = "Coerente con: «$neighbors»",
                    visualDescription = "Scena chiara in verde che mostra «$word» in azione secondo il testo.",
                    sceneType = VisualSceneType.POSITIVE_EXAMPLE
                ),
                negativeScenario = VisualContrastScenario(
                    badge = "NO · $upper",
                    title = "Non riflette «$word»",
                    subtitle = "Mostra il caso opposto",
                    visualDescription = "Scena in rosso che mostra il contrario del significato di «$word».",
                    sceneType = VisualSceneType.NEGATIVE_EXAMPLE
                ),
                memoryTip = "Collega «$word» alla scena verde legata a «$neighbors».",
                ttsContrastScript = "Confrontiamo il significato di $word. La scena verde rispetta il testo, mentre quella rossa mostra l'opposto."
            )

            else -> VisualContrastData(
                word = word,
                title = "¿Qué significa «$word»?",
                summary = "Compara cuándo se cumple la idea de «$word» según «$neighbors» y cuándo ocurre lo contrario.",
                positiveScenario = VisualContrastScenario(
                    badge = "SÍ CUMPLE · $upper",
                    title = "Sí refleja «$word»",
                    subtitle = "Coincide con: «$neighbors»",
                    visualDescription = "Escena clara en verde que representa correctamente «$word» según la lectura.",
                    sceneType = VisualSceneType.POSITIVE_EXAMPLE
                ),
                negativeScenario = VisualContrastScenario(
                    badge = "NO CUMPLE · $upper",
                    title = "No refleja «$word»",
                    subtitle = "Muestra la situación opuesta",
                    visualDescription = "Escena en rojo que muestra el caso contrario donde no se cumple «$word».",
                    sceneType = VisualSceneType.NEGATIVE_EXAMPLE
                ),
                memoryTip = "Relaciona «$word» con la escena verde que coincide con «$neighbors».",
                ttsContrastScript = "Comparemos el significado de $word. La imagen verde cumple la idea del texto y la roja muestra lo opuesto."
            )
        }
    }

    private fun buildFallbackQuestions(
        word: String,
        exactSentence: String,
        contrast: VisualContrastData,
        language: String
    ): List<EvaluationQuestion> {
        val lang = SalaStrings.languageCode(language)
        val keywords = findConcept(word)?.keywords ?: listOf(word, "correct", "match", "cumple", "acuerdo", "sim", "si")

        val posOpt = EvaluationVisualOption(
            id = "positive",
            label = contrast.positiveScenario.badge,
            caption = contrast.positiveScenario.title,
            visualDescription = contrast.positiveScenario.visualDescription,
            sceneType = contrast.positiveScenario.sceneType,
            isCorrect = true
        )
        val negOpt = EvaluationVisualOption(
            id = "negative",
            label = contrast.negativeScenario.badge,
            caption = contrast.negativeScenario.title,
            visualDescription = contrast.negativeScenario.visualDescription,
            sceneType = contrast.negativeScenario.sceneType,
            isCorrect = false
        )

        val posLow = contrast.positiveScenario.title.lowercase(Locale.ROOT)
        val negLow = contrast.negativeScenario.title.lowercase(Locale.ROOT)

        return when (lang) {
            "en" -> listOf(
                EvaluationQuestion(
                    id = 1,
                    word = word,
                    prompt = "Which image correctly shows the meaning of “$word”?",
                    contextHint = "Compare: ${contrast.positiveScenario.title} vs ${contrast.negativeScenario.title}.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "I chose this image because it shows: $posLow.",
                        "In the reading, “$word” means $posLow.",
                        "The other scene does not match because it shows $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Question 1 about $word. Which image correctly shows the meaning of $word?",
                    feedbackCorrect = "Correct! That scene represents “$word”: ${contrast.positiveScenario.title}.",
                    feedbackNeedsReview = "Look closely: that scene shows “${contrast.negativeScenario.title}”. Try picking the matching scene."
                ),
                EvaluationQuestion(
                    id = 2,
                    word = word,
                    prompt = "In “$exactSentence”, which scene best explains “$word”?",
                    contextHint = "Tip: ${contrast.memoryTip}",
                    visualOptions = listOf(negOpt, posOpt),
                    responseSuggestions = listOf(
                        "This scene matches what happens in the paragraph.",
                        "In this sentence, “$word” shows $posLow.",
                        "It reminded me of the tip: ${contrast.memoryTip}"
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Question 2 about $word. In the sentence from the text, which scene best explains $word?",
                    feedbackCorrect = "Great job! You connected the reading directly with “$word”.",
                    feedbackNeedsReview = "Almost there! Re-read the sentence and pick the scene showing “${contrast.positiveScenario.title}”."
                ),
                EvaluationQuestion(
                    id = 3,
                    word = word,
                    prompt = "If you taught a classmate what “$word” means, which image would you choose and why?",
                    contextHint = "Use your voice, type, or pick a suggestion to explain.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "I would show this picture because you can clearly see $posLow.",
                        "“$word” happens when $posLow.",
                        "The other image shows the opposite: $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Question 3 about $word. If you taught a classmate what $word means, which image would you choose and why?",
                    feedbackCorrect = "Awesome explanation! That is the best scene to teach “$word”.",
                    feedbackNeedsReview = "That picture shows the opposite case ($negLow). Try selecting the positive scene."
                )
            )

            "pt" -> listOf(
                EvaluationQuestion(
                    id = 1,
                    word = word,
                    prompt = "Qual imagem representa corretamente o significado de «$word»?",
                    contextHint = "Compare: ${contrast.positiveScenario.title} frente a ${contrast.negativeScenario.title}.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "Escolhi esta imagem porque mostra: $posLow.",
                        "No texto, «$word» significa $posLow.",
                        "A outra cena não corresponde porque mostra $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Pergunta 1 sobre $word. Qual imagem representa corretamente o significado de $word?",
                    feedbackCorrect = "Correto! Essa cena representa «$word»: ${contrast.positiveScenario.title}.",
                    feedbackNeedsReview = "Observe bem: essa cena mostra «${contrast.negativeScenario.title}». Procure a cena que cumpre."
                ),
                EvaluationQuestion(
                    id = 2,
                    word = word,
                    prompt = "Na frase «$exactSentence», qual cena explica melhor «$word»?",
                    contextHint = "Dica: ${contrast.memoryTip}",
                    visualOptions = listOf(negOpt, posOpt),
                    responseSuggestions = listOf(
                        "Esta cena combina com o que acontece no parágrafo.",
                        "Na leitura, «$word» indica $posLow.",
                        "Lembrei da dica: ${contrast.memoryTip}"
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Pergunta 2 sobre $word. Na frase do texto, qual cena explica melhor $word?",
                    feedbackCorrect = "Muito bem! Você relacionou a leitura com «$word».",
                    feedbackNeedsReview = "Quase lá! Releia a frase e escolha a cena que mostra «${contrast.positiveScenario.title}»."
                ),
                EvaluationQuestion(
                    id = 3,
                    word = word,
                    prompt = "Se você fosse ensinar a um colega o que é «$word», qual imagem escolheria e por quê?",
                    contextHint = "Explique com sua voz, escrevendo ou tocando em uma sugestão.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "Eu mostraria esta imagem porque mostra claramente $posLow.",
                        "«$word» acontece quando $posLow.",
                        "A outra imagem mostra o oposto: $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Pergunta 3 sobre $word. Qual imagem você escolheria para ensinar a um colega o que é $word?",
                    feedbackCorrect = "Excelente explicação! Essa cena é ideal para ensinar «$word».",
                    feedbackNeedsReview = "Essa imagem mostra o oposto ($negLow). Tente escolher a cena positiva."
                )
            )

            "it" -> listOf(
                EvaluationQuestion(
                    id = 1,
                    word = word,
                    prompt = "Quale immagine rappresenta correttamente il significato di «$word»?",
                    contextHint = "Confronta: ${contrast.positiveScenario.title} e ${contrast.negativeScenario.title}.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "Ho scelto questa immagine perché mostra: $posLow.",
                        "Nel testo, «$word» significa $posLow.",
                        "L'altra scena non va bene perché mostra $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Domanda 1 su $word. Quale immagine rappresenta correttamente il significato di $word?",
                    feedbackCorrect = "Corretto! Questa scena rappresenta «$word»: ${contrast.positiveScenario.title}.",
                    feedbackNeedsReview = "Guarda bene: questa scena mostra «${contrast.negativeScenario.title}». Scegli la scena corretta."
                ),
                EvaluationQuestion(
                    id = 2,
                    word = word,
                    prompt = "Nella frase «$exactSentence», quale scena spiega meglio «$word»?",
                    contextHint = "Consiglio: ${contrast.memoryTip}",
                    visualOptions = listOf(negOpt, posOpt),
                    responseSuggestions = listOf(
                        "Questa immagine corrisponde a ciò che accade nel paragrafo.",
                        "Nella lettura «$word» indica $posLow.",
                        "Mi ha aiutato ricordare: ${contrast.memoryTip}"
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Domanda 2 su $word. Nella frase del testo, quale scena spiega meglio $word?",
                    feedbackCorrect = "Bravissimo! Hai collegato bene la lettura a «$word».",
                    feedbackNeedsReview = "Ci sei quasi! Rileggi la frase e scegli la scena che mostra «${contrast.positiveScenario.title}»."
                ),
                EvaluationQuestion(
                    id = 3,
                    word = word,
                    prompt = "Se dovessi spiegare a un compagno cosa significa «$word», quale immagine sceglieresti e perché?",
                    contextHint = "Rispondi a voce, scrivendo o scegliendo un suggerimento.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "Mostrerei questa immagine perché si vede chiaramente $posLow.",
                        "«$word» accade quando $posLow.",
                        "L'altra immagine mostra l'opposto: $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Domanda 3 su $word. Quale immagine sceglieresti per spiegare a un compagno cosa significa $word?",
                    feedbackCorrect = "Ottima spiegazione! Questa scena è perfetta per spiegare «$word».",
                    feedbackNeedsReview = "Questa immagine mostra il contrario ($negLow). Prova a scegliere la scena positiva."
                )
            )

            else -> listOf(
                EvaluationQuestion(
                    id = 1,
                    word = word,
                    prompt = "¿Cuál de estas imágenes representa correctamente el significado de «$word»?",
                    contextHint = "Recuerda el contraste: ${contrast.positiveScenario.title} frente a ${contrast.negativeScenario.title}.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "Elegí esta imagen porque muestra: $posLow.",
                        "En el texto, «$word» significa $posLow.",
                        "La otra escena no corresponde porque muestra $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Pregunta 1 sobre $word. ¿Cuál de estas imágenes representa correctamente el significado de $word?",
                    feedbackCorrect = "¡Correcto! Identificaste la escena que representa «$word»: ${contrast.positiveScenario.title}.",
                    feedbackNeedsReview = "Observa con cuidado: esa escena muestra «${contrast.negativeScenario.title}». Busca la imagen donde $posLow."
                ),
                EvaluationQuestion(
                    id = 2,
                    word = word,
                    prompt = "En la oración «$exactSentence», ¿qué escena explica mejor el papel de «$word»?",
                    contextHint = "Pista: ${contrast.memoryTip}",
                    visualOptions = listOf(negOpt, posOpt),
                    responseSuggestions = listOf(
                        "Esta imagen coincide mejor con lo que pasa en el párrafo.",
                        "En la lectura «$word» muestra $posLow.",
                        "Me ayudó recordar que ${contrast.memoryTip.replaceFirstChar { it.lowercase(Locale.ROOT) }}"
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Pregunta 2 sobre $word. En la oración del texto, ¿qué escena explica mejor el papel de $word?",
                    feedbackCorrect = "¡Muy bien! Relacionaste correctamente la lectura con «$word».",
                    feedbackNeedsReview = "Casi lo logras. Relee la oración del párrafo y elige la escena que refleja «${contrast.positiveScenario.title}»."
                ),
                EvaluationQuestion(
                    id = 3,
                    word = word,
                    prompt = "Si tuvieras que enseñarle a un compañero qué significa «$word», ¿qué imagen elegirías y por qué?",
                    contextHint = "Responde con tu voz, escribiendo o tocando una sugerencia.",
                    visualOptions = listOf(posOpt, negOpt),
                    responseSuggestions = listOf(
                        "Le mostraría esta imagen porque se ve claramente $posLow.",
                        "«$word» ocurre cuando $posLow.",
                        "No elegiría la otra porque muestra lo contrario: $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Pregunta 3 sobre $word. Si tuvieras que enseñarle a un compañero qué significa $word, ¿qué imagen elegirías y por qué?",
                    feedbackCorrect = "¡Excelente explicación! Esa escena es ideal para enseñar qué significa «$word».",
                    feedbackNeedsReview = "Esa imagen muestra el caso contrario ($negLow). Intenta seleccionar la escena positiva."
                ),
                EvaluationQuestion(
                    id = 4,
                    word = word,
                    prompt = "Observa el contraste: ¿cuál escena SÍ cumple con «$word» (y no muestra lo opuesto)?",
                    contextHint = "Compara los detalles de ambas ilustraciones antes de elegir.",
                    visualOptions = listOf(negOpt, posOpt),
                    responseSuggestions = listOf(
                        "Sí cumple porque en la imagen $posLow.",
                        "La diferencia clave es ${contrast.positiveScenario.subtitle.lowercase(Locale.ROOT)}.",
                        "La otra opción es el opuesto porque $negLow."
                    ),
                    expectedKeywords = keywords,
                    ttsQuestionScript = "Pregunta 4 sobre $word. Observa el contraste: ¿cuál escena sí cumple con $word?",
                    feedbackCorrect = "¡Genial! Distinguiste muy bien el contraste visual de «$word».",
                    feedbackNeedsReview = "Fíjate en los detalles visuales: busca la escena que cumple con «$word»."
                )
            )
        }
    }

    private fun extractNeighborPhrase(word: String, sentence: String): String {
        val tokens = sentence.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return sentence.take(50)
        val targetNorm = normalizeKey(word)
        val idx = tokens.indexOfFirst { normalizeKey(it) == targetNorm }
        if (idx == -1) return sentence.take(50)
        val start = maxOf(0, idx - 2)
        val end = minOf(tokens.lastIndex, idx + 2)
        return tokens.subList(start, end + 1).joinToString(" ")
            .trim { ch -> !ch.isLetterOrDigit() && ch != ' ' }
    }

    private fun normalizeKey(text: String): String {
        val clean = cleanWord(text).lowercase(Locale.ROOT)
        val decomposed = Normalizer.normalize(clean, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "")
    }

    // -------------------------------------------------------------------------
    // Helpers opcionales para Gemini API
    // -------------------------------------------------------------------------

    private suspend fun generateWithGemini(prompt: String): String? {
        val generativeModel = GenerativeModel(
            modelName = MODEL_NAME,
            apiKey = geminiApiKey.trim()
        )
        return generativeModel.generateContent(prompt).text
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val cleaned = raw.replace("```json", "").replace("```", "").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return try {
            JSONObject(cleaned.substring(start, end + 1))
        } catch (_: Exception) {
            null
        }
    }

    private fun extractJsonArray(raw: String): JSONArray? {
        val cleaned = raw.replace("```json", "").replace("```", "").trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start == -1 || end <= start) return null
        return try {
            JSONArray(cleaned.substring(start, end + 1))
        } catch (_: Exception) {
            null
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until length()) {
            val value = optString(i).trim()
            if (value.isNotEmpty()) list.add(value)
        }
        return list
    }
}
