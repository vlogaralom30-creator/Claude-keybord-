# Architecture Map (`EMO Keys v3.3`)

## 1. Core Package Layout (`com.banglakeys.app`)

| Component | Responsibility |
|---|---|
| `BanglaIME.kt`, `KeyboardView.kt`, `Layouts.kt`, `Phonetic.kt` | InputMethodService, 60fps keyboard canvas, Avro Phonetic, Probhat, QWERTY, & keystroke routing |
| `BanglaKeysScreen.kt`, `ThemePicker.kt`, `AppLocale.kt` | Compose Settings Home, Setup Card, Verified Keyboard Info & Reviews, Live Theme Controls, `EN`/`BN` switcher |
| `EmoOpenScreen.kt` | Launch screen with interactive Lavender/Cyan EMO body & quick entry |
| `CopypadStore.kt`, `NotepadActivity.kt`, `SuggestionsRepo.kt` | Live clipboard history, saved notes, and local word prediction |
| `Translator.kt`, `VoiceInput.kt` | Bangla ↔ English translation and continuous speech input |
| `AssistantActivity.kt`, `AssistantListenerService.kt`, `AssistantAccessibilityService.kt` | EMO Control Center (40 faces + 35 event testers), hands-free voice listener, and accessibility actions |
| `CommandParser.kt`, `CommandExecutor.kt`, `CommandOverlayManager.kt` | Voice command parsing, execution, and side-edge floating EMO HUD |

## 2. Live EMO Companion (`com.banglakeys.app.robot`)

| File | Responsibility |
|---|---|
| `FaceId.kt`, `FaceRenderer.kt` | 40 HD vector expressions (Classic 12 + Expressive 20 + Retro Toon/Stage 8) |
| `HdEyeStyle.kt`, `HdEyeRenderer.kt` | 12 procedural eye animation styles (`TOON_PIE`, `DROOPY_PIE`, `TALL_TOON`, `STAR_POP`, etc.) |
| `RobotBodyMove.kt`, `RobotBodyRenderer.kt`, `OldFaceRenderer.kt` | 16 procedural 60fps poses, full-keyboard roaming, and all 3 EMO visual forms |
| `EmoPropRenderer.kt`, `EmoBodyState.kt` | Stage props (`HEADPHONES`, `MIC`, `GUITAR`) shared across all 3 forms + sensor state |
| `EmoFrameAnimator.kt`, `TypingMoodTracker.kt` | 60fps spring choreography, edge-to-edge keyboard patrol, key hops, and keyword/key reactions |
| `EmoAudioAndHaptics.kt`, `EmoBodySensors.kt` | 14 synthesized PCM cute voice tones, high-pitch TTS chimes, haptic heartbeat, and body sensors |
| `EmoBrainHub.kt`, `RobotBrain.kt`, `EmoLearningStore.kt` | Unified brain state, needs/sleep cycle, listener sync, and typing/emoji learning progression |
| `EmoBodyActivity.kt`, `EmoLearningActivity.kt` | Dedicated interactive EMO Body stage and Learning Mode breakdown |

## 3. Build & Namespace Notes
- Gradle `namespace` is `com.example` (`import com.example.R`, `import com.example.BuildConfig`).
- Kotlin app package is `com.banglakeys.app`; `versionCode = 33`, `versionName = "3.3"`.
- Sensitive preferences remain excluded from cloud backup (`backup_rules.xml`), and all standard typing stays 100% on-device.
