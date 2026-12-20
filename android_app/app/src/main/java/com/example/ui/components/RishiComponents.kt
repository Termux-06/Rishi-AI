package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiOrbState
import com.example.data.model.DetectedLanguage
import com.example.data.model.StepStatus
import com.example.ui.theme.ApprovalAmber
import com.example.ui.theme.ApprovalAmberBg
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.LogoCoralAccent
import com.example.ui.theme.LogoCyanAccent
import com.example.ui.theme.LogoIndigoPrimary
import com.example.ui.theme.LogoPurpleSecondary
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import kotlin.math.sin

@Composable
fun FuturisticBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val tertiary = MaterialTheme.colorScheme.tertiary
  val bg = MaterialTheme.colorScheme.background

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(bg)
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(secondary.copy(alpha = 0.12f), Color.Transparent),
          center = Offset(size.width * 0.88f, size.height * 0.08f),
          radius = size.width * 0.78f
        ),
        center = Offset(size.width * 0.88f, size.height * 0.08f),
        radius = size.width * 0.78f
      )
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(tertiary.copy(alpha = 0.10f), Color.Transparent),
          center = Offset(size.width * 0.12f, size.height * 0.30f),
          radius = size.width * 0.68f
        ),
        center = Offset(size.width * 0.12f, size.height * 0.30f),
        radius = size.width * 0.68f
      )
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(primary.copy(alpha = 0.09f), Color.Transparent),
          center = Offset(size.width * 0.68f, size.height * 0.84f),
          radius = size.width * 0.75f
        ),
        center = Offset(size.width * 0.68f, size.height * 0.84f),
        radius = size.width * 0.75f
      )
    }
    content()
  }
}

@Composable
fun FuturisticOrbRing(
  size: Dp,
  isActive: Boolean = true,
  rmsLevel: Float = 0f,
  modifier: Modifier = Modifier
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val tertiary = MaterialTheme.colorScheme.tertiary

  val transition = rememberInfiniteTransition(label = "hud_orb")
  val rotation by transition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = if (isActive) 4200 else 10000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "hud_rot"
  )

  Canvas(modifier = modifier.size(size)) {
    val strokePx = 3.5.dp.toPx()
    val inset = strokePx + (rmsLevel * 6.dp.toPx())
    val arcSize = Size(
      this.size.width - inset * 2,
      this.size.height - inset * 2
    )
    drawArc(
      brush = Brush.sweepGradient(listOf(tertiary, primary, secondary, LogoCoralAccent, tertiary)),
      startAngle = rotation,
      sweepAngle = 260f,
      useCenter = false,
      topLeft = Offset(inset, inset),
      size = arcSize,
      style = Stroke(width = strokePx, cap = StrokeCap.Round)
    )
    val innerInset = inset + 9.dp.toPx()
    val innerSize = Size(
      (this.size.width - innerInset * 2).coerceAtLeast(8f),
      (this.size.height - innerInset * 2).coerceAtLeast(8f)
    )
    drawArc(
      color = secondary.copy(alpha = 0.42f),
      startAngle = -rotation * 1.35f,
      sweepAngle = 155f,
      useCenter = false,
      topLeft = Offset(innerInset, innerInset),
      size = innerSize,
      style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
    )
  }
}

/**
 * Hero 3D Holographic AI Orb supporting Idle, Listening, Thinking, and Speaking states.
 */
