package com.emokeys.app

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.emokeys.app.robot.EmoBrainHub
import com.emokeys.app.robot.EmoLearningStore
import com.emokeys.app.robot.EmoSoundSynth
import com.emokeys.app.robot.EmoTone
import com.emokeys.app.robot.FaceId
import com.emokeys.app.robot.RobotBodyMove
import com.example.R
import kotlinx.coroutines.launch

@Composable
fun BanglaKeysScreen(
  modifier: Modifier = Modifier,
  initialTab: MainAppTab = MainAppTab.HOME,
  openUpdates: Boolean = false,
  openAiThemeStudio: Boolean = false,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val prefs = remember { context.getSharedPreferences("bk", Context.MODE_PRIVATE) }

  var activeTab by rememberSaveable { mutableStateOf(initialTab) }
  var showTour by rememberSaveable { mutableStateOf(!AppAppearancePrefs.isTourCompleted(context)) }
  var triggerAiThemeStudio by rememberSaveable { mutableStateOf(openAiThemeStudio) }

  var imeStatus by remember { mutableStateOf(checkImeStatus(context)) }
  var assistantReady by remember { mutableStateOf(AssistantSetup.isReady(context)) }
  var assistantRunning by remember { mutableStateOf(AssistantListenerService.running) }
  var secretContactCount by remember { mutableIntStateOf(SecretConfig.getContacts(context).size) }
  var micGranted by remember { mutableStateOf(AssistantSetup.hasMic(context)) }

  var haptic by remember { mutableStateOf(prefs.getBoolean("haptic", true)) }
  var sound by remember { mutableStateOf(prefs.getBoolean("sound", false)) }
  var fxLevel by remember { mutableIntStateOf(EffectsConfig.chosenLevel(context)) }
  var fxGuardOff by remember { mutableStateOf(EffectsConfig.autoDisabled(context)) }
  var numRow by remember { mutableStateOf(prefs.getBoolean("numrow", false)) }
  var bnDigits by remember { mutableStateOf(prefs.getBoolean("bndigits", true)) }
  var coachTipsEnabled by remember { mutableStateOf(AssistantPrefs.emoKeyboardCoachEnabled(context)) }
  var themeVersion by remember { mutableIntStateOf(0) }

  val learningSnapshot by EmoLearningStore.state.collectAsState()
  val appLanguage by AppLocale.state.collectAsState()
  val appearance by AppAppearancePrefs.state.collectAsState()
  val syncedCoachEnabled by EmoKeyboardCoachHub.coachSettingEnabled.collectAsState()
  val isBn = appLanguage == AppLanguage.BN

  LaunchedEffect(Unit) {
    AppLocale.refresh(context)
    AppAppearancePrefs.refresh(context)
    coachTipsEnabled = EmoKeyboardCoachHub.syncCoachSetting(context)
    EmoLearningStore.snapshot(context)
  }

  LaunchedEffect(syncedCoachEnabled) {
    coachTipsEnabled = AssistantPrefs.emoKeyboardCoachEnabled(context)
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    AppLocale.refresh(context)
    AppAppearancePrefs.refresh(context)
    imeStatus = checkImeStatus(context)
    assistantReady = AssistantSetup.isReady(context)
    assistantRunning = AssistantListenerService.running
    secretContactCount = SecretConfig.getContacts(context).size
    micGranted = AssistantSetup.hasMic(context)
    fxLevel = EffectsConfig.chosenLevel(context)
    fxGuardOff = EffectsConfig.autoDisabled(context)
    coachTipsEnabled = EmoKeyboardCoachHub.syncCoachSetting(context)
    themeVersion++
    EmoLearningStore.snapshot(context)
  }

  BackHandler(enabled = !showTour && activeTab != MainAppTab.HOME) {
    activeTab = MainAppTab.HOME
  }

  Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        MainAppTopBar(
          isBn = isBn,
          appearance = appearance,
          onAvatarTap = {
            EmoBrainHub.triggerTapHop()
            if (AssistantPrefs.emoVoiceSfxEnabled(context)) {
              EmoSoundSynth.play(EmoTone.CUTE_GIGGLE)
            }
            activeTab = MainAppTab.THEMES
          },
          onTourClick = { showTour = true },
        )
      },
      bottomBar = {
        MainBottomNavigationBar(
          activeTab = activeTab,
          onSelectTab = { activeTab = it },
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Crossfade(
          targetState = activeTab,
          animationSpec = tween(durationMillis = 210),
          label = "main_tab_crossfade",
        ) { tab ->
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 600.dp)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            when (tab) {
              MainAppTab.HOME -> HomeTabContent(
                isBn = isBn,
                appearance = appearance,
                imeStatus = imeStatus,
                assistantRunning = assistantRunning,
                assistantReady = assistantReady,
                micGranted = micGranted,
                numRow = numRow,
                bnDigits = bnDigits,
                themeVersion = themeVersion,
                highlightUpdates = openUpdates,
                onMicPermissionResult = { micGranted = it },
                onThemeVersionBump = { themeVersion++ },
                onNavigateToThemes = { activeTab = MainAppTab.THEMES },
                onOpenAiThemeStudio = {
                  activeTab = MainAppTab.THEMES
                  triggerAiThemeStudio = true
                },
                onShowSnackbar = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
              )
              MainAppTab.THEMES -> ThemesTabContent(
                isBn = isBn,
                appearance = appearance,
                refreshKey = themeVersion + appLanguage.ordinal * 1000,
                onChanged = { themeVersion++ },
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                openAiThemeStudio = triggerAiThemeStudio,
                onAiThemeStudioConsumed = { triggerAiThemeStudio = false },
              )
              MainAppTab.SIZE -> SizeTabContent(
                isBn = isBn,
                sizing = appearance.sizing,
                numRow = numRow,
                bnDigits = bnDigits,
                themeVersion = themeVersion,
                onNumRowChange = {
                  numRow = it
                  prefs.edit().putBoolean("numrow", it).apply()
                },
                onBnDigitsChange = {
                  bnDigits = it
                  prefs.edit().putBoolean("bndigits", it).apply()
                },
                onThemeVersionBump = { themeVersion++ },
              )
              MainAppTab.OTHERS -> OthersTabContent(
                isBn = isBn,
                appLanguage = appLanguage,
                activeEmoForm = appearance.activeEmoForm,
                assistantReady = assistantReady,
                secretContactCount = secretContactCount,
                learningSnapshot = learningSnapshot,
                haptic = haptic,
                sound = sound,
                fxLevel = fxLevel,
                fxGuardOff = fxGuardOff,
                coachTipsEnabled = coachTipsEnabled,
                onHapticChange = {
                  haptic = it
                  prefs.edit().putBoolean("haptic", it).apply()
                },
                onSoundChange = {
                  sound = it
                  prefs.edit().putBoolean("sound", it).apply()
                },
                onFxChange = {
                  if (it) {
                    EffectsConfig.resetGuard(context)
                    PerfRecorder.reset()
                    fxGuardOff = false
                    fxLevel = if (fxLevel == 0) EffectsConfig.DEFAULT_LEVEL else fxLevel
                  } else {
                    fxLevel = 0
                  }
                  EffectsConfig.setLevel(context, fxLevel)
                  themeVersion++
                },
                onFxRichChange = {
                  fxLevel = if (it) 3 else 1
                  EffectsConfig.setLevel(context, fxLevel)
                  themeVersion++
                },
                onCoachTipsChange = { enabled ->
                  coachTipsEnabled = enabled
                  AssistantPrefs.setEmoKeyboardCoachEnabled(context, enabled)
                  themeVersion++
                },
                onReplayTour = { showTour = true },
              )
            }
          }
        }
      }
    }

    if (showTour) {
      EmoAppTourOverlay(
        isBn = isBn,
        emoForm = appearance.activeEmoForm,
        onSelectTab = { activeTab = it },
        onFinish = { completed ->
          showTour = false
          if (completed) {
            AppAppearancePrefs.setTourCompleted(context, true)
          }
        },
      )
    }
  }
}

