package com.example.vinculacion.data

import java.util.Locale

data class SampleParagraphItem(
    val chipLabel: String,
    val subjectTag: String,
    val text: String,
    val highlightWord: String
)

/**
 * Diccionario de textos de interfaz en 4 idiomas (Español, English, Português, Italiano).
 */
data class SalaUiStrings(
    val langCode: String,
    val demoModePrefix: String,
    val backContentDesc: String,
    val loading: String,

    // HomeScreen
    val homeSubtitle: String,
    val homeGreeting: String,
    val homeTagline: String,
    val homeReadingLanguage: String,
    val homeScannerCardTitle: String,
    val homeScanButton: String,
    val homeAutonomyTitle: String,
    val autonomyInitial: String,
    val autonomyIntermediate: String,
    val autonomyAdvanced: String,
    val homeCurrentWordTemplate: String,

    // ScannerScreen
    val scannerTitle: String,
    val scannerSubtitle: String,
    val scannerSamplesLabel: String,
    val scannerOcrLive: String,
    val scannerEditing: String,
    val scannerLanguagePrefix: String,
    val scannerEditButton: String,
    val scannerDoneButton: String,
    val scannerCustomTag: String,
    val scannerFieldLabel: String,
    val scannerFieldPlaceholder: String,
    val scannerEmptyHint: String,
    val scannerTapTip: String,
    val scannerWordsReadyTemplate: String,
    val scannerEnterSentence: String,
    val scannerConfirmButton: String,
    val sampleParagraphs: List<SampleParagraphItem>,

    // AssistedReadingScreen
    val readingTag: String,
    val readingTitle: String,
    val readingSubtitle: String,
    val readingCapturedLabel: String,
    val readingContextTitle: String,
    val readingWordPrefix: String,
    val readingListen: String,
    val readingPause: String,
    val readingAnalyzingTemplate: String,
    val readingInParagraph: String,
    val readingEverydayExample: String,
    val readingTipPrefix: String,
    val readingAudioParagraph: String,
    val readingSpeakingParagraph: String,
    val readingAdaptedTitle: String,
    val readingGoToGlossaryTemplate: String,
    val ttsPreparingToast: String,

    // VisualGlossaryScreen
    val glossaryTag: String,
    val glossaryListenVisual: String,
    val glossaryPauseVisual: String,
    val glossaryInYourParagraph: String,
    val glossaryMemoryTipTitle: String,
    val glossaryGoToEvalTemplate: String,
    val glossaryFallbackTitleTemplate: String,
    val glossaryFallbackSummary: String,

    // EvaluationScreen
    val evalTag: String,
    val evalProgressTemplate: String,
    val evalRepeatQuestion: String,
    val evalSpinQuestion: String,
    val evalStep1: String,
    val evalOptionA: String,
    val evalOptionB: String,
    val evalStep2: String,
    val evalStep2Hint: String,
    val evalMicTitle: String,
    val evalListening: String,
    val evalListeningNow: String,
    val evalListeningExplain: String,
    val evalProcessingVoice: String,
    val evalVoiceTranscribed: String,
    val evalVoiceNoText: String,
    val evalMicStopped: String,
    val evalMicDefaultStatus: String,
    val evalMicUnavailable: String,
    val evalMicPermissionDenied: String,
    val evalMicPermissionToast: String,
    val evalMicStartFailed: String,
    val evalSuggestionsLabel: String,
    val evalFieldLabel: String,
    val evalFieldPlaceholder: String,
    val evalCheckButton: String,
    val evalGoodJob: String,
    val evalReviewTogether: String,
    val evalNextQuestion: String,
    val evalFinishButton: String,
    val evalCompletedTitle: String,
    val evalScoreTemplate: String,
    val evalAutonomyUpdated: String,
    val evalPracticeAgain: String,
    val evalBackHome: String
) {
    fun homeCurrentWordHint(word: String): String = homeCurrentWordTemplate.replace("{word}", word)
    fun scannerWordsReady(count: Int): String = scannerWordsReadyTemplate.replace("{count}", count.toString())
    fun readingAnalyzing(word: String): String = readingAnalyzingTemplate.replace("{word}", word)
    fun readingGoToGlossary(word: String): String = readingGoToGlossaryTemplate.replace("{word}", word)
    fun glossaryGoToEval(word: String): String = glossaryGoToEvalTemplate.replace("{word}", word)
    fun glossaryFallbackTitle(word: String): String = glossaryFallbackTitleTemplate.replace("{word}", word)
    fun evalProgress(current: Int, total: Int): String =
        evalProgressTemplate.replace("{current}", current.toString()).replace("{total}", total.toString())
    fun evalScore(correct: Int, total: Int, word: String): String =
        evalScoreTemplate
            .replace("{correct}", correct.toString())
            .replace("{total}", total.toString())
            .replace("{word}", word)
}