@Composable
fun FuturisticAiOrb(
  orbState: AiOrbState,
  rmsLevel: Float = 0f,
  orbSize: Dp = 196.dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed) 0.93f else 1f,
    animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
    label = "orb_press"
  )

  val transition = rememberInfiniteTransition(label = "ai_orb_hero")
  val orbitAngle by transition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(
        durationMillis = when (orbState) {
          AiOrbState.IDLE -> 11000
          AiOrbState.LISTENING -> 3200
          AiOrbState.THINKING -> 1900
          AiOrbState.SPEAKING -> 2600
        },
        easing = LinearEasing
      ),
      repeatMode = RepeatMode.Restart
    ),
    label = "orbit_angle"
  )

  val breatheScale by transition.animateFloat(
    initialValue = 0.96f,
    targetValue = when (orbState) {
      AiOrbState.IDLE -> 1.03f
      AiOrbState.LISTENING -> 1.09f
      AiOrbState.THINKING -> 1.05f
      AiOrbState.SPEAKING -> 1.08f
    },
    animationSpec = infiniteRepeatable(
      animation = tween(
        durationMillis = if (orbState == AiOrbState.IDLE) 2200 else 720,
        easing = FastOutSlowInEasing
      ),
      repeatMode = RepeatMode.Reverse
    ),
    label = "breathe"
  )

  val totalScale = (breatheScale + (rmsLevel * 0.14f)) * pressScale

  Box(
    modifier = modifier
      .size(orbSize)
      .scale(totalScale)
      .clip(CircleShape)
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        role = Role.Button,
        onClickLabel = orbState.label,
        onClick = onClick
      )
      .testTag("ai_hero_orb"),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      val radius = size.minDimension * 0.34f

      // Outer ambient iridescent glow halo
      val haloColors = when (orbState) {
        AiOrbState.IDLE -> listOf(
          LogoCyanAccent.copy(alpha = 0.24f),
          LogoPurpleSecondary.copy(alpha = 0.18f),
          Color.Transparent
        )
        AiOrbState.LISTENING -> listOf(
          LogoCyanAccent.copy(alpha = 0.42f),
          LogoIndigoPrimary.copy(alpha = 0.30f),
          Color.Transparent
        )
        AiOrbState.THINKING -> listOf(
          LogoPurpleSecondary.copy(alpha = 0.44f),
          LogoIndigoPrimary.copy(alpha = 0.28f),
          Color.Transparent
        )
        AiOrbState.SPEAKING -> listOf(
          LogoCoralAccent.copy(alpha = 0.40f),
          LogoPurpleSecondary.copy(alpha = 0.30f),
          Color.Transparent
        )
      }

      drawCircle(
        brush = Brush.radialGradient(
          colors = haloColors,
          center = Offset(cx, cy),
          radius = size.minDimension * 0.50f
        ),
        center = Offset(cx, cy),
        radius = size.minDimension * 0.50f
      )

      // Orbital light ribbons (dual tilted ellipses)
      rotate(degrees = orbitAngle, pivot = Offset(cx, cy)) {
        drawOval(
          brush = Brush.sweepGradient(
            listOf(Color.Transparent, LogoCyanAccent.copy(alpha = 0.72f), Color.White.copy(alpha = 0.85f), Color.Transparent)
          ),
          topLeft = Offset(cx - radius * 1.32f, cy - radius * 0.76f),
          size = Size(radius * 2.64f, radius * 1.52f),
          style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
      }
      rotate(degrees = -orbitAngle * 0.85f + 55f, pivot = Offset(cx, cy)) {
        drawOval(
          brush = Brush.sweepGradient(
            listOf(Color.Transparent, LogoPurpleSecondary.copy(alpha = 0.68f), LogoCoralAccent.copy(alpha = 0.65f), Color.Transparent)
          ),
          topLeft = Offset(cx - radius * 1.26f, cy - radius * 0.68f),
          size = Size(radius * 2.52f, radius * 1.36f),
          style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
      }

      // Main 3D glassmorphic gradient sphere
      val sphereColors = when (orbState) {
        AiOrbState.IDLE -> listOf(
          Color(0xFF7BE8FF),
          LogoIndigoPrimary,
          LogoPurpleSecondary,
          LogoCoralAccent
        )
        AiOrbState.LISTENING -> listOf(
          Color(0xFF67F3FF),
          LogoCyanAccent,
          LogoIndigoPrimary,
          LogoPurpleSecondary
        )
        AiOrbState.THINKING -> listOf(
          Color(0xFFB794FF),
          LogoPurpleSecondary,
          LogoIndigoPrimary,
          LogoCyanAccent
        )
        AiOrbState.SPEAKING -> listOf(
          Color(0xFFFFB27D),
          LogoCoralAccent,
          LogoPurpleSecondary,
          LogoIndigoPrimary
        )
      }

      drawCircle(
        brush = Brush.linearGradient(
          colors = sphereColors,
          start = Offset(cx - radius, cy - radius),
          end = Offset(cx + radius, cy + radius)
        ),
        center = Offset(cx, cy),
        radius = radius
      )

      // Specular translucent highlight
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(Color.White.copy(alpha = 0.72f), Color.Transparent),
          center = Offset(cx - radius * 0.34f, cy - radius * 0.36f),
          radius = radius * 0.68f
        ),
        center = Offset(cx - radius * 0.25f, cy - radius * 0.25f),
        radius = radius * 0.58f
      )

      // Crisp inner iridescent rim
      drawCircle(
        brush = Brush.sweepGradient(
          listOf(Color.White.copy(alpha = 0.75f), LogoCyanAccent.copy(alpha = 0.45f), LogoCoralAccent.copy(alpha = 0.55f), Color.White.copy(alpha = 0.75f))
        ),
        center = Offset(cx, cy),
        radius = radius,
        style = Stroke(width = 2.dp.toPx())
      )
    }
  }
}

