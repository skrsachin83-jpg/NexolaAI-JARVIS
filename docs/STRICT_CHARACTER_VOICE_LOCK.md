# NexolaAI — Strict Voice & Character Lock Specification

Status: REQUIRED / STRICT
Scope: Android app + Cloudflare Worker TTS pipeline
Applies to the five named speaking personas: JARVIS, ULTRON, FRIDAY, NEXULA and RIYA. The optional DEVICE utility avatar explicitly uses the NEXULA core voice; it is not a sixth persona and must never silently fall back to JARVIS.

These rules are compatibility constraints. Implementations must preserve existing NexolaAI chat, wake-word, microphone permission, background-service, conversation, memory, phone-control and navigation behavior. Do not remove or silently change unrelated features to implement this specification.

## 1. Immutable persona-to-voice mapping
- JARVIS always uses the JARVIS voice profile and its fixed provider voice ID.
- ULTRON always uses the ULTRON voice profile and its fixed provider voice ID.
- FRIDAY always uses the FRIDAY voice profile and its fixed provider voice ID.
- NEXULA always uses the NEXULA voice profile and its fixed provider voice ID.
- RIYA always uses the RIYA voice profile and its fixed provider voice ID.
- The mapping is explicit, stable across app restarts, and may only be changed by an owner-authorized code/configuration update.
- A response's language may change; its persona voice identity must not.

## 2. Explicit voice-engine modes
- The default global mode is `Auto`; the precedence and per-avatar Manual Offline Override are defined in rule 7 below.
- `Voice Studio Only` is fail-closed: never play Free TTS after a cloud failure.
- `Free TTS Only` bypasses cloud TTS completely.
- Per-avatar `Manual Offline Override` ON bypasses cloud TTS for that avatar only.
- A fallback must retain the same persona. Never substitute another avatar's voice or identity.
- Unknown persona IDs must still be rejected by the Worker.

## 3. One persona per utterance
- The persona selected for the spoken response is the single source of truth for both the TTS request and the visible avatar.
- Explicit persona overrides must update the visual avatar before playback.
- Never mix voice identity, personality, avatar artwork, or metadata between personas.

## 4. Background appearance lock
- When a persona speaks while the app is backgrounded, show that same persona's Arc Reactor/HUD overlay.
- The overlay must read the active persona from the shared avatar state; it must not show a stale or previously selected persona.
- The overlay must use that persona's assigned color and remain synchronized with the speaking lifecycle.
- Existing user-granted overlay permissions remain required; do not bypass Android permissions.

## 5. Permanent character color lock
- JARVIS: electric cyan.
- ULTRON: distinct red.
- FRIDAY: bright ice-cyan.
- NEXULA: royal/electric blue.
- RIYA: soft rose-pink.
- Color is sourced from the avatar definition and used consistently by the orb, glow, HUD rings, labels and background overlay. Do not borrow another persona's color.

## 6. Automatic character exit
- When speech playback completes, begin hiding the character immediately.
- The background overlay must begin its exit within 1.2 seconds and finish its fade promptly; it must not remain parked on screen.
- In continuous voice sessions, the character stays hidden while waiting for the next user utterance and reappears when the next persona response actually starts.
- A new speaking event cancels any pending exit for the previous event.

## 7. Voice source precedence and stable profile/cache behavior
Apply this exact order for every spoken response:
1. If that avatar's `Manual Offline Override` is ON, use its saved offline voice and make no cloud request.
2. Otherwise, if global mode is `Free TTS Only`, use that same avatar's offline voice and make no cloud request.
3. Otherwise, if global mode is `Voice Studio Only`, use cloud Voice Studio only; on failure show an error and never use Free TTS.
4. Otherwise, in `Auto` (default), try that avatar's own Voice Studio voice first. On quota, daily cap, network, API error or timeout, use only that avatar's own free offline voice.
- A voice manually saved by the user in Offline Voice Studio always takes precedence over an automatically matched voice, even when Manual Offline Override is OFF.
- Never use another avatar's voice, the phone default voice, or a network-required voice. If no usable voice exists, remain silent and show a visible error. DEVICE maps to NEXULA.
- Cache entries are namespaced by persona and exact Voice Studio voice ID, expire after 30 days, and must not reuse audio from a different voice ID.
- Prefetch each configured wake, switch and boot line once; fresh voice-ID-keyed cache entries prevent repeated cloud prefetch on later launches.
- App launch must not request cloud TTS while the quota gate is blocked, global Free TTS Only is selected, or the corresponding avatar's Manual Offline Override is ON.
- The Worker daily cap defaults to 100 outbound Gemini TTS calls per IST day and uses `TTS_DAILY_LIMIT`; rejected preflight requests do not consume quota.
- Live Voice shows exactly one status line: `Cloud voice ON`, `Limit reached - free voice`, or `Free voice only`.

