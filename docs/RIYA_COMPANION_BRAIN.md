# RIYA Companion Brain — Implementation v1.0

## Scope
RIYA remains one of the five existing NexolaAI characters. This feature preserves the existing avatar enum, personality prompt, Voice Studio voice ID, strict voice lock, wake-word behavior, orb behavior, and all non-RIYA character behavior.

## Android-to-Worker contract
The Android chat request now sends:
- `avatar`: lowercase active Avatar enum value.
- `systemPrompt`: the existing active-character personality instruction.
- Existing user, conversation, message, and history fields unchanged.

The Worker validates the avatar against an allowlist. The client-provided prompt is length-limited and appended as active-character context; it does not grant tool access or change provider secrets.

## RIYA model routing
- Default RIYA chat route prefers Gemini, then Cloudflare Workers AI.
- Explicit user-selected provider modes remain respected.
- Tavily search is invoked only when the existing search-intent classifier matches.
- Existing provider budget and fallback logic remains in place.
- Other characters retain the existing routeOrder behavior.

## Selective verification
A second provider is considered only for high-impact keywords (security, authentication, production deployment, data deletion, payment, medical, legal, financial, architecture) or long prompts classified as heavy work.
- At most one verifier is called.
- Claude is preferred when it is not the primary engine and is configured; otherwise NVIDIA may verify.
- If verification fails, the original answer is retained.
- Ordinary conversation does not trigger a second provider call.
- Verification is not a guarantee of correctness; it is an additional audit pass.

## RIYA memory isolation
A separate D1 table, `riya_memories`, is created by the existing idempotent schema setup. RIYA's explicit "याद रखो"/"remember" and "सब भूल जाओ"/"forget everything" commands operate on that table. Other avatars continue using the existing `memories` table. This does not yet introduce automatic long-term inference or cross-account memory sharing.

## Caring check-ins
The Android app includes an opt-in daily notification-only check-in:
- Default is OFF.
- User enables/disables it in More → RIYA Companion Check-ins.
- Android notification permission is requested only after the user enables it.
- The receiver posts a fixed gentle check-in notification only; it never starts the microphone, orb, chat request, or background recording.
- The check-in repeats approximately every 24 hours while enabled. Android may defer delivery under battery restrictions.

## Privacy and security
- No API key values are added to source.
- No D1 rows or existing Voice Studio rows are migrated or modified.
- RIYA memory is separated from other avatar memory.
- The Android prompt is bounded to 12,000 characters; messages retain existing Worker limits.
- Notification check-ins are explicit opt-in and can be disabled at any time.

## Not included
- No autonomous emotional inference, hidden background listening, automatic message sending, or relationship exclusivity behavior.
- No changes to voice IDs, STT/TTS engines, wake model, orb timing, call handling, or other avatars' personalities.
- No Worker deployment, merge, or main-branch update as part of this PR.