@Composable
fun AnimatedAudioWaveform(
  isActive: Boolean,
  rmsLevel: Float = 0f,
  modifier: Modifier = Modifier
) {
  val transition = rememberInfiniteTransition(label = "waveform")
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = (Math.PI * 2).toFloat(),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = if (isActive) 850 else 2400, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "wave_phase"
  )

  val barCount = 19
  Canvas(
    modifier = modifier
      .height(34.dp)
      .fillMaxWidth(0.72f)
  ) {
    val barWidth = 3.2.dp.toPx()
    val totalSpacing = (size.width - barCount * barWidth) / (barCount - 1).coerceAtLeast(1)
    val midY = size.height / 2f

    for (i in 0 until barCount) {
      val distFromCenter = kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
      val envelope = (1f - distFromCenter * 0.72f)
      val wave = if (isActive) {
        (0.32f + 0.68f * kotlin.math.abs(sin(phase + i * 0.58f))) * (0.65f + rmsLevel * 0.7f)
      } else {
        0.18f + 0.16f * kotlin.math.abs(sin(phase + i * 0.45f))
      }
      val barH = (size.height * envelope * wave).coerceIn(5.dp.toPx(), size.height)
      val x = i * (barWidth + totalSpacing)
      val color = when {
        i < 6 -> LogoCoralAccent
        i < 13 -> LogoPurpleSecondary
        else -> LogoCyanAccent
      }.copy(alpha = if (isActive) 0.92f else 0.55f)

      drawLine(
        color = color,
        start = Offset(x + barWidth / 2f, midY - barH / 2f),
        end = Offset(x + barWidth / 2f, midY + barH / 2f),
        strokeWidth = barWidth,
        cap = StrokeCap.Round
      )
    }
  }
}

data class PillNavDestination(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String
)

@Composable
fun FloatingPillBottomBar(
  destinations: List<PillNavDestination>,
  currentRoute: String?,
  onNavigate: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 14.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = RoundedCornerShape(30.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
      tonalElevation = 4.dp,
      shadowElevation = 10.dp,
      border = BorderStroke(
        1.dp,
        Brush.horizontalGradient(
          listOf(
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.32f),
            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.32f)
          )
        )
      ),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
      ) {
        destinations.forEach { dest ->
          val selected = currentRoute == dest.route
          val iconTint by animateColorAsState(
            targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            label = "nav_tint"
          )

          Column(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(22.dp))
              .clickable(
                role = Role.Tab,
                onClick = { onNavigate(dest.route) }
              )
              .padding(vertical = 6.dp)
              .testTag(dest.testTag),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(
                  if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                  else Color.Transparent
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                contentDescription = dest.label,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
              )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = dest.label,
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
              ),
              color = iconTint,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (selected) {
              Spacer(modifier = Modifier.height(2.dp))
              Box(
                modifier = Modifier
                  .width(20.dp)
                  .height(3.dp)
                  .clip(CircleShape)
                  .background(
                    Brush.horizontalGradient(
                      listOf(LogoCoralAccent, LogoPurpleSecondary, LogoCyanAccent)
                    )
                  )
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RishiTopBar(
  title: String,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
  actions: @Composable () -> Unit = {}
) {
  TopAppBar(
    title = {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    },
    navigationIcon = {
      if (onBack != null) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("top_bar_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back)
          )
        }
      }
    },
    actions = { actions() },
    windowInsets = windowInsets,
    colors = TopAppBarDefaults.topAppBarColors(
      containerColor = Color.Transparent,
      titleContentColor = MaterialTheme.colorScheme.onBackground
    )
  )
}

@Composable
fun RishiCard(
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
  highlightBorder: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(16.dp),
  content: @Composable ColumnScope.() -> Unit
) {
  val borderBrush = if (highlightBorder) {
    Brush.linearGradient(
      colors = listOf(
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.50f),
        MaterialTheme.colorScheme.primary.copy(alpha = 0.40f),
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
      )
    )
  } else {
    Brush.linearGradient(
      colors = listOf(
        MaterialTheme.colorScheme.outline,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
      )
    )
  }

  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(1.dp, borderBrush),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
  ) {
    Column(modifier = Modifier.padding(contentPadding), content = content)
  }
}

/**
 * Always renders the authentic RISHI AI logo untouched.
 */