object SalaStrings {

    fun languageCode(language: String): String {
        val lower = language.trim().lowercase(Locale.ROOT)
        return when {
            lower.startsWith("en") -> "en"
            lower.startsWith("pt") || lower.startsWith("port") -> "pt"
            lower.startsWith("it") -> "it"
            else -> "es"
        }
    }

    fun forLanguage(language: String): SalaUiStrings = when (languageCode(language)) {
        "en" -> englishStrings
        "pt" -> portugueseStrings
        "it" -> italianStrings
        else -> spanishStrings
    }

    fun defaultParagraphFor(language: String): String = forLanguage(language).sampleParagraphs.first().text
    fun defaultWordFor(language: String): String = forLanguage(language).sampleParagraphs.first().highlightWord

    fun isBuiltInSample(paragraph: String): Boolean {
        val trimmed = paragraph.trim()
        return listOf(spanishStrings, englishStrings, portugueseStrings, italianStrings).any { lang ->
            lang.sampleParagraphs.any { it.text.trim() == trimmed }
        }
    }

    private val spanishStrings = SalaUiStrings(
        langCode = "es",
        demoModePrefix = "Modo Demo",
        backContentDesc = "Atrás",
        loading = "Cargando...",

        homeSubtitle = "TU ESPACIO DE LECTURA",
        homeGreeting = "¡Hola, Mateo!",
        homeTagline = "Aprende a tu ritmo, una palabra a la vez.",
        homeReadingLanguage = "Idioma de lectura",
        homeScannerCardTitle = "Hoy practicaremos con un texto de Estudios Sociales.",
        homeScanButton = "Escanear texto del libro",
        homeAutonomyTitle = "Nivel de Autonomía",
        autonomyInitial = "Inicial",
        autonomyIntermediate = "Intermedio",
        autonomyAdvanced = "Avanzado",
        homeCurrentWordTemplate = "Palabra actual: «{word}». Toca aquí para continuar la lectura.",

        scannerTitle = "Escáner de texto",
        scannerSubtitle = "Alinea el párrafo, edítalo o prueba con otro texto escolar.",
        scannerSamplesLabel = "Textos de prueba rápidos:",
        scannerOcrLive = "OCR en vivo",
        scannerEditing = "Editando párrafo",
        scannerLanguagePrefix = "Idioma",
        scannerEditButton = "Editar texto",
        scannerDoneButton = "Listo",
        scannerCustomTag = "TEXTO PERSONALIZADO",
        scannerFieldLabel = "Párrafo capturado",
        scannerFieldPlaceholder = "Escribe o pega aquí un párrafo escolar...",
        scannerEmptyHint = "Toca «Editar texto» para ingresar un párrafo escolar.",
        scannerTapTip = "Podrás pulsar cualquier palabra de este párrafo en la siguiente pantalla.",
        scannerWordsReadyTemplate = "Texto listo · {count} palabras detectadas",
        scannerEnterSentence = "Ingresa al menos una oración para continuar",
        scannerConfirmButton = "Confirmar y Aprender",
        sampleParagraphs = listOf(
            SampleParagraphItem(
                chipLabel = "Atenas (Sociales)",
                subjectTag = "ESTUDIOS SOCIALES · UNIDAD 3",
                text = "Durante la asamblea ciudadana de Atenas, todos los miembros votaron de forma unánime a favor de la nueva ley de convivencia.",
                highlightWord = "unánime"
            ),
            SampleParagraphItem(
                chipLabel = "Convivencia escolar",
                subjectTag = "EDUCACIÓN CÍVICA · UNIDAD 2",
                text = "En la asamblea del aula, los miembros escucharon cada propuesta con respeto y votaron una nueva norma de convivencia basada en la democracia.",
                highlightWord = "democracia"
            ),
            SampleParagraphItem(
                chipLabel = "Ecosistema (Ciencias)",
                subjectTag = "CIENCIAS NATURALES · UNIDAD 4",
                text = "En un ecosistema saludable, las plantas, el agua y los animales mantienen un equilibrio constante que permite proteger la biodiversidad de la región.",
                highlightWord = "ecosistema"
            )
        ),

        readingTag = "LECTURA ASISTIDA",
        readingTitle = "Escucha y comprende",
        readingSubtitle = "Pulsa cualquier palabra del párrafo para escuchar su explicación en contexto.",
        readingCapturedLabel = "TEXTO CAPTURADO · TOCA UNA PALABRA",
        readingContextTitle = "EXPLICACIÓN EN CONTEXTO",
        readingWordPrefix = "Palabra",
        readingListen = "Escuchar",
        readingPause = "Pausar",
        readingAnalyzingTemplate = "Analizando «{word}» en el párrafo...",
        readingInParagraph = "En el párrafo",
        readingEverydayExample = "Ejemplo cotidiano",
        readingTipPrefix = "Pista",
        readingAudioParagraph = "Audio del párrafo",
        readingSpeakingParagraph = "Leyendo párrafo...",
        readingAdaptedTitle = "LECTURA ADAPTADA",
        readingGoToGlossaryTemplate = "Ver Glosario Visual de «{word}»",
        ttsPreparingToast = "Preparando voz de lectura...",

        glossaryTag = "GLOSARIO VISUAL CONTRASTANTE",
        glossaryListenVisual = "Escuchar explicación visual (Audio)",
        glossaryPauseVisual = "Pausar explicación visual",
        glossaryInYourParagraph = "EN TU PÁRRAFO",
        glossaryMemoryTipTitle = "Pista para recordar",
        glossaryGoToEvalTemplate = "Ir a la Evaluación de «{word}»",
        glossaryFallbackTitleTemplate = "¿Qué significa «{word}»?",
        glossaryFallbackSummary = "Comparando escenas visuales para comprender la palabra.",

        evalTag = "EVALUACIÓN",
        evalProgressTemplate = "Pregunta {current} de {total}",
        evalRepeatQuestion = "Repetir pregunta",
        evalSpinQuestion = "Girar pregunta",
        evalStep1 = "1. Selecciona la imagen correcta",
        evalOptionA = "Opción A",
        evalOptionB = "Opción B",
        evalStep2 = "2. Explica por qué elegiste esa imagen",
        evalStep2Hint = "Puedes responder con tu voz, elegir una sugerencia o redactar tu respuesta.",
        evalMicTitle = "Responder con tu voz",
        evalListening = "Escuchando...",
        evalListeningNow = "Escuchando... habla ahora",
        evalListeningExplain = "Escuchando tu explicación...",
        evalProcessingVoice = "Procesando voz...",
        evalVoiceTranscribed = "Voz transcrita al campo de respuesta.",
        evalVoiceNoText = "No se reconoció texto. Intenta de nuevo.",
        evalMicStopped = "Micrófono detenido.",
        evalMicDefaultStatus = "Pulsa el micrófono para explicar con tu voz.",
        evalMicUnavailable = "Este dispositivo no tiene reconocimiento de voz disponible. Puedes escribir o usar sugerencias.",
        evalMicPermissionDenied = "Permiso de micrófono denegado. Puedes escribir o tocar una sugerencia.",
        evalMicPermissionToast = "Activa el permiso de micrófono para responder por voz.",
        evalMicStartFailed = "No se pudo activar el micrófono. Puedes redactar tu respuesta.",
        evalSuggestionsLabel = "Sugerencias rápidas (toca una para completar):",
        evalFieldLabel = "Tu explicación",
        evalFieldPlaceholder = "Escribe aquí por qué elegiste esa imagen...",
        evalCheckButton = "Comprobar respuesta",
        evalGoodJob = "¡Buen trabajo!",
        evalReviewTogether = "Revisemos juntos",
        evalNextQuestion = "Siguiente pregunta",
        evalFinishButton = "Finalizar evaluación",
        evalCompletedTitle = "¡Evaluación completada!",
        evalScoreTemplate = "Lograste {correct} de {total} respuestas correctas sobre la palabra «{word}».",
        evalAutonomyUpdated = "Tu nivel de autonomía se ha actualizado en Inicio.",
        evalPracticeAgain = "Practicar otra vez",
        evalBackHome = "Volver al Inicio"
    )

