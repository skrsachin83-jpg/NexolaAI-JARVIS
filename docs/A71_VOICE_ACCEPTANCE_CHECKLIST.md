# Samsung Galaxy A71 — Voice Acceptance Checklist

Physical-device checklist only; CI does not prove sound quality or Samsung background behavior.

- [ ] Auto: normal reply uses that avatar's saved Voice Studio voice first.
- [ ] Auto: force `GEMINI_QUOTA`, `TTS_DAILY_CAP`, network loss, API error and timeout; only that avatar's offline voice speaks.
- [ ] Voice Studio Only: force cloud failure; visible error appears and no Free TTS audio plays.
- [ ] Free TTS Only: verify no cloud TTS request occurs, including launch prefetch.
- [ ] Manual Offline Override ON: each avatar uses its own saved offline voice and makes no cloud request; OFF restores Auto precedence.
- [ ] Confirm a hand-saved offline voice beats the auto-matched voice.
- [ ] Listen to Jarvis, Ultron, Friday, Riya and Nexula; confirm distinct voices and no close-pitch collisions.
- [ ] Confirm Offline Voice Studio shows a warning naming characters if safe voice/pitch separation is impossible.
- [ ] Confirm DEVICE always speaks with NEXULA's voice.
- [ ] Confirm network-required voices are never selected; no available voice means silence plus visible error.
- [ ] Trigger quota, wait 30 minutes, verify exactly one cloud probe; repeat with app restart during the probe.
- [ ] Confirm Live Voice shows only `Cloud voice ON`, `Limit reached - free voice`, or `Free voice only`.
- [ ] Confirm wake, stop/interruption, continuous listening, and background/foreground behavior remain unchanged.
- [ ] Confirm wake/switch/boot quick-line cache is voice-ID-specific, lasts 30 days, and is not refetched on every launch.
