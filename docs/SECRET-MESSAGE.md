# Privacy & Password-Safe Architecture (`EMO Keys v3.3`)

EMO Keys is designed with an **on-device, privacy-first** architecture:

- **Zero Cloud Keylogging:** All keystrokes, Avro phonetic conversions, Probhat fixed typing, suggestions, and Copypad entries stay strictly local on your device.
- **Automatic Password-Safe Mode:** When Android focuses a password or sensitive credential field, EMO Keys automatically bypasses composing/learning (`SuggestionsRepo` and `EmoLearningStore` do not record password text).
- **Clear Hardware Permissions:** Camera (optional Eye Cam gaze tracking), Microphone (optional Voice Typing & Hey EMO), and Accessibility (optional hands-free UI commands) only operate when explicitly enabled by the user.
- **No Cloud Telemetry Uploads:** Keyboard preferences, EMO theme customizations, and notepad items stay inside private app preferences (`backup_rules.xml` excludes sensitive preferences from cloud device transfers).
