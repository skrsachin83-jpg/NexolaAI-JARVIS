# NexolaAI Android Behavior Rules

Status: REQUIRED CONTRACT
Scope: Android app plus separately versioned Cloudflare Worker candidates. Worker v5.9.6 is a new candidate copied from v5.9.5 for smart STT fallback and response consistency; older Worker files remain unchanged. No secrets, live Worker deployment, Voice Studio cloud rows, or app bindings may be changed.

## A. Single source of truth
1. `OrbStateHolder` is the sole runtime state authority: `IDLE`, `LISTENING`, `THINKING`, `SPEAKING`. Orb, overlay, HUD, and lock-screen renderers must read this state; no view may maintain an independent visible/idle state.
2. `IDLE` means no orb/HUD artwork is drawn and no animation loop is scheduled on Home, overlay, or lock screen. The former low-intensity rotating idle Arc is prohibited. Stop renderers while hidden.

## B. Appearance whitelist
3. The character may appear only after: (a) an installed, validated on-device wake model detects its exact character name (`Nexula`, `Jarvis`, `Ultron`, `Friday`, or `Riya`); (b) the user presses the in-app mic/Live Voice control; (c) the user says or types a character name during an active session; or (d) shake-to-wake, only when explicitly enabled. Shake defaults OFF. A character without its matching installed model is not idle-wake-callable.
4. App launch, screen-on, unlock, charging, notifications, timers, proactive messages, and boot must not show or wake the character. Startup greeting is opt-in and defaults OFF.

## C. Character lock
5. The selected character ID is locked for the active session. Orb colour/style, label, personality prompt, and voice must all derive from that same ID. A different character is selected only by an explicit name command in the active session.
6. Idle wake detection is on-device only and uses one independent ONNX model per installed name. The original `wake.onnx` / `wake.json` remains the Nexula model; optional `wake_jarvis`, `wake_ultron`, `wake_friday`, and `wake_riya` model pairs arm only when both a valid JSON config and ONNX model asset are present. Missing models are shown as unarmed and must not crash the service. A name without its own installed model can switch characters only inside an active session; do not simulate idle name wake with continuous SpeechRecognizer. Riya is selected only by the Riya model or an explicit Riya name inside an active session.
7. Voice source precedence is strict and per avatar: (1) that avatar's Manual Offline Override ON uses its saved offline voice and makes no cloud request; (2) global Free TTS Only uses the same avatar's offline voice and makes no cloud request; (3) Voice Studio Only uses cloud voice only and shows an error on failure, never Free TTS; (4) Auto (default) tries that avatar's Voice Studio voice, then on quota, daily cap, network, API error or timeout uses only that avatar's own free offline voice. A hand-saved Offline Voice Studio voice always beats an auto-matched voice. Never use another avatar's voice, the phone default voice, or a network-required voice. If no usable voice exists, remain silent and show a visible error. DEVICE maps to NEXULA.

## D. Background and lock screen
8. Wake Word defaults OFF. When enabled by the user, `WakeWordService` runs as a microphone foreground service with its persistent notification and remains eligible to run after the app is swiped from recents.
9. Overlay windows require `SYSTEM_ALERT_WINDOW` and must use `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE`. They must not intercept touches, take focus, or move the keyboard. If permission is absent, show a clear one-time prompt and keep the in-app orb as the fallback.
10. `VoiceLockActivity` (`showWhenLocked`) is the only character surface on the keyguard. While locked, sensitive phone actions are blocked. Phone actions always require explicit user confirmation.
11. Never auto-start the microphone service after reboot unless Wake Word was explicitly enabled. Otherwise display Wake Word OFF. Provide Samsung battery-optimization guidance in settings.

## E. Exit lifecycle
12. `ORB_HIDE_DELAY_MS = 2500L` is the single exit delay. When state becomes IDLE, remove the overlay view from `WindowManager` after this delay (do not leave an alpha-zero view attached). A new call before expiry cancels the pending removal.
13. Stop / चुप / बंद / cancel and the close control remove the character immediately.

## F. Interrupt and latency
14. If a new user command arrives while SPEAKING, stop current audio within approximately 300 ms, cancel the in-flight request, then process the new command using the same locked character. Wake acknowledgement should begin within approximately 1 second; no beep or listening tone.
15. The microphone is opened for user capture only in LISTENING. Wake detection remains on-device; no audio is sent off-device before one of the installed name models detects its exact wake name.

