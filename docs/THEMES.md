# Keyboard Themes & 4 Live EMO Themes (`EMO Keys v3.4`)

## Adding a Standard Theme
Add a `KeyboardTheme(...)` entry in `KeyboardTheme.kt` inside `Themes.all`. The theme picker card, live keyboard preview, and `ThemeAutoSwitcher` pick it up automatically.

## Key Styles
| `KeyStyle` | Appearance |
|---|---|
| `FLAT` | Clean rounded keycap with optional border and subtle shadow |
| `PIXEL` | Retro pixel bevel outline with monospace key legends |
| `BLOCK` | Layered top accent cap over textured body |
| `NEON` | High-contrast luminous neon outline |
| `GLASS` | Translucent glass keycaps paired with gradient or live EMO backdrop |
| `GRADIENT` | Smooth vertical gradient per key |
| `TILE` | Per-key textured image tile (`keyTiles` + `tileScrim`) |

## 4 Dedicated Live EMO Themes (`Themes.isEmoThemeId`)
When any EMO theme is active in `ThemePicker.kt` (`emo_purple`, `emo_blue`, `emo_robo`, or `emo_slime`):
- **Purple EMO (`emo_purple`):** Lavender 3D robot + violet translucent glass keys.
- **Blue EMO (`emo_blue`):** Cyan 3D robot + ice-blue translucent glass keys.
- **Old Robo EMO (`emo_robo`):** Classic wide cyber visor + luminous neon cyan keys.
- **EMO Slime V4 (`emo_slime`):** Glossy Sky Blue Slime (`SlimeRenderer.kt`) + sky-blue glass keys.
- **Live Brain & Auto Props:** Toggle **Autonomous Brain Props** so EMO picks up `HEADPHONES`, `GUITAR`, or `MIC` on its own rhythm, or manually pin any prop, move, or 12 HD/Toon eye style.
- **Full-Screen Free Roam:** Toggle **Full-Screen Free Roam** and tap **Let EMO Roam Full Screen** (with Overlay permission) to let EMO roam over any screen; tap blank space inside the keyboard or `⌨️` on the overlay to bring EMO back.
- **Glass Key Opacity:** Adjust key transparency slider (`ThemeStore.emoKeyAlpha`) so the roaming companion stays clearly visible behind translucent keys.

## Custom Photo Theme & Storage
- Pick any gallery photo via Android Photo Picker (`PickVisualMedia`) — stored privately at `filesDir/kb_theme_bg.jpg` with Key Transparency & Background Dim sliders.
- Selected theme ID & settings persist in SharedPreferences (`bk`).
