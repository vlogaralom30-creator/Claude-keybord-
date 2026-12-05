# Character Props Polish & Jarvis AI Mobile Control Upgrade

Upgrade the stage Microphone and Electric Guitar props with character-fitted 3D artwork across all EMO companions, and transform the Mobile Control Assistant into a conversational, Bangla/Banglish-speaking Jarvis AI agent with live screen awareness, full phone/app/browser/typing control, and spoken Text-to-Speech replies.

## User Review & Critical Decisions

> [!IMPORTANT] All four product decisions were confirmed during clarification and govern both the visual prop polish and the Jarvis voice assistant architecture.

- **Confirmed Decision 1 — 3D Studio Mic & Rock Guitar Prop Fit**: Redesign both the Microphone and Electric Guitar as glossy 3D character-fitted stage props with diagonal guitar strap framing, fretboard/pickup details, diamond grille mesh, and per-character hand/body anchor coordinates across all 6 companions and classic EMO forms.
- **Confirmed Decision 2 — Conversational Gemini Brain + Multi-Turn Memory**: Elevate the assistant from a rigid one-shot command matcher to a conversational Gemini brain that reads live on-screen context, remembers prior turns (so *"ekta old gan chalao"* works naturally right after opening YouTube), and speaks back via Android Text-to-Speech.
- **Confirmed Decision 3 — Warm Bangla & Banglish Boss Persona**: Jarvis replies aloud and on-screen in a warm, natural Bangladeshi Boss style (e.g., *"Boss, YouTube open korechi — ekhon ki dekhben bolen?"*, *"Ok, old song chalacchi — kono problem hole ba change korte hole bolben"*), while seamlessly understanding Banglish, Bangla, and English commands.
- **Confirmed Decision 4 — Balanced Safety Guardrails**: App launches, settings screens, browser navigation, screen taps/scrolls, and YouTube/song playback execute immediately without friction, while voice/visual confirmation remains active before sending outgoing messages, placing calls, closing all apps, or locking the device.

---

## 1. Overview & Core Concept

- **What It Does**:
  1. Gives every EMO character properly scaled, naturally held **3D Studio Mic** and **Electric Rock Guitar** props aligned to their specific arms, cheek/mouth height, and torso curve.
  2. Upgrades the voice assistant into **EMO Jarvis** — a hands-free conversational AI copilot that sees what app and buttons are on screen, speaks back naturally in Bangla/Banglish, executes single or multi-step phone/browser/screen tasks, and stays open for follow-up instructions.
- **Target Audience / Persona**: Bangladeshi and bilingual smartphone users who want expressive character visuals on their keyboard/bubble and a genuinely conversational, Iron Man Jarvis-style voice assistant that talks back warmly and controls any screen or app.
- **Key Value**: Eliminates floating/misaligned props on cute characters, replaces silent robotic command errors with natural spoken dialogue, and turns multi-turn mobile control (opening YouTube, picking songs, tweaking settings, browsing Chrome, tapping on-screen buttons, reading screens aloud, typing/sending messages) into effortless conversation.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **Character-Fitted Stage Props Flow**:
   - Whenever an EMO companion (Ghostie Puff, Cloudie Sky, Zuki Fox, Slime V4, Numi Orb, Eve Pearl, Lavender 3D, Blue Cyber, or Classic Visor) equips `Mic` or `Guitar` — manually via tap/picker or automatically during music/singing moods — the prop snaps directly to that character's custom grip anchor.
   - Guitar sits diagonally across the chest with a shoulder strap, sculpted double-cutaway body, fret markers, pickups, and vibrating strings; Studio Mic aligns beside the cheek/right paw with metallic grille crosshatching, glow ring, and animated soundwave arcs.
