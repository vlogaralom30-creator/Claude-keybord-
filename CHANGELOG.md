# Changelog

## v3.5 — 9 HD EMO Themes, Per-Character Brain Personalities & Custom Visual Effects
- **5 New HD EMO Companion Themes:** Added **Numi Star** (`emo_numi`), **Eve Pearl** (`emo_eve`), **Zuki Fox** (`emo_zuki`), **Ghostie Puff** (`emo_ghostie`), and **Cloudie Sky** (`emo_cloudie`) alongside Purple EMO, Blue EMO, Old Robo EMO, and EMO Slime V4—bringing the full suite to **9 synchronized EMO companion themes**.
- **Vibrant Colorful Palettes & Typing Effects:** Added royal violet, polar pearl + cyan, sunset tangerine + charcoal, pastel lavender light glass, and sunny pastel sky light glass keyboard palettes, plus zero-allocation `STAR_SPARK`, `NEON_PULSE`, and `CLOUD_POP` key animations.
- **Unique HD Particles & Lighting:** Added `STAR_BURST`, `HOLO_SCAN`, `FOX_EMBERS`, `MIST_HEARTS`, and `CLOUD_PUFFS` ambient/reaction particle systems in `EmoParticles.kt` and unified 9-form rendering via `EmoCompanionRenderer`.
- **Per-Character Autonomous Brain (`EmoPersonality`):** Each EMO character now has its own restlessness rhythm, favorite stage prop bias (`Headphones`, `Guitar`, `Mic`), signature mood pool, and bilingual idle thoughts, seamlessly syncing across Keyboard, Open Screen, EMO Body Mode, and Full-Screen Free Roam.
- **Keyboard Info & Version Sync:** Updated `v3.5` (`Build 35`), Setup details, and verified reviews with zero hidden info.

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