## G. Multi-name wake extension
16. Wake DSP (HPF, peak normalization, log-mel, CMN) is computed once per audio window and shared by all loaded name scorers. Each model retains its own threshold, consecutive-frame count, and refractory interval. When multiple models fire in one window, choose the highest `probability - threshold`; after any wake, enforce a 1.5 second global refractory while retaining the energy gate.
17. `CallEvent(avatarId, source)` is the common entry point for `WAKE_WORD`, `VOICE_NAME`, and `BUTTON`. One Avatar-parameterized path selects and acknowledges only that character.
18. Training exports are validation-gated. The ZIP contains 30 positive recordings per character, shared non-wake negatives, similar-sound/name hard negatives, and the existing owner/other groups. Export reports precision, recall, and estimated false triggers/hour; failed validation must not install or publish the model bundle.

## H. Verification
19. JVM tests cover: IDLE draws nothing; only whitelisted triggers activate; character lock; hide deadline and cancellation; speech interruption; and cloud/offline/silent voice ordering.
20. The PR must list changed files and a Samsung A71 manual test checklist. For every armed name, test idle wake with screen off, locked, and app swiped from recents; read 20 ordinary sentences containing Friday/Jarvis/day names and count false triggers. Do not claim physical-device testing unless it was actually performed.

## Implementation notes
- The in-app mic button and an exact match from an installed on-device character wake model are explicit session entry points.
- The Android app may send post-wake user audio for transcription only after the local wake detector has triggered.
- A locked-screen phone action is rejected before any device API is invoked; unlocked actions must present a confirmation UI.
- The v5.9.6 candidate may change only the explicitly requested /stt diagnostics/fallback behavior and related /status reporting plus the system-language policy. Do not edit older Worker files, credentials, cloud Voice Studio rows or bindings, and do not deploy the candidate.

## I. Samsung Galaxy A71 manual acceptance checklist
- [ ] Enable Wake Word and confirm the persistent microphone notification remains visible.
- [ ] Confirm the armed-name list matches installed model/config pairs; remove one optional ONNX file and verify that only that name becomes unarmed without crashing the service.
- [ ] For each armed name (Nexula, Jarvis, Ultron, Friday, Riya), call it from IDLE with screen ON, screen OFF, keyguard locked, and app swiped away from recents.
- [ ] Verify exactly the called avatar appears, with its own label, orb appearance, personality and saved voice; no second character may appear.
- [ ] Verify the called character gives one short acknowledgement, returns to IDLE, and its overlay is detached after 2500 ms.
- [ ] Verify a new call during the 2500 ms hide window cancels the old removal and displays only the newly called character.
- [ ] Read 20 ordinary sentences containing “Friday”, “Jarvis”, weekday names and similar-sounding words. Count and record every false trigger from the local trigger log.
- [ ] Change each per-name sensitivity independently and verify the other names' thresholds remain unchanged.
- [ ] Verify local trigger entries contain only name, probability and timestamp; no audio recording is created by Wake Test.
- [ ] Verify the detector keeps listening after the app is swiped away while Wake Word remains ON; repeat with the phone locked and screen off.
- [ ] Run the dataset export and Colab pipeline; do not install any model unless precision, recall, false-triggers/hour and tensor shape [1,40,101] validation all pass.
- [ ] Confirm no audio is sent off-device before local wake detection.

Device validation status: not performed as part of repository CI. Record actual A71 results before release.


## J. Explicit call entry points and resilience
21. Call Readiness is a live checklist. Fix actions may open system settings or request a runtime permission, but must never enable Wake Word or display a character automatically.
22. Wake Word recovery may retry only while the persisted user Wake Word toggle is ON. If Android rejects a microphone foreground-service restart, post a tap-to-resume notification. Boot, process creation and screen-on never enable Wake Word.
23. Microphone contention pauses detector capture and exposes a "Mic busy" notification state. Retry only after a delay and only while Wake Word remains ON. Do not fight an active phone call, camera recording, SpeechRecognizer or TTS session.
24. Orb overlays use TYPE_APPLICATION_OVERLAY with NOT_TOUCHABLE and NOT_FOCUSABLE. An addView failure is logged locally and falls back to the full-screen VoiceLockActivity notification path; fallback is reachable only after a valid call event.
25. Tile, notification action and selected digital-assistant gesture are explicit user actions. They use the shared CallEvent flow with source TILE, NOTIFICATION and ASSISTANT. Assistant registration is user-selected in Android settings; passive registration never launches a character.
26. All external call entry points require a deliberate character selection and must not start a listening session or show a character until selection.