2. **Jarvis Multi-Turn Voice Control Loop**:
   - User says *"Hey EMO"* or taps the floating bubble -> EMO wakes with listening chimes and awaits instruction.
   - User: *"Boss, YouTube open koro"* -> EMO launches YouTube directly and speaks aloud via TTS: *"Boss, YouTube open korechi — ekhon ki dekhben bolen?"*, keeping the follow-up mic ready for a brief reply window.
   - User: *"Ekta old song chalao"* -> Jarvis sees YouTube is currently open on screen, injects the search + play action, executes it inside YouTube, and replies aloud: *"Ok Boss, old song chalacchi — kono problem hole ba change korte hole bolben!"*
3. **Full Screen, Browser, Settings & Screen-Reader Control**:
   - Asking *"Screen-e ki ache poro"* captures visible screen text/buttons and speaks a clear summary aloud.
   - Asking *"Wi-Fi / Battery / Display settings khulo"*, *"Chrome-e cricket score dekhao"*, *"Niche scroll kore 2 number video chalao"*, or *"Romi-ke WhatsApp-e lekho..."* either runs immediately (navigation/playback/browsing) or asks confirmation (outgoing send/call).

### Visual Identity & Theme

- **Prop Art Direction**: Cohesive studio-gloss vector rendering tuned to each character's palette — vibrant gradient lacquer, crisp chrome rim strokes, subtle drop shadows, and glowing stage feedback pulsing with the animation beat.
- **Jarvis Overlay HUD & Control Card**: Dark translucent obsidian card with glowing cyan/emerald audio state rings (`Speaking`, `Listening`, `Executing`), bold spoken-reply bubble with `Stop Voice` / `Continue` actions, and Material 3 tonal setting cards in Control Center using `MaterialTheme.colorScheme` tokens (`primaryContainer`, `surfaceContainerLow`, `tertiaryContainer`) with `48.dp` minimum touch targets.

### Interactive Feedback & Motion

- **Speak-Listen Coordination**: Voice recognizer pauses cleanly while TTS speaks so Jarvis never triggers on its own voice, displaying a pulsing `🗣️ Jarvis Speaking…` pill until speech completes, then smoothly reopening the follow-up listen window.
- **Anti-Stutter Step Progress**: Multi-step tasks render real-time progress ticks (`○` → `◉` → `✓`) inside the HUD alongside Jarvis's warm spoken summary.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1 — Per-Character Prop Anchor Geometry Over Generic Offsets**
  - *Chosen Approach*: Define an explicit prop anchor profile (`guitarCenterX/Y, guitarScale, guitarTilt, micHandX/Y, micScale, flipMicSide`) computed from each character's actual rendered torso, cheek, and right-hand coordinates.
  - *Why*: Cloudie, Slime, Ghostie, Numi, Eve, and Zuki Fox have completely different body proportions; per-character anchors guarantee both Mic and Guitar attach naturally instead of floating awkwardly.
  - *Alternatives Considered*: Adjusting shared ratios globally (fixes one character while breaking placement on wider/taller forms like Slime or Eve).

- **Decision 2 — Conversational Gemini Brain + Fast Emergency Bypass**
  - *Chosen Approach*: Keep instant zero-latency local execution for urgent device keys (`panic stop`, `sleep`, `mute`, `volume up/down`, `screenshot`, `back`, `home`), while routing conversational requests, app/settings tasks, browser/YouTube flows, and screen queries through the multi-turn Gemini Jarvis Brain enriched with live foreground screen state.
  - *Why*: Hardware volume/stop controls should never wait on network round-trips, whereas real Jarvis conversation, screen understanding, follow-up context (*"ekta old gan chalao"*), and Bangla/Banglish TTS replies thrive with Gemini reasoning.
  - *Alternatives Considered*: Routing everything locally first and using Gemini only on total mismatch (causes robotic command-parser misses and misses spoken replies on common requests); routing `stop`/`mute` through cloud (adds unacceptable delay).

