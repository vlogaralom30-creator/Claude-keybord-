# Fast AI Engine & Keyboard EMO Live Board Coach

Speed up AI Auto-Reply and assistant responses with a Flash-Lite-first low-latency pipeline while upgrading the keyboard's EMO character and Theme Screen into an interactive live status board, scrolling subtitle ticker, and app-aware coach that warns about AI limits, missing settings, errors, and thinking states in warm Banglish.

## User Review & Critical Decisions

> [!IMPORTANT]
> Your confirmed preferences from clarification are locked in as the core specification below, along with one recommended default for balancing AI speed versus voice command accuracy.

- **Confirmed AI Speed Strategy**: Prioritize **Gemini Flash-Lite first** with low-latency tuning (`thinkingBudget = 0`, compact prompts, faster HTTP timeouts, and parallelized AFK auto-chat pre-generation) to cut response times dramatically.
- **Confirmed Keyboard Board Presentation**: Each active **EMO companion character physically holds an illuminated live mini-board** showing punchy status badges (*"AI LIMIT!"*, *"VABTECHE..."*, *"SETTING OFF!"*), paired with a **smooth scrolling subtitle ticker** and **one-tap Fix/Try pill** on the keyboard and Theme Screen.
- **Confirmed Contextual Coaching**: Deliver **smart tips matched to the open app** (chat apps, browsers, media, typing bursts) with direct **tap-to-fix buttons** that jump straight to missing settings, the API Key Vault, or the suggested feature.
- **Confirmed Language & Tone**: Use a **warm Banglish-friendly voice with automatic Bangla script support** across all board headlines, warning subtitles, and coaching prompts.
- **Recommended Default (Fast Routing Split)**: Route latency-sensitive **Auto-Reply, ✨AI Suggestions, and quick single-turn actions** to Flash-Lite first for sub-second feel, while allowing heavy multi-step Jarvis plans to escalate smoothly to standard Flash only if needed.

---

## 1. Overview & Core Concept

- **What It Does**:
  1. **Turbo AI Latency Pipeline**: Eliminates multi-second stalls across AFK Auto-Chat, ✨AI Smart Reply pills, and Jarvis voice commands by putting Flash-Lite first, disabling unnecessary hidden reasoning tokens (`thinkingBudget = 0`), shortening network timeouts, trimming redundant chat-history scrolls, and pre-generating AFK replies *in parallel* with the brief human-like delay instead of sequentially afterward.
  2. **Keyboard EMO Live Board & Diagnostic Reporter**: Continuously monitors AI quota limits, key cooldowns/rotations, Accessibility/Overlay/Microphone/Voice readiness, network state, and active AI thinking states. Whenever an issue occurs or AI is working (*"Chat reply vabteche..."*, *"AI limit shesh!"*, *"Accessibility on koro ni"*), the EMO character pulls up its glowing hand-held **Coach Board**, updates its facial mood & body animation, and streams a clear Banglish/Bangla explanation across a scrolling subtitle ticker.
  3. **Interactive Theme Screen & App-Matched Coach**: Turns both the keyboard companion backdrop and the Themes customization screen into a responsive **mini smart-screen**—displaying live system health, context-aware feature tips matched to whatever app is open, and instant **Tap-to-Fix / Try Now** actions.
- **Target Audience / Persona**: Bilingual Bangladeshi Android users who type fast in Banglish/Bangla and want snappy AI replies plus zero-confusion visual feedback right on their keyboard without digging through hidden menus.
- **Key Value**: Cuts perceived AI waiting time roughly in half while ensuring users never wonder why AI stopped, which setting is missing, or which EMO feature helps in the current app.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **Live Thinking & Fast Reply Flow ("Chat reply vabteche...")**:
   - User triggers `✨AI` or enables `AFK Auto-Chat` inside WhatsApp/Messenger.
   - Instead of silently stalling, the EMO character tilts forward holding a **Cyan/Violet Thinking Board** (`"VABTECHE..."`), the subtitle scrolls *"Boss, message pore fast reply ready korchi..."*, and the Flash-Lite pipeline generates the response in parallel with the shortened AFK pacing window.