@Composable
private fun MainAppTopBar(
  isBn: Boolean,
  appearance: AppAppearanceState,
  onAvatarTap: () -> Unit,
  onTourClick: () -> Unit,
) {
  val ctx = LocalContext.current
  val resolved = remember(appearance.activeThemeId, appearance.revision) { ThemeStore.resolve(ctx) }
  Surface(
    color = MaterialTheme.colorScheme.background,
    tonalElevation = 1.dp,
    modifier = Modifier.fillMaxWidth().testTag("main_top_bar"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = CircleShape,
          modifier = Modifier.size(44.dp),
        ) {
          LiveEmoCompanionAvatar(
            emoForm = appearance.activeEmoForm,
            move = RobotBodyMove.IDLE,
            face = FaceId.SMILE,
            modifier = Modifier.size(44.dp).padding(3.dp).testTag("topbar_emo_avatar"),
            onTap = onAvatarTap,
          )
        }
        Column {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${resolved.emoji} ${resolved.name} · ${if (appearance.syncAppColorWithEmo) (if (isBn) "থিম সিঙ্ক" else "Theme Sync") else (if (isBn) "সফট পার্পল" else "Soft Purple")}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      FilledTonalButton(
        onClick = onTourClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("header_tour_button"),
      ) {
        Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.tour_button), maxLines = 1)
      }
    }
  }
}

