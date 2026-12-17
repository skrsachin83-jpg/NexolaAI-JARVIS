# JARVIS Dating Assistant — MVP Scope

## Goal
Add a ₹0-first, privacy-preserving assistant inside NexolaAI that helps the user discover conversation topics, draft short natural replies, and manage their own dating conversations across supported social and dating apps.

## Existing account constraints
- Keep the user's Instagram account Personal/Private.
- Do not request, store, or transmit Instagram, Snapchat, Tinder, Bumble, or Hinge passwords.
- Do not use unofficial APIs, scraping, session-cookie extraction, or accessibility-based message harvesting.
- Do not claim access to global online status, private profiles, or inboxes.

## MVP capabilities
1. A JARVIS Dating Assistant dashboard with platform cards and a manual conversation workspace.
2. User-provided public profile text, bio, captions, or screenshots can be reviewed for visible interests and possible conversation topics. Any personality interpretation must be framed as uncertain, not diagnosis or fact.
3. Generate concise, personalized, respectful openers and short Hinglish replies (normally one or two lines).
4. Offer conversation modes: Friendly, Funny, Romantic, Light Flirty, Caring, Serious, and Gentleman.
5. User copies/shares the suggested message into the selected app and presses Send themselves.
6. The user can paste an incoming reply to receive a contextual next-reply suggestion.
7. Stop suggestions when the other person declines, disengages, or sets a boundary.

## Platform integration policy
- Instagram Personal/Private: manual copy/share workflow only; no direct inbox access or outbound DM automation.
- Snapchat, Tinder, Bumble, Hinge, Threads: manual copy/share workflow unless a platform provides a documented, approved API for the exact feature. No unsupported integrations are promised.
- Future official API integrations must be separately reviewed for eligibility, permissions, messaging windows, and app review.

## Privacy and safety
- Process only content the user deliberately shares.
- Do not infer sensitive traits or claim to know someone's mentality from profile content.
- Do not rank people by attractiveness or target users based on online presence.
- No bulk messaging, unsolicited automated outreach, or repeated follow-ups.
- Be transparent that JARVIS is an AI assistant helping the user draft messages; do not impersonate the user autonomously.

## Non-goals for MVP
- Finding every online woman worldwide.
- Monitoring online/active status.
- Automatically liking, following, matching, or sending DMs.
- Background reading of third-party apps or private messages.
- Paid API/services; keep the initial design ₹0-first.

## Acceptance criteria
- Existing NexolaAI screens, avatars, voice, wake, orb, and Worker behavior remain unchanged.
- The new dashboard is isolated from existing voice and wake flows.
- No secrets, credentials, cookies, or private inbox content are added to the repository.
- Tests cover message-length guidance, mode selection, and boundary/stop behavior where practical.
- CI is reported only for the exact PR head SHA.