2. **AI Limit / Key Cooldown / Error Flow ("AI limit shesh")**:
   - If the active Gemini key hits quota (`429`) and auto-rotates, EMO flashes an **Amber Switch Board** (`"KEY SWITCH"`) and scrolls *"Key #1 limit shesh -> Key #2 te shift korchi"*.
   - If *all* keys are exhausted or missing, EMO raises a **Coral Alert Board** (`"AI LIMIT SHESH"`), scrolls *"Shob AI key limit shesh — 45s wait koro ba Vault theke key dao"*, and illuminates a **`Fix / Vault`** pill right beside the subtitle. Tapping either the pill or EMO's board opens the API Key Vault immediately.
3. **Missing Setting & Permission Flow ("Tumi ei setting on koro ni")**:
   - Tapping `AFK`, `Voice`, `Jarvis`, or `Secret` when a prerequisite is off (Accessibility Service, Overlay permission, Microphone permission, or Internet) triggers EMO to hold a **Warm Amber Warning Board** (`"SETTING OFF!"`), while the subtitle scrolls *"Accessibility service on koro ni — tap korlei settings open hobe"* with a direct **`On Koro →`** action chip.
4. **App-Matched Smart Coaching & Theme Smart-Screen Flow**:
   - As the user switches between apps, a quiet contextual coach matches the foreground package:
     - *Chat Apps (WhatsApp, Messenger, Telegram, Instagram DM)* -> Hints once per session: *"Chat app open! Chaile AFK Auto-Reply ba ✨AI try korte paro"* (`Try ✨AI` pill).
     - *Browser / YouTube / Search* -> *"Kichu khujte ba video chalate EMO Voice/Jarvis use koro!"* (`Mic` quick trigger).
     - *Repeated Backspaces / Typos* -> *"Vul hole uporer suggestion pill tap korlei auto-fix hobe"*.
   - Inside the **Themes Screen**, an **Interactive EMO Smart-Screen Preview** mirrors the live keyboard state—showing system readiness lights (AI Keys, Accessibility, Mic, Overlay), letting the user preview board moods (*Thinking*, *AI Limit*, *Setting Warning*, *App Tip*), toggle **AI Speed Mode**, and fix any missing setup directly from the Theme view.

### Visual Identity & Theme

- **Aesthetic Direction**: Tactile cyberpunk-cozy companion stage—crisp vector signboard props physically integrated into each character's silhouette, paired with frosted glassmorphic subtitle pills that inherit the active keyboard theme palette without cluttering keycaps.
- **Color Palette & Mood**:
  - *Thinking / Processing*: Electric Cyan & Soft Iris glow (`#36D1FF` / `#8C7BFF` tint)
  - *Coaching Tip / Missing Setting*: Warm Honey Amber (`#FFC857`)
  - *Limit Exhausted / Error*: Soft Coral Red (`#FF5D6C`)
  - *Ready / Fixed*: Mint Emerald (`#3CE39B`)
  - Always layered with translucent dark-tinted frosted backing inside the keyboard strip/backdrop so text maintains high contrast across both light and dark keyboard themes.
- **Typography & Hierarchy**:
  - *Board Headline*: Bold uppercase/compact condensed label (`"AI LIMIT!"`, `"VABTECHE"`, `"ON KORO!"`, `"TIP ✨"`) sized cleanly inside the drawn mini-board so it remains legible even behind semi-transparent key rows.
  - *Scrolling Subtitle Ticker*: Smooth marquee horizontal scroll at clean readable scale when text exceeds pill width, accompanied by a dedicated high-contrast **`Tap-to-Fix`** action pill (minimum 48dp interactive hit target on Compose views and generous strip hitbox on the keyboard canvas).
