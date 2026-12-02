# Perf Baseline (`EMO Keys v3.3`)

- **Typing-Path Draw Budget:** Keyboard canvas invalidation runs smoothly at 60fps (`EmoFrameAnimator`) with pre-allocated `Paint` / `Path` caches inside `FaceRenderer`, `HdEyeRenderer`, `RobotBodyRenderer`, `OldFaceRenderer`, and `EmoPropRenderer`.
- **Key Effects Guard:** `PerfRecorder` monitors touch-to-draw latency and automatically steps down rich glow animations via `EffectsConfig` if frame times spike on lower-end devices.
- **Verified Builds:**
  - `v3.1`: Baseline phonetic + voice + translate release
  - `v3.2`: Typing-safe Key Effects + Auto Theme Switcher
  - `v3.3`: Unified 3-Form Live EMO + 40 Expressions + 12 HD/Toon Eyes + Stage Props + Cute Voice
