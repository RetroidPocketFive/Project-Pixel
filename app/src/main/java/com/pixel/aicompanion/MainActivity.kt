package com.pixel.aicompanion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PixelHome() } }
    }
}

@Composable
private fun PixelHome() {
    val transition = rememberInfiniteTransition(label = "pixelBlink")
    val eyeScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(130, delayMillis = 2600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eyeScale"
    )
    Surface(Modifier.fillMaxSize(), color = Color(0xFF202124)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.width(250.dp).height(390.dp)
                    .background(Color(0xFF999999), RoundedCornerShape(34.dp))
                    .padding(12.dp)
            ) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black, RoundedCornerShape(25.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                        val eyeY = size.height * 0.38f
                        val eyeW = size.width * 0.18f
                        val eyeH = size.height * 0.30f * eyeScale
                        val left = size.width * 0.30f
                        val right = size.width * 0.70f
                        drawRect(Color.White, Offset(left-eyeW/2, eyeY-eyeH/2), Size(eyeW, eyeH))
                        drawRect(Color.White, Offset(right-eyeW/2, eyeY-eyeH/2), Size(eyeW, eyeH))
                        val pupil = eyeW * 0.32f
                        drawRect(Color.Black, Offset(left-pupil/2, eyeY-pupil/2), Size(pupil,pupil))
                        drawRect(Color.Black, Offset(right-pupil/2, eyeY-pupil/2), Size(pupil,pupil))
                        drawLine(Color.White, Offset(size.width*0.43f,size.height*0.78f), Offset(size.width*0.57f,size.height*0.78f), 5f)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Text("PIXEL", color = Color.White, fontSize = 22.sp)
            Text("Starter interface · AI not connected yet", color = Color.LightGray, fontSize = 12.sp)
        }
    }
}