- **Interactive Feedback & Motion**:
  - Board pop-in uses bouncy spring scale-up paired with character posture changes (leaning curiously on warnings, gentle bobbing while thinking, celebratory hop when fixed).
  - Auto-dismisses transient info/coaching tips cleanly after a non-intrusive timeout (or stays subtly docked when a critical blocker like missing Accessibility/no keys remains unresolved until tapped or dismissed).

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Flash-Lite First + Zero Thinking Budget for Real-Time AI**
  - *Chosen Approach*: Configure conversational smart replies, AFK auto-chat, and real-time Jarvis turns to prioritize `gemini-2.5-flash-lite` first, attach `thinkingConfig: { thinkingBudget: 0 }` (with seamless fallback retry if an older fallback model rejects the parameter), shorten connection/read timeouts (6s/10s), trim prompt & history payload sizes, and run AFK Gemini calls concurrently with a crisp 0.9–1.7s human-like delay. Add a subtle instant local fast-path for single-word greetings/acknowledgments when AFK is active.
  - *Why*: Eliminates the hidden 3–6 second Gemini 2.5 reasoning overhead and serial sleep-then-fetch bottleneck, making Auto-Chat and Jarvis feel near-instant.
  - *Alternatives Considered*: Switching all features solely to static offline templates (rejected because replies become robotic and repetitive) or waiting on `gemini-2.5-flash` with full thinking budget (too slow for live chat pacing).

- **Decision 2: Unified Keyboard Board Hub (`EmoKeyboardCoachHub`) Driving Both Keyboard Canvas & Theme Smart-Screen**
  - *Chosen Approach*: Create a single reactive state hub collecting signals from the Gemini router, AFK agent, Jarvis service, Setup Readiness checker, and foreground `EditorInfo` app detector. Both the keyboard canvas (character prop + top strip subtitle/fix bar) and the Themes screen observe this same stream.
  - *Why*: Ensures every warning (*AI limit*, *missing setting*, *error*, *thinking*, *app tip*) appears consistently in real time wherever the user is looking—whether actively typing or adjusting themes.
  - *Alternatives Considered*: Separate ad-hoc Toasts and disconnected Compose banners (leads to invisible errors when typing and duplicated logic).

- **Decision 3: Character-Integrated Mini-Board Prop Across All 9 Companions**
  - *Chosen Approach*: Add a dedicated **Coach Board prop** inside the shared prop renderer using the character-fitted `PropAnchorSpec` anchors established across all 9 companion silhouettes (Robot, Old Face, Slime, Ghostie, Cloudie, Numi, Eve, Zuki), overriding temporary idle props cleanly whenever an active diagnostic/thinking state needs attention.
  - *Why*: Fulfils the user's vision of the EMO character itself holding/writing the message on a board rather than looking like a disconnected system popup, while respecting each character's unique silhouette and proportions.
  - *Alternatives Considered*: Floating a third overlapping window above the keyboard (causes Android window z-order conflicts and obstructs chat bubbles).

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                    Signal & Speed Sources                               │
│  ┌──────────────────┐  ┌──────────────────┐  ┌───────────────────────┐  │
│  │ Fast Gemini      │  │ AFK Auto-Chat    │  │ IME EditorInfo +      │  │
│  │ Engine           │  │ Parallel Agent   │  │ Setup Readiness       │  │
│  │ • Flash-Lite 1st │  │ • Concurrent gen │  │ • Accessibility/Mic   │  │
│  │ • thinking=0     │  │ • Smart scroll   │  │ • Overlay/Net/Vault   │  │
│  │ • Key auto-route │  │ • 0.9–1.7s pace  │  │ • Foreground app type │  │
│  └────────┬─────────┘  └────────┬─────────┘  └──────────┬────────────┘  │
└───────────┼─────────────────────┼────────────────────────┼──────────────┘
            │                     │                        │
            └─────────────────────▼────────────────────────┘
                   ┌──────────────────────────────┐
                   │   EmoKeyboardCoachHub        │
                   │  • Priority Queue (Critical  │
                   │    > Thinking > Tip > Idle)  │
                   │  • Banglish / Bangla Copy    │
                   │  • Tap-to-Fix Action Router  │
                   └──────┬───────────────┬───────┘
                          │               │
          ┌───────────────▼───────┐   ┌───▼────────────────────────┐
          │ Keyboard Surface      │   │ Themes Smart-Screen        │
          │ • Character + Held    │   │ • Live Board Preview       │
          │   Coach Board Prop    │   │ • AI Speed Mode Toggle     │
          │ • Scrolling Subtitle  │   │ • Live Readiness &         │
          │   & Tap-to-Fix Pill   │   │   One-Tap Fix Controls     │
          └───────────────────────┘   └────────────────────────────┘
