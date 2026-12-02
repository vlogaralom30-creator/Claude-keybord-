# Changelog

## v3.4 — 4 EMO Themes, EMO Slime V4, Autonomous Life Brain & Full-Screen Free Roam
- **4 Dedicated EMO Themes:** Split EMO into **Purple EMO** (`emo_purple`), **Blue EMO** (`emo_blue`), **Old Robo EMO** (`emo_robo`), and **EMO Slime V4** (`emo_slime`), with automatic theme sync across the keyboard, App Open Screen, and EMO Body Mode.
- **EMO Slime V4 (Sky Blue Slime):** Added `SlimeRenderer.kt` with glossy volume-preserving squash-stretch jelly jumps, high-float happy squint, white outer rim, upper-left highlight sparkles, dark ground shadow, and full prop/expression support.
- **Real-Life Autonomous Brain:** Upgraded `RobotBrain.kt` with circadian mood weights, curiosity & restlessness drives, live `EmoLifeActivity` labels, autonomous self-play sessions (`Headphones`, `Guitar`, `Mic`), and smart coexistence with user-pinned props.
- **Full-Screen Free-Roaming Master Feature:** Added `EmoRoamingOverlayController.kt` (via `SYSTEM_ALERT_WINDOW` permission) letting EMO step out of the keyboard and roam across any screen with drag/flick physics, mini tap controls (`🎭`, `🎧`, `⌨️`), and tap-blank-area return inside the keyboard.
- **Keyboard Info & Version Sync:** Updated `v3.4` (`Build 34`), Setup safety info, and verified reviews with zero hidden info.

## v3.3 — EMO Keys Stage Props, 40 Expressions, 12 HD/Toon Eyes & Cute Voice
- Added 3-form EMO switcher (`PURPLE_BODY`, `BLUE_BODY`, `OLD_FACE`), 40 expressions, 12 HD/Toon eye styles, stage props (`Headphones`, `Mic`, `Guitar`), 16 body moves, 14 cute voice tones, and English/Bangla UI toggle.

## v3.2.1 — Clipboard, Layouts & Stability
- Unified **Copypad** live clipboard sync with pinned notes and instant paste.
- Added fixed **Probhat** Bangla layout alongside **Avro Phonetic** and **English QWERTY** (`Layouts.kt`).
- Strengthened `Translator.kt` with sentence chunking, offline classification, and LRU caching.

## v3.2 — Typing-Safe Key Effects & Adaptive Themes
- Added `KeyEffects` (`RIPPLE`, `GLOW`, `FLASH`), `EffectsConfig`, and `PerfRecorder` automatic latency guard.
- Added `ThemeAutoSwitcher` (Time of Day & Usage Frequency rotation) and custom photo background slider controls.

## v3.1 — Voice Engine & Live Overlay
- Rewrote `VoiceInput.kt` with reliable continuous speech restarts and `bn-BD` / `en-US` language switching.
- Added `RobotBrain` needs/sleep/wake state machine and side-edge EMO floating HUD (`CommandOverlayManager.kt`).