## K. Samsung Galaxy A71 manual acceptance checklist — call from anywhere
- [ ] Home screen: test each installed wake name and each explicit Tile/Notification/Assistant entry point; only the selected character appears.
- [ ] YouTube open: invoke wake name and explicit entry points; media remains touchable.
- [ ] WhatsApp open: invoke wake name and explicit entry points; no automatic display.
- [ ] Lock screen: verify VoiceLockActivity only; sensitive phone actions remain blocked until unlock/confirmation.
- [ ] Screen off: wake works only when Wake Word was previously enabled; no startup greeting.
- [ ] App swiped away: service persists only when toggle ON; if Android stops it, recovery notification is shown.
- [ ] During phone call: mic busy is reported, capture is released, and listening resumes after the call.
- [ ] While recording video: camera retains mic; detector does not steal it and resumes after recording.
- [ ] After reboot with Wake Word OFF: remains OFF. With ON: obey Android background FGS restrictions and show tap-to-resume if denied.
- [ ] Deny each permission, use its Fix action, return, and confirm live checklist status.
- [ ] Revoke overlay permission / simulate addView failure; confirm local debug reason and full-screen fallback after explicit call.
- [ ] Select NexolaAI as system assistant, invoke side-key/assistant gesture, select a character, and verify source ASSISTANT.
- [ ] Confirm no character appears from launch, screen-on, unlock, passive notification, timer, reboot, or assistant registration.

Physical Samsung A71 validation: not performed by CI; complete this checklist on-device before release.


## L. YouTube, calendar and local memory voice commands
27. "YouTube pe <query> chalao / search karo / dikhao" opens the official YouTube app search intent. If the app cannot resolve the intent, open the official YouTube results URL in a browser. Do not use YouTube Data API, API keys, audio extraction or background-play workarounds.
28. Calendar read commands query only the on-device CalendarContract Instances provider. Request READ_CALENDAR only after explaining the read-only purpose; denial must produce a graceful response. Calendar read never writes or deletes events and never uses Google OAuth. Keep the existing add-event draft flow unchanged.
29. "bhool jao <fact>" removes one uniquely matched saved fact from the existing on-device SharedPreferences memory. If no fact or multiple facts match, explain or ask for a more precise match; do not clear all memories. "meri memory dikhao" lists the same local saved facts. Existing remember commands remain supported.
30. YouTube, calendar and memory answers use the currently called avatar's name/address and existing voice path. No avatar voice substitution is allowed.

## M. Gemini voice quota block and same-character offline fallback

37. Persist the Cloud voice blocked-until timestamp on-device. Only HTTP 429 responses with code `GEMINI_QUOTA` or `TTS_DAILY_CAP` start a 30-minute block. During the block, every avatar skips the cloud request and uses only its own offline voice assignment (a hand-saved Offline Voice Studio voice takes priority; otherwise use its deterministic persisted auto-assignment), including that profile's pitch and rate.
38. The first reply after the block expires is the single cloud probe. A successful cloud audio response clears the block; either quota code on HTTP 429 starts a fresh 30-minute block. In Auto, network, API errors and timeouts also fall back to the same avatar's offline voice. In Voice Studio Only, every cloud failure shows an error and never falls back.
39. Use the hand-saved voice when one exists; otherwise use the deterministic, persisted best-ranked unused local voice. Never overwrite a hand-saved voice or automatically enable Manual Offline Override. If no usable offline voice can be assigned, remain silent and show the visible error. Never use another character's voice or the phone default. DEVICE continues to map to NEXULA.
40. Quick wake, switch and boot-line cache entries include the exact Voice Studio voice ID, expire after 30 days, and each configured wake line is prefetched once (a fresh cache entry prevents repeat prefetch on later launches). App launch must make no cloud TTS request while the quota gate is blocked, global Free TTS Only is selected, or that avatar's Manual Offline Override is ON. The Worker caps outbound Gemini TTS calls by IST calendar day using `TTS_DAILY_LIMIT` (default 100); rejected preflight requests do not consume the cap.
41. Live Voice displays exactly one cloud/free status line: `Cloud voice ON`, `Limit reached - free voice`, or `Free voice only`.

