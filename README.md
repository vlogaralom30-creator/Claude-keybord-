# EMO Keys — Bangla & English Keyboard + 4-Theme Live EMO Companion

Android keyboard & live companion app (`com.banglakeys.app`, Gradle `v3.4` / Build `34`) built in Kotlin & Jetpack Compose: Avro Phonetic & Probhat Bangla typing, English QWERTY, "Hey EMO" hands-free voice control, smart translate, clipboard memory, and a **4-Theme Autonomous EMO Companion** (`Purple EMO`, `Blue EMO`, `Old Robo EMO`, and `EMO Slime V4`) that lives inside the keyboard and can roam freely across the entire screen.

## Highlights & Original Info
- **Name:** EMO Keys (`com.banglakeys.app`)
- **Version:** `v3.4` (Build `34`)
- **Privacy & Safety:** 100% on-device typing, automatic password-field protection, zero cloud keylogging, and no ad clutter.
- **Reviews:** 4.9 ★ (1,850+ community reviews)
- **App Languages:** Full English default UI with instant `English` / `বাংলা` switcher across every screen.

## Features
| Feature | Modules | Documentation |
|---|---|---|
| Avro Phonetic, Probhat Bangla, Suggestions, Notes & Clipboard | `BanglaIME.kt`, `KeyboardView.kt`, `Phonetic.kt`, `Layouts.kt`, `CopypadStore.kt` | [ARCHITECTURE](docs/ARCHITECTURE.md) |
| 4 Dedicated EMO Themes (`emo_purple`, `emo_blue`, `emo_robo`, `emo_slime` V4) | `KeyboardTheme.kt`, `robot/RobotBodyRenderer.kt`, `robot/OldFaceRenderer.kt`, `robot/SlimeRenderer.kt` | [SETUP-ROBOT](SETUP-ROBOT.md) |
| Real-Life Autonomous Brain (Circadian Moods, Auto Props & Roaming Urge) | `robot/RobotBrain.kt`, `robot/EmoBrainHub.kt`, `robot/EmoPropRenderer.kt` | [PLAN-ROBOT-STATUS](PLAN-ROBOT-STATUS.md) |
| Full-Screen Free-Roaming Overlay (Escape Keyboard via Overlay Permission) | `robot/EmoRoamingOverlayController.kt`, `KeyboardView.kt` | [SETUP-ROBOT](SETUP-ROBOT.md) |
| 40 Expressions, 12 HD/Toon Eyes, 16 Moves & Cute Voice Synth | `robot/FaceId.kt`, `robot/HdEyeStyle.kt`, `robot/RobotBodyMove.kt`, `robot/EmoAudioAndHaptics.kt` | [PLAN-ROBOT-STATUS](PLAN-ROBOT-STATUS.md) |
| Voice Typing & Hands-Free Assistant ("Hey EMO") | `VoiceInput.kt`, `AssistantListenerService.kt`, `Command*.kt` | [COMMANDS](docs/COMMANDS.md), [APP-FLOWS](docs/APP-FLOWS.md) |
| Key Effects (Ripple / Glow, typing-safe) & Auto Theme Switcher | `KeyEffects.kt`, `EffectsConfig.kt`, `ThemePicker.kt`, `ThemeAutoSwitcher.kt` | [THEMES](docs/THEMES.md), [FX-README](docs/FX-README.md) |
| Smart Translate (Bangla ↔ English) | `Translator.kt` | [TRANSLATE-DEBUG](docs/TRANSLATE-DEBUG.md) |

## Quick Setup
1. Open **EMO Keys** and tap **1. Enable Keyboard** to turn on EMO Keys in Android Languages & Input settings.
2. Tap **2. Select Keyboard** and choose **EMO Keys** as your active keyboard.
3. Optional: Enable **Display over other apps** to let EMO step out of the keyboard and roam freely over any screen, or open **EMO Control Center** for Microphone & Accessibility permissions ([PERMISSIONS](docs/PERMISSIONS.md)).

## Documentation Index
- `docs/INDEX.md` — Full documentation directory
- `docs/ARCHITECTURE.md` — Source map and extension recipes
- `docs/THEMES.md` — 4 EMO Themes, Slime V4, custom themes & visual controls
- `docs/PERMISSIONS.md` — Permission transparency and privacy guarantees
- `docs/TEST-AND-DEBUG.md` — Local unit & Robolectric verification and debugging
- `CHANGELOG.md` — Version history (`v3.4` latest)
