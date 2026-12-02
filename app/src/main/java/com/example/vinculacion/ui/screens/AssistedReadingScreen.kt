package com.example.vinculacion.ui.screens

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vinculacion.LocalSalaSharedState
import com.example.vinculacion.data.SalaAiService
import com.example.vinculacion.data.SalaStrings
import java.util.Locale

private const val UTTERANCE_PARAGRAPH = "sala_paragraph_tts"
private const val UTTERANCE_EXPLANATION = "sala_explanation_tts"

private fun resolveTtsLocale(language: String): Locale {
    return when (SalaStrings.languageCode(language)) {
        "en" -> Locale.US
        "pt" -> Locale.forLanguageTag("pt-BR")
        "it" -> Locale.ITALIAN
        else -> Locale.forLanguageTag("es-ES")
    }
}

private fun configureTtsLanguage(tts: TextToSpeech, language: String) {
    try {
        val preferredLocale = resolveTtsLocale(language)
        val result = tts.setLanguage(preferredLocale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallbackLocale = when (preferredLocale.language) {
                "es" -> Locale.forLanguageTag("es-MX")
                "pt" -> Locale.forLanguageTag("pt-PT")
                else -> Locale.getDefault()
            }
            val fallbackResult = tts.setLanguage(fallbackLocale)
            if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault())
            }
        }
    } catch (_: Exception) {
        // Evita cierres si el emulador no tiene voces TTS instaladas
    }
}

/**
 * Layout propio estable basado en Compose Layout que envuelve palabras en múltiples líneas
 * sin depender de FlowRow experimental (evita NoSuchMethodError por diferencias de BOM).
 */