## N. Samsung Galaxy A71 manual acceptance checklist — quota fallback
- [ ] On a test Worker deployment only, set `TTS_DAILY_LIMIT=1`; verify first Gemini TTS call is admitted and the next receives HTTP 429 with `TTS_DAILY_CAP`; only calls receiving a Gemini response count.
- [ ] Confirm each configured character switches immediately to its own offline voice assignment while the 30-minute block is active.
- [ ] Confirm saved pitch and rate are applied independently for Jarvis, Ultron, Friday, Riya and Nexula.
- [ ] Confirm no other character's voice and no phone-default voice is ever heard.
- [ ] Confirm a character without a saved offline voice remains silent and displays the Tools → Offline Voice Studio setup instruction.
- [ ] Advance the test clock beyond 30 minutes; verify exactly one cloud probe occurs on the next reply.
- [ ] Confirm successful probe restores Cloud voice ON; quota 429 restarts the 30-minute block.
- [ ] Confirm cache files are voice-ID-specific and 30-day freshness is honored.
- [ ] Confirm every configured wake line, switch line and boot line is prefetched.
- [ ] Verify DEVICE speech uses NEXULA's cloud/offline profile.
- [ ] This is a manual checklist; CI cannot claim physical Samsung A71 testing.

## O. Samsung Galaxy A71 manual acceptance checklist — YouTube, Calendar and Memory
- [ ] Say "YouTube pe Arijit Singh songs chalao": installed official YouTube app opens its search results; no YouTube API key/network API request is made.
- [ ] Temporarily disable or uninstall YouTube: command opens the official YouTube search results URL in the browser.
- [ ] Try Hindi/Hinglish query phrases ending in "chalao", "search karo" and "dikhao"; verify the exact query is retained.
- [ ] Say "aaj meri meetings", "kal ka schedule" and "next event"; verify only matching device calendar instances are read in chronological order.
- [ ] Deny READ_CALENDAR: Nexula explains that schedule cannot be read and continues to work; grant it later and retry successfully.
- [ ] Verify the permission rationale is shown before Android's runtime permission dialog.
- [ ] Confirm no calendar event is created, edited or deleted by read commands; test the existing add-event draft flow separately and verify it still requires the user to press Save.
- [ ] Save two local facts, say "meri memory dikhao", then "bhool jao <one fact>"; verify only the uniquely matched fact is removed and the other remains.
- [ ] Try a broad ambiguous memory match; verify Nexula asks for a more precise fact rather than deleting multiple entries.
- [ ] Repeat local replies while each avatar is active and confirm the same character's reply text and saved voice are used.

Meeting Notes is implemented as a separate opt-in mode described below. It remains OFF unless the user explicitly starts a session.


## P. Optional Meeting Notes mode
31. Meeting Notes is OFF by default. It can be invoked by tapping Tools → Meeting Notes → Start a new recording or saying “start meeting notes”; either path opens the participant notice and recording starts only after the user explicitly confirms. It never starts from boot, wake-word detection, or app launch.
32. Before each recording session, tell the user to inform all participants and obtain any required consent. Do not start recording if the user cancels or denies microphone/notification permission.
33. While active, run a microphone foreground service and show a persistent notification with a Stop action. Stop immediately on user request; finish transcription of already captured chunks, then summarize.
34. Capture in short in-memory WAV chunks and send each chunk to the existing /stt route. Do not save raw audio files. Do not record when Meeting Notes mode is inactive.
35. Send the transcript to the existing Worker /chat endpoint with explicit instructions to return SUMMARY, DECISIONS and ACTION ITEMS. The Worker may retain the submitted transcript in the account chat history; disclose this before recording. Save the resulting summary locally on this device; each saved summary has its own Delete action.
36. Do not join or control Google Meet, Zoom or Teams. Do not add automatic recording, call recording, or background capture outside the explicit Meeting Notes session.

