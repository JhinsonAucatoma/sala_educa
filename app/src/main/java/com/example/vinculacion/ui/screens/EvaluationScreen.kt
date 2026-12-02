package com.example.vinculacion.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.vinculacion.LocalSalaSharedState
import com.example.vinculacion.data.EvaluationFeedback
import com.example.vinculacion.data.EvaluationQuestion
import com.example.vinculacion.data.EvaluationVisualOption
import com.example.vinculacion.data.SalaAiService
import com.example.vinculacion.data.SalaStrings
import kotlinx.coroutines.launch
import java.util.Locale

private const val UTTERANCE_EVAL_QUESTION = "sala_eval_question_tts"
private const val UTTERANCE_EVAL_FEEDBACK = "sala_eval_feedback_tts"

private fun resolveEvalLanguageTag(language: String): String {
    return when (SalaStrings.languageCode(language)) {
        "en" -> "en-US"
        "pt" -> "pt-BR"
        "it" -> "it-IT"
        else -> "es-ES"
    }
}

private fun configureEvalTtsLocale(tts: TextToSpeech, language: String) {
    try {
        val tag = resolveEvalLanguageTag(language)
        val res = tts.setLanguage(Locale.forLanguageTag(tag))
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = when {
                tag.startsWith("es") -> Locale.forLanguageTag("es-MX")
                tag.startsWith("pt") -> Locale.forLanguageTag("pt-PT")
                else -> Locale.getDefault()
            }
            val fbRes = tts.setLanguage(fallback)
            if (fbRes == TextToSpeech.LANG_MISSING_DATA || fbRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault())
            }
        }
    } catch (_: Exception) {
        // Evita cierres si TTS no está disponible
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EvaluationScreen(
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit
) {
    val context = LocalContext.current
    val sharedState = LocalSalaSharedState.current
    val strings = remember(sharedState.selectedLanguage) {
        SalaStrings.forLanguage(sharedState.selectedLanguage)
    }
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var questions by remember { mutableStateOf<List<EvaluationQuestion>>(emptyList()) }
    var currentQuestionIndex by remember { mutableIntStateOf(0) }
    var spinCount by remember { mutableIntStateOf(0) }

    var selectedOptionId by remember { mutableStateOf<String?>(null) }
    var studentAnswerText by remember { mutableStateOf("") }
    var currentFeedback by remember { mutableStateOf<EvaluationFeedback?>(null) }

    var answeredQuestionIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var correctQuestionIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var isTestCompleted by remember { mutableStateOf(false) }
    var autonomyUpdated by remember { mutableStateOf(false) }

    // Estados de TTS
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var isTtsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }

    // Estados de SpeechRecognizer
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var isListening by remember { mutableStateOf(false) }
    var voiceStatusMessage by remember(strings) { mutableStateOf(strings.evalMicDefaultStatus) }

    val spinAngle by animateFloatAsState(
        targetValue = spinCount * 360f,
        animationSpec = tween(durationMillis = 420),
        label = "spin_question_icon"
    )

    // Carga dinámica de preguntas según la palabra seleccionada, párrafo e idioma
    LaunchedEffect(sharedState.selectedWord, sharedState.capturedParagraph, sharedState.selectedLanguage) {
        questions = try {
            SalaAiService.generateQuestionsForWord(
                word = sharedState.selectedWord,
                paragraph = sharedState.capturedParagraph,
                language = sharedState.selectedLanguage
            )
        } catch (_: Exception) {
            emptyList()
        }
        currentQuestionIndex = 0
        selectedOptionId = null
        studentAnswerText = ""
        currentFeedback = null
        answeredQuestionIds = emptySet()
        correctQuestionIds = emptySet()
        isTestCompleted = false
        autonomyUpdated = false
        voiceStatusMessage = strings.evalMicDefaultStatus
    }

    // Inicialización y liberación segura de TextToSpeech
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        try {
            engine = TextToSpeech(context) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        try {
                            engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    mainHandler.post { isSpeaking = true }
                                }

                                override fun onDone(utteranceId: String?) {
                                    mainHandler.post { isSpeaking = false }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    mainHandler.post { isSpeaking = false }
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    mainHandler.post { isSpeaking = false }
                                }

                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    mainHandler.post {
                                        if (!interrupted) isSpeaking = false
                                    }
                                }
                            })
                            isTtsReady = true
                        } catch (_: Exception) {
                            isTtsReady = false
                        }
                    }
                }
            }
        } catch (_: Exception) {
            engine = null
            isTtsReady = false
        }
        ttsEngine = engine
        onDispose {
            try {
                engine?.stop()
                engine?.shutdown()
            } catch (_: Exception) {
                // Liberación segura
            }
            ttsEngine = null
            isTtsReady = false
            isSpeaking = false
        }
    }

    LaunchedEffect(isTtsReady, sharedState.selectedLanguage) {
        val engine = ttsEngine
        if (isTtsReady && engine != null) {
            configureEvalTtsLocale(engine, sharedState.selectedLanguage)
        }
    }

    fun stopTts() {
        try {
            ttsEngine?.stop()
        } catch (_: Exception) {
            // Ignora error al detener
        }
        isSpeaking = false
    }

    fun speakEval(text: String, utteranceId: String) {
        val engine = ttsEngine
        if (!isTtsReady || engine == null) {
            Toast.makeText(context, strings.ttsPreparingToast, Toast.LENGTH_SHORT).show()
            return
        }
        if (text.isBlank()) return
        try {
            configureEvalTtsLocale(engine, sharedState.selectedLanguage)
            engine.setSpeechRate(0.95f)
            isSpeaking = true
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (_: Exception) {
            isSpeaking = false
        }
    }

    // Inicialización y liberación segura de SpeechRecognizer
    DisposableEffect(context, strings) {
        val recognizer = try {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            isListening = true
                            voiceStatusMessage = strings.evalListeningNow
                        }

                        override fun onBeginningOfSpeech() {
                            isListening = true
                            voiceStatusMessage = strings.evalListeningExplain
                        }

                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            isListening = false
                            voiceStatusMessage = strings.evalProcessingVoice
                        }

                        override fun onError(error: Int) {
                            isListening = false
                            voiceStatusMessage = when (error) {
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> strings.evalMicPermissionDenied
                                else -> strings.evalMicStartFailed
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            isListening = false
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val spoken = matches?.firstOrNull()?.trim().orEmpty()
                            if (spoken.isNotEmpty()) {
                                studentAnswerText = if (studentAnswerText.isBlank()) {
                                    spoken
                                } else {
                                    "${studentAnswerText.trim()} $spoken"
                                }
                                voiceStatusMessage = strings.evalVoiceTranscribed
                            } else {
                                voiceStatusMessage = strings.evalVoiceNoText
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                                .orEmpty()
                            if (partial.isNotEmpty()) {
                                voiceStatusMessage = "${strings.evalListening} “$partial”"
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
        speechRecognizer = recognizer

        onDispose {
            try {
                recognizer?.cancel()
                recognizer?.destroy()
            } catch (_: Exception) {
                // Liberación segura
            }
            speechRecognizer = null
            isListening = false
        }
    }

    fun startVoiceListening() {
        stopTts()
        val recognizer = speechRecognizer
        if (recognizer == null) {
            voiceStatusMessage = strings.evalMicUnavailable
            Toast.makeText(context, strings.evalMicUnavailable, Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolveEvalLanguageTag(sharedState.selectedLanguage))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            isListening = true
            voiceStatusMessage = strings.evalListeningNow
            recognizer.startListening(intent)
        } catch (_: Exception) {
            isListening = false
            voiceStatusMessage = strings.evalMicStartFailed
        }
    }

    fun stopVoiceListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
            // Ignora error al detener
        }
        isListening = false
        voiceStatusMessage = strings.evalMicStopped
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceListening()
        } else {
            voiceStatusMessage = strings.evalMicPermissionDenied
            Toast.makeText(context, strings.evalMicPermissionToast, Toast.LENGTH_SHORT).show()
        }
    }

    fun handleMicClick() {
        if (isListening) {
            stopVoiceListening()
            return
        }
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            startVoiceListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val currentQuestion = questions.getOrNull(currentQuestionIndex)

    fun resetAttemptForCurrentQuestion() {
        selectedOptionId = null
        studentAnswerText = ""
        currentFeedback = null
        voiceStatusMessage = strings.evalMicDefaultStatus
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "SALA",
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = Color(0xFF1E3A8A)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        stopTts()
                        if (isListening) stopVoiceListening()
                        onNavigateBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backContentDesc
                        )
                    }
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                    ) {
                        Text(
                            text = "${strings.demoModePrefix} · ${sharedState.selectedLanguage}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFB45309)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        containerColor = Color(0xFFF8FAFC)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header & Dynamic Progress
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${strings.evalTag} · «${sharedState.selectedWord.uppercase(Locale.ROOT)}»",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00897B)
                    )
                    Text(
                        text = if (questions.isNotEmpty()) {
                            strings.evalProgress(currentQuestionIndex + 1, questions.size)
                        } else {
                            strings.loading
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF64748B)
                    )
                }

                // Dynamic segmented progress bars
                if (questions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        questions.forEachIndexed { idx, q ->
                            val isAnswered = q.id in answeredQuestionIds
                            val isCurrent = idx == currentQuestionIndex && !isTestCompleted
                            val barColor = when {
                                q.id in correctQuestionIds -> Color(0xFF16A34A)
                                isAnswered -> Color(0xFFF59E0B)
                                isCurrent -> Color(0xFF0D9488)
                                else -> Color(0xFFE2E8F0)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(barColor)
                            )
                        }
                    }
                }
            }

            if (isTestCompleted && questions.isNotEmpty()) {
                // Completion Summary Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .background(Color(0xFFDCFCE7), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Text(
                            text = strings.evalCompletedTitle,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = strings.evalScore(correctQuestionIds.size, questions.size, sharedState.selectedWord),
                            fontSize = 15.sp,
                            color = Color(0xFF475569),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = strings.evalAutonomyUpdated,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF0D9488),
                            textAlign = TextAlign.Center
                        )

                        Button(
                            onClick = {
                                currentQuestionIndex = 0
                                answeredQuestionIds = emptySet()
                                correctQuestionIds = emptySet()
                                isTestCompleted = false
                                autonomyUpdated = false
                                resetAttemptForCurrentQuestion()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.evalPracticeAgain, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        OutlinedButton(
                            onClick = {
                                stopTts()
                                onNavigateHome()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(strings.evalBackHome, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                        }
                    }
                }
            } else if (currentQuestion == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFF0D9488))
                }
            } else {
                // Animated Question Card with "Repetir pregunta" & "Girar pregunta"
                AnimatedContent(
                    targetState = currentQuestion,
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInHorizontally { it / 3 })
                            .togetherWith(fadeOut(tween(200)) + slideOutHorizontally { -it / 3 })
                    },
                    label = "evaluation_question_transition"
                ) { question ->
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = question.prompt,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = question.contextHint,
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Action Buttons: Repetir pregunta + Girar pregunta
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        if (isListening) stopVoiceListening()
                                        speakEval(question.ttsQuestionScript, UTTERANCE_EVAL_QUESTION)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color(0xFFE0F2FE),
                                        contentColor = Color(0xFF1E3A8A)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.evalRepeatQuestion,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                FilledTonalButton(
                                    onClick = {
                                        if (questions.size > 1) {
                                            stopTts()
                                            if (isListening) stopVoiceListening()
                                            spinCount += 1
                                            currentQuestionIndex = (currentQuestionIndex + 1) % questions.size
                                            resetAttemptForCurrentQuestion()
                                        }
                                    },
                                    enabled = questions.size > 1,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color(0xFFCCFBF1),
                                        contentColor = Color(0xFF0F766E)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Autorenew,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .graphicsLayer { rotationZ = spinAngle }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.evalSpinQuestion,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // 1. Selectable Contrasting Visual Cards
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.evalStep1,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        currentQuestion.visualOptions.forEachIndexed { idx, option ->
                            val optionLetter = if (idx == 0) strings.evalOptionA else strings.evalOptionB
                            SelectableVisualOptionCard(
                                optionLabel = optionLetter,
                                option = option,
                                isSelected = selectedOptionId == option.id,
                                showResultState = currentFeedback != null,
                                modifier = Modifier.weight(1f),
                                onSelect = {
                                    selectedOptionId = option.id
                                    if (currentFeedback != null) {
                                        currentFeedback = null
                                    }
                                }
                            )
                        }
                    }
                }

                // 2. Multimodal Answer Card (Voice SpeechRecognizer + Suggestion Chips + TextField)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.evalStep2,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = strings.evalStep2Hint,
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )

                        // Voice Mic Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isListening) Color(0xFFFEF2F2) else Color(0xFFF1F5F9))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(
                                onClick = { handleMicClick() },
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(
                                        color = if (isListening) Color(0xFFDC2626) else Color(0xFF1E3A8A),
                                        shape = CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = if (isListening) strings.evalMicStopped else strings.evalMicTitle,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isListening) strings.evalListening else strings.evalMicTitle,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isListening) Color(0xFFDC2626) else Color(0xFF1E293B)
                                )
                                Text(
                                    text = voiceStatusMessage,
                                    fontSize = 11.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                        }

                        // Quick Response Suggestion Chips
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = strings.evalSuggestionsLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0D9488)
                            )
                            currentQuestion.responseSuggestions.forEach { suggestion ->
                                val isChosenSuggestion = studentAnswerText.trim() == suggestion.trim()
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isChosenSuggestion) Color(0xFFCCFBF1) else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isChosenSuggestion) Color(0xFF0D9488) else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            studentAnswerText = suggestion
                                        }
                                ) {
                                    Text(
                                        text = suggestion,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        fontSize = 12.sp,
                                        color = if (isChosenSuggestion) Color(0xFF0F766E) else Color(0xFF334155),
                                        fontWeight = if (isChosenSuggestion) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        // Editable Text Response Field
                        OutlinedTextField(
                            value = studentAnswerText,
                            onValueChange = { studentAnswerText = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(strings.evalFieldLabel) },
                            placeholder = { Text(strings.evalFieldPlaceholder) },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF0D9488),
                                unfocusedBorderColor = Color(0xFFCBD5E1)
                            )
                        )
                    }
                }

                // Check Answer Button
                Button(
                    onClick = {
                        if (isListening) stopVoiceListening()
                        scope.launch {
                            val result = SalaAiService.evaluateStudentAnswer(
                                question = currentQuestion,
                                selectedOptionId = selectedOptionId,
                                answerText = studentAnswerText,
                                language = sharedState.selectedLanguage
                            )
                            currentFeedback = result
                            if (selectedOptionId != null) {
                                answeredQuestionIds = answeredQuestionIds + currentQuestion.id
                                if (result.isCorrect) {
                                    correctQuestionIds = correctQuestionIds + currentQuestion.id
                                }
                            }
                            speakEval(result.ttsFeedback, UTTERANCE_EVAL_FEEDBACK)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = strings.evalCheckButton,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // Feedback Card + Next / Finish Button
                val feedback = currentFeedback
                if (feedback != null) {
                    val fbContainer = if (feedback.isCorrect) Color(0xFFF0FDF4) else Color(0xFFFEF2F2)
                    val fbBorder = if (feedback.isCorrect) Color(0xFF86EFAC) else Color(0xFFFECACA)
                    val fbTitleColor = if (feedback.isCorrect) Color(0xFF15803D) else Color(0xFFDC2626)

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = fbContainer),
                        border = BorderStroke(1.5.dp, fbBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (feedback.isCorrect) strings.evalGoodJob else strings.evalReviewTogether,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fbTitleColor
                                )
                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = feedback.explanationQuality,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fbTitleColor
                                    )
                                }
                            }
                            Text(
                                text = feedback.message,
                                fontSize = 13.sp,
                                color = Color(0xFF1E293B)
                            )

                            val allAnswered = answeredQuestionIds.size >= questions.size
                            val isLastQuestion = currentQuestionIndex >= questions.lastIndex

                            Button(
                                onClick = {
                                    stopTts()
                                    if (allAnswered || isLastQuestion) {
                                        isTestCompleted = true
                                        if (!autonomyUpdated) {
                                            sharedState.onEvaluationCompleted(
                                                correctQuestionIds.size,
                                                questions.size
                                            )
                                            autonomyUpdated = true
                                        }
                                    } else {
                                        currentQuestionIndex += 1
                                        resetAttemptForCurrentQuestion()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (allAnswered || isLastQuestion) strings.evalFinishButton else strings.evalNextQuestion,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Back to Home Button
                OutlinedButton(
                    onClick = {
                        stopTts()
                        if (isListening) stopVoiceListening()
                        onNavigateHome()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = strings.evalBackHome,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectableVisualOptionCard(
    optionLabel: String,
    option: EvaluationVisualOption,
    isSelected: Boolean,
    showResultState: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit
) {
    val borderColor = when {
        showResultState && option.isCorrect -> Color(0xFF16A34A)
        showResultState && isSelected && !option.isCorrect -> Color(0xFFDC2626)
        isSelected -> Color(0xFF1E3A8A)
        else -> Color(0xFFCBD5E1)
    }
    val containerColor = when {
        showResultState && option.isCorrect -> Color(0xFFF0FDF4)
        showResultState && isSelected && !option.isCorrect -> Color(0xFFFEF2F2)
        isSelected -> Color(0xFFEFF6FF)
        else -> Color.White
    }

    Card(
        modifier = modifier.clickable { onSelect() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isSelected || showResultState) 2.5.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 3.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (isSelected) Color(0xFF1E3A8A) else Color(0xFFF1F5F9),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = optionLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color.White else Color(0xFF475569)
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = borderColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Reutiliza el componente vectorial Canvas del glosario
            VisualContrastSceneIllustration(
                sceneType = option.sceneType,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(RoundedCornerShape(10.dp))
            )

            Text(
                text = option.caption,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                textAlign = TextAlign.Center
            )
        }
    }
}
