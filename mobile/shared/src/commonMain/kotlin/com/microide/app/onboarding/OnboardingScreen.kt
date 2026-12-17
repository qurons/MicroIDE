package com.microide.app.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.microide.app.designsystem.ObsidianIcons
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class OnboardingStep(
    val number: Int,
    val badge: String,
    val title: String,
    val subtitle: String,
    val highlights: List<String>,
    val accent: Color,
    val secondaryAccent: Color,
)

/**
 * Five-step English creative onboarding prototype for first-time MicroIDE users.
 */
val DefaultOnboardingSteps: List<OnboardingStep> = listOf(
    OnboardingStep(
        number = 1,
        badge = "OBSIDIAN STUDIO",
        title = "Code Hardware Anywhere",
        subtitle = "Meet MicroIDE — the offline-first C/C++ mobile studio crafted for Arduino and ESP32 makers.",
        highlights = listOf("Arduino Uno", "ESP32-S3", "Offline-First"),
        accent = Color(0xFF38BDF8),
        secondaryAccent = Color(0xFF10B981),
    ),
    OnboardingStep(
        number = 2,
        badge = "PRO C/C++ EDITOR",
        title = "Write Firmware at Full Speed",
        subtitle = "Enjoy syntax highlighting, smart auto-indent, bracket matching, and multi-file projects on touch screens.",
        highlights = listOf("Syntax Highlight", "Auto-Indent", "ZIP Export"),
        accent = Color(0xFF818CF8),
        secondaryAccent = Color(0xFF38BDF8),
    ),
    OnboardingStep(
        number = 3,
        badge = "REAL CLOUD BUILD",
        title = "Compile Real .HEX & .BIN",
        subtitle = "Build genuine AVR & ESP32 firmware on our arduino-cli cloud servers with live logs and SHA-256 verification.",
        highlights = listOf("arduino-cli", "Live Logs", "SHA-256"),
        accent = Color(0xFFF59E0B),
        secondaryAccent = Color(0xFF38BDF8),
    ),
    OnboardingStep(
        number = 4,
        badge = "USB OTG TELEMETRY",
        title = "Monitor & Flash Over USB",
        subtitle = "Stream live ASCII & HEX serial telemetry over USB-C OTG and push verified binaries straight to your boards.",
        highlights = listOf("115200 bps", "ASCII / HEX", "USB-C OTG"),
        accent = Color(0xFF10B981),
        secondaryAccent = Color(0xFF38BDF8),
    ),
    OnboardingStep(
        number = 5,
        badge = "READY TO LAUNCH",
        title = "Zero Ads. Full Control.",
        subtitle = "Start coding offline immediately — or sign in anytime for encrypted HTTPS sync, board catalogs, and cloud builds.",
        highlights = listOf("TLS 1.3 HTTPS", "Keystore AES-256", "No Ads"),
        accent = Color(0xFF06B6D4),
        secondaryAccent = Color(0xFF10B981),
    ),
)

