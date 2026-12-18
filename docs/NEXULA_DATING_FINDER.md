# Nexula Dating Finder

## Single-screen conversation workspace

- Platform selector for Instagram, Bumble, and Tinder.
- Open the official platform or a saved public profile without closing the Dating Finder activity.
- Save user-selected public profile details locally; switch between saved profiles in the shortlist.
- Keep a separate conversation ID and local conversation transcript for each profile.
- Draft a first message or a reply through the existing NexolaAI Worker `/chat` endpoint, displayed in the same Dating Finder screen.
- Include recent local conversation context in subsequent drafting requests.
- Copy a draft, open the profile, and manually mark a message as sent.
- Remove an individual profile and its locally stored conversation.
- Record an activity indicator only when the user personally sees it in the official app. Bumble is kept as Unknown because it does not expose an online/last-active indicator.

## Activity and platform boundaries

- The app does not automatically detect who is online. Activity labels are user-entered observations, not verified live status.
- Instagram activity visibility depends on the account's Activity Status settings and platform rules.
- Tinder may show activity indicators in its own interface; Nexula does not read them.
- Bumble does not provide an online/last-active status indicator.
- The feature does not scrape or automatically enumerate profiles, read private inboxes, monitor presence, auto-swipe, follow, like, or send DMs.
- The user reviews every draft and sends it manually in the official platform.

## Privacy

Profile details and the local transcript are stored in app-private SharedPreferences on this Android device. Draft requests use the existing NexolaAI Worker `/chat` endpoint with a separate conversation ID for each saved profile. No platform password, session cookie, or access token is requested or stored. Users can remove individual shortlist entries and their local transcript.