## 8. Regression and non-destructive change lock
- Keep existing NexolaAI functionality, wake-word OFF-by-default behavior, explicit microphone controls, foreground microphone notification and permission boundaries intact.
- Do not merge or deploy code automatically as part of a code change.
- Validate Android compilation/tests and inspect the Worker status/route behavior before declaring the lock fully verified.
- If a requirement cannot be satisfied, report the limitation instead of claiming success.

## Acceptance checks
1. Trigger each of the five personas repeatedly and verify the same fixed provider voice is requested every time.
2. In `Voice Studio Only`, force a Worker/TTS failure and verify that no Free TTS plays; in `Auto`, verify only that same avatar's offline voice is used.
3. Trigger each persona while the app is backgrounded and verify its own avatar and color appear.
4. Verify ULTRON is red, FRIDAY ice-cyan, JARVIS cyan, NEXULA blue and RIYA rose-pink.
5. Verify the character exits within the specified interval after each completed response, including during a continuous listening session.
6. Restart the app and verify the persona-to-voice mapping remains unchanged.
7. Run the Android CI build/tests and test on a real Android device; CI alone does not verify the actual sound.


## 9. Voice Studio is the sole voice source

When the selected mode uses Voice Studio (Auto or Voice Studio Only), the Cloudflare Worker’s saved per-avatar Voice Studio assignment is the cloud source of voice identity. The Android app must send the selected avatar's lowercase key to `POST /tts-human/{avatar}`; the Worker must resolve that avatar's saved Voice Studio voice ID and reject missing or mismatched assignments. Free TTS is a separate, explicitly selected or Auto-authorized device engine and must keep the same avatar's gender preference, language preference, pitch and rate.

- JARVIS uses only the Voice Studio voice ID saved for JARVIS.
- ULTRON uses only the Voice Studio voice ID saved for ULTRON.
- FRIDAY uses only the Voice Studio voice ID saved for FRIDAY.
- NEXULA uses only the Voice Studio voice ID saved for NEXULA.
- RIYA uses only the Voice Studio voice ID saved for RIYA.
- DEVICE uses the NEXULA assignment; it is not a separate voice profile.

Do not hardcode, display, request, or silently substitute legacy stock/prebuilt voice names or IDs in Android or Worker runtime code. The Android Voice Studio preview buttons must call the same locked per-avatar Worker route used for normal speech. Preview must not bypass Strict Voice Lock.

Voice identity and speaking style are separate. Use the supplied Jarvis, Friday and Ultron personality prompts exactly as specified, retaining the shared mood-tag and language rules; Nexula, Riya and DEVICE prompts remain unchanged. Voice provider errors must be surfaced; never replace them with another avatar's voice or Android device TTS.

The voice-training dataset intentionally retains four recording groups: wake-positive, non-wake-negative, owner-positive and other-speaker-negative. These are four dataset classes, not four avatar voices.

