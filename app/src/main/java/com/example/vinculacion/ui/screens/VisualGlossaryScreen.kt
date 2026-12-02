package com.example.vinculacion.ui.screens

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vinculacion.LocalSalaSharedState
import com.example.vinculacion.data.SalaAiService
import com.example.vinculacion.data.SalaStrings
import com.example.vinculacion.data.VisualContrastData
import com.example.vinculacion.data.VisualContrastScenario
import com.example.vinculacion.data.VisualSceneType
import java.util.Locale

private const val UTTERANCE_GLOSSARY = "sala_glossary_tts"

private fun resolveGlossaryLocale(language: String): Locale {
    return when (SalaStrings.languageCode(language)) {
        "en" -> Locale.US
        "pt" -> Locale.forLanguageTag("pt-BR")
        "it" -> Locale.ITALIAN
        else -> Locale.forLanguageTag("es-ES")
    }
}

private fun configureGlossaryTtsLocale(tts: TextToSpeech, language: String) {
    try {
        val preferred = resolveGlossaryLocale(language)
        val res = tts.setLanguage(preferred)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = when (preferred.language) {
                "es" -> Locale.forLanguageTag("es-MX")
                "pt" -> Locale.forLanguageTag("pt-PT")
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
fun VisualGlossaryScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEvaluation: () -> Unit
) {
    val context = LocalContext.current
    val sharedState = LocalSalaSharedState.current
    val strings = remember(sharedState.selectedLanguage) {
        SalaStrings.forLanguage(sharedState.selectedLanguage)
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var contrastData by remember { mutableStateOf<VisualContrastData?>(null) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var isTtsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }

    // Carga el contraste visual dinámico para la palabra, párrafo e idioma seleccionados
    LaunchedEffect(sharedState.selectedWord, sharedState.capturedParagraph, sharedState.selectedLanguage) {
        contrastData = try {
            SalaAiService.generateVisualContrast(
                word = sharedState.selectedWord,
                paragraph = sharedState.capturedParagraph,
                language = sharedState.selectedLanguage
            )
        } catch (_: Exception) {
            null
        }
    }

    // TextToSpeech real para narrar el contraste visual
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
            configureGlossaryTtsLocale(engine, sharedState.selectedLanguage)
        }
    }

    fun speakGlossaryText(text: String) {
        val engine = ttsEngine
        if (!isTtsReady || engine == null) {
            Toast.makeText(context, strings.ttsPreparingToast, Toast.LENGTH_SHORT).show()
            return
        }
        if (text.isBlank()) return
        try {
            configureGlossaryTtsLocale(engine, sharedState.selectedLanguage)
            engine.setSpeechRate(0.95f)
            isSpeaking = true
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_GLOSSARY)
        } catch (_: Exception) {
            isSpeaking = false
        }
    }

    fun stopSpeaking() {
        try {
            ttsEngine?.stop()
        } catch (_: Exception) {
            // Ignora error al detener
        }
        isSpeaking = false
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
                            onNavigateToEvaluation()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            text = strings.glossaryGoToEval(sharedState.selectedWord),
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
            val contrast = contrastData

            // Header + Audio button
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.glossaryTag,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00897B)
                )
                Text(
                    text = contrast?.title ?: strings.glossaryFallbackTitle(sharedState.selectedWord),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = contrast?.summary
                        ?: sharedState.currentExplanation?.simpleDefinition
                        ?: strings.glossaryFallbackSummary,
                    fontSize = 14.sp,
                    color = Color(0xFF475569)
                )

                // TTS button to hear detailed visual explanation of both scenes
                FilledTonalButton(
                    onClick = {
                        if (isSpeaking) {
                            stopSpeaking()
                        } else if (contrast != null) {
                            val detailedScript = buildString {
                                append(contrast.ttsContrastScript)
                                append(". ")
                                append(contrast.negativeScenario.badge)
                                append(": ")
                                append(contrast.negativeScenario.visualDescription)
                                append(" ")
                                append(contrast.positiveScenario.badge)
                                append(": ")
                                append(contrast.positiveScenario.visualDescription)
                            }
                            speakGlossaryText(detailedScript)
                        }
                    },
                    enabled = contrast != null,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (isSpeaking) Color(0xFF1E3A8A) else Color(0xFFE0F2FE),
                        contentColor = if (isSpeaking) Color.White else Color(0xFF1E3A8A)
                    )
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Default.Pause else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = strings.glossaryListenVisual,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSpeaking) strings.glossaryPauseVisual else strings.glossaryListenVisual,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (contrast == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFF0D9488))
                }
            } else {
                // Comparison Cards Row (NO cumple vs SÍ cumple) with Vector Canvas Graphics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ContrastScenarioCard(
                        scenario = contrast.negativeScenario,
                        isPositive = false,
                        modifier = Modifier.weight(1f),
                        onSpeakScenario = {
                            speakGlossaryText(
                                "${contrast.negativeScenario.badge}. ${contrast.negativeScenario.title}. " +
                                    contrast.negativeScenario.visualDescription
                            )
                        }
                    )

                    ContrastScenarioCard(
                        scenario = contrast.positiveScenario,
                        isPositive = true,
                        modifier = Modifier.weight(1f),
                        onSpeakScenario = {
                            speakGlossaryText(
                                "${contrast.positiveScenario.badge}. ${contrast.positiveScenario.title}. " +
                                    contrast.positiveScenario.visualDescription
                            )
                        }
                    )
                }

                // Exact sentence connection from the captured paragraph
                val sentence = sharedState.currentExplanation?.exactSentence
                if (!sentence.isNullOrBlank()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = strings.glossaryInYourParagraph,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0D9488)
                            )
                            Text(
                                text = "“$sentence”",
                                fontSize = 13.sp,
                                fontStyle = FontStyle.Italic,
                                color = Color(0xFF334155)
                            )
                        }
                    }
                }

                // Tip Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = Color(0xFF3B82F6)
                        )
                        Column {
                            Text(
                                text = strings.glossaryMemoryTipTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF1E40AF)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = contrast.memoryTip,
                                fontSize = 12.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContrastScenarioCard(
    scenario: VisualContrastScenario,
    isPositive: Boolean,
    modifier: Modifier = Modifier,
    onSpeakScenario: () -> Unit
) {
    val containerColor = if (isPositive) Color(0xFFF0FDF4) else Color(0xFFFEF2F2)
    val borderColor = if (isPositive) Color(0xFF86EFAC) else Color(0xFFFECACA)
    val badgeBg = if (isPositive) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
    val badgeText = if (isPositive) Color(0xFF15803D) else Color(0xFFDC2626)

    Card(
        modifier = modifier.clickable { onSpeakScenario() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = scenario.badge,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeText,
                    textAlign = TextAlign.Center
                )
            }

            // Vector Graphic Canvas Scene
            VisualContrastSceneIllustration(
                sceneType = scenario.sceneType,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
            )

            Text(
                text = scenario.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                textAlign = TextAlign.Center
            )
            Text(
                text = scenario.subtitle,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = badgeText,
                textAlign = TextAlign.Center
            )
            Text(
                text = scenario.visualDescription,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = Color(0xFF475569),
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Componente gráfico vectorial reutilizable (Compose Canvas) que dibuja escenas claras
 * y contrastantes para cada VisualSceneType (usado en Glosario Visual y Evaluación).
 */
@Composable
fun VisualContrastSceneIllustration(
    sceneType: VisualSceneType,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Fondo sutil de escena escolar
        val isPositiveScene = when (sceneType) {
            VisualSceneType.UNANIMOUS_GROUP,
            VisualSceneType.ASSEMBLY_MEETING,
            VisualSceneType.LAW_RULES_ORDER,
            VisualSceneType.HARMONY_COEXISTENCE,
            VisualSceneType.VOTE_BALLOT,
            VisualSceneType.CITIZEN_COMMUNITY,
            VisualSceneType.HISTORIC_CITY,
            VisualSceneType.POSITIVE_EXAMPLE -> true

            else -> false
        }

        drawRect(
            color = if (isPositiveScene) Color(0xFFF0FDF4) else Color(0xFFFFF5F5)
        )
        // Línea suave de piso
        drawLine(
            color = Color(0xFFE2E8F0),
            start = Offset(w * 0.08f, h * 0.86f),
            end = Offset(w * 0.92f, h * 0.86f),
            strokeWidth = 2.5f,
            cap = StrokeCap.Round
        )

        when (sceneType) {
            VisualSceneType.UNANIMOUS_GROUP -> {
                // 5 de 5 personas alzando la mano a favor
                val colors = listOf(
                    Color(0xFF0D9488),
                    Color(0xFF2563EB),
                    Color(0xFF16A34A),
                    Color(0xFF0284C7),
                    Color(0xFF0F766E)
                )
                for (i in 0 until 5) {
                    val cx = w * (0.14f + i * 0.18f)
                    drawHumanFigure(
                        cx = cx,
                        baseY = h * 0.85f,
                        scale = (h / 120f).coerceIn(0.65f, 1.1f),
                        shirtColor = colors[i],
                        handRaised = true,
                        happy = true
                    )
                }
                // Sello verde de acuerdo total arriba
                drawCheckBadge(Offset(w * 0.5f, h * 0.16f), h * 0.11f, Color(0xFF16A34A))
            }

            VisualSceneType.DIVIDED_GROUP -> {
                // 2 personas a favor (mano alzada) vs 3 en desacuerdo (brazos abajo/cruzados)
                for (i in 0 until 2) {
                    val cx = w * (0.14f + i * 0.17f)
                    drawHumanFigure(
                        cx = cx,
                        baseY = h * 0.85f,
                        scale = (h / 125f).coerceIn(0.62f, 1.05f),
                        shirtColor = Color(0xFF16A34A),
                        handRaised = true,
                        happy = true
                    )
                }
                // Línea divisoria punteada entre grupos
                drawLine(
                    color = Color(0xFF94A3B8),
                    start = Offset(w * 0.44f, h * 0.18f),
                    end = Offset(w * 0.44f, h * 0.86f),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )
                for (i in 0 until 3) {
                    val cx = w * (0.55f + i * 0.16f)
                    drawHumanFigure(
                        cx = cx,
                        baseY = h * 0.85f,
                        scale = (h / 125f).coerceIn(0.62f, 1.05f),
                        shirtColor = Color(0xFFDC2626),
                        handRaised = false,
                        happy = false
                    )
                }
                drawCheckBadge(Offset(w * 0.22f, h * 0.16f), h * 0.09f, Color(0xFF16A34A))
                drawCrossBadge(Offset(w * 0.72f, h * 0.16f), h * 0.09f, Color(0xFFDC2626))
            }

            VisualSceneType.ASSEMBLY_MEETING -> {
                // Mesa circular de asamblea + personas dialogando con burbujas
                drawOval(
                    color = Color(0xFFBAE6FD),
                    topLeft = Offset(w * 0.28f, h * 0.54f),
                    size = Size(w * 0.44f, h * 0.22f)
                )
                drawOval(
                    color = Color(0xFF0284C7),
                    topLeft = Offset(w * 0.28f, h * 0.54f),
                    size = Size(w * 0.44f, h * 0.22f),
                    style = Stroke(width = 2.5f)
                )
                val positions = listOf(0.20f, 0.38f, 0.62f, 0.80f)
                val colors = listOf(Color(0xFF0D9488), Color(0xFF2563EB), Color(0xFF16A34A), Color(0xFF7C3AED))
                positions.forEachIndexed { idx, xFrac ->
                    drawHumanFigure(
                        cx = w * xFrac,
                        baseY = h * 0.84f,
                        scale = (h / 130f).coerceIn(0.6f, 1f),
                        shirtColor = colors[idx],
                        handRaised = idx % 2 == 0,
                        happy = true
                    )
                }
                // Burbujas de diálogo arriba
                drawSpeechBubble(Offset(w * 0.34f, h * 0.12f), Size(w * 0.22f, h * 0.16f), Color(0xFF0D9488))
                drawSpeechBubble(Offset(w * 0.58f, h * 0.16f), Size(w * 0.22f, h * 0.16f), Color(0xFF2563EB))
            }

            VisualSceneType.SOLO_PERSON -> {
                // 1 persona sola encerrada tomando decisión sin escuchar a los demás
                drawRoundRect(
                    color = Color(0xFFFEE2E2),
                    topLeft = Offset(w * 0.10f, h * 0.18f),
                    size = Size(w * 0.32f, h * 0.68f),
                    cornerRadius = CornerRadius(12f, 12f)
                )
                drawRoundRect(
                    color = Color(0xFFDC2626),
                    topLeft = Offset(w * 0.10f, h * 0.18f),
                    size = Size(w * 0.32f, h * 0.68f),
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 2.5f)
                )
                drawHumanFigure(
                    cx = w * 0.26f,
                    baseY = h * 0.83f,
                    scale = (h / 120f).coerceIn(0.65f, 1.05f),
                    shirtColor = Color(0xFFDC2626),
                    handRaised = false,
                    happy = false
                )
                // Personas aparte sin ser consultadas
                for (i in 0 until 2) {
                    drawHumanFigure(
                        cx = w * (0.62f + i * 0.20f),
                        baseY = h * 0.83f,
                        scale = (h / 135f).coerceIn(0.55f, 0.9f),
                        shirtColor = Color(0xFF94A3B8),
                        handRaised = false,
                        happy = false
                    )
                }
                drawCrossBadge(Offset(w * 0.50f, h * 0.22f), h * 0.10f, Color(0xFFDC2626))
            }

            VisualSceneType.LAW_RULES_ORDER -> {
                // Balanza equilibrada + pergamino con normas claras
                val poleX = w * 0.34f
                drawLine(Color(0xFF0F766E), Offset(poleX, h * 0.24f), Offset(poleX, h * 0.82f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(Color(0xFF0F766E), Offset(poleX - w * 0.12f, h * 0.82f), Offset(poleX + w * 0.12f, h * 0.82f), strokeWidth = 6f, cap = StrokeCap.Round)
                drawLine(Color(0xFF14B8A6), Offset(poleX - w * 0.18f, h * 0.32f), Offset(poleX + w * 0.18f, h * 0.32f), strokeWidth = 4.5f, cap = StrokeCap.Round)
                // Platillos equilibrados
                drawScalePan(Offset(poleX - w * 0.18f, h * 0.32f), h * 0.22f, Color(0xFF0D9488))
                drawScalePan(Offset(poleX + w * 0.18f, h * 0.32f), h * 0.22f, Color(0xFF0D9488))
                // Documento de ley
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.62f, h * 0.24f),
                    size = Size(w * 0.26f, h * 0.54f),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = Color(0xFF0D9488),
                    topLeft = Offset(w * 0.62f, h * 0.24f),
                    size = Size(w * 0.26f, h * 0.54f),
                    cornerRadius = CornerRadius(8f, 8f),
                    style = Stroke(width = 2.5f)
                )
                for (line in 0 until 3) {
                    val ly = h * (0.36f + line * 0.11f)
                    drawLine(Color(0xFF64748B), Offset(w * 0.66f, ly), Offset(w * 0.84f, ly), strokeWidth = 3f, cap = StrokeCap.Round)
                }
                drawCheckBadge(Offset(w * 0.75f, h * 0.69f), h * 0.08f, Color(0xFF16A34A))
            }

            VisualSceneType.CHAOS_NO_RULES -> {
                // Balanza inclinada + flechas desordenadas + X roja
                val poleX = w * 0.36f
                drawLine(Color(0xFF991B1B), Offset(poleX, h * 0.26f), Offset(poleX, h * 0.82f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(Color(0xFF991B1B), Offset(poleX - w * 0.12f, h * 0.82f), Offset(poleX + w * 0.12f, h * 0.82f), strokeWidth = 6f, cap = StrokeCap.Round)
                // Barra inclinada
                drawLine(Color(0xFFDC2626), Offset(poleX - w * 0.18f, h * 0.44f), Offset(poleX + w * 0.18f, h * 0.24f), strokeWidth = 4.5f, cap = StrokeCap.Round)
                drawScalePan(Offset(poleX - w * 0.18f, h * 0.44f), h * 0.20f, Color(0xFFDC2626))
                drawScalePan(Offset(poleX + w * 0.18f, h * 0.24f), h * 0.20f, Color(0xFFDC2626))
                // Líneas de caos
                drawLine(Color(0xFFEF4444), Offset(w * 0.64f, h * 0.30f), Offset(w * 0.86f, h * 0.56f), strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(Color(0xFFEF4444), Offset(w * 0.86f, h * 0.30f), Offset(w * 0.64f, h * 0.56f), strokeWidth = 4f, cap = StrokeCap.Round)
                drawCrossBadge(Offset(w * 0.75f, h * 0.70f), h * 0.10f, Color(0xFFDC2626))
            }

            VisualSceneType.HARMONY_COEXISTENCE -> {
                // Dos estudiantes sonriendo compartiendo con arco de armonía
                drawHumanFigure(w * 0.30f, h * 0.84f, (h / 115f).coerceIn(0.7f, 1.1f), Color(0xFF0D9488), handRaised = true, happy = true)
                drawHumanFigure(w * 0.70f, h * 0.84f, (h / 115f).coerceIn(0.7f, 1.1f), Color(0xFF2563EB), handRaised = true, happy = true)
                // Arco de conexión positiva
                drawArc(
                    color = Color(0xFF16A34A),
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(w * 0.30f, h * 0.14f),
                    size = Size(w * 0.40f, h * 0.32f),
                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                )
                drawCheckBadge(Offset(w * 0.50f, h * 0.48f), h * 0.11f, Color(0xFF16A34A))
            }

            VisualSceneType.CONFLICT_ARGUMENT -> {
                // Dos personas separadas con rayo rojo de discusión
                drawHumanFigure(w * 0.24f, h * 0.84f, (h / 115f).coerceIn(0.7f, 1.1f), Color(0xFFDC2626), handRaised = false, happy = false)
                drawHumanFigure(w * 0.76f, h * 0.84f, (h / 115f).coerceIn(0.7f, 1.1f), Color(0xFFEA580C), handRaised = false, happy = false)
                val bolt = Path().apply {
                    moveTo(w * 0.52f, h * 0.18f)
                    lineTo(w * 0.44f, h * 0.46f)
                    lineTo(w * 0.54f, h * 0.46f)
                    lineTo(w * 0.46f, h * 0.72f)
                }
                drawPath(
                    path = bolt,
                    color = Color(0xFFDC2626),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            VisualSceneType.VOTE_BALLOT -> {
                // Urna con papeletas entrando + personas participando
                drawHumanFigure(w * 0.20f, h * 0.84f, (h / 122f).coerceIn(0.65f, 1.05f), Color(0xFF0D9488), handRaised = true, happy = true)
                drawHumanFigure(w * 0.80f, h * 0.84f, (h / 122f).coerceIn(0.65f, 1.05f), Color(0xFF2563EB), handRaised = true, happy = true)
                // Urna central
                drawRoundRect(
                    color = Color(0xFF1E3A8A),
                    topLeft = Offset(w * 0.38f, h * 0.44f),
                    size = Size(w * 0.24f, h * 0.40f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                // Ranura
                drawLine(Color.White, Offset(w * 0.43f, h * 0.50f), Offset(w * 0.57f, h * 0.50f), strokeWidth = 4f, cap = StrokeCap.Round)
                // Papeleta entrando
                drawRoundRect(
                    color = Color(0xFFDCFCE7),
                    topLeft = Offset(w * 0.44f, h * 0.22f),
                    size = Size(w * 0.12f, h * 0.26f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawCheckBadge(Offset(w * 0.50f, h * 0.34f), h * 0.07f, Color(0xFF16A34A))
            }

            VisualSceneType.NO_PARTICIPATION -> {
                // Urna vacía bloqueada con X roja
                drawRoundRect(
                    color = Color(0xFFCBD5E1),
                    topLeft = Offset(w * 0.36f, h * 0.42f),
                    size = Size(w * 0.28f, h * 0.42f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                drawLine(Color(0xFF64748B), Offset(w * 0.42f, h * 0.48f), Offset(w * 0.58f, h * 0.48f), strokeWidth = 4f, cap = StrokeCap.Round)
                drawCrossBadge(Offset(w * 0.50f, h * 0.26f), h * 0.12f, Color(0xFFDC2626))
            }

            VisualSceneType.CITIZEN_COMMUNITY -> {
                // Edificios estilizados detrás + 4 personas unidas
                drawRoundRect(Color(0xFFDBEAFE), Offset(w * 0.12f, h * 0.16f), Size(w * 0.18f, h * 0.42f), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFFBFDBFE), Offset(w * 0.36f, h * 0.10f), Size(w * 0.26f, h * 0.48f), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFFDBEAFE), Offset(w * 0.68f, h * 0.20f), Size(w * 0.18f, h * 0.38f), CornerRadius(6f, 6f))
                val colors = listOf(Color(0xFF0D9488), Color(0xFF2563EB), Color(0xFF16A34A), Color(0xFF0284C7))
                for (i in 0 until 4) {
                    drawHumanFigure(
                        cx = w * (0.18f + i * 0.21f),
                        baseY = h * 0.85f,
                        scale = (h / 125f).coerceIn(0.62f, 1.0f),
                        shirtColor = colors[i],
                        handRaised = true,
                        happy = true
                    )
                }
            }

            VisualSceneType.ISOLATED_INDIVIDUAL -> {
                // Comunidad lejana + barrera + 1 persona aislada
                drawRoundRect(Color(0xFFE2E8F0), Offset(w * 0.10f, h * 0.24f), Size(w * 0.26f, h * 0.58f), CornerRadius(6f, 6f))
                drawLine(Color(0xFFDC2626), Offset(w * 0.48f, h * 0.16f), Offset(w * 0.48f, h * 0.85f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawHumanFigure(w * 0.74f, h * 0.84f, (h / 118f).coerceIn(0.65f, 1.05f), Color(0xFFDC2626), handRaised = false, happy = false)
                drawCrossBadge(Offset(w * 0.74f, h * 0.20f), h * 0.10f, Color(0xFFDC2626))
            }

            VisualSceneType.HISTORIC_CITY -> {
                // Templo griego clásico (Atenas) con columnas y frontón
                val roof = Path().apply {
                    moveTo(w * 0.16f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.12f)
                    lineTo(w * 0.84f, h * 0.34f)
                    close()
                }
                drawPath(roof, color = Color(0xFF0D9488))
                // Columnas clásicas
                for (i in 0 until 4) {
                    val colX = w * (0.24f + i * 0.16f)
                    drawRoundRect(
                        color = Color(0xFFCBD5E1),
                        topLeft = Offset(colX, h * 0.36f),
                        size = Size(w * 0.07f, h * 0.38f),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
                // Escalones
                drawRect(Color(0xFF64748B), Offset(w * 0.16f, h * 0.74f), Size(w * 0.68f, h * 0.06f))
                drawRect(Color(0xFF475569), Offset(w * 0.12f, h * 0.80f), Size(w * 0.76f, h * 0.06f))
            }

            VisualSceneType.MODERN_UNKNOWN -> {
                // Contorno vacío punteado con signo de duda
                drawRoundRect(
                    color = Color(0xFF94A3B8),
                    topLeft = Offset(w * 0.20f, h * 0.20f),
                    size = Size(w * 0.60f, h * 0.58f),
                    cornerRadius = CornerRadius(14f, 14f),
                    style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                )
                drawCrossBadge(Offset(w * 0.50f, h * 0.49f), h * 0.14f, Color(0xFFDC2626))
            }

            VisualSceneType.POSITIVE_EXAMPLE -> {
                // Escena genérica positiva: 3 figuras cooperando + check verde destacado
                val colors = listOf(Color(0xFF0D9488), Color(0xFF16A34A), Color(0xFF2563EB))
                for (i in 0 until 3) {
                    drawHumanFigure(
                        cx = w * (0.24f + i * 0.26f),
                        baseY = h * 0.85f,
                        scale = (h / 118f).coerceIn(0.65f, 1.05f),
                        shirtColor = colors[i],
                        handRaised = true,
                        happy = true
                    )
                }
                drawCheckBadge(Offset(w * 0.50f, h * 0.18f), h * 0.12f, Color(0xFF16A34A))
            }

            VisualSceneType.NEGATIVE_EXAMPLE -> {
                // Escena genérica negativa: figuras desconectadas + X roja
                drawHumanFigure(w * 0.24f, h * 0.85f, (h / 120f).coerceIn(0.65f, 1.05f), Color(0xFFDC2626), handRaised = false, happy = false)
                drawHumanFigure(w * 0.76f, h * 0.85f, (h / 120f).coerceIn(0.65f, 1.05f), Color(0xFF94A3B8), handRaised = false, happy = false)
                drawLine(
                    color = Color(0xFFDC2626),
                    start = Offset(w * 0.38f, h * 0.54f),
                    end = Offset(w * 0.62f, h * 0.54f),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                drawCrossBadge(Offset(w * 0.50f, h * 0.22f), h * 0.12f, Color(0xFFDC2626))
            }
        }
    }
}

private fun DrawScope.drawHumanFigure(
    cx: Float,
    baseY: Float,
    scale: Float,
    shirtColor: Color,
    handRaised: Boolean,
    happy: Boolean
) {
    val headRadius = 9f * scale
    val bodyWidth = 18f * scale
    val bodyHeight = 24f * scale
    val legHeight = 14f * scale

    val bodyBottom = baseY - legHeight
    val bodyTop = bodyBottom - bodyHeight
    val headCenterY = bodyTop - headRadius - 2f * scale

    // Piernas
    drawLine(
        color = Color(0xFF334155),
        start = Offset(cx - 4f * scale, bodyBottom),
        end = Offset(cx - 5f * scale, baseY),
        strokeWidth = 3.5f * scale,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFF334155),
        start = Offset(cx + 4f * scale, bodyBottom),
        end = Offset(cx + 5f * scale, baseY),
        strokeWidth = 3.5f * scale,
        cap = StrokeCap.Round
    )

    // Torso
    drawRoundRect(
        color = shirtColor,
        topLeft = Offset(cx - bodyWidth / 2f, bodyTop),
        size = Size(bodyWidth, bodyHeight),
        cornerRadius = CornerRadius(6f * scale, 6f * scale)
    )

    // Brazos (alzados = acuerdo/participación, abajo = desacuerdo/inacción)
    val shoulderY = bodyTop + 5f * scale
    if (handRaised) {
        drawLine(
            color = shirtColor,
            start = Offset(cx - bodyWidth / 2f, shoulderY),
            end = Offset(cx - bodyWidth * 0.85f, headCenterY - 8f * scale),
            strokeWidth = 3.6f * scale,
            cap = StrokeCap.Round
        )
        drawLine(
            color = shirtColor,
            start = Offset(cx + bodyWidth / 2f, shoulderY),
            end = Offset(cx + bodyWidth * 0.85f, headCenterY - 8f * scale),
            strokeWidth = 3.6f * scale,
            cap = StrokeCap.Round
        )
    } else {
        drawLine(
            color = shirtColor,
            start = Offset(cx - bodyWidth / 2f, shoulderY),
            end = Offset(cx - bodyWidth * 0.78f, bodyBottom - 2f * scale),
            strokeWidth = 3.4f * scale,
            cap = StrokeCap.Round
        )
        drawLine(
            color = shirtColor,
            start = Offset(cx + bodyWidth / 2f, shoulderY),
            end = Offset(cx + bodyWidth * 0.78f, bodyBottom - 2f * scale),
            strokeWidth = 3.4f * scale,
            cap = StrokeCap.Round
        )
    }

    // Cabeza
    drawCircle(
        color = Color(0xFFFDE68A),
        radius = headRadius,
        center = Offset(cx, headCenterY)
    )
    // Ojos
    drawCircle(Color(0xFF1E293B), radius = 1.4f * scale, center = Offset(cx - 3f * scale, headCenterY - 1.5f * scale))
    drawCircle(Color(0xFF1E293B), radius = 1.4f * scale, center = Offset(cx + 3f * scale, headCenterY - 1.5f * scale))

    // Expresión facial (sonrisa o desacuerdo)
    if (happy) {
        drawArc(
            color = Color(0xFF1E293B),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(cx - 4f * scale, headCenterY),
            size = Size(8f * scale, 5f * scale),
            style = Stroke(width = 1.6f * scale, cap = StrokeCap.Round)
        )
    } else {
        drawLine(
            color = Color(0xFF1E293B),
            start = Offset(cx - 3.5f * scale, headCenterY + 3.5f * scale),
            end = Offset(cx + 3.5f * scale, headCenterY + 3.5f * scale),
            strokeWidth = 1.6f * scale,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawCheckBadge(center: Offset, radius: Float, color: Color) {
    drawCircle(color = color, radius = radius, center = center)
    val checkPath = Path().apply {
        moveTo(center.x - radius * 0.45f, center.y)
        lineTo(center.x - radius * 0.1f, center.y + radius * 0.38f)
        lineTo(center.x + radius * 0.48f, center.y - radius * 0.35f)
    }
    drawPath(
        path = checkPath,
        color = Color.White,
        style = Stroke(width = radius * 0.26f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawCrossBadge(center: Offset, radius: Float, color: Color) {
    drawCircle(color = color, radius = radius, center = center)
    val d = radius * 0.42f
    drawLine(Color.White, Offset(center.x - d, center.y - d), Offset(center.x + d, center.y + d), strokeWidth = radius * 0.26f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(center.x + d, center.y - d), Offset(center.x - d, center.y + d), strokeWidth = radius * 0.26f, cap = StrokeCap.Round)
}

private fun DrawScope.drawSpeechBubble(topLeft: Offset, bubbleSize: Size, color: Color) {
    drawRoundRect(
        color = Color.White,
        topLeft = topLeft,
        size = bubbleSize,
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = bubbleSize,
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(width = 2.2f)
    )
    drawLine(
        color = color,
        start = Offset(topLeft.x + bubbleSize.width * 0.22f, topLeft.y + bubbleSize.height * 0.5f),
        end = Offset(topLeft.x + bubbleSize.width * 0.78f, topLeft.y + bubbleSize.height * 0.5f),
        strokeWidth = 2.4f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawScalePan(anchor: Offset, dropHeight: Float, color: Color) {
    val panY = anchor.y + dropHeight
    val halfW = dropHeight * 0.42f
    drawLine(color, anchor, Offset(anchor.x - halfW, panY), strokeWidth = 2f)
    drawLine(color, anchor, Offset(anchor.x + halfW, panY), strokeWidth = 2f)
    drawArc(
        color = color,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(anchor.x - halfW, panY - halfW * 0.35f),
        size = Size(halfW * 2f, halfW * 0.85f)
    )
}