    private val englishStrings = SalaUiStrings(
        langCode = "en",
        demoModePrefix = "Demo Mode",
        backContentDesc = "Back",
        loading = "Loading...",

        homeSubtitle = "YOUR READING SPACE",
        homeGreeting = "Hi, Mateo!",
        homeTagline = "Learn at your own pace, one word at a time.",
        homeReadingLanguage = "Reading language",
        homeScannerCardTitle = "Today we will practice with a Social Studies text.",
        homeScanButton = "Scan book text",
        homeAutonomyTitle = "Autonomy Level",
        autonomyInitial = "Beginner",
        autonomyIntermediate = "Intermediate",
        autonomyAdvanced = "Advanced",
        homeCurrentWordTemplate = "Current word: “{word}”. Tap here to continue reading.",

        scannerTitle = "Text Scanner",
        scannerSubtitle = "Align the paragraph, edit it, or try another school text.",
        scannerSamplesLabel = "Quick sample texts:",
        scannerOcrLive = "Live OCR",
        scannerEditing = "Editing paragraph",
        scannerLanguagePrefix = "Language",
        scannerEditButton = "Edit text",
        scannerDoneButton = "Done",
        scannerCustomTag = "CUSTOM TEXT",
        scannerFieldLabel = "Captured paragraph",
        scannerFieldPlaceholder = "Type or paste a school paragraph here...",
        scannerEmptyHint = "Tap “Edit text” to enter a school paragraph.",
        scannerTapTip = "You will be able to tap any word in this paragraph on the next screen.",
        scannerWordsReadyTemplate = "Text ready · {count} words detected",
        scannerEnterSentence = "Enter at least one sentence to continue",
        scannerConfirmButton = "Confirm & Learn",
        sampleParagraphs = listOf(
            SampleParagraphItem(
                chipLabel = "Athens (Social Studies)",
                subjectTag = "SOCIAL STUDIES · UNIT 3",
                text = "During the citizen assembly in Athens, all members voted unanimously in favor of the new coexistence law.",
                highlightWord = "unanimously"
            ),
            SampleParagraphItem(
                chipLabel = "School Democracy",
                subjectTag = "CIVICS · UNIT 2",
                text = "In the classroom assembly, all members listened respectfully and voted for a new coexistence rule based on democracy.",
                highlightWord = "democracy"
            ),
            SampleParagraphItem(
                chipLabel = "Ecosystem (Science)",
                subjectTag = "NATURAL SCIENCE · UNIT 4",
                text = "In a healthy ecosystem, plants, water, and animals keep a steady balance that protects local biodiversity.",
                highlightWord = "ecosystem"
            )
        ),

        readingTag = "ASSISTED READING",
        readingTitle = "Listen and understand",
        readingSubtitle = "Tap any word in the paragraph to hear its explanation in context.",
        readingCapturedLabel = "CAPTURED TEXT · TAP ANY WORD",
        readingContextTitle = "EXPLANATION IN CONTEXT",
        readingWordPrefix = "Word",
        readingListen = "Listen",
        readingPause = "Pause",
        readingAnalyzingTemplate = "Analyzing “{word}” in the paragraph...",
        readingInParagraph = "In the paragraph",
        readingEverydayExample = "Everyday example",
        readingTipPrefix = "Tip",
        readingAudioParagraph = "Paragraph audio",
        readingSpeakingParagraph = "Reading paragraph...",
        readingAdaptedTitle = "ADAPTED READING",
        readingGoToGlossaryTemplate = "View Visual Glossary for “{word}”",
        ttsPreparingToast = "Preparing reading voice...",

        glossaryTag = "CONTRASTING VISUAL GLOSSARY",
        glossaryListenVisual = "Listen to visual explanation (Audio)",
        glossaryPauseVisual = "Pause visual explanation",
        glossaryInYourParagraph = "IN YOUR PARAGRAPH",
        glossaryMemoryTipTitle = "Memory tip",
        glossaryGoToEvalTemplate = "Go to Evaluation for “{word}”",
        glossaryFallbackTitleTemplate = "What does “{word}” mean?",
        glossaryFallbackSummary = "Comparing visual scenes to understand the word.",

        evalTag = "EVALUATION",
        evalProgressTemplate = "Question {current} of {total}",
        evalRepeatQuestion = "Repeat question",
        evalSpinQuestion = "Spin question",
        evalStep1 = "1. Select the correct image",
        evalOptionA = "Option A",
        evalOptionB = "Option B",
        evalStep2 = "2. Explain why you chose that image",
        evalStep2Hint = "You can answer with your voice, choose a suggestion, or type your answer.",
        evalMicTitle = "Answer with your voice",
        evalListening = "Listening...",
        evalListeningNow = "Listening... speak now",
        evalListeningExplain = "Listening to your explanation...",
        evalProcessingVoice = "Processing voice...",
        evalVoiceTranscribed = "Voice transcribed into your answer.",
        evalVoiceNoText = "No speech recognized. Please try again.",
        evalMicStopped = "Microphone stopped.",
        evalMicDefaultStatus = "Tap the microphone to explain with your voice.",
        evalMicUnavailable = "Speech recognition is not available on this device. You can type or pick a suggestion.",
        evalMicPermissionDenied = "Microphone permission denied. You can type or tap a suggestion.",
        evalMicPermissionToast = "Enable microphone permission to answer by voice.",
        evalMicStartFailed = "Could not start the microphone. You can type your answer.",
        evalSuggestionsLabel = "Quick suggestions (tap one to fill):",
        evalFieldLabel = "Your explanation",
        evalFieldPlaceholder = "Write here why you chose that image...",
        evalCheckButton = "Check answer",
        evalGoodJob = "Great job!",
        evalReviewTogether = "Let's review together",
        evalNextQuestion = "Next question",
        evalFinishButton = "Finish evaluation",
        evalCompletedTitle = "Evaluation completed!",
        evalScoreTemplate = "You got {correct} out of {total} correct answers for the word “{word}”.",
        evalAutonomyUpdated = "Your autonomy level has been updated on Home.",
        evalPracticeAgain = "Practice again",
        evalBackHome = "Back to Home"
    )

