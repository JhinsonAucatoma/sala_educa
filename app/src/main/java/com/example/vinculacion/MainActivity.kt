package com.example.vinculacion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.example.vinculacion.ui.screens.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var currentScreen by remember { mutableStateOf("home") }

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
