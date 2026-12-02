package com.bharath.studypulseai.presentation.ui.screen

import android.app.Activity
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharath.studypulseai.domain.model.BreathingPhase
import com.bharath.studypulseai.domain.model.BreathingSessionStatus
import com.bharath.studypulseai.domain.model.BreathingTechnique
import com.bharath.studypulseai.presentation.viewmodel.BreathingUiState
import com.bharath.studypulseai.presentation.viewmodel.BreathingViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreathingScreen(
    viewModel: BreathingViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val darkTheme = isSystemInDarkTheme()

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 30) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { toneGenerator?.release() }
    }

    // Keep screen awake with FLAG_KEEP_SCREEN_ON during active session or pre-countdown
    val keepAwake = uiState.status == BreathingSessionStatus.RUNNING ||
        uiState.status == BreathingSessionStatus.COUNTDOWN
    DisposableEffect(keepAwake, activity) {
        if (keepAwake) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Auto-pause on background; preserve state on configuration rotation
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !(activity?.isChangingConfigurations ?: false)) {
                viewModel.pauseSession()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!(activity?.isChangingConfigurations ?: false)) {
                viewModel.pauseSession()
            }
        }
    }

    // Auto-dim controls gently after a brief pause when controls are revealed during a session
    LaunchedEffect(uiState.status, uiState.controlsVisible) {
        if (uiState.status == BreathingSessionStatus.RUNNING && uiState.controlsVisible) {
            delay(3_200L)
            viewModel.dimControlsDuringSession()
        }
    }

    // Haptics + optional audio cue on phase transition and completion
    LaunchedEffect(uiState.phase, uiState.currentCycle, uiState.status) {
        when (uiState.status) {
            BreathingSessionStatus.RUNNING -> {
                if (uiState.phase != BreathingPhase.IDLE) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (uiState.soundEnabled) {
                        runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 75) }
                    }
                }
            }
            BreathingSessionStatus.COMPLETED -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (uiState.soundEnabled) {
                    runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 140) }
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvent.collectLatest { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    // Phase-aware vertical gradient colors (Light & Dark themes)
    val (targetTopColor, targetBottomColor) = phaseGradientColors(
        phase = uiState.phase,
        darkTheme = darkTheme,
    )
    val bgTop by animateColorAsState(
        targetValue = targetTopColor,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "bg_top",
    )
    val bgBottom by animateColorAsState(
        targetValue = targetBottomColor,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "bg_bottom",
    )

    val controlsAlpha by animateFloatAsState(
        targetValue = if (uiState.status == BreathingSessionStatus.RUNNING && !uiState.controlsVisible) {
            0.28f
        } else {
            1f
        },
        animationSpec = tween(400),
        label = "controls_alpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (uiState.status == BreathingSessionStatus.RUNNING) {
                    viewModel.revealControls()
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Close (X), technique title, sound toggle, info (i)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(controlsAlpha),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (uiState.status == BreathingSessionStatus.RUNNING ||
                            uiState.status == BreathingSessionStatus.COUNTDOWN ||
                            uiState.status == BreathingSessionStatus.PAUSED
                        ) {
                            viewModel.stopSession()
                        } else {
                            onClose()
                        }
                    },
                    modifier = Modifier.semantics {
                        contentDescription = "Close or stop breathing session"
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = uiState.technique.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = uiState.technique.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = viewModel::toggleSound,
                        modifier = Modifier.semantics {
                            contentDescription = if (uiState.soundEnabled) {
                                "Mute phase cue sound"
                            } else {
                                "Enable phase cue sound"
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (uiState.soundEnabled) {
                                Icons.Outlined.VolumeUp
                            } else {
                                Icons.Outlined.VolumeOff
                            },
                            contentDescription = null,
                            tint = if (uiState.soundEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }

                    IconButton(
                        onClick = { viewModel.setInfoSheetVisible(true) },
                        modifier = Modifier.semantics {
                            contentDescription = "Learn about ${uiState.technique.displayName} breathing"
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Center Stage: either Completion view OR Orb Stage + pre-session chips
            if (uiState.status == BreathingSessionStatus.COMPLETED) {
                SessionCompleteStage(
                    uiState = uiState,
                    onSelectMood = viewModel::saveMoodRating,
                    onRestart = viewModel::startSession,
                    onDone = viewModel::stopSession,
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    AnimatedVisibility(
                        visible = uiState.status == BreathingSessionStatus.IDLE,
                        enter = fadeIn(tween(240)),
                        exit = fadeOut(tween(180)),
                    ) {
                        PreSessionSelectors(
                            selectedTechnique = uiState.technique,
                            selectedMinutes = uiState.sessionMinutes,
                            onSelectTechnique = viewModel::selectTechnique,
                            onSelectMinutes = viewModel::selectSessionMinutes,
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    OrganicBreathingOrb(
                        uiState = uiState,
                        reduceMotion = reduceMotion,
                    )

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = uiState.phase.instruction,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }

                // Bottom Controls
                BreathingBottomControls(
                    uiState = uiState,
                    controlsAlpha = controlsAlpha,
                    onStart = viewModel::startSession,
                    onPause = viewModel::pauseSession,
                    onResume = viewModel::resumeSession,
                    onStop = viewModel::stopSession,
                )
            }
        }
    }

    if (uiState.showInfoSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setInfoSheetVisible(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${uiState.technique.displayName} Breathing",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = uiState.technique.benefits,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val timings = buildList {
                        add("Inhale ${uiState.technique.inhaleSec}s")
                        if (uiState.technique.holdSec > 0) add("Hold ${uiState.technique.holdSec}s")
                        add("Exhale ${uiState.technique.exhaleSec}s")
                        if (uiState.technique.holdEmptySec > 0) add("Hold ${uiState.technique.holdEmptySec}s")
                    }.joinToString("  •  ")
                    Text(
                        text = timings,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreSessionSelectors(
    selectedTechnique: BreathingTechnique,
    selectedMinutes: Int,
    onSelectTechnique: (BreathingTechnique) -> Unit,
    onSelectMinutes: (Int) -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            BreathingTechnique.entries.forEach { technique ->
                FilterChip(
                    selected = technique == selectedTechnique,
                    onClick = { onSelectTechnique(technique) },
                    label = { Text(technique.displayName) },
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 2, 5).forEach { minutes ->
                FilterChip(
                    selected = minutes == selectedMinutes,
                    onClick = { onSelectMinutes(minutes) },
                    label = { Text("$minutes min") },
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            }
        }
    }
}

@Composable
private fun OrganicBreathingOrb(
    uiState: BreathingUiState,
    reduceMotion: Boolean,
) {
    // Use Animatable + graphicsLayer + drawBehind so 60fps animation frames never trigger full-screen recomposition
    val innerScale = remember { Animatable(0.62f) }
    val middleScale = remember { Animatable(0.72f) }
    val haloScale = remember { Animatable(0.80f) }
    val phaseArcProgress = remember { Animatable(0f) }
    val exhaleRipple = remember { Animatable(0f) }
    val fadeAlpha = remember { Animatable(0.8f) }

    val primaryOrbColor = when (uiState.phase) {
        BreathingPhase.INHALE -> Color(0xFF2B8C96)
        BreathingPhase.HOLD -> Color(0xFF7D70BF)
        BreathingPhase.EXHALE -> Color(0xFF3E9472)
        BreathingPhase.HOLD_EMPTY -> Color(0xFF5D6FB0)
        BreathingPhase.COUNTDOWN -> MaterialTheme.colorScheme.secondary
        BreathingPhase.IDLE -> MaterialTheme.colorScheme.primary
    }
    val orbColor by animateColorAsState(
        targetValue = primaryOrbColor,
        animationSpec = tween(durationMillis = 600),
        label = "orb_color",
    )

    // Trigger exact phase-duration animations whenever phase / cycle / status changes
    LaunchedEffect(uiState.phase, uiState.currentCycle, uiState.status, reduceMotion) {
        if (uiState.status == BreathingSessionStatus.PAUSED) {
            return@LaunchedEffect
        }

        val durationMs = if (uiState.phaseDurationSec > 0) {
            uiState.phaseDurationSec * 1_000
        } else {
            350
        }

        if (reduceMotion) {
            val targetAlpha = when (uiState.phase) {
                BreathingPhase.INHALE, BreathingPhase.HOLD -> 1.0f
                BreathingPhase.EXHALE, BreathingPhase.HOLD_EMPTY -> 0.52f
                else -> 0.8f
            }
            coroutineScope {
                launch {
                    fadeAlpha.animateTo(
                        targetValue = targetAlpha,
                        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                    )
                }
                launch {
                    phaseArcProgress.snapTo(0f)
                    if (uiState.status == BreathingSessionStatus.RUNNING) {
                        phaseArcProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                        )
                    }
                }
            }
            return@LaunchedEffect
        }

        val (targetInner, targetMiddle, targetHalo) = when (uiState.phase) {
            BreathingPhase.INHALE -> Triple(1.0f, 1.0f, 1.0f)
            BreathingPhase.HOLD -> Triple(1.0f, 1.02f, 1.03f)
            BreathingPhase.EXHALE -> Triple(0.60f, 0.70f, 0.78f)
            BreathingPhase.HOLD_EMPTY -> Triple(0.60f, 0.70f, 0.78f)
            BreathingPhase.COUNTDOWN -> Triple(0.68f, 0.76f, 0.84f)
            BreathingPhase.IDLE -> Triple(0.64f, 0.74f, 0.82f)
        }

        coroutineScope {
            launch {
                innerScale.animateTo(
                    targetValue = targetInner,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                )
            }
            launch {
                middleScale.animateTo(
                    targetValue = targetMiddle,
                    animationSpec = tween(
                        durationMillis = (durationMs * 0.96f).toInt().coerceAtLeast(250),
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
            launch {
                haloScale.animateTo(
                    targetValue = targetHalo,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                )
            }
            launch {
                phaseArcProgress.snapTo(0f)
                if (uiState.status == BreathingSessionStatus.RUNNING) {
                    phaseArcProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                    )
                }
            }
            launch {
                if (uiState.phase == BreathingPhase.EXHALE && uiState.status == BreathingSessionStatus.RUNNING) {
                    exhaleRipple.snapTo(0f)
                    exhaleRipple.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                    )
                } else {
                    exhaleRipple.snapTo(0f)
                }
            }
        }
    }

    // Subtle floating particles drift while breathing (read .value inside Canvas to avoid recomposition)
    val infiniteTransition = rememberInfiniteTransition(label = "particles")
    val particlePhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "particle_phase",
    )

    val arcTrackColor = orbColor.copy(alpha = 0.16f)

    Box(
        modifier = Modifier
            .size(276.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = when (uiState.status) {
                    BreathingSessionStatus.RUNNING ->
                        "${uiState.phase.label}, ${uiState.phaseSecondsRemaining} seconds"
                    BreathingSessionStatus.COUNTDOWN ->
                        "Get comfortable, starting in ${uiState.phaseSecondsRemaining}"
                    BreathingSessionStatus.PAUSED -> "Session paused"
                    else -> "Breathing orb ready for ${uiState.technique.displayName}"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Phase progress ring + exhale ripples + subtle ambient particles drawn in Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Exhale expanding ripple rings
            if (!reduceMotion && exhaleRipple.value > 0f) {
                val r1 = maxRadius * (0.58f + exhaleRipple.value * 0.40f)
                drawCircle(
                    color = orbColor.copy(alpha = (1f - exhaleRipple.value) * 0.24f),
                    radius = r1,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                val secondPhase = ((exhaleRipple.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
                if (secondPhase > 0f) {
                    drawCircle(
                        color = orbColor.copy(alpha = (1f - secondPhase) * 0.18f),
                        radius = maxRadius * (0.58f + secondPhase * 0.36f),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            }

            // Soft floating particles
            if (!reduceMotion) {
                val particlePhase = particlePhaseState.value
                for (i in 0 until 6) {
                    val angle = (i * 60f + particlePhase * 360f) * (Math.PI / 180.0)
                    val orbit = maxRadius * (0.82f + (i % 2) * 0.08f)
                    val px = center.x + (kotlin.math.cos(angle) * orbit).toFloat()
                    val py = center.y + (kotlin.math.sin(angle) * orbit).toFloat()
                    drawCircle(
                        color = orbColor.copy(alpha = 0.22f),
                        radius = (2.5f + (i % 3)).dp.toPx(),
                        center = Offset(px, py),
                    )
                }
            }

            // Phase progress arc
            val arcDiameter = size.minDimension - 16.dp.toPx()
            val arcTopLeft = Offset(8.dp.toPx(), 8.dp.toPx())
            drawArc(
                color = arcTrackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = Size(arcDiameter, arcDiameter),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
            )
            if (uiState.status == BreathingSessionStatus.RUNNING) {
                drawArc(
                    color = orbColor,
                    startAngle = -90f,
                    sweepAngle = 360f * phaseArcProgress.value,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = Size(arcDiameter, arcDiameter),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        // Outer faint halo (drawBehind + graphicsLayer)
        Box(
            modifier = Modifier
                .size(236.dp)
                .graphicsLayer {
                    scaleX = if (reduceMotion) 0.9f else haloScale.value
                    scaleY = if (reduceMotion) 0.9f else haloScale.value
                    alpha = if (reduceMotion) fadeAlpha.value * 0.35f else 1f
                }
                .drawBehind {
                    drawCircle(color = orbColor.copy(alpha = 0.13f))
                }
        )

        // Middle translucent ring
        Box(
            modifier = Modifier
                .size(204.dp)
                .graphicsLayer {
                    scaleX = if (reduceMotion) 0.85f else middleScale.value
                    scaleY = if (reduceMotion) 0.85f else middleScale.value
                    alpha = if (reduceMotion) fadeAlpha.value * 0.55f else 1f
                }
                .drawBehind {
                    drawCircle(color = orbColor.copy(alpha = 0.20f))
                }
        )

        // Solid inner orb with radial gradient
        Box(
            modifier = Modifier
                .size(172.dp)
                .graphicsLayer {
                    scaleX = if (reduceMotion) 0.88f else innerScale.value
                    scaleY = if (reduceMotion) 0.88f else innerScale.value
                    alpha = if (reduceMotion) fadeAlpha.value else 1f
                }
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                orbColor.copy(alpha = 0.92f),
                                orbColor.copy(alpha = 0.72f),
                            )
                        )
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Crossfade(
                    targetState = if (uiState.status == BreathingSessionStatus.PAUSED) {
                        "Paused"
                    } else {
                        uiState.phase.label
                    },
                    animationSpec = tween(320),
                    label = "orb_phase_label",
                ) { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Light,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(4.dp))

                if (uiState.phaseSecondsRemaining > 0) {
                    Text(
                        text = "${uiState.phaseSecondsRemaining}",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                } else {
                    Text(
                        text = uiState.technique.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BreathingBottomControls(
    uiState: BreathingUiState,
    controlsAlpha: Float,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(controlsAlpha)
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Text(
                text = if (uiState.currentCycle > 0) {
                    "Cycle ${uiState.currentCycle} of ${uiState.totalCycles}"
                } else {
                    "${uiState.totalCycles} cycles planned"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Elapsed ${formatSeconds(uiState.elapsedSeconds)} / ${formatSeconds(uiState.sessionMinutes * 60)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val isRunningOrCountdown = uiState.status == BreathingSessionStatus.RUNNING ||
                uiState.status == BreathingSessionStatus.COUNTDOWN
            val isPaused = uiState.status == BreathingSessionStatus.PAUSED

            FilledIconButton(
                onClick = {
                    when {
                        isRunningOrCountdown -> onPause()
                        isPaused -> onResume()
                        else -> onStart()
                    }
                },
                modifier = Modifier
                    .size(68.dp)
                    .semantics {
                        contentDescription = when {
                            isRunningOrCountdown -> "Pause breathing session"
                            isPaused -> "Resume breathing session"
                            else -> "Start breathing session"
                        }
                    },
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                AnimatedContent(
                    targetState = isRunningOrCountdown,
                    transitionSpec = {
                        (scaleIn(tween(180)) + fadeIn(tween(180))) togetherWith
                            (scaleOut(tween(140)) + fadeOut(tween(140)))
                    },
                    label = "play_pause_morph",
                ) { running ->
                    Icon(
                        imageVector = if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            if (isRunningOrCountdown || isPaused) {
                FilledTonalIconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Stop breathing session" },
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionCompleteStage(
    uiState: BreathingUiState,
    onSelectMood: (Int) -> Unit,
    onRestart: () -> Unit,
    onDone: () -> Unit,
) {
    val moodOptions = listOf(
        Triple(1, "😣", "Very tense"),
        Triple(2, "😕", "Slightly tense"),
        Triple(3, "😐", "Neutral"),
        Triple(4, "🙂", "Relaxed"),
        Triple(5, "😌", "Very calm"),
    )

    val celebrationScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(550, easing = EaseOutBack),
        label = "complete_scale",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = celebrationScale
                    scaleY = celebrationScale
                },
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Session complete",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )

                Text(
                    text = "Session complete",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )

                val totalMinutes = (uiState.elapsedSeconds + 59) / 60
                Text(
                    text = "${uiState.technique.displayName} • $totalMinutes min • ${uiState.completedCycles} cycle${if (uiState.completedCycles == 1) "" else "s"} completed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "How do you feel now?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    moodOptions.forEach { (score, emoji, description) ->
                        val selected = uiState.moodAfter == score
                        Surface(
                            onClick = { if (!uiState.moodSaved) onSelectMood(score) },
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .semantics {
                                    contentDescription = "Mood $score out of 5: $description"
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = emoji,
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.moodSaved, enter = fadeIn(), exit = fadeOut()) {
                    Text(
                        text = "Saved to your calm log",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                // Weekly streak card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Air,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "This week: ${uiState.weeklyStats.sessionCount} session${if (uiState.weeklyStats.sessionCount == 1) "" else "s"}, ${uiState.weeklyStats.totalMinutes} min",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onRestart,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Repeat")
                    }
                    OutlinedButton(
                        onClick = onDone,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun phaseGradientColors(
    phase: BreathingPhase,
    darkTheme: Boolean,
): Pair<Color, Color> {
    return if (darkTheme) {
        when (phase) {
            BreathingPhase.INHALE -> Color(0xFF0E2C34) to Color(0xFF133B4D)
            BreathingPhase.HOLD -> Color(0xFF201D3D) to Color(0xFF2D2757)
            BreathingPhase.EXHALE -> Color(0xFF102C26) to Color(0xFF172744)
            BreathingPhase.HOLD_EMPTY -> Color(0xFF19223B) to Color(0xFF141D2D)
            else -> Color(0xFF0D171B) to Color(0xFF15252E)
        }
    } else {
        when (phase) {
            BreathingPhase.INHALE -> Color(0xFFD9F3F0) to Color(0xFFE0F1FC)
            BreathingPhase.HOLD -> Color(0xFFEDE9FA) to Color(0xFFE1DCF7)
            BreathingPhase.EXHALE -> Color(0xFFDFF4E9) to Color(0xFFE5EAFA)
            BreathingPhase.HOLD_EMPTY -> Color(0xFFE8EEF8) to Color(0xFFF3F6FA)
            else -> Color(0xFFF0FAF9) to Color(0xFFF5F3FC)
        }
    }
}

private fun formatSeconds(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "%d:%02d".format(mins, secs)
}