## Q. Samsung Galaxy A71 manual acceptance checklist — Meeting Notes
- [ ] Fresh install / first launch: verify Meeting Notes is idle and microphone is not opened by the feature.
- [ ] Tools → Meeting Notes → Start: verify participant notice appears before Android microphone permission.
- [ ] Cancel the notice: verify no recording notification appears and no audio is captured.
- [ ] Accept notice and permissions: verify persistent "Nexula Meeting Notes" recording notification with Stop action appears.
- [ ] Record a short test meeting after informing participants; tap Stop from notification and verify final chunk is transcribed through /stt.
- [ ] Verify the Worker summary contains SUMMARY, DECISIONS and ACTION ITEMS sections.
- [ ] Open Tools → Meeting Notes → View saved summaries; verify summary remains after app restart.
- [ ] Delete one saved summary and verify only that summary is removed.
- [ ] While recording, force-close the Activity (not the service) and verify the foreground notification remains with Stop action.
- [ ] Stop recording and verify the previously enabled wake-word service resumes only if it was enabled before Meeting Notes.
- [ ] Confirm no raw audio file is written to shared storage or app files and no recording occurs after Stop.
- [ ] Verify no Meet/Zoom/Teams joining or integration occurs.

## R. Groq routing test coverage limitation
The current Android branch and the existing Cloudflare Worker have no Groq provider route, Groq client, or Groq key configuration. The existing Worker routes are Claude, OpenAI, Gemini and Cloudflare AI. A meaningful missing-key / timeout / HTTP 429 Groq fallback test cannot be added without introducing a new Groq integration and changing Worker configuration/secrets. Do not add a disconnected fake policy test or silently introduce a new provider as part of this Android-only change.

## S. Offline character voice requirements (owner-requested)
42. When cloud TTS is unavailable because of quota, daily cap or no validated Internet, Auto mode must skip cloud entirely when ConnectivityManager has no validated network and immediately use the same character's offline Android TTS voice. Do not wait for a network timeout. Cloud Voice Studio Only remains fail-closed as specified in rule 38.
43. Offline candidates must be installed voices only: `isNetworkConnectionRequired == false` and no `notInstalled` feature. Never select a network voice or let Android silently choose its default voice. If no voice exists, show a visible error; if Hindi or English packs are missing, show “Wifi par ek baar offline awaaz download karein”, list missing languages, and open Android TTS data installation (or TTS settings).
44. Android exposes no standard gender property. Voice-name/feature matches (including `SMTf` and `SMTm`) are suggestions only. The one-time Voice Check plays each offline candidate and saves the user's Male/Female tag by voice name; a saved tag overrides all guesses. JARVIS/ULTRON prefer Male; FRIDAY/RIYA/NEXULA prefer Female. If no voice of the required gender exists, use the closest installed offline voice, never stay silent while any offline voice exists, and show a warning naming the character and language.
45. Default offline profiles (pitch/rate; pitch clamp 0.65–1.40, rate clamp 0.80–1.20): JARVIS male 0.90/0.92 (English en-GB → en-IN → en-US; Hindi male hi-IN); ULTRON male 0.72/0.85 (en-GB → en-US); FRIDAY female 1.10/1.10 (en-IE → en-GB → en-IN); RIYA female 1.18/0.94 (hi-IN first); NEXULA female 1.00/1.02 (hi-IN first). DEVICE always maps to NEXULA.
46. Assignment is deterministic and persisted per character and reply language (Hindi/English), in priority JARVIS, ULTRON, FRIDAY, RIYA, NEXULA. Prefer best-ranked unused voice of the requested gender, then locale order and quality; re-pick only on user action or when the saved voice disappears. Hand-picked voices always win. If a same-gender voice must be shared, use shared pitch profiles: JARVIS 0.98/0.95, ULTRON 0.70/0.85, NEXULA 0.92/1.00, FRIDAY 1.15/1.12, RIYA 1.40/0.92. Same-voice pitch gaps must be at least 0.22; show a named warning if impossible. Per-character pitch/rate controls move in 0.02 steps, include Preview and Reset to profile, and warn on collisions.
47. Offline Voice Studio provides a five-character Offline test with pass/fail results and explains that AI chat still needs Internet while supported local commands work offline. Airplane-mode voice operation must be tested on the physical device; CI cannot certify the installed vendor TTS engine or sound quality.

## T. Character roles — Phase 1 metadata only

This table documents specialization metadata only. Tool enforcement and automatic handoff are deferred to Phase 2; no existing behavior rule is relaxed.

