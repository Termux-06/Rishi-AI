package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.integrations.PermissionStatusItem
import com.example.ui.components.FuturisticBackdrop
import com.example.ui.components.FuturisticOrbRing
import com.example.ui.components.LogoAvatar
import com.example.ui.components.RishiCard
import com.example.ui.components.RishiTopBar
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
  isSettingsLoaded: Boolean,
  onboardingCompleted: Boolean,
  hasSetUserName: Boolean,
  onNavigateNext: (Boolean) -> Unit
) {
  val infiniteTransition = rememberInfiniteTransition(label = "splash_pulse")
  val scale by infiniteTransition.animateFloat(
    initialValue = 0.96f,
    targetValue = 1.04f,
    animationSpec = infiniteRepeatable(
      animation = tween(1100, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "emblem_scale"
  )

  val isReady = onboardingCompleted && hasSetUserName
  LaunchedEffect(isSettingsLoaded, isReady) {
    if (isSettingsLoaded) {
      delay(850)
      onNavigateNext(isReady)
    }
  }

  FuturisticBackdrop(
    modifier = Modifier
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier
        .fillMaxSize()
        .padding(32.dp)
    ) {
      Box(contentAlignment = Alignment.Center) {
        FuturisticOrbRing(size = 240.dp, isActive = true)
        Image(
          painter = painterResource(id = R.drawable.rishi_brand_logo),
          contentDescription = "RISHI AI Brand Logo",
          modifier = Modifier
            .size(188.dp)
            .scale(scale)
            .clip(CircleShape)
            .testTag("splash_logo"),
          contentScale = ContentScale.Fit
        )
      }
      Spacer(modifier = Modifier.height(22.dp))
      Text(
        text = "RISHI AI",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Personal AI Agent • Offline First",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(18.dp))
      Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer
      ) {
        Text(
          text = "NEURAL CORE • EN • தமிழ் • THANGLISH",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
      }
    }
  }
}

private data class OnboardingPageData(
  val title: String,
  val subtitle: String,
  val sampleCommand: String,
  val icon: ImageVector
)

@Composable
fun OnboardingScreen(
  initialName: String,
  onFinishOnboarding: (String) -> Unit,
  onOpenPermissions: (String) -> Unit
) {
  var userNameInput by rememberSaveable { mutableStateOf(initialName) }
  var showNameWarning by rememberSaveable { mutableStateOf(false) }

  val pages = listOf(
    OnboardingPageData(
      title = "Vanakkam! Who am I assisting?",
      subtitle = "Tell me your name first so RISHI AI can greet and address you personally in every chat and voice reply.",
      sampleCommand = "Name Calibration • Saved locally on-device only",
      icon = Icons.Default.Badge
    ),
    OnboardingPageData(
      title = "Speaks Your Language",
      subtitle = "Give natural instructions in English, Tamil script, or Thanglish. RISHI splits multi-step tasks automatically.",
      sampleCommand = "\"Tomorrow 10 AM meeting schedule pannu. Karthik-ku WhatsApp anuppu.\"",
      icon = Icons.Default.Translate
    ),
    OnboardingPageData(
      title = "Human-Approved & 100% Offline",
      subtitle = "RISHI asks your approval before sending messages, emails, files, or calls — with zero cloud AI uploads.",
      sampleCommand = "Plan → Approve → Execute → Verify Real Result",
      icon = Icons.Default.Security
    )
  )

  val pagerState = rememberPagerState(pageCount = { pages.size })
  val scope = rememberCoroutineScope()

  FuturisticBackdrop {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding(),
      contentAlignment = Alignment.Center
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer
          ) {
            Text(
              text = "STEP ${pagerState.currentPage + 1} OF ${pages.size}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
          }
          if (userNameInput.trim().isNotEmpty() && pagerState.currentPage > 0) {
            TextButton(
              onClick = { onFinishOnboarding(userNameInput.trim()) },
              modifier = Modifier.testTag("onboarding_skip_button")
            ) {
              Text("Skip")
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(contentAlignment = Alignment.Center) {
          FuturisticOrbRing(size = 156.dp, isActive = true)
          Image(
            painter = painterResource(id = R.drawable.rishi_brand_logo),
            contentDescription = "RISHI AI brand logo",
            modifier = Modifier
              .size(124.dp)
              .clip(CircleShape),
            contentScale = ContentScale.Fit
          )
        }

        Spacer(modifier = Modifier.height(16.dp))

        HorizontalPager(
          state = pagerState,
          userScrollEnabled = userNameInput.trim().isNotEmpty() || pagerState.currentPage > 0,
          modifier = Modifier.weight(1f)
        ) { idx ->
          val page = pages[idx]
          RishiCard(
            highlightBorder = true,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(20.dp)
          ) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primaryContainer,
              modifier = Modifier.size(44.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = page.icon,
                  contentDescription = page.title,
                  tint = MaterialTheme.colorScheme.primary
                )
              }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(page.title, style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              page.subtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (idx == 0) {
              OutlinedTextField(
                value = userNameInput,
                onValueChange = {
                  userNameInput = it
                  showNameWarning = false
                },
                label = { Text("Enter your name (e.g., Rohith)") },
                singleLine = true,
                isError = showNameWarning,
                supportingText = if (showNameWarning) {
                  { Text("Please enter your name so RISHI knows how to call you.") }
                } else if (userNameInput.trim().isNotEmpty()) {
                  { Text("RISHI will call you: \"Vanakkam, ${userNameInput.trim()}!\"") }
                } else null,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("onboarding_name_input"),
                shape = RoundedCornerShape(14.dp)
              )
            } else {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = page.sampleCommand,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(14.dp)
                )
              }
            }
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(vertical = 14.dp)
        ) {
          repeat(pages.size) { index ->
            val active = pagerState.currentPage == index
            Box(
              modifier = Modifier
                .height(8.dp)
                .width(if (active) 24.dp else 8.dp)
                .clip(CircleShape)
                .background(
                  if (active) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outline
                )
            )
          }
        }

        if (pagerState.currentPage < pages.lastIndex) {
          Button(
            onClick = {
              if (pagerState.currentPage == 0 && userNameInput.trim().isEmpty()) {
                showNameWarning = true
              } else {
                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .testTag("onboarding_next_button"),
            shape = RoundedCornerShape(16.dp)
          ) {
            Text(if (pagerState.currentPage == 0) "Confirm Name & Continue" else "Continue")
          }
        } else {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Button(
              onClick = {
                val clean = userNameInput.trim().ifEmpty { "Friend" }
                onOpenPermissions(clean)
              },
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("onboarding_setup_permissions_button"),
              shape = RoundedCornerShape(16.dp)
            ) {
              Text("Setup Permissions")
            }
            OutlinedButton(
              onClick = {
                val clean = userNameInput.trim().ifEmpty { "Friend" }
                onFinishOnboarding(clean)
              },
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("onboarding_enter_dashboard_button"),
              shape = RoundedCornerShape(16.dp)
            ) {
              Text("Enter Dashboard")
            }
          }
        }
      }
    }
  }
}

@Composable
fun PermissionSetupScreen(
  permissions: List<PermissionStatusItem>,
  onRefreshPermissions: () -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onBack: (() -> Unit)?,
  onContinueToDashboard: () -> Unit
) {
  val singlePermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { _ ->
    onRefreshPermissions()
  }

  val multiPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { _ ->
    onRefreshPermissions()
  }

  val grantableList = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.READ_CALENDAR)
    add(Manifest.permission.WRITE_CALENDAR)
    add(Manifest.permission.CALL_PHONE)
    add(Manifest.permission.SEND_SMS)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      add(Manifest.permission.POST_NOTIFICATIONS)
    }
  }.toTypedArray()

  FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        RishiTopBar(
          title = "Permission Setup",
          subtitle = "Least-privilege local access with safe Intent fallbacks",
          onBack = onBack
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter
      ) {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          item {
            RishiCard(
              highlightBorder = true,
              containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
              Text(
                "You control every permission",
                style = MaterialTheme.typography.titleMedium
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                "Skipped permissions still work safely via Android Dialer, Calendar, and Share intents.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = { multiPermLauncher.launch(grantableList) },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("grant_recommended_permissions_button"),
                shape = RoundedCornerShape(14.dp)
              ) {
                Text("Grant Recommended Permissions")
              }
            }
          }

          items(permissions, key = { it.permission }) { item ->
            RishiCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(item.title, style = MaterialTheme.typography.titleMedium)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    item.rationale,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    "Fallback: ${item.fallbackNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                if (item.isGranted) {
                  Surface(
                    shape = RoundedCornerShape(50),
                    color = VerifiedEmeraldBg
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Granted",
                        tint = VerifiedEmerald,
                        modifier = Modifier.size(16.dp)
                      )
                      Text(
                        "Granted",
                        style = MaterialTheme.typography.labelSmall,
                        color = VerifiedEmerald
                      )
                    }
                  }
                } else {
                  OutlinedButton(
                    onClick = {
                      if (item.isRuntimeRequestable) {
                        singlePermLauncher.launch(item.permission)
                      } else {
                        onOpenNotificationListenerSettings()
                      }
                    },
                    modifier = Modifier
                      .height(48.dp)
                      .testTag("grant_perm_${item.permission}"),
                    shape = RoundedCornerShape(12.dp)
                  ) {
                    Text(if (item.isRuntimeRequestable) "Allow" else "Open Settings")
                  }
                }
              }
            }
          }

          item {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
              onClick = onContinueToDashboard,
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("permissions_continue_button"),
              shape = RoundedCornerShape(16.dp)
            ) {
              Text("Continue to RISHI Dashboard")
            }
          }
        }
      }
    }
  }
}
