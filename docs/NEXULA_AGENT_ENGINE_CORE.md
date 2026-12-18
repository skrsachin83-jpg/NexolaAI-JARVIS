# Nexula Agent Engine — Core

## Included in this phase
- Avatar-aware request planning against the existing `ToolId` enum.
- Tool metadata registry, including confirmation and external-state flags.
- Permission gate that checks both the active avatar's `allowedTools` and explicit user confirmation.
- Bounded in-memory action history. It stores tool/status metadata only, not prompts, message bodies, credentials, or arguments.
- JVM tests for routing, avatar allow-lists, confirmation, and history capacity.

## Safety contract
- Planning is not execution. These classes do not invoke Android APIs, network requests, or third-party apps.
- Device-changing actions, calls, SMS preparation, memory changes, location access, and calendar writes require explicit confirmation.
- A tool outside the active avatar's `allowedTools` is denied.
- Unmatched or ambiguous requests remain on the normal chat route.

## Remaining integration work
- Connect planner output to the existing `MainActivity` local-action router.
- Add typed adapters for existing Android actions and expose only registered adapters.
- Add durable action-history UI after retention and deletion behavior are reviewed.
- Connect Worker-side planning only after the Android tool contract and API compatibility tests are complete.
- This phase does not implement Instagram/Tinder/Bumble inbox access or automated messaging. The Dating Assistant remains a user-reviewed draft/copy workflow; no unofficial APIs, scraping, session extraction, or accessibility harvesting.
- SANDAR live business operations remain disabled until the website's authenticated admin API is connected and verified.
