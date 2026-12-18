# Nexula Dating Finder

## What this MVP does

- Opens Instagram, Bumble, or Tinder through their public website/app link so the user can browse inside the official platform.
- Lets the user manually save a profile using only details they choose to provide (name/handle, public profile URL, public bio/interests).
- Keeps the shortlist locally on the Android device using app-private SharedPreferences.
- Calculates a simple interest-overlap score from the user's entered interests and the public bio text. This is not a compatibility guarantee, activity indicator, or reply-probability estimate.
- Tracks a manually updated conversation stage: Saved, Sent manually, or Replied.
- Sends a profile-aware prompt into Nexula chat to draft a first message or a reply.

## Explicit limitations

This MVP does not:
- scrape or automatically enumerate Instagram/Bumble/Tinder profiles;
- infer who is online or monitor activity/presence;
- read private inboxes or receive replies in the background;
- auto-swipe, follow, like, or send DMs;
- bypass platform restrictions or use unofficial/private APIs.

The user opens the platform, chooses a profile, and manually sends any drafted message. Platform integrations can only be added where the platform provides and permits an official API and the account is eligible.

## Privacy

Profile details entered into this feature remain in app-private local preferences. The feature does not request platform passwords, session cookies, or access tokens. Users can remove individual shortlist entries from the screen.
