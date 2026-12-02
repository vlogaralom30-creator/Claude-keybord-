# EMO Robot Companion — Architecture & Setup (`v3.4`)

The **EMO Companion** runs seamlessly across the keyboard (`KeyboardView`), **Full-Screen Free-Roam Overlay** (`EmoRoamingOverlayController`), **EMO Body Mode** (`EmoBodyActivity`), **EMO Control Center** (`AssistantActivity`), and **Open Screen** (`EmoOpenScreen`).

## 4 Dedicated EMO Themes & Forms
1. **Purple EMO** (`Themes.EMO_PURPLE_ID` → `EmoForm.PURPLE_BODY`): Chubby Lavender 3D robot with expressive visor & glass violet keyboard.
2. **Blue EMO** (`Themes.EMO_BLUE_ID` → `EmoForm.BLUE_BODY`): Classic Cyan 3D cyber robot with dark ice-glass keys.
3. **Old Robo EMO** (`Themes.EMO_ROBO_ID` → `EmoForm.OLD_FACE`): Classic wide cyber visor head with glowing neon face animations.
4. **EMO Slime V4** (`Themes.EMO_SLIME_ID` → `EmoForm.SLIME_V4`): Glossy Sky Blue Slime companion with squash-stretch jumps, high-float squint, white rim, and dark ground shadow (`SlimeRenderer.kt`).

Selecting any EMO theme in `ThemePicker.kt` automatically syncs **EMO Body Mode** and **Open Screen** (`ThemeStore.resolveActiveEmoForm`).

## Core Modules (`com.banglakeys.app.robot`)
- **`RobotBrain.kt`:** Autonomous life-like brain with circadian time-of-day mood weighting, curiosity & restlessness drives, `EmoLifeActivity` states (`LISTENING_TO_BEATS`, `JAMMING_GUITAR`, `SINGING_KARAOKE`, `PATROL_ROAMING`, `DAYDREAMING`, `PLAYFUL_HOP`), self-play prop sessions (`HEADPHONES`, `GUITAR`, `MIC`), and autonomous urges to roam outside the keyboard.
- **`EmoRoamingOverlayController.kt`:** Uses `SYSTEM_ALERT_WINDOW` (`WRAP_CONTENT`, non-focusable touch-passthrough overlay) so EMO can step out of the keyboard—either automatically when curious/restless or via user toggle—walk/hop across any screen, support drag-and-flick physics, quick tap controls (`🎭`, `🎧`, `⌨️`), and return smoothly to the keyboard.
- **`SlimeRenderer.kt`, `RobotBodyRenderer.kt`, `OldFaceRenderer.kt`:** High-DPI vector renderers for all 4 EMO forms sharing `EmoPropRenderer` (Headphones, Mic, Guitar), 40 expressions (`FaceId.kt`), 12 animated HD & Toon eye styles (`HdEyeStyle.kt`), and 16 spring poses (`RobotBodyMove.kt`).
- **`EmoBrainHub.kt`:** Thread-safe hub syncing brain state, props (`USER_PINNED` vs `AUTO_BRAIN`), roaming status, effects, and speech bubbles across all surfaces.

## Quick Verification
- Pick any of the **4 EMO Themes** in **Settings → Keyboard Theme** and test **Auto Props** + **Full-Screen Free Roam** ("Let EMO Roam Full Screen" / "Call EMO Back to Keyboard").
- Open **EMO Body Mode** or the **App Open Screen** to verify automatic theme sync across all 4 EMO appearances.
