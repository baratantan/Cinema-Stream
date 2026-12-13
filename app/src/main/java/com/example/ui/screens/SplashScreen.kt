package com.example.ui.screens

import android.annotation.SuppressLint
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class BokehParticle(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val isGold: Boolean,
    val alpha: Float
)

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun SplashScreen(
    onSplashComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var hasCompleted by remember { mutableStateOf(false) }
    var canSkip by remember { mutableStateOf(false) }

    val finishSplash = remember(onSplashComplete) {
        {
            if (!hasCompleted) {
                hasCompleted = true
                onSplashComplete()
            }
        }
    }

    // One-shot cinematic entrance timelines
    val panProgress = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoTiltY = remember { Animatable(-18f) }
    val titleSplitProgress = remember { Animatable(0f) }
    val dividerProgress = remember { Animatable(0f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val loadingProgress = remember { Animatable(0f) }

    // Continuous atmospheric shimmer & pulse
    val infiniteTransition = rememberInfiniteTransition(label = "splash_ambient")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 14f,
        targetValue = 38f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )
    val shimmerSweep by infiniteTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )
    val floatPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "float_phase"
    )

    val bokehParticles = remember {
        listOf(
            BokehParticle(0.14f, 0.24f, 3.2f, 0.8f, true, 0.55f),
            BokehParticle(0.28f, 0.72f, 2.4f, 1.1f, false, 0.45f),
            BokehParticle(0.42f, 0.18f, 2.0f, 0.6f, true, 0.35f),
            BokehParticle(0.58f, 0.80f, 3.5f, 0.9f, false, 0.50f),
            BokehParticle(0.74f, 0.30f, 2.8f, 1.2f, true, 0.60f),
            BokehParticle(0.86f, 0.64f, 2.2f, 0.7f, false, 0.40f),
            BokehParticle(0.20f, 0.48f, 1.8f, 1.0f, true, 0.38f),
            BokehParticle(0.80f, 0.44f, 2.6f, 0.85f, true, 0.48f)
        )
    }

    LaunchedEffect(Unit) {
        launch {
            panProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2500, easing = FastOutSlowInEasing)
            )
        }
        launch {
            logoAlpha.animateTo(1f, animationSpec = tween(550, easing = LinearOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        launch {
            logoTiltY.animateTo(
                targetValue = 0f,
                animationSpec = tween(900, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(180)
            titleSplitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(850, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(360)
            dividerProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(750, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(500)
            subtitleAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(650, easing = LinearOutSlowInEasing)
            )
        }
        launch {
            loadingProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2400, easing = LinearEasing)
            )
        }
        launch {
            delay(650)
            canSkip = true
        }
        delay(2500)
        finishSplash()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color(0xFF060608))
            .clickable(
                enabled = canSkip,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                finishSplash()
            }
            .testTag("splash_screen_root")
    ) {
        val isCompactHeight = maxHeight < 540.dp
        val isNarrowWidth = maxWidth < 380.dp
        val logoBadgeSize = if (isCompactHeight) 92.dp else 120.dp
        val titleFontSize = when {
            isCompactHeight || maxWidth < 340.dp -> 23.sp
            isNarrowWidth -> 27.sp
            else -> 32.sp
        }

        // 1. Panoramic Ken Burns Moving Cinema Background
        Image(
            painter = painterResource(id = R.drawable.img_splash_cinema_bg_1797088893991),
            contentDescription = stringResource(id = R.string.splash_background_content_description),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val zoom = 1.32f + (0.14f * panProgress.value)
                    scaleX = zoom
                    scaleY = zoom
                    // Smooth horizontal panoramic camera glide across the 16:9 theater backdrop
                    translationX = size.width * (0.12f - (0.24f * panProgress.value))
                    translationY = size.height * (0.02f - (0.04f * panProgress.value))
                    alpha = 0.72f + (0.20f * panProgress.value)
                }
        )

        // 2. Deep Cinematic Vignette + Crimson Spotlight Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xEB050507),
                        0.32f to Color(0x6E070709),
                        0.55f to Color(0x88070709),
                        0.82f to Color(0xD9060608),
                        1.0f to Color(0xFA050507)
                    )
                )
        )

        // 3. Panoramic Anamorphic Light Flare, Ambient Glow & Floating Bokeh Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w * 0.5f, h * 0.45f)

            // Center crimson atmospheric halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CinemaCrimson.copy(alpha = 0.28f * logoAlpha.value),
                        CinemaGold.copy(alpha = 0.08f * logoAlpha.value),
                        Color.Transparent
                    ),
                    center = center,
                    radius = (w.coerceAtMost(h)) * 0.62f
                ),
                radius = (w.coerceAtMost(h)) * 0.62f,
                center = center
            )

            // Sweeping panoramic anamorphic horizontal beam
            val flareHalfWidth = w * (0.15f + 0.42f * dividerProgress.value)
            val flareY = h * 0.45f
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        CinemaCrimson.copy(alpha = 0.35f * logoAlpha.value),
                        CinemaGold.copy(alpha = 0.45f * logoAlpha.value),
                        CinemaCrimson.copy(alpha = 0.35f * logoAlpha.value),
                        Color.Transparent
                    ),
                    startX = center.x - flareHalfWidth,
                    endX = center.x + flareHalfWidth
                ),
                start = Offset(center.x - flareHalfWidth, flareY),
                end = Offset(center.x + flareHalfWidth, flareY),
                strokeWidth = 3.dp.toPx()
            )

            // Subtle floating cinema bokeh dust motes
            bokehParticles.forEachIndexed { idx, p ->
                val driftY = sin(floatPhase + idx * 0.9f) * 14.dp.toPx()
                val driftX = cos(floatPhase * 0.7f + idx) * 10.dp.toPx()
                val px = (p.xFraction * w) + driftX + ((panProgress.value - 0.5f) * -28.dp.toPx() * p.speedFactor)
                val py = (p.yFraction * h) + driftY
                val baseColor = if (p.isGold) CinemaGold else CinemaCrimson
                drawCircle(
                    color = baseColor.copy(alpha = p.alpha * logoAlpha.value),
                    radius = p.radiusDp.dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }

        // 4. Centerpiece Animated Logo + Panoramic Split-Reveal Title
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .widthIn(max = 520.dp)
        ) {
            // Animated Panoramic Emblem Badge
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        alpha = logoAlpha.value
                        rotationY = logoTiltY.value
                        cameraDistance = 14f * density
                        translationY = sin(floatPhase) * 3.dp.toPx()
                    }
            ) {
                // Pulsing outer crimson aura ring
                Box(
                    modifier = Modifier
                        .size(logoBadgeSize + 22.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    CinemaCrimson.copy(alpha = 0.42f),
                                    CinemaGold.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // App Logo Card with metallic border and sweeping light shimmer
                Box(
                    modifier = Modifier
                        .size(logoBadgeSize)
                        .shadow(
                            elevation = 24.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = CinemaCrimson,
                            spotColor = CinemaCrimson
                        )
                        .clip(RoundedCornerShape(28.dp))
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    CinemaCrimson.copy(alpha = 0.95f),
                                    CinemaGold.copy(alpha = 0.65f),
                                    Color.White.copy(alpha = 0.35f),
                                    CinemaCrimson.copy(alpha = 0.95f)
                                )
                            ),
                            shape = RoundedCornerShape(28.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.cinema_stream_logo_1784238499040),
                        contentDescription = stringResource(id = R.string.splash_logo_content_description),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.24f
                                scaleY = 1.24f
                            }
                    )

                    // Diagonal glossy cinema shimmer across the logo
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.18f),
                                        Color.Transparent
                                    ),
                                    start = Offset(
                                        x = shimmerSweep * 320f - 120f,
                                        y = 0f
                                    ),
                                    end = Offset(
                                        x = shimmerSweep * 320f + 80f,
                                        y = 320f
                                    )
                                )
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 24.dp))

            // Panoramic Split-Reveal Title ("CINEMA" glides from left, "STREAM" glides from right on one crisp line)
            val trackingSp = (4.5f - (2.3f * titleSplitProgress.value)).sp
            val splitOffsetPx = (1f - titleSplitProgress.value) * 34f

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(titleSplitProgress.value)
                ) {
                    Text(
                        text = "CINEMA",
                        fontFamily = OutfitFontFamily,
                        fontSize = titleFontSize,
                        lineHeight = titleFontSize,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = trackingSp,
                        maxLines = 1,
                        softWrap = false,
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = Shadow(
                                color = CinemaCrimson.copy(alpha = 0.85f),
                                offset = Offset(0f, 0f),
                                blurRadius = glowPulse
                            )
                        ),
                        modifier = Modifier
                            .alignByBaseline()
                            .graphicsLayer {
                                translationX = -splitOffsetPx.dp.toPx()
                            }
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = "STREAM",
                        fontFamily = OutfitFontFamily,
                        fontSize = titleFontSize,
                        lineHeight = titleFontSize,
                        fontWeight = FontWeight.Bold,
                        color = CinemaCrimson,
                        letterSpacing = trackingSp,
                        maxLines = 1,
                        softWrap = false,
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = Shadow(
                                color = CinemaCrimson.copy(alpha = 0.95f),
                                offset = Offset(0f, 0f),
                                blurRadius = glowPulse
                            )
                        ),
                        modifier = Modifier
                            .alignByBaseline()
                            .graphicsLayer {
                                translationX = splitOffsetPx.dp.toPx()
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Expanding Panoramic Light Divider
            Box(
                modifier = Modifier
                    .width((210f * dividerProgress.value).dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                CinemaCrimson,
                                CinemaGold,
                                CinemaCrimson,
                                Color.Transparent
                            )
                        )
                    )
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Staggered Arabic Tagline & Quality Pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .alpha(subtitleAlpha.value)
                    .graphicsLayer {
                        translationY = (1f - subtitleAlpha.value) * 14.dp.toPx()
                    }
            ) {
                Text(
                    text = stringResource(id = R.string.splash_tagline),
                    fontSize = 15.sp,
                    color = Color(0xFFE5E5EE),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(
                            width = 1.dp,
                            color = CinemaGold.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.splash_quality_badge),
                        fontFamily = OutfitFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp,
                        color = CinemaGold
                    )
                }
            }
        }

        // 5. Bottom Panoramic Loading Rail
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isCompactHeight) 18.dp else 36.dp)
                .alpha(subtitleAlpha.value.coerceAtLeast(0.35f))
        ) {
            Box(
                modifier = Modifier
                    .width(190.dp)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(loadingProgress.value.coerceIn(0.04f, 1f))
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    CinemaCrimson,
                                    CinemaGold
                                )
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(id = R.string.splash_loading_label),
                fontSize = 12.sp,
                color = Color(0xFFA0A0B0),
                fontWeight = FontWeight.Normal
            )
        }
    }
}
