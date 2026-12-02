# EMO Robot Companion — Architecture & Setup (`v3.5`)

The **EMO Companion** runs seamlessly across the keyboard (`KeyboardView`), **Full-Screen Free-Roam Overlay** (`EmoRoamingOverlayController`), **EMO Body Mode** (`EmoBodyActivity`), **EMO Control Center** (`AssistantActivity`), and **Open Screen** (`EmoOpenScreen`).

## 9 Dedicated HD EMO Themes & Personalities
1. **Purple EMO** (`emo_purple` → `EmoForm.PURPLE_BODY`): Dreamy Lavender 3D robot with expressive visor & glass violet keyboard.
2. **Blue EMO** (`emo_blue` → `EmoForm.BLUE_BODY`): Cyber Curious Cyan 3D robot with dark ice-glass keys.
3. **Old Robo EMO** (`emo_robo` → `EmoForm.OLD_FACE`): Classic Retro wide cyber visor head with luminous neon face animations.
4. **EMO Slime V4** (`emo_slime` → `EmoForm.SLIME_V4`): Bouncy Glossy Sky Blue Slime companion with squash-stretch jumps, white rim & dark ground shadow (`SlimeRenderer.kt`).
5. **Numi Star** (`emo_numi` → `EmoForm.NUMI_ORB`): Cosmic Stargazer — royal violet 3D orb with orbiting 5-point star, star-spark key effects & cosmic star bursts (`NumiOrbRenderer.kt`).
6. **Eve Pearl** (`emo_eve` → `EmoForm.EVE_PEARL`): Sleek Explorer — glossy pearlescent floating capsule robot with cyan segmented LED visor & holographic scan arcs (`EvePearlRenderer.kt`).
7. **Zuki Fox** (`emo_zuki` → `EmoForm.ZUKI_FOX`): Playful Fox Rocker — vivid tangerine & charcoal fox-hood robot with wagging tail, amber visor & ember sparks (`ZukiFoxRenderer.kt`).
8. **Ghostie Puff** (`emo_ghostie` → `EmoForm.GHOSTIE_PUFF`): Cozy Pastel Spirit — lavender floating ghost with scalloped skirt, pastel frosted glass keys & mist heart puffs (`GhostiePuffRenderer.kt`).
9. **Cloudie Sky** (`emo_cloudie` → `EmoForm.CLOUDIE_SKY`): Sunny Daydreamer — fluffy sky-blue cloud buddy with cream-sclera cartoon eyes, cloud pop key effects & drifting puffs (`CloudieSkyRenderer.kt`).

Selecting any EMO theme in `ThemePicker.kt` automatically syncs **EMO Body Mode**, **Open Screen**, **Full-Screen Overlay**, and the active **Brain Personality** (`EmoBrainHub.syncPersonality`).

## Core Modules (`com.banglakeys.app.robot`)
- **`RobotBrain.kt` & `RobotBodySkin.kt` (`EmoPersonality`):** Autonomous life-like brain with per-character personality traits (restlessness speed, preferred prop affinity, favorite mood pools, signature particle aura, and bilingual idle thoughts), circadian time-of-day weighting, and self-play prop sessions (`HEADPHONES`, `GUITAR`, `MIC`).
- **`EmoRoamingOverlayController.kt`, `EmoOverlayPhysics.kt` & `OverlayEnvironmentMonitor.kt`:** Uses `SYSTEM_ALERT_WINDOW` (`WRAP_CONTENT`, non-focusable touch-passthrough overlay) so the active EMO steps out cleanly (leaving the keyboard canvas completely empty with a compact top-strip recall icon), bounces elastically inside screen & open-IME walls, dashes playfully away on quick pokes while allowing smooth dragging on steady holds, reacts to foreground app categories, and automatically parks in a non-intrusive top-left corner whenever video playback or calls are detected.
- **`CosmicAndBotRenderers.kt`, `PastelPuffRenderers.kt` & `EmoCompanionRenderer`:** High-DPI zero-allocation Canvas renderers for all 9 EMO forms sharing `EmoPropRenderer` (Headphones, Mic, Guitar), `EmoParticles` (`STAR_BURST`, `HOLO_SCAN`, `FOX_EMBERS`, `MIST_HEARTS`, `CLOUD_PUFFS`), 40 expressions (`FaceId.kt`), 12 animated eye styles, and 16 spring poses.
- **`EmoBrainHub.kt`:** Thread-safe hub syncing active personality, brain state, props (`USER_PINNED` vs `AUTO_BRAIN`), roaming status, wall-bounce/dash kinematics, corner parking, and speech bubbles across all surfaces.

## Quick Verification
- Pick any of the **9 HD EMO Themes** in **Settings → Keyboard Theme** and test **Smart Full-Screen Free Roam** ("Let EMO Roam Full Screen" / "Call EMO Back to Keyboard" or the compact keyboard top-strip recall icon).
- Open **EMO Body Mode** or the **App Open Screen** to verify automatic character, lighting, and personality sync across all 9 EMO forms.