@Composable
fun LogoAvatar(
  logoUri: String? = null,
  size: Dp = 44.dp,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(14.dp))
      .background(Color.White)
      .border(
        width = 1.2.dp,
        brush = Brush.linearGradient(
          listOf(
            LogoCyanAccent.copy(alpha = 0.55f),
            LogoPurpleSecondary.copy(alpha = 0.55f)
          )
        ),
        shape = RoundedCornerShape(14.dp)
      ),
    contentAlignment = Alignment.Center
  ) {
    Image(
      painter = painterResource(id = R.drawable.rishi_logo_mark),
      contentDescription = stringResource(R.string.cd_rishi_logo),
      modifier = Modifier.size(size),
      contentScale = ContentScale.Crop
    )
  }
}

@Composable
fun LanguagePill(language: DetectedLanguage, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.secondaryContainer
  ) {
    Text(
      text = language.badge,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.secondary,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
    )
  }
}

@Composable
fun StepStatusBadge(status: StepStatus, modifier: Modifier = Modifier) {
  val (bg, fg, icon) = when (status) {
    StepStatus.VERIFIED -> Triple(VerifiedEmeraldBg, VerifiedEmerald, Icons.Default.CheckCircle)
    StepStatus.USER_ASSISTED -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, Icons.AutoMirrored.Filled.OpenInNew)
    StepStatus.NEEDS_APPROVAL -> Triple(ApprovalAmberBg, ApprovalAmber, Icons.Default.Security)
    StepStatus.FAILED -> Triple(ErrorCrimsonBg, ErrorCrimson, Icons.Default.ErrorOutline)
    StepStatus.SKIPPED -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.SkipNext)
    StepStatus.EXECUTING, StepStatus.APPROVED, StepStatus.PENDING -> Triple(
      MaterialTheme.colorScheme.secondaryContainer,
      MaterialTheme.colorScheme.secondary,
      Icons.Default.HourglassTop
    )
  }
  val animBg by animateColorAsState(targetValue = bg, label = "status_bg")

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = animBg
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = status.label,
        tint = fg,
        modifier = Modifier.size(14.dp)
      )
      Text(
        text = status.label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = fg
      )
    }
  }
}

@Composable
fun CommandComposerBar(
  value: String,
  onValueChange: (String) -> Unit,
  onSend: () -> Unit,
  onVoiceClick: () -> Unit,
  isBusy: Boolean,
  placeholder: String = "Ask RISHI in English, தமிழ், or Thanglish...",
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(28.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      1.2.dp,
      Brush.linearGradient(
        listOf(
          MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f),
          MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
          MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
        )
      )
    ),
    tonalElevation = 2.dp,
    shadowElevation = 4.dp
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      FilledTonalIconButton(
        onClick = onVoiceClick,
        modifier = Modifier.testTag("composer_voice_button")
      ) {
        Icon(
          imageVector = Icons.Default.Mic,
          contentDescription = stringResource(R.string.cd_voice_orb),
          tint = MaterialTheme.colorScheme.primary
        )
      }

      Spacer(modifier = Modifier.width(6.dp))

      OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
          .weight(1f)
          .testTag("command_input_field"),
        placeholder = {
          Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        },
        singleLine = false,
        maxLines = 3,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank() && !isBusy) onSend() }),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = Color.Transparent,
          unfocusedBorderColor = Color.Transparent,
          focusedContainerColor = Color.Transparent,
          unfocusedContainerColor = Color.Transparent
        )
      )

      Spacer(modifier = Modifier.width(4.dp))

      IconButton(
        onClick = onSend,
        enabled = value.isNotBlank() && !isBusy,
        modifier = Modifier
          .clip(CircleShape)
          .background(
            if (value.isNotBlank() && !isBusy) {
              Brush.linearGradient(
                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
              )
            } else {
              Brush.linearGradient(
                listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant)
              )
            }
          )
          .testTag("command_send_button")
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Send,
          contentDescription = stringResource(R.string.cd_send_command),
          tint = if (value.isNotBlank() && !isBusy) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
fun ApprovalActionButtons(
  onApprove: () -> Unit,
  onSkip: () -> Unit,
  approveTag: String,
  skipTag: String,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Button(
      onClick = onApprove,
      modifier = Modifier
        .weight(1f)
        .height(48.dp)
        .testTag(approveTag),
      shape = RoundedCornerShape(14.dp),
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
      Text(stringResource(R.string.action_approve))
    }
    OutlinedButton(
      onClick = onSkip,
      modifier = Modifier
        .height(48.dp)
        .testTag(skipTag),
      shape = RoundedCornerShape(14.dp)
    ) {
      Text(stringResource(R.string.action_skip))
    }
  }
}