    private val portugueseStrings = SalaUiStrings(
        langCode = "pt",
        demoModePrefix = "Modo Demo",
        backContentDesc = "Voltar",
        loading = "Carregando...",

        homeSubtitle = "SEU ESPAÇO DE LEITURA",
        homeGreeting = "Olá, Mateo!",
        homeTagline = "Aprenda no seu ritmo, uma palavra de cada vez.",
        homeReadingLanguage = "Idioma de leitura",
        homeScannerCardTitle = "Hoje vamos praticar com um texto de Estudos Sociais.",
        homeScanButton = "Escanear texto do livro",
        homeAutonomyTitle = "Nível de Autonomia",
        autonomyInitial = "Inicial",
        autonomyIntermediate = "Intermediário",
        autonomyAdvanced = "Avançado",
        homeCurrentWordTemplate = "Palavra atual: «{word}». Toque aqui para continuar a leitura.",

        scannerTitle = "Scanner de texto",
        scannerSubtitle = "Alinhe o parágrafo, edite-o ou teste outro texto escolar.",
        scannerSamplesLabel = "Textos de exemplo rápidos:",
        scannerOcrLive = "OCR ao vivo",
        scannerEditing = "Editando parágrafo",
        scannerLanguagePrefix = "Idioma",
        scannerEditButton = "Editar texto",
        scannerDoneButton = "Pronto",
        scannerCustomTag = "TEXTO PERSONALIZADO",
        scannerFieldLabel = "Parágrafo capturado",
        scannerFieldPlaceholder = "Digite ou cole aqui um parágrafo escolar...",
        scannerEmptyHint = "Toque em «Editar texto» para inserir um parágrafo escolar.",
        scannerTapTip = "Você poderá tocar em qualquer palavra deste parágrafo na próxima tela.",
        scannerWordsReadyTemplate = "Texto pronto · {count} palavras detectadas",
        scannerEnterSentence = "Insira pelo menos uma frase para continuar",
        scannerConfirmButton = "Confirmar e Aprender",
        sampleParagraphs = listOf(
            SampleParagraphItem(
                chipLabel = "Atenas (Sociais)",
                subjectTag = "ESTUDOS SOCIAIS · UNIDADE 3",
                text = "Durante a assembleia cidadã de Atenas, todos os membros votaram de forma unânime a favor da nova lei de convivência.",
                highlightWord = "unânime"
            ),
            SampleParagraphItem(
                chipLabel = "Convivência escolar",
                subjectTag = "EDUCAÇÃO CÍVICA · UNIDADE 2",
                text = "Na assembleia da sala, os membros ouviram cada proposta com respeito e votaram uma nova norma de convivência baseada na democracia.",
                highlightWord = "democracia"
            ),
            SampleParagraphItem(
                chipLabel = "Ecossistema (Ciências)",
                subjectTag = "CIÊNCIAS NATURAIS · UNIDADE 4",
                text = "Em um ecossistema saudável, as plantas, a água e os animais mantêm um equilíbrio constante para proteger a biodiversidade da região.",
                highlightWord = "ecossistema"
            )
        ),

        readingTag = "LEITURA ASSISTIDA",
        readingTitle = "Ouça e compreenda",
        readingSubtitle = "Toque em qualquer palavra do parágrafo para ouvir sua explicação no contexto.",
        readingCapturedLabel = "TEXTO CAPTURADO · TOQUE UMA PALAVRA",
        readingContextTitle = "EXPLICAÇÃO NO CONTEXTO",
        readingWordPrefix = "Palavra",
        readingListen = "Ouvir",
        readingPause = "Pausar",
        readingAnalyzingTemplate = "Analisando «{word}» no parágrafo...",
        readingInParagraph = "No parágrafo",
        readingEverydayExample = "Exemplo do dia a dia",
        readingTipPrefix = "Dica",
        readingAudioParagraph = "Áudio do parágrafo",
        readingSpeakingParagraph = "Lendo parágrafo...",
        readingAdaptedTitle = "LEITURA ADAPTADA",
        readingGoToGlossaryTemplate = "Ver Glossário Visual de «{word}»",
        ttsPreparingToast = "Preparando voz de leitura...",

        glossaryTag = "GLOSSÁRIO VISUAL CONTRASTANTE",
        glossaryListenVisual = "Ouvir explicação visual (Áudio)",
        glossaryPauseVisual = "Pausar explicação visual",
        glossaryInYourParagraph = "NO SEU PARÁGRAFO",
        glossaryMemoryTipTitle = "Dica para lembrar",
        glossaryGoToEvalTemplate = "Ir para a Avaliação de «{word}»",
        glossaryFallbackTitleTemplate = "O que significa «{word}»?",
        glossaryFallbackSummary = "Comparando cenas visuais para entender a palavra.",

        evalTag = "AVALIAÇÃO",
        evalProgressTemplate = "Pergunta {current} de {total}",
        evalRepeatQuestion = "Repetir pergunta",
        evalSpinQuestion = "Girar pergunta",
        evalStep1 = "1. Selecione a imagem correta",
        evalOptionA = "Opção A",
        evalOptionB = "Opção B",
        evalStep2 = "2. Explique por que você escolheu essa imagem",
        evalStep2Hint = "Você pode responder com sua voz, escolher uma sugestão ou escrever sua resposta.",
        evalMicTitle = "Responder com sua voz",
        evalListening = "Ouvindo...",
        evalListeningNow = "Ouvindo... fale agora",
        evalListeningExplain = "Ouvindo sua explicação...",
        evalProcessingVoice = "Processando voz...",
        evalVoiceTranscribed = "Voz transcrita no campo de resposta.",
        evalVoiceNoText = "Nenhum texto reconhecido. Tente novamente.",
        evalMicStopped = "Microfone parado.",
        evalMicDefaultStatus = "Toque no microfone para explicar com sua voz.",
        evalMicUnavailable = "Reconhecimento de voz indisponível neste dispositivo. Você pode escrever ou usar sugestões.",
        evalMicPermissionDenied = "Permissão de microfone negada. Você pode escrever ou tocar em uma sugestão.",
        evalMicPermissionToast = "Ative a permissão de microfone para responder por voz.",
        evalMicStartFailed = "Não foi possível ativar o microfone. Você pode escrever sua resposta.",
        evalSuggestionsLabel = "Sugestões rápidas (toque em uma para preencher):",
        evalFieldLabel = "Sua explicação",
        evalFieldPlaceholder = "Escreva aqui por que você escolheu essa imagem...",
        evalCheckButton = "Verificar resposta",
        evalGoodJob = "Bom trabalho!",
        evalReviewTogether = "Vamos revisar juntos",
        evalNextQuestion = "Próxima pergunta",
        evalFinishButton = "Finalizar avaliação",
        evalCompletedTitle = "Avaliação concluída!",
        evalScoreTemplate = "Você acertou {correct} de {total} perguntas sobre a palavra «{word}».",
        evalAutonomyUpdated = "Seu nível de autonomia foi atualizado no Início.",
        evalPracticeAgain = "Praticar novamente",
        evalBackHome = "Voltar ao Início"
    )