| Character | Role title | Strengths | Engine tier | Allowed tools |
|---|---|---|---|---|
| NEXULA | मुख्य दिमाग | General help, specialist handoff, tool coordination | BALANCED | All ToolId values |
| JARVIS | निजी सचिव | Read-only calendar, alarms/timers, memory, daily brief, system check, phone actions | BALANCED | All ToolId values |
| FRIDAY | तेज़ मददगार | Quick answers, web/YouTube search, weather/news, translation, app launch | FAST | SET_TIMER, OPEN_APP, FLASHLIGHT, VOLUME, YOUTUBE_SEARCH, WEB_SEARCH |
| ULTRON | गहरा सोचने वाला | Code, maths, planning, step-by-step analysis, devil's-advocate critique | DEEP | None |
| RIYA | साथी | Friendly conversation, mood support, Hindi/English practice | FAST | None |
| DEVICE | मुख्य दिमाग | Existing device-usage companion profile | BALANCED | Same metadata as NEXULA; voice routing remains NEXULA |

Every speaking character retains its original personality text and TAG_RULE; one short ROLE paragraph is appended after it. Riya's existing persona limits remain unchanged and she is never auto-selected. DEVICE continues to map to NEXULA. Tool permissions are descriptive metadata only in this phase.


## U. Speech recognition and script safety
- Android sends the persisted `stt_language` preference to `/stt`; default is `hi` (Hindi + English), with `en` available for English only.
- Worker STT uses Deepgram Nova-3 with the selected hi or en language (unless DEEPGRAM_LANG explicitly overrides it) and ten one-per-name keyterms; Gemini fallback handles empty, short low-confidence, unsupported-script, unavailable and blocked Deepgram results.
- Both STT paths accept only Latin and Devanagari letters. A transcript containing another script is retried once through Gemini; a second failure is returned as an empty transcript with reason script.
- Android repeats listening through its existing retry counter and never forwards an empty, rejected, or unsupported-script transcript to `/chat`.
- Assistant replies are restricted to Hindi (Devanagari with common English words) or English. Never echo or answer in another script.
- Character aliases include observed Latin, Devanagari, Urdu and Telugu variants; fuzzy matching is limited to whole Latin tokens, and any exact/fuzzy tie never changes the active character.
- Wake availability is model-file based: Nexula is armed; Jarvis, Ultron, Friday and Riya are not trained until their own ONNX files exist. Their JSON configs remain intact.

### Samsung Galaxy A71 manual acceptance checklist — listening (10 checks)
- [ ] In an active session, say Nexula, Ultron, Jarvis, Friday and Riya one at a time; verify the correct character each time.
- [ ] Say all five names inside natural Hindi and English sentences; verify only an explicit name switches character.
- [ ] Repeat the five-name tests with Bluetooth OFF.
- [ ] Repeat with Bluetooth ON and the default built-in phone microphone; confirm the headset mic is not selected.
- [ ] Enable “Use headset mic” and verify Bluetooth microphone capture is selected only while that setting is ON.
- [ ] Speak one normal Hindi/Hinglish sentence; confirm Devanagari + Latin output and no Urdu/Telugu script.
- [ ] Speak very quietly; clips under 250 ms are rejected and “आवाज़ बहुत धीमी है” appears no more than once per 10 seconds.
- [ ] Remain silent for 10 seconds; verify no transcript is sent to /chat and no AI reply is triggered.
- [ ] Open Voice Settings → Mic Test; verify live level, clip length, reason, confidence and transcript are visible but not persisted.
- [ ] Speak immediately after TTS and at normal distance; verify capture waits 250 ms after TTS and the first syllable is preserved by pre-roll.


## V. STT diagnostics and visible failure reasons
- Every Worker /stt response includes text, confidence, engine, language and reason; reasons include ok, empty, low_confidence, script, gemini_cap, deepgram key malformed, provider HTTP status and worker HTTP status.
- A Deepgram HTTP 200 response with an empty transcript, or confidence below 0.45 on a transcript of three words or fewer, is rescued once by Gemini (gemini-flash-lite-latest by default; GEMINI_STT_MODEL overrides). Select a non-empty rescue; Gemini confidence remains null because the provider does not expose a calibrated score.
- Gemini fallback calls are counted per Asia/Kolkata calendar day in D1 and capped by STT_GEMINI_DAILY_LIMIT (default 150); when exhausted the response reason is gemini_cap. Deepgram 401/402/403 blocks Deepgram for ten minutes in Worker memory. /status shows the current engine, cap counters and deepgramKeyFormat without exposing secrets.
- A malformed Deepgram token is trimmed and validated as printable non-space ASCII before use; invalid tokens never reach Deepgram and the diagnostic is deepgram key malformed unless the Gemini daily cap is reached.
- The reason field contains no API keys, authorization headers, audio, transcript or provider response body.
- Android persists the latest result in `nexolaai` preferences as `last_stt_result`, displays it as “Last STT result” in Voice Settings, and shows a one-line `STT: <reason>` toast on every failed or empty transcription. Toast text is capped at 60 characters.
- A successful non-empty transcript stores `ok`; no generic speech-recognition message may replace a provider failure reason.