## 10. Free TTS identity lock and zero-haptics policy
- Free TTS is allowed in `Auto` after a Voice Studio failure, when `Free TTS Only` is selected, or when that avatar's `Manual Offline Override` is ON. `Voice Studio Only` must remain silent and report an error if cloud speech fails.
- Free TTS must use an offline-capable Android `TextToSpeech.Voice`; do not select a network-required voice or silently use the engine default.
- Match the same avatar's preferred gender hints and the response language where the device exposes usable metadata. Android's `TextToSpeech.Voice` has no standard gender property, so do not claim reliable gender detection; when metadata is absent, rank by locale and preserve character distinction with pitch/rate.
- Never use another avatar's saved voice profile. DEVICE maps to NEXULA.
- Per-avatar Free TTS defaults: NEXULA female, rate 1.00/pitch 1.12; RIYA female, 0.98/1.22; JARVIS male, 0.92/0.88; FRIDAY female, 1.12/1.15; ULTRON male, 0.85/0.72.
- NexolaAI must produce zero app-triggered vibration or haptic feedback: no `VIBRATE` permission, `Vibrator`/`VibratorManager`, `VibrationEffect`, `performHapticFeedback`, Compose haptic feedback, or vibration-enabled notifications. Disable haptic feedback on the app root/decor views.
- Existing user-controlled microphone, wake-word and foreground-service behavior must remain intact. System/recognizer cue sounds must remain suppressed where Android permits, without muting persona audio or changing system volume permanently.

### Additional acceptance checks
8. Verify Auto tries Voice Studio first, then speaks with the same avatar's Free TTS after quota, timeout, network or provider failure.
9. Verify Voice Studio Only never falls back and Free TTS Only makes no cloud TTS request.
10. Verify each avatar's Free TTS profile keeps its own gender preference, language preference, pitch and rate; verify no cross-avatar voice is used.
11. Verify app taps, wake detection, alerts and error paths trigger no app-generated vibration or haptic feedback.

## 11. Offline-only character voice, gender and profile lock
- Only installed Android TTS voices with `isNetworkConnectionRequired == false` and without the `notInstalled` feature are eligible. No network voice and no implicit Android default voice are permitted.
- If ConnectivityManager reports no active network with both INTERNET and VALIDATED capabilities, do not make a cloud TTS request; immediately invoke the same persona's offline voice. This fast path applies to Auto; Voice Studio Only remains fail-closed per rule 7.
- Android TTS has no gender field. Voice-name/feature analysis (including `SMTf` / `SMTm`) is a suggestion. Voice Check plays each offline candidate and stores the user's Male/Female/Skip result per voice name. User tags always override guesses.
- JARVIS and ULTRON prefer Male voices. FRIDAY, RIYA and NEXULA prefer Female voices. If the requested gender is unavailable, use the closest available offline voice, show a warning naming the character and Hindi/English language, and never stay silent while any eligible offline voice exists. If no offline voice exists, show an actionable missing-pack card.
- Missing Hindi/English packs must display “Wifi par ek baar offline awaaz download karein”, list the missing language(s), and open `TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA`, falling back to Android TTS settings.
- Default profiles (pitch/rate): JARVIS 0.90/0.92; ULTRON 0.72/0.85; FRIDAY 1.10/1.10; RIYA 1.18/0.94; NEXULA 1.00/1.02. Clamp pitch to 0.65–1.40 and rate to 0.80–1.20. JARVIS English locale order is en-GB, en-IN, en-US; ULTRON en-GB then en-US; FRIDAY en-IE, en-GB, en-IN; RIYA and NEXULA prefer hi-IN. Hindi JARVIS requires male hi-IN where available.
- Persist deterministic assignments per avatar and reply language (Hindi/English), in priority JARVIS, ULTRON, FRIDAY, RIYA, NEXULA. Re-pick only on user action or voice disappearance. An explicitly hand-picked voice always wins.
- If a same-gender voice must be shared, use shared pitch/rate: JARVIS 0.98/0.95, ULTRON 0.70/0.85, NEXULA 0.92/1.00, FRIDAY 1.15/1.12, RIYA 1.40/0.92. Shared voices must have at least 0.22 pitch gap; show a visible warning naming all affected characters if the device's voice inventory makes this impossible.
- Studio controls provide per-character/per-language pitch and rate sliders in 0.02 steps, Preview, Re-pick and Reset to profile. Offline test speaks one line for each of the five characters and reports pass/fail. Note: AI chat needs Internet; supported local commands remain offline-capable.
- DEVICE maps to NEXULA. Never use another character's voice, an unassigned voice or a phone-default voice.
