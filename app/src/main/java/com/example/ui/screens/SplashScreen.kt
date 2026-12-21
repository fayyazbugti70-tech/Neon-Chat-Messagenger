package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.NeonPlaneEmblem
import com.example.ui.components.NeonWordmark
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.SkyBlue

@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val pulse = rememberInfiniteTransition(label = "splash_pulse")
    val scale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "logo_scale",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0077FF), Color(0xFF66B2FF), Color(0xFFFFFFFF), Color(0xFFE6F3FF))
                )
            )
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        // Sky clouds backdrop image
        Image(
            painter = painterResource(id = R.drawable.img_splash_sky),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.55f,
            modifier = Modifier.fillMaxSize(),
        )
        // Soft bottom wave fade into crisp blue
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x550077FF),
                        0.38f to Color(0x33FFFFFF),
                        0.68f to Color(0xBBFFFFFF),
                        1.0f to Color(0xCC0077FF),
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .systemBarsPadding()
                .padding(horizontal = 32.dp),
        ) {
            NeonPlaneEmblem(
                size = 128.dp,
                modifier = Modifier.scale(scale),
            )
            Spacer(modifier = Modifier.height(14.dp))
            NeonWordmark(fontSize = 44.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Fly Higher Together",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = DeepNavy.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.height(54.dp))
            CircularProgressIndicator(
                color = SkyBlue,
                trackColor = Color(0xFFD6E9FF),
                strokeWidth = 4.dp,
                modifier = Modifier.size(42.dp),
            )
        }
    }
}