## W. Listening — capture, transcription and name understanding
- Capture keeps a rolling 400 ms PCM pre-roll and prepends it when speech begins. The first 300 ms of each listening window measures ambient RMS; the start threshold is max(280, 2.5 × ambient RMS).
- End-of-speech silence is 900 ms for speech shorter than two seconds and 1300 ms for longer speech. A capture window is capped at ten seconds; fewer than 250 ms of speech is discarded. The quiet warning is rate-limited to once per ten seconds.
- NoiseSuppressor and AutomaticGainControl are enabled on the active AudioRecord session when Android provides them. Stop capture before TTS; do not reopen the microphone until at least 250 ms after TTS ends.
- Bluetooth defaults to the built-in phone microphone. The optional “Use headset mic” setting is OFF by default and is the only way to prefer a connected headset microphone.
- stt_language defaults to hi (Hindi + English); en means English only. Android sends this preference on every /stt request.
- Voice Settings → Mic Test shows the live input level, last clip length, last STT reason, confidence and transcript in memory only. Do not write test audio or transcripts to files, preferences, logs or analytics.
- If STT reason is not ok, text is empty or the script guard rejects it, never call /chat. The active character says “सर, दोबारा बोलिए” using its own assigned voice at most once every ten seconds.
- Alias resolution accepts only whole-token Latin fuzzy matching (normalised lowercase, x → ks, repeated letters collapsed); edit distance is one, or two for names of seven or more letters. At most three words are considered; a match to multiple characters is a tie and never switches.
- Learned aliases are confirmed only when the user taps a character within ten seconds after a short unmatched utterance. Only Latin/Devanagari text is eligible; max 20 total; ordinary words and aliases colliding with another character are rejected. Voice Settings lists and deletes learned aliases.
- Worker manual smoke test (use a short speech WAV file; keep the base64 in a shell variable, never in source control):
  ```sh
  AUDIO_B64="$(base64 -w0 sample.wav)"
  curl -sS "$WORKER_URL/status"
  curl -sS -X POST "$WORKER_URL/stt" -H 'Content-Type: application/json' \
    --data "{\"mimeType\":\"audio/wav\",\"language\":\"hi\",\"audio\":\"$AUDIO_B64\"}"
  curl -sS -X POST "$WORKER_URL/stt" -H 'Content-Type: application/json' \
    --data "{\"mimeType\":\"audio/wav\",\"language\":\"en\",\"audio\":\"$AUDIO_B64\"}"
  ```
- A71 physical testing remains a user-run release checklist; repository CI cannot certify Bluetooth routing, microphone quality, or TTS timing.


## X. Listening and response rules
48. Ask once: never re-ask for information already given in the active session; ask only what the task cannot proceed without, one question at a time.
49. Local first: commands already routed locally (time, date, battery, flashlight, volume, timer/alarm, open app, YouTube search, memory) never go to /chat.
50. Interrupt words: "रुको" or "बस" said alone stop speech and keep the character in LISTENING; "चुप", "बंद", "stop", "cancel" keep their existing behavior (rule 13).
51. Short report: after a safe action, confirm in at most 6 words, for example "हो गया, सर।". Phone actions still require confirmation (rule 10).
52. Direct answer: the first sentence is the answer, at most 12 words; never open with filler such as "जी ज़रूर" or "बिलकुल", never restate the question; at most 3 sentences in total.
53. Unknown: if the answer is not known, or live data is needed (weather, score, price, news) and no search tool is available, the first sentence is exactly the character's unknownLine, for example "सर, मुझे पता नहीं है।"; one short next step may follow; never guess or invent facts.
54. No false claims: say a task is done only after the tool returned success; otherwise say it did not work and give the reason in one sentence.
55. Original language: never quote film dialogue or famous lines; every character speaks in its own original words.
56. Out of role: help briefly if safe, then name the better character in one sentence; never switch character automatically (rule 5).
