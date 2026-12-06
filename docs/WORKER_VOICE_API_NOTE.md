# Worker Voice API compatibility note

**Audit date:** 2026-12-06  
**Scope:** Documentation-only audit. No Worker request shape was changed here.

## Finding

The current `cloudflare/nexolaai-worker-v5.9.0.js` sends custom stored IDs through:

- `POST /v1beta/models/{model}:generateContent`
- `contents[].parts[] = { text, speech_metadata: { style } }`
- `generationConfig = { responseModalities: ["AUDIO"], speechConfig: { voiceConfig: { voice: "voice_..." } } }`

This exact combination is **not the documented custom-voice request shape** in Google's current Voice Design and Speech Generation guides.

Google's Voice Design guide shows custom `voice_...` IDs being synthesized with the **Interactions API**:

- `POST /v1beta/interactions`
- `input: [{ type: "user_input", content: [{ type: "text", text, annotations: [{ type: "speech_metadata", style }] }] }]`
- `response_format: { type: "audio" }`
- `generation_config: { speech_config: [{ voice: "voice_..." }] }`

The Voices API reference says a stored voice ID is passed directly to `SpeechConfig.voice_config.voice` (or `SpeechConfig.voice`) during synthesis. The Speech Generation guide's custom Voice Design example uses the Interactions API and the `speech_config` array; its documented `speech_metadata.style` is a text-item annotation, not a property embedded inside a `generateContent` Part.

## Minimal proposed change — not applied

Change only the `geminiSpeak` upstream transport and response parser:

1. POST to `https://generativelanguage.googleapis.com/v1beta/interactions`.
2. Send the transcript as an Interactions `user_input` text content item and attach `annotations: [{ type: "speech_metadata", style }]`.
3. Send `response_format: { type: "audio" }` and `generation_config: { speech_config: [{ voice }] }`, retaining the exact saved `voice_...` ID.
4. Decode the returned audio from the Interactions response's `steps[].content[]` audio block (the SDK convenience property is `output_audio`).
5. Preserve the existing strict avatar lock, retry policy, audio conversion, public daily cap and admin `/voice-test` bypass.

Do not assume that changing `voiceConfig.voice` to `prebuiltVoiceConfig.voiceName` is correct: that latter shape is for named prebuilt voices and does not represent the documented stored custom voice ID flow.

## Official references

- Voice Design: https://ai.google.dev/gemini-api/docs/voice-design
- Voices API: https://ai.google.dev/api/voices
- Speech Generation: https://ai.google.dev/gemini-api/docs/speech-generation