/**
 * Full-screen interactive 5-step animated onboarding experience in English.
 * Shown once on first app launch with live custom Canvas animations per step.
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    steps: List<OnboardingStep> = DefaultOnboardingSteps,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { steps.size })
    val scope = rememberCoroutineScope()
    val currentStep = steps[pagerState.currentPage]
    val isLastPage = pagerState.currentPage == steps.lastIndex

    val animatedAccent by animateColorAsState(
        targetValue = currentStep.accent,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "onboardingAccent",
    )
    val animatedSecondary by animateColorAsState(
        targetValue = currentStep.secondaryAccent,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "onboardingSecondary",
    )

    val bgDark = Color(0xFF070A10)
    val surfaceDark = Color(0xFF101622)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgDark),
    ) {
        // Dynamic ambient radial glow that shifts smoothly with each step
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(animatedAccent.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.28f),
                    radius = size.minDimension * 0.85f,
                ),
                radius = size.minDimension * 0.85f,
                center = Offset(size.width * 0.5f, size.height * 0.28f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(animatedSecondary.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.82f),
                    radius = size.minDimension * 0.65f,
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.85f, size.height * 0.82f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: step indicator badge + Skip button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = surfaceDark.copy(alpha = 0.88f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = "0${pagerState.currentPage + 1} / 0${steps.size}",
                        color = animatedAccent,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                if (!isLastPage) {
                    TextButton(onClick = onFinished) {
                        Text(
                            text = "Skip",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    Spacer(Modifier.height(40.dp))
                }
            }

            // Swipeable 5-step animated pager
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { page ->
                val step = steps[page]
                val pageOffset = abs(pagerState.getOffsetDistanceInPages(page)).coerceIn(0f, 1f)
                val scale = 1f - (pageOffset * 0.08f)
                val alpha = 1f - (pageOffset * 0.45f)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // Animated Hero Stage (unique custom animation per step)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (page) {
                            0 -> StepOneSiliconChipHero(step.accent, step.secondaryAccent)
                            1 -> StepTwoLiveCodeEditorHero(step.accent, step.secondaryAccent)
                            2 -> StepThreeCloudBuildHero(step.accent, step.secondaryAccent)
                            3 -> StepFourSerialWaveHero(step.accent, step.secondaryAccent)
                            else -> StepFiveLaunchpadHero(step.accent, step.secondaryAccent)
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    // Step Category Pill
                    Surface(
                        color = step.accent.copy(alpha = 0.14f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, step.accent.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = step.badge,
                            color = step.accent,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Headline
                    Text(
                        text = step.title,
                        color = Color(0xFFF8FAFC),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(10.dp))

                    // Subtitle
                    Text(
                        text = step.subtitle,
                        color = Color(0xFF94A3B8),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        lineHeight = 23.sp,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )

                    Spacer(Modifier.height(18.dp))

                    // Compact feature highlight chips (single-line pills; wrap by whole chip on narrow screens)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        step.highlights.forEach { tag ->
                            Surface(
                                color = surfaceDark,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                            ) {
                                Text(
                                    text = tag,
                                    color = Color(0xFFCBD5E1),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Controls: morphing capsule dots + Back / Next / Start Building
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    steps.indices.forEach { idx ->
                        val active = idx == pagerState.currentPage
                        val width by animateDpAsState(
                            targetValue = if (active) 28.dp else 8.dp,
                            animationSpec = tween(260),
                            label = "dotWidth",
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(
                                    if (active) animatedAccent else Color(0xFF334155),
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pagerState.currentPage > 0) {
                        Surface(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            },
                            color = surfaceDark,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFF1E293B)),
                            modifier = Modifier.size(54.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = ObsidianIcons.Back,
                                    contentDescription = "Previous step",
                                    tint = Color(0xFFE2E8F0),
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (isLastPage) {
                                onFinished()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = animatedAccent,
                            contentColor = Color(0xFF04101B),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                    ) {
                        AnimatedContent(
                            targetState = if (isLastPage) "Start Building" else "Continue",
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                            label = "ctaLabel",
                        ) { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Step 1: Pulsing Obsidian Microchip with animated glowing PCB circuit traces and data packets. */
