package com.pixel.aicompanion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private const val BOREDOM_TIMEOUT_MS = 30_000L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PixelHome() } }
    }
}

@androidx.compose.runtime.Composable
private fun PixelHome() {
    // The face is derived from Pixel's activity, not selected independently.
    var interactionState by remember { mutableStateOf(PixelInteractionState.IDLE) }

    // Any new activity cancels the idle timer. If nothing happens for 30 seconds,
    // Pixel starts its bored eye-scan; real input events will reset this state later.
    LaunchedEffect(interactionState) {
        if (interactionState == PixelInteractionState.IDLE) {
            delay(BOREDOM_TIMEOUT_MS)
            interactionState = PixelInteractionState.BORED
        }
    }

    val expression = interactionState.expression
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
                        expression = expression,
                        modifier = Modifier.width(240.dp).height(190.dp)
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("PIXEL", color = Color.White, fontSize = 22.sp)
            Text(
                "Status: $status",
                color = Color.LightGray,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(18.dp))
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
            Spacer(Modifier.height(12.dp))
            Text(
                "Pixel becomes bored after 30 seconds without activity. Select another state to wake it.",
                color = Color.LightGray,
                fontSize = 11.sp
            )
        }
    }
}
