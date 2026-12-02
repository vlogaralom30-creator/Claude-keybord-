# Testing & Debugging Guide (`EMO Keys v3.3`)

## Local JVM & Robolectric Verification
Run the full unit and Robolectric suite locally with:
```bash
gradle :app:testDebugUnitTest
```

## Covered Suites
- `RobotFaceTest` — Validates all 40 `FaceId` expressions (`12 + 20 + 8`), `FaceRenderer` vector path counts, `TypingMoodTracker` keyword/emotion detection, and `AssistantActivity` face tiles.
- `RobotBodyAnimationTest` — Validates all 12 `HdEyeStyle` variants, all 16 `RobotBodyMove` poses and 4 `EmoProp` props across `PURPLE_BODY`, `BLUE_BODY`, and `OLD_FACE`, full-keyboard roaming motion, and all 14 `EmoTone` audio waveforms.
- `ExampleRobolectricTest` — Verifies Compose settings UI, Keyboard Info details (`EMO Keys`, `v3.3`), Setup card, and interactive state changes.
- `PhoneticTest`, `TranslatorTest`, `CopypadStoreTest`, `AppLocaleTest`, `EffectsConfigTest` — Verify Bangla phonetic conversion, translation logic, clipboard persistence, `EN`/`BN` locale switching, and key effect safety guards.

## Live Device Logs
Filter runtime logs when testing on hardware:
```bash
adb logcat -s BanglaIME BKAssistant
```