    private val italianStrings = SalaUiStrings(
        langCode = "it",
        demoModePrefix = "Modalità Demo",
        backContentDesc = "Indietro",
        loading = "Caricamento...",

        homeSubtitle = "IL TUO SPAZIO DI LETTURA",
        homeGreeting = "Ciao, Mateo!",
        homeTagline = "Impara al tuo ritmo, una parola alla volta.",
        homeReadingLanguage = "Lingua di lettura",
        homeScannerCardTitle = "Oggi ci eserciteremo con un testo di Studi Sociali.",
        homeScanButton = "Scansiona testo del libro",
        homeAutonomyTitle = "Livello di Autonomia",
        autonomyInitial = "Iniziale",
        autonomyIntermediate = "Intermedio",
        autonomyAdvanced = "Avanzato",
        homeCurrentWordTemplate = "Parola attuale: «{word}». Tocca qui per continuare la lettura.",

        scannerTitle = "Scanner di testo",
        scannerSubtitle = "Allinea il paragrafo, modificalo o prova un altro testo scolastico.",
        scannerSamplesLabel = "Testi di prova rapidi:",
        scannerOcrLive = "OCR dal vivo",
        scannerEditing = "Modifica paragrafo",
        scannerLanguagePrefix = "Lingua",
        scannerEditButton = "Modifica testo",
        scannerDoneButton = "Fatto",
        scannerCustomTag = "TESTO PERSONALIZZATO",
        scannerFieldLabel = "Paragrafo acquisito",
        scannerFieldPlaceholder = "Scrivi o incolla qui un paragrafo scolastico...",
        scannerEmptyHint = "Tocca «Modifica testo» per inserire un paragrafo scolastico.",
        scannerTapTip = "Potrai toccare qualsiasi parola di questo paragrafo nella schermata successiva.",
        scannerWordsReadyTemplate = "Testo pronto · {count} parole rilevate",
        scannerEnterSentence = "Inserisci almeno una frase per continuare",
        scannerConfirmButton = "Conferma e Impara",
        sampleParagraphs = listOf(
            SampleParagraphItem(
                chipLabel = "Atene (Sociali)",
                subjectTag = "STUDI SOCIALI · UNITÀ 3",
                text = "Durante l'assemblea cittadina di Atene, tutti i membri hanno votato in modo unanime a favore della nuova legge di convivenza.",
                highlightWord = "unanime"
            ),
            SampleParagraphItem(
                chipLabel = "Convivenza scolastica",
                subjectTag = "EDUCAZIONE CIVICA · UNITÀ 2",
                text = "Nell'assemblea di classe, i membri hanno ascoltato ogni proposta con rispetto e hanno votato una nuova regola di convivenza basata sulla democrazia.",
                highlightWord = "democrazia"
            ),
            SampleParagraphItem(
                chipLabel = "Ecosistema (Scienze)",
                subjectTag = "SCIENZE NATURALI · UNITÀ 4",
                text = "In un ecosistema sano, le piante, l'acqua e gli animali mantengono un equilibrio costante che protegge la biodiversità della regione.",
                highlightWord = "ecosistema"
            )
        ),

        readingTag = "LETTURA ASSISTITA",
        readingTitle = "Ascolta e comprendi",
        readingSubtitle = "Tocca qualsiasi parola del paragrafo per ascoltare la sua spiegazione nel contesto.",
        readingCapturedLabel = "TESTO ACQUISITO · TOCCA UNA PAROLA",
        readingContextTitle = "SPIEGAZIONE NEL CONTESTO",
        readingWordPrefix = "Parola",
        readingListen = "Ascolta",
        readingPause = "Pausa",
        readingAnalyzingTemplate = "Analisi di «{word}» nel paragrafo...",
        readingInParagraph = "Nel paragrafo",
        readingEverydayExample = "Esempio quotidiano",
        readingTipPrefix = "Consiglio",
        readingAudioParagraph = "Audio del paragrafo",
        readingSpeakingParagraph = "Lettura del paragrafo...",
        readingAdaptedTitle = "LETTURA ADATTATA",
        readingGoToGlossaryTemplate = "Vedi Glossario Visivo di «{word}»",
        ttsPreparingToast = "Preparazione voce di lettura...",

        glossaryTag = "GLOSSARIO VISIVO A CONTRASTO",
        glossaryListenVisual = "Ascolta spiegazione visiva (Audio)",
        glossaryPauseVisual = "Metti in pausa",
        glossaryInYourParagraph = "NEL TUO PARAGRAFO",
        glossaryMemoryTipTitle = "Consiglio per ricordare",
        glossaryGoToEvalTemplate = "Vai alla Valutazione di «{word}»",
        glossaryFallbackTitleTemplate = "Cosa significa «{word}»?",
        glossaryFallbackSummary = "Confronto tra scene visive per comprendere la parola.",

        evalTag = "VALUTAZIONE",
        evalProgressTemplate = "Domanda {current} di {total}",
        evalRepeatQuestion = "Ripeti domanda",
        evalSpinQuestion = "Cambia domanda",
        evalStep1 = "1. Seleziona l'immagine corretta",
        evalOptionA = "Opzione A",
        evalOptionB = "Opzione B",
        evalStep2 = "2. Spiega perché hai scelto questa immagine",
        evalStep2Hint = "Puoi rispondere con la voce, scegliere un suggerimento o scrivere la risposta.",
        evalMicTitle = "Rispondi con la voce",
        evalListening = "In ascolto...",
        evalListeningNow = "In ascolto... parla ora",
        evalListeningExplain = "Ascolto la tua spiegazione...",
        evalProcessingVoice = "Elaborazione voce...",
        evalVoiceTranscribed = "Voce trascritta nel campo di risposta.",
        evalVoiceNoText = "Nessun testo riconosciuto. Riprova.",
        evalMicStopped = "Microfono fermo.",
        evalMicDefaultStatus = "Tocca il microfono per spiegare con la voce.",
        evalMicUnavailable = "Riconoscimento vocale non disponibile su questo dispositivo. Puoi scrivere o usare i suggerimenti.",
        evalMicPermissionDenied = "Permesso microfono negato. Puoi scrivere o toccare un suggerimento.",
        evalMicPermissionToast = "Attiva il permesso microfono per rispondere a voce.",
        evalMicStartFailed = "Impossibile avviare il microfono. Puoi scrivere la risposta.",
        evalSuggestionsLabel = "Suggerimenti rapidi (tocca uno per completare):",
        evalFieldLabel = "La tua spiegazione",
        evalFieldPlaceholder = "Scrivi qui perché hai scelto questa immagine...",
        evalCheckButton = "Verifica risposta",
        evalGoodJob = "Ottimo lavoro!",
        evalReviewTogether = "Rivediamo insieme",
        evalNextQuestion = "Prossima domanda",
        evalFinishButton = "Termina valutazione",
        evalCompletedTitle = "Valutazione completata!",
        evalScoreTemplate = "Hai ottenuto {correct} risposte corrette su {total} per la parola «{word}».",
        evalAutonomyUpdated = "Il tuo livello di autonomia è stato aggiornato nella Home.",
        evalPracticeAgain = "Esercitati di nuovo",
        evalBackHome = "Torna alla Home"
    )
}