- **Decision 3 — Android Native TextToSpeech + Follow-Up Window**
  - *Chosen Approach*: Build a dedicated lifecycle-safe `JarvisVoiceResponder` on Android `TextToSpeech` prioritizing Bengali (`bn-BD`/`bn-IN`) with automatic English fallback, audio focus management, mute toggle, and automatic post-speech mic handoff when `keepListening` is true.
  - *Why*: Works reliably offline/online with zero extra latency or quota burn after Gemini returns text, and ensures clean duplex turn-taking without self-echo.
  - *Alternatives Considered*: Cloud TTS audio streaming on every reply (higher latency, extra token/network failure surface).

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌────────────────────────────────────────────────────────────────────┐
│               Character & Stage Visual Rendering                   │
│  [Ghostie / Cloudie / Zuki / Slime / Numi / Eve / 3D / Old Face]   │
│        │  Per-character PropAnchorSpec (grip XY, scale, tilt)      │
│        ▼                                                           │
│  EmoPropRenderer  ──▶ Studio 3D Mic (grille mesh, collar LED, arcs)│
│                   ──▶ Electric Rock Guitar (strap, frets, pickups) │
└────────────────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────────────────┐
│                  Jarvis Conversational Voice Loop                  │
│                                                                    │
│  SpeechRecognizer ──▶ Urgent Local Fast-Path (Stop/Mute/Back/Vol)  │
│         ▲                        │                                 │
│         │ (keepListening)        ▼ (Conversational / Screen / App) │
│  JarvisVoiceResponder ◀── Gemini Jarvis Brain ◀── Live Screen Tree │
│  (Bangla/En TTS + Echo Guard)  │ (Turns + Apps)   (Accessibility)  │
│                                ▼                                   │
│                        TaskPlanner & CommandExecutor               │
│          (Apps, Settings, Chrome, YouTube, Tap, Scroll, Type)      │
│             └─▶ Safety Gate: Confirm Calls / Outgoing Sends Only   │
└────────────────────────────────────────────────────────────────────┘
```

### Data Model & State

- **`PropAnchorSpec`**: Coordinates, scale, rotation offset, and mirror flag passed by every character renderer into `EmoPropRenderer.draw(...)`.
- **`JarvisTurnResult`**: Structured Gemini JSON output holding `kind` (`tasks` / `reply`), `spoken_reply` (natural Bangla/Banglish Boss text spoken via TTS), `keep_listening` (auto-reopen follow-up mic), and ordered `steps` (with expanded commands: `read_screen`, enhanced `open_system_settings` covering Battery/Storage/Location/Accessibility/Display/Apps/Wi-Fi/Bluetooth/Sound, `click_text`, `in_app_search`, `chrome_navigate`, `app_chat`, `app_call`, `app_message`).
- **`JarvisConversationMemory`**: Bounded rolling 8-turn ring buffer storing user speech + Jarvis replies + active foreground app label so follow-up commands stay grounded.
- **Voice Preferences**: Saved toggles for `TTS Voice Enabled`, `Voice Style (Banglish Boss / বাংলা / English)`, `Auto Follow-Up Listen`, and speech rate inside `AssistantPrefs`.

### Interactive Component & State Mapping

- **Spoken TTS + Overlay HUD**: When Jarvis enters `Speaking`, `CommandOverlayManager` renders the **Jarvis Spoken Card** with speaker waveform badge, spoken text transcript, **Mute/Stop Speech** button, and **Reply Now** tap button; `AssistantListenerService` pauses ASR during TTS playback and automatically re-arms listening on `onUtteranceCompleted` when `keep_listening` is true.
- **Screen-Aware Action Execution**: Before calling Gemini, `JarvisScreenContextBuilder` snapshots the foreground app name, editable input presence, and top visible clickable/text items (`<= 18` labels) via `AssistantAccessibilityService` so Jarvis can immediately answer *"What's on my screen?"* or tap exact buttons/videos accurately.
- **Control Center Settings Integration**: Control Center surfaces a **Jarvis Voice & AI Brain** card enabling one-tap toggling of spoken voice replies, persona style, follow-up mic, and TTS voice testing.
