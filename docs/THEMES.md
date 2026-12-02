# Keyboard Themes & 9 Live EMO Themes (`EMO Keys v3.5`)

## Adding a Standard Theme
Add a `KeyboardTheme(...)` entry in `KeyboardTheme.kt` inside `Themes.all`. The theme picker card, live keyboard preview, and `ThemeAutoSwitcher` pick it up automatically.

## Key Styles
| `KeyStyle` | Appearance |
|---|---|
| `FLAT` | Clean rounded keycap with optional border and subtle shadow |
| `PIXEL` | Retro pixel bevel outline with monospace key legends |
| `BLOCK` | Layered top accent cap over textured body |
| `NEON` | High-contrast luminous neon outline |
| `GLASS` | Translucent glass keycaps paired with dark or pastel light EMO backdrop |
| `GRADIENT` | Smooth vertical gradient per key |
| `TILE` | Per-key textured image tile (`keyTiles` + `tileScrim`) |

## 9 Dedicated Live HD EMO Themes (`Themes.isEmoThemeId`)
When any EMO theme is active in `ThemePicker.kt`, its appearance, color palette, key press effect, and autonomous brain personality sync automatically:
- **Purple EMO (`emo_purple`):** Dreamy Lavender 3D robot + violet translucent glass keys (`GLOW`).
- **Blue EMO (`emo_blue`):** Cyber Curious Cyan 3D robot + ice-blue translucent glass keys (`GLOW`).
- **Old Robo EMO (`emo_robo`):** Classic wide cyber visor + luminous neon cyan keys (`NEON_PULSE`).
- **EMO Slime V4 (`emo_slime`):** Glossy Sky Blue Slime (`SlimeRenderer.kt`) + sky-blue glass keys (`RIPPLE`).
- **Numi Star (`emo_numi`):** Royal violet 3D orb + orbiting star + `STAR_SPARK` key effects & `STAR_BURST` aura.
- **Eve Pearl (`emo_eve`):** Pearlescent floating capsule robot + polar cyan glass keys (`NEON_PULSE` + `HOLO_SCAN`).
- **Zuki Fox (`emo_zuki`):** Vibrant tangerine & charcoal fox-hood robot + sunset amber keys (`STAR_SPARK` + `FOX_EMBERS`).
- **Ghostie Puff (`emo_ghostie`):** Pastel lavender floating ghost + crisp frosted light lavender glass keys (`CLOUD_POP` + `MIST_HEARTS`).
- **Cloudie Sky (`emo_cloudie`):** Fluffy sky-blue cloud buddy + crisp frosted light sky glass keys (`CLOUD_POP` + `CLOUD_PUFFS`).

### Shared Controls
- **Live Brain & Auto Props:** Toggle **Autonomous Brain Props** so each character picks up `HEADPHONES`, `GUITAR`, or `MIC` on its own personality rhythm, or manually pin any prop, move, or eye style.
- **Full-Screen Free Roam:** Toggle **Full-Screen Free Roam** and tap **Let EMO Roam Full Screen** (with Overlay permission) to let the active companion roam over any screen; tap blank space inside the keyboard or `⌨️` on the overlay to call EMO back.
- **Glass Key Opacity:** Adjust key transparency slider (`ThemeStore.emoKeyAlpha`) so the animated character stays clearly visible behind translucent keys.

## Custom Photo Theme & Storage
- Pick any gallery photo via Android Photo Picker (`PickVisualMedia`) — stored privately at `filesDir/kb_theme_bg.jpg` with Key Transparency & Background Dim sliders.
- Selected theme ID & settings persist in SharedPreferences (`bk`).