```

### Data Model & State

- **AI Latency Configuration**:
  - Preference flag in `AssistantPrefs` for **Fast Flash-Lite Mode** (default ON) and **Ultra-Fast Local + AI Auto-Reply** behavior, controlling model cascade ordering (`gemini-2.5-flash-lite` -> `gemini-2.5-flash` -> `gemini-2.0-flash`), zero-thinking config injection, and reduced socket timeouts.
- **Coach Board Diagnostic State (`EmoCoachMessage`)**:
  - Holds `id`, `severity` (`THINKING`, `LIMIT_EXHAUSTED`, `MISSING_SETTING`, `ERROR`, `COACHING_TIP`, `READY`), `boardTag` (short 1–2 word board headline), `subtitleBn` / `subtitleBanglish` (scrolling explanation), `fixLabel` + `FixAction` (`OPEN_API_VAULT`, `OPEN_ACCESSIBILITY`, `OPEN_OVERLAY`, `REQUEST_MIC`, `OPEN_WIFI`, `OPEN_ASSISTANT_SETUP`, `TOGGLE_AFK`, `TRIGGER_AI_REPLY`, `OPEN_THEMES_COACH`, `NONE`), optional countdown timer for key cooldowns, and `expiresAtMs`.
- **Per-Session App Tip Throttle**:
  - Tracks recently shown contextual coaching tips per app category (`CHAT_APP`, `BROWSER_MEDIA`, `TYPING_ERRORS`, `VOICE_READY`) so EMO teaches helpfully at the right moment without spamming the user on every keystroke.

### Interactive Component & State Mapping

- **Keyboard Strip & Companion Backdrop**:
  - When `EmoKeyboardCoachHub` emits an active message while typing is idle (or critical blocker exists), the companion stage triggers the **Coach Board prop** with the severity accent color and matching expressive face, while the keyboard top bar displays a smooth marquee subtitle alongside a tappable **Fix / Try** pill and compact dismiss `✕`.
  - Typing (`composing.isNotEmpty()`) smoothly yields priority back to live Bangla/English word suggestion pills so keystroke speed and word prediction accuracy are never compromised, resuming the board notice seamlessly when idle.
- **Action Execution from Tap-to-Fix**:
  - Tapping the character's board or the subtitle's **Fix** pill invokes the exact system/app action (`OPEN_ACCESSIBILITY`, `OPEN_API_VAULT`, `REQUEST_MIC`, `TRIGGER_AI_REPLY`, `TOGGLE_AFK`, `OPEN_THEME_SCREEN`) directly from the IME or Theme Studio without forcing manual navigation.
- **Theme Smart-Screen Integration**:
  - The Themes tab & embedded preview host an **EMO Smart-Screen Status & Speed Card** displaying live key-pool health, missing permissions checklist with instant Fix buttons, AI Speed toggle (`Flash-Lite Turbo` vs `Deep Flash`), and interactive state simulation buttons so users can inspect how their chosen EMO character writes alerts and subtitles on its board right inside the theme preview.