@Composable
private fun MainBottomNavigationBar(
  activeTab: MainAppTab,
  onSelectTab: (MainAppTab) -> Unit,
) {
  NavigationBar(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    windowInsets = WindowInsets.navigationBars,
    modifier = Modifier.testTag("main_bottom_nav"),
  ) {
    NavigationBarItem(
      selected = activeTab == MainAppTab.HOME,
      onClick = { onSelectTab(MainAppTab.HOME) },
      icon = {
        Icon(
          imageVector = if (activeTab == MainAppTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
          contentDescription = stringResource(R.string.nav_home),
        )
      },
      label = { Text(stringResource(R.string.nav_home), maxLines = 1) },
      modifier = Modifier.testTag("nav_tab_home"),
    )
    NavigationBarItem(
      selected = activeTab == MainAppTab.THEMES,
      onClick = { onSelectTab(MainAppTab.THEMES) },
      icon = {
        Icon(
          imageVector = if (activeTab == MainAppTab.THEMES) Icons.Filled.Palette else Icons.Outlined.Palette,
          contentDescription = stringResource(R.string.nav_themes),
        )
      },
      label = { Text(stringResource(R.string.nav_themes), maxLines = 1) },
      modifier = Modifier.testTag("nav_tab_themes"),
    )
    NavigationBarItem(
      selected = activeTab == MainAppTab.SIZE,
      onClick = { onSelectTab(MainAppTab.SIZE) },
      icon = {
        Icon(
          imageVector = if (activeTab == MainAppTab.SIZE) Icons.Filled.AspectRatio else Icons.Outlined.AspectRatio,
          contentDescription = stringResource(R.string.nav_size),
        )
      },
      label = { Text(stringResource(R.string.nav_size), maxLines = 1) },
      modifier = Modifier.testTag("nav_tab_size"),
    )
    NavigationBarItem(
      selected = activeTab == MainAppTab.OTHERS,
      onClick = { onSelectTab(MainAppTab.OTHERS) },
      icon = {
        Icon(
          imageVector = if (activeTab == MainAppTab.OTHERS) Icons.Filled.Tune else Icons.Outlined.Tune,
          contentDescription = stringResource(R.string.nav_others),
        )
      },
      label = { Text(stringResource(R.string.nav_others), maxLines = 1) },
      modifier = Modifier.testTag("nav_tab_others"),
    )
  }
}
