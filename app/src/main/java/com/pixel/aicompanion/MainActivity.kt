package com.pixel.aicompanion

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private const val BOREDOM_TIMEOUT_MS = 30_000L
private const val RETURN_TO_IDLE_MS = 3_000L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PixelHome() } }
    }
}

@androidx.compose.runtime.Composable
private fun PixelHome() {
    val context = LocalContext.current
    var interactionState by remember { mutableStateOf(PixelInteractionState.IDLE) }
    var transcript by remember { mutableStateOf("") }
    var voiceMessage by remember { mutableStateOf("Voice recognition stays on-device when an offline speech service is available.") }

    val voiceInput = remember(context) {
        PixelVoiceInput(
            context = context,
            onStateChanged = { interactionState = it },
            onPartialResult = { if (it.isNotBlank()) transcript = it },
            onFinalResult = {
                transcript = it
                voiceMessage = "Speech recognised. Pixel is ready for the next stage: understanding your request."
            },
            onFailure = { voiceMessage = it }
        )
    }
    DisposableEffect(voiceInput) {
        onDispose { voiceInput.destroy() }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceMessage = "Microphone permission granted. Starting on-device recognition."
            voiceInput.start()
        } else {
            voiceMessage = "Microphone permission was denied. You can still use the face preview."
            interactionState = PixelInteractionState.IDLE
        }
    }

    LaunchedEffect(interactionState) {
        when (interactionState) {
            PixelInteractionState.IDLE -> {
                delay(BOREDOM_TIMEOUT_MS)
                interactionState = PixelInteractionState.BORED
            }
            PixelInteractionState.RESPONDING,
            PixelInteractionState.ERROR -> {
                delay(RETURN_TO_IDLE_MS)
                interactionState = PixelInteractionState.IDLE
            }
            else -> Unit
        }
    }

    val status = interactionState.name.lowercase()
        .replace('_', ' ')
        .replaceFirstChar { it.uppercase() }

    Surface(Modifier.fillMaxSize(), color = Color(0xFF202124)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.width(280.dp).height(430.dp)
                    .background(Color(0xFF999999), RoundedCornerShape(36.dp))
                    .padding(12.dp)
            ) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black, RoundedCornerShape(27.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    PixelFace(
                        expression = interactionState.expression,
                        modifier = Modifier.width(240.dp).height(190.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("PIXEL", color = Color.White, fontSize = 22.sp)
            Text("Status: $status", color = Color.LightGray, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        voiceInput.start()
                    } else {
                        microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF555555))
            ) {
                Text("Talk to Pixel", color = Color.White)
            }
            Text(voiceMessage, color = Color.LightGray, fontSize = 11.sp)
            if (transcript.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("Heard:", color = Color.White, fontSize = 12.sp)
                Text(transcript, color = Color.White, fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelInteractionState.entries.forEach { option ->
                    Button(
                        onClick = { interactionState = option },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (interactionState == option) Color(0xFF777777) else Color(0xFF353535),
                            contentColor = Color.White
                        )
                    ) {
                        Text(option.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Pixel becomes bored after 30 seconds without activity.",
                color = Color.LightGray,
                fontSize = 11.sp
            )
        }
    }
}