@Composable
private fun StepOneSiliconChipHero(accent: Color, secondary: Color) {
    val transition = rememberInfiniteTransition(label = "chip")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )

    Box(modifier = Modifier.size(240.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val chipHalf = size.minDimension * 0.21f

            // Subtle expanding radar ring
            val ringRadius = chipHalf * (1.2f + pulse * 1.45f)
            drawCircle(
                color = accent.copy(alpha = (1f - pulse) * 0.35f),
                radius = ringRadius,
                center = c,
                style = Stroke(width = 2.dp.toPx()),
            )

            // 8 radiating PCB traces with moving glowing data pulses
            val angles = listOf(0, 45, 90, 135, 180, 225, 270, 315)
            angles.forEachIndexed { idx, deg ->
                val rad = deg * (PI / 180.0)
                val startR = chipHalf * 1.15f
                val endR = size.minDimension * 0.46f
                val sx = c.x + (cos(rad) * startR).toFloat()
                val sy = c.y + (sin(rad) * startR).toFloat()
                val ex = c.x + (cos(rad) * endR).toFloat()
                val ey = c.y + (sin(rad) * endR).toFloat()
                val traceColor = if (idx % 2 == 0) accent else secondary

                drawLine(
                    color = traceColor.copy(alpha = 0.28f),
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(color = traceColor.copy(alpha = 0.55f), radius = 3.dp.toPx(), center = Offset(ex, ey))

                val t = (pulse + idx * 0.125f) % 1f
                val px = sx + (ex - sx) * t
                val py = sy + (ey - sy) * t
                drawCircle(color = traceColor, radius = 4.dp.toPx(), center = Offset(px, py))
            }

            // Metallic chip pins (top, bottom, left, right)
            val pinColor = Color(0xFF94A3B8)
            val pinCount = 4
            for (i in 0 until pinCount) {
                val frac = (i + 0.5f) / pinCount
                val offset = -chipHalf * 0.72f + frac * (chipHalf * 1.44f)
                val pinLen = 10.dp.toPx()
                val pinThick = 3.5.dp.toPx()
                // Top & bottom
                drawLine(pinColor, Offset(c.x + offset, c.y - chipHalf - pinLen), Offset(c.x + offset, c.y - chipHalf), pinThick, StrokeCap.Round)
                drawLine(pinColor, Offset(c.x + offset, c.y + chipHalf), Offset(c.x + offset, c.y + chipHalf + pinLen), pinThick, StrokeCap.Round)
                // Left & right
                drawLine(pinColor, Offset(c.x - chipHalf - pinLen, c.y + offset), Offset(c.x - chipHalf, c.y + offset), pinThick, StrokeCap.Round)
                drawLine(pinColor, Offset(c.x + chipHalf, c.y + offset), Offset(c.x + chipHalf + pinLen, c.y + offset), pinThick, StrokeCap.Round)
            }

            // Obsidian silicon body
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(c.x - chipHalf, c.y - chipHalf),
                size = Size(chipHalf * 2f, chipHalf * 2f),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            )
            drawRoundRect(
                color = accent.copy(alpha = 0.75f * breathe.coerceAtMost(1f)),
                topLeft = Offset(c.x - chipHalf, c.y - chipHalf),
                size = Size(chipHalf * 2f, chipHalf * 2f),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        Text(
            text = "</>",
            color = accent,
            fontFamily = FontFamily.Monospace,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.graphicsLayer {
                scaleX = breathe
                scaleY = breathe
            },
        )
    }
}

/** Step 2: Live animated typing C++ code card with syntax colors and blinking cursor. */
@Composable
private fun StepTwoLiveCodeEditorHero(accent: Color, secondary: Color) {
    val transition = rememberInfiniteTransition(label = "editor")
    val typingProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "typing",
    )
    val cursorAlpha by transition.animateFloat(
        initialValue = 0.1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
        label = "cursor",
    )

    val fullCode = listOf(
        "#include <Arduino.h>",
        "constexpr int LED = 2;",
        "void setup() {",
        "  pinMode(LED, OUTPUT);",
        "  Serial.begin(115200);",
        "}",
        "void loop() { digitalWrite(LED, HIGH); }",
    )
    val totalChars = fullCode.sumOf { it.length }
    val visibleChars = (totalChars * typingProgress.coerceIn(0.15f, 1f)).toInt()

    Surface(
        color = Color(0xFF0C121E),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFF59E0B)))
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF10B981)))
                }
                Text(
                    text = "src/main.ino",
                    color = secondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                var remaining = visibleChars
                fullCode.forEachIndexed { idx, line ->
                    val slice = if (remaining <= 0) "" else line.take(remaining)
                    val isCursorLine = remaining in 1..line.length
                    remaining -= line.length
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${idx + 1} ",
                            color = Color(0xFF475569),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.width(22.dp),
                        )
                        val styled = buildAnnotatedString {
                            when {
                                slice.startsWith("#") -> withStyle(SpanStyle(color = Color(0xFFF472B6))) { append(slice) }
                                slice.startsWith("void") || slice.startsWith("constexpr") -> {
                                    val firstSpace = slice.indexOf(' ')
                                    if (firstSpace > 0) {
                                        withStyle(SpanStyle(color = accent)) { append(slice.substring(0, firstSpace)) }
                                        withStyle(SpanStyle(color = Color(0xFFE2E8F0))) { append(slice.substring(firstSpace)) }
                                    } else {
                                        withStyle(SpanStyle(color = accent)) { append(slice) }
                                    }
                                }
                                else -> withStyle(SpanStyle(color = Color(0xFF93C5FD))) { append(slice) }
                            }
                            if (isCursorLine) {
                                withStyle(SpanStyle(color = secondary.copy(alpha = cursorAlpha))) { append("▌") }
                            }
                        }
                        Text(
                            text = styled,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Step 3: Orbital Cloud Build pipeline animation (Code → arduino-cli core → .BIN/.HEX). */
@Composable
private fun StepThreeCloudBuildHero(accent: Color, secondary: Color) {
    val transition = rememberInfiniteTransition(label = "cloud")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )
    val flow by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "flow",
    )

    Box(modifier = Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val leftNode = Offset(size.width * 0.16f, size.height * 0.5f)
            val centerNode = Offset(size.width * 0.5f, size.height * 0.5f)
            val rightNode = Offset(size.width * 0.84f, size.height * 0.5f)

            // Connecting pipes
            drawLine(secondary.copy(alpha = 0.3f), leftNode, centerNode, 3.dp.toPx(), StrokeCap.Round)
            drawLine(accent.copy(alpha = 0.3f), centerNode, rightNode, 3.dp.toPx(), StrokeCap.Round)

            // Moving packets
            val p1 = Offset(leftNode.x + (centerNode.x - leftNode.x) * flow, leftNode.y)
            val p2 = Offset(centerNode.x + (rightNode.x - centerNode.x) * ((flow + 0.5f) % 1f), centerNode.y)
            drawCircle(secondary, 5.dp.toPx(), p1)
            drawCircle(Color(0xFF10B981), 5.dp.toPx(), p2)

            // Center spinning compiler arc
            val r = 52.dp.toPx()
            drawCircle(Color(0xFF0F172A), r, centerNode)
            drawCircle(accent.copy(alpha = 0.22f), r, centerNode, style = Stroke(4.dp.toPx()))
            drawArc(
                color = accent,
                startAngle = spin,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(centerNode.x - r, centerNode.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = secondary,
                startAngle = spin + 180f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(centerNode.x - r * 0.78f, centerNode.y - r * 0.78f),
                size = Size(r * 1.56f, r * 1.56f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )

            // Left & right satellite nodes
            val satR = 24.dp.toPx()
            drawCircle(Color(0xFF0F172A), satR, leftNode)
            drawCircle(secondary.copy(alpha = 0.7f), satR, leftNode, style = Stroke(2.dp.toPx()))

            drawCircle(Color(0xFF0F172A), satR, rightNode)
            drawCircle(Color(0xFF10B981).copy(alpha = 0.85f), satR, rightNode, style = Stroke(2.dp.toPx()))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = ".INO",
                color = secondary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 18.dp),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("BUILD", color = accent, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Text("AVR · ESP32", color = Color(0xFF94A3B8), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
            Text(
                text = ".BIN",
                color = Color(0xFF10B981),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 18.dp),
            )
        }
    }
}

/** Step 4: Live scrolling oscilloscope UART telemetry waveform with RX/TX LEDs. */
@Composable
private fun StepFourSerialWaveHero(accent: Color, secondary: Color) {
    val transition = rememberInfiniteTransition(label = "serial")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase",
    )
    val rxBlink by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "rxBlink",
    )

    Surface(
        color = Color(0xFF0A101B),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .padding(horizontal = 6.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(accent.copy(alpha = rxBlink)))
                    Text("RX ACTIVE", color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text("115200 8N1", color = secondary, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }

            Canvas(modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)) {
                // Oscilloscope grid
                val gridColor = Color(0xFF1E293B)
                for (i in 1..3) {
                    val y = size.height * i / 4f
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                for (i in 1..5) {
                    val x = size.width * i / 6f
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                }

                // Dual smooth telemetry waves
                val primaryPath = Path()
                val secondaryPath = Path()
                val midY = size.height / 2f
                val amp1 = size.height * 0.30f
                val amp2 = size.height * 0.18f
                val steps = 64
                for (i in 0..steps) {
                    val x = size.width * i / steps
                    val theta = (i.toFloat() / steps) * (4.0 * PI) - phase
                    val y1 = midY + (sin(theta) * amp1).toFloat()
                    val y2 = midY + (cos(theta * 1.5 + 0.7) * amp2).toFloat()
                    if (i == 0) {
                        primaryPath.moveTo(x, y1)
                        secondaryPath.moveTo(x, y2)
                    } else {
                        primaryPath.lineTo(x, y1)
                        secondaryPath.lineTo(x, y2)
                    }
                }
                drawPath(secondaryPath, secondary.copy(alpha = 0.55f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                drawPath(primaryPath, accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }

            Text(
                text = "> T=24.6C  H=51%  RSSI=-54dBm  OK",
                color = Color(0xFF94A3B8),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

/** Step 5: Shielded launchpad halo with orbiting studio capability nodes. */
@Composable
private fun StepFiveLaunchpadHero(accent: Color, secondary: Color) {
    val transition = rememberInfiniteTransition(label = "launch")
    val orbit by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit",
    )
    val glow by transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow",
    )

    Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.42f
            val innerR = size.minDimension * 0.28f

            drawCircle(accent.copy(alpha = 0.22f), outerR, c, style = Stroke(1.5.dp.toPx()))
            drawCircle(secondary.copy(alpha = 0.28f), innerR, c, style = Stroke(1.5.dp.toPx()))

            // 4 orbiting capability dots
            for (i in 0 until 4) {
                val angle = orbit + i * (PI / 2.0)
                val x = c.x + (cos(angle) * outerR).toFloat()
                val y = c.y + (sin(angle) * outerR).toFloat()
                val dotColor = if (i % 2 == 0) accent else secondary
                drawCircle(dotColor.copy(alpha = 0.25f), 11.dp.toPx(), Offset(x, y))
                drawCircle(dotColor, 5.dp.toPx(), Offset(x, y))
            }

            // Central launchpad medallion
            drawCircle(Color(0xFF0F172A), 42.dp.toPx(), c)
            drawCircle(
                brush = Brush.linearGradient(listOf(accent, secondary)),
                radius = 42.dp.toPx(),
                center = c,
                style = Stroke(width = 3.dp.toPx()),
            )
        }

        Icon(
            imageVector = ObsidianIcons.Bolt,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = glow
                    scaleY = glow
                },
        )
    }
}