@Composable
private fun WordWrapFlowLayout(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 5.dp,
    verticalSpacing: Dp = 6.dp,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<List<Placeable>>()
        val rowHeights = mutableListOf<Int>()
        var currentRow = mutableListOf<Placeable>()
        var currentRowWidth = 0
        var currentRowHeight = 0

        measurables.forEach { measurable ->
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentRowWidth + hGap + placeable.width
            if (currentRow.isNotEmpty() && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowHeights.add(currentRowHeight)
                currentRow = mutableListOf(placeable)
                currentRowWidth = placeable.width
                currentRowHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentRowWidth = neededWidth
                currentRowHeight = maxOf(currentRowHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowHeights.add(currentRowHeight)
        }

        val totalHeight = if (rowHeights.isEmpty()) {
            0
        } else {
            rowHeights.sum() + vGap * (rowHeights.size - 1)
        }
        val layoutWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else currentRowWidth

        layout(
            width = layoutWidth.coerceIn(constraints.minWidth, constraints.maxWidth),
            height = totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        ) {
            var y = 0
            rows.forEachIndexed { rowIndex, row ->
                var x = 0
                row.forEach { placeable ->
                    placeable.placeRelative(x = x, y = y)
                    x += placeable.width + hGap
                }
                y += rowHeights[rowIndex] + vGap
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistedReadingScreen(
    onNavigateBack: () -> Unit,
    onNavigateToGlossary: () -> Unit
) {
    val context = LocalContext.current
    val sharedState = LocalSalaSharedState.current
    val strings = remember(sharedState.selectedLanguage) {
        SalaStrings.forLanguage(sharedState.selectedLanguage)
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var playbackSpeedLabel by remember { mutableStateOf("1.0x") }
    val speechRate = if (playbackSpeedLabel == "0.8x") 0.8f else 1.0f

    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var isTtsReady by remember { mutableStateOf(false) }
    var activeUtteranceId by remember { mutableStateOf<String?>(null) }
    var paragraphProgress by remember { mutableFloatStateOf(0f) }

    var pendingAutoSpeakWord by remember { mutableStateOf<String?>(null) }
    var adaptedReadingText by remember { mutableStateOf("") }

    val paragraphTokens = remember(sharedState.capturedParagraph) {
        sharedState.capturedParagraph
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
    }
    val totalParagraphChars = remember(sharedState.capturedParagraph) {
        sharedState.capturedParagraph.length.coerceAtLeast(1)
    }

    val isSpeakingParagraph = activeUtteranceId == UTTERANCE_PARAGRAPH
    val isSpeakingExplanation = activeUtteranceId == UTTERANCE_EXPLANATION

    // Inicialización y liberación segura del motor TextToSpeech real
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        try {
            engine = TextToSpeech(context) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        try {
                            engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    mainHandler.post {
                                        activeUtteranceId = utteranceId
                                        if (utteranceId == UTTERANCE_PARAGRAPH) {
                                            paragraphProgress = 0.05f
                                        }
                                    }
                                }

                                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                                    if (utteranceId == UTTERANCE_PARAGRAPH) {
                                        val progress = (end.toFloat() / totalParagraphChars.toFloat()).coerceIn(0.05f, 1f)
                                        mainHandler.post {
                                            paragraphProgress = progress
                                        }
                                    }
                                }

                                override fun onDone(utteranceId: String?) {
                                    mainHandler.post {
                                        if (activeUtteranceId == utteranceId) {
                                            activeUtteranceId = null
                                        }
                                        if (utteranceId == UTTERANCE_PARAGRAPH) {
                                            paragraphProgress = 1f
                                        }
                                    }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    mainHandler.post {
                                        if (activeUtteranceId == utteranceId) {
                                            activeUtteranceId = null
                                        }
                                    }
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    mainHandler.post {
                                        if (activeUtteranceId == utteranceId) {
                                            activeUtteranceId = null
                                        }
                                    }
                                }

                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    mainHandler.post {
                                        if (!interrupted && activeUtteranceId == utteranceId) {
                                            activeUtteranceId = null
                                        }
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
            activeUtteranceId = null
        }
    }

    // Configura idioma y velocidad de TTS en tiempo real
    LaunchedEffect(isTtsReady, sharedState.selectedLanguage, speechRate) {
        val engine = ttsEngine
        if (isTtsReady && engine != null) {
            configureTtsLanguage(engine, sharedState.selectedLanguage)
            try {
                engine.setSpeechRate(speechRate)
            } catch (_: Exception) {
                // Ignora si el motor TTS no está listo
            }
        }
    }

    fun speakText(text: String, utteranceId: String, rateOverride: Float = speechRate) {
        val engine = ttsEngine
        if (!isTtsReady || engine == null) {
            Toast.makeText(context, strings.ttsPreparingToast, Toast.LENGTH_SHORT).show()
            return
        }
        if (text.isBlank()) return
        try {
            configureTtsLanguage(engine, sharedState.selectedLanguage)
            engine.setSpeechRate(rateOverride)
            activeUtteranceId = utteranceId
            if (utteranceId == UTTERANCE_PARAGRAPH) {
                paragraphProgress = 0.05f
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (_: Exception) {
            activeUtteranceId = null
        }
    }

    fun stopSpeaking() {
        try {
            ttsEngine?.stop()
        } catch (_: Exception) {
            // Ignora error al detener
        }
        activeUtteranceId = null
    }

    // Genera la Lectura Adaptada según el párrafo e idioma activos
    LaunchedEffect(sharedState.capturedParagraph, sharedState.selectedLanguage) {
        adaptedReadingText = try {
            SalaAiService.simplifyText(
                originalText = sharedState.capturedParagraph,
                language = sharedState.selectedLanguage
            )
        } catch (_: Exception) {
            sharedState.capturedParagraph
        }
    }

    // Reproduce automáticamente la explicación detallada cuando el usuario pulsa una palabra
    LaunchedEffect(sharedState.currentExplanation, pendingAutoSpeakWord, isTtsReady) {
        val targetWord = pendingAutoSpeakWord
        val explanation = sharedState.currentExplanation
        if (targetWord != null &&
            explanation != null &&
            explanation.word.equals(targetWord, ignoreCase = true)
        ) {
            if (isTtsReady) {
                speakText(explanation.ttsScript, UTTERANCE_EXPLANATION)
                pendingAutoSpeakWord = null
            }
        }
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
                        stopSpeaking()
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
        bottomBar = {
            Surface(
                color = Color.White,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            stopSpeaking()
                            onNavigateToGlossary()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            text = strings.readingGoToGlossary(sharedState.selectedWord),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        },
        containerColor = Color(0xFFF8FAFC)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Column {
                Text(
                    text = strings.readingTag,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00897B)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.readingTitle,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = strings.readingSubtitle,
                    fontSize = 13.sp,
                    color = Color(0xFF64748B)
                )
            }

            // Original Interactive Paragraph Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.readingCapturedLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF64748B)
                        )
                        IconButton(
                            onClick = {
                                if (isSpeakingParagraph) {
                                    stopSpeaking()
                                } else {
                                    speakText(sharedState.capturedParagraph, UTTERANCE_PARAGRAPH)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isSpeakingParagraph) Icons.Default.Pause else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = strings.readingAudioParagraph,
                                tint = Color(0xFF00897B)
                            )
                        }
                    }

                    // Interactive custom WordWrapFlowLayout where ANY word in the paragraph is tappable
                    WordWrapFlowLayout(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 5.dp,
                        verticalSpacing = 6.dp
                    ) {
                        paragraphTokens.forEach { rawToken ->
                            val cleanToken = SalaAiService.cleanWord(rawToken)
                            val isSelected = cleanToken.isNotEmpty() &&
                                cleanToken.equals(sharedState.selectedWord, ignoreCase = true)

                            Surface(
                                color = if (isSelected) Color(0xFFCCFBF1) else Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF0D9488) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier.clickable(enabled = cleanToken.isNotEmpty()) {
                                    if (cleanToken.isNotEmpty()) {
                                        val isSameWord = cleanToken.equals(sharedState.selectedWord, ignoreCase = true)
                                        sharedState.onWordSelected(cleanToken)
                                        if (isSameWord && sharedState.currentExplanation?.word.equals(cleanToken, ignoreCase = true)) {
                                            sharedState.currentExplanation?.ttsScript?.let { script ->
                                                speakText(script, UTTERANCE_EXPLANATION)
                                            }
                                        } else {
                                            pendingAutoSpeakWord = cleanToken
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    text = rawToken,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color(0xFF0F766E) else Color(0xFF1E293B)
                                )
                            }
                        }
                    }
                }
            }

            // Contextual Word Explanation Card + Audio TTS
            val explanation = sharedState.currentExplanation
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFECFEFF)),
                border = BorderStroke(1.dp, Color(0xFF67E8F9))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = Color(0xFF0E7490),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.readingContextTitle,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0E7490)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${strings.readingWordPrefix}: «${sharedState.selectedWord}»",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                if (isSpeakingExplanation) {
                                    stopSpeaking()
                                } else if (explanation != null) {
                                    speakText(explanation.ttsScript, UTTERANCE_EXPLANATION)
                                }
                            },
                            enabled = explanation != null,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isSpeakingExplanation) Color(0xFF0E7490) else Color.White,
                                contentColor = if (isSpeakingExplanation) Color.White else Color(0xFF0E7490)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeakingExplanation) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isSpeakingExplanation) strings.readingPause else strings.readingListen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isSpeakingExplanation) strings.readingPause else strings.readingListen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (explanation == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF0E7490)
                            )
                            Text(
                                text = strings.readingAnalyzing(sharedState.selectedWord),
                                fontSize = 13.sp,
                                color = Color(0xFF334155)
                            )
                        }
                    } else {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFCFFAFE))
                        ) {
                            Text(
                                text = "${strings.readingInParagraph}: “${explanation.exactSentence}”",
                                modifier = Modifier.padding(10.dp),
                                fontSize = 12.sp,
                                fontStyle = FontStyle.Italic,
                                color = Color(0xFF475569)
                            )
                        }

                        Text(
                            text = explanation.simpleDefinition,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F172A)
                        )

                        Text(
                            text = explanation.contextualMeaning,
                            fontSize = 13.sp,
                            color = Color(0xFF334155)
                        )

                        Surface(
                            color = Color.White.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = strings.readingEverydayExample,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F766E)
                                )
                                Text(
                                    text = explanation.exampleSentence,
                                    fontSize = 13.sp,
                                    color = Color(0xFF1E293B)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = "${strings.readingTipPrefix}: ${explanation.memoryTip}",
                                fontSize = 12.sp,
                                color = Color(0xFF334155)
                            )
                        }
                    }
                }
            }

            // Full Paragraph Audio Player Widget Card (Real TTS + Speed)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (isSpeakingParagraph) {
                                stopSpeaking()
                            } else {
                                speakText(sharedState.capturedParagraph, UTTERANCE_PARAGRAPH)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF1E3A8A), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isSpeakingParagraph) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isSpeakingParagraph) strings.readingPause else strings.readingListen,
                            tint = Color.White
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isSpeakingParagraph) strings.readingSpeakingParagraph else strings.readingAudioParagraph,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF475569)
                            )
                            Text(
                                text = playbackSpeedLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E3A8A)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { paragraphProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Color(0xFF1E3A8A),
                            trackColor = Color(0xFFCBD5E1)
                        )
                    }

                    // Real Speed Selector (0.8x / 1.0x)
                    Row(
                        modifier = Modifier
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("0.8x", "1.0x").forEach { speed ->
                            val selected = speed == playbackSpeedLabel
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) Color(0xFF1E3A8A) else Color.Transparent)
                                    .clickable {
                                        playbackSpeedLabel = speed
                                        val newRate = if (speed == "0.8x") 0.8f else 1.0f
                                        try {
                                            ttsEngine?.setSpeechRate(newRate)
                                        } catch (_: Exception) {
                                            // Ignora si TTS no está inicializado
                                        }
                                        when (activeUtteranceId) {
                                            UTTERANCE_PARAGRAPH -> speakText(
                                                sharedState.capturedParagraph,
                                                UTTERANCE_PARAGRAPH,
                                                rateOverride = newRate
                                            )
                                            UTTERANCE_EXPLANATION -> sharedState.currentExplanation?.ttsScript?.let {
                                                speakText(it, UTTERANCE_EXPLANATION, rateOverride = newRate)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = speed,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else Color(0xFF64748B)
                                )
                            }
                        }
                    }
                }
            }

            // Adapted Reading Card (Dynamic)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                border = BorderStroke(1.dp, Color(0xFF86EFAC))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.readingAdaptedTitle,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF16A34A)
                        )
                    }
                    Text(
                        text = adaptedReadingText.ifBlank { sharedState.capturedParagraph },
                        fontSize = 15.sp,
                        color = Color(0xFF1E293B)
                    )
                }
            }
        }
    }
}
