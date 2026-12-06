# Final Merge Steps — NexolaAI voice reconciliation

Do not merge anything until the checks below are green. These steps are for GitHub Mobile; no merge or Worker deployment is performed by this document.

1. Open PR #39. Confirm its base is `integration/jarvis-v1` and its head is `feat/voice-quota-fallback`. Open **Files changed** / **Checks**, confirm the latest checks belong to the current head SHA and are green, then tap **Merge pull request**. Do not merge #38 yet.
2. Open PR #38. Because #39 changed its head branch `integration/jarvis-v1`, wait for a NEW GitHub Actions run on PR #38's new head SHA. Merge only after that exact run completes successfully; do not rely on the older run.
3. Confirm PR #38 still targets `main`, then tap **Merge pull request** on #38. Do not merge or push directly to `main`.
4. After #38 is merged, these older PRs are superseded by the consolidated integration and may be closed manually: #15, #16, #17, #18, #19, #20, #31, #34, #35, #37 and #40. Do not close #39 or #38 before their merges complete.
5. Cloudflare Worker update is a separate manual action: open the existing NexolaAI Worker in Cloudflare Dashboard → **Edit code**, replace the complete editor contents with the repository file `cloudflare/nexolaai-worker-v5.9.0.js`, save/deploy it yourself, then request `GET /status` on the Worker URL and verify the JSON field `version` is exactly `5.9.0`. The Worker daily cap defaults to 100 calls per IST day; set the optional Worker variable `TTS_DAILY_LIMIT` only if you want a different cap. Do not paste only a diff or the Android APK.
   
Rollback: if the deployed Worker fails its /status or TTS checks, restore the complete previous `cloudflare/worker.js` (5.8.8) source in the Cloudflare editor and deploy that rollback.

6. Designed Voice IDs: the five stored voice IDs were created on 2026-12-03. Google exposes an `expire_time` for stored voices with a one-year expiry window; successful synthesis can extend that expiry. As a conservative maintenance deadline, recreate/verify the five IDs in Voice Studio before 2027-12-01, and check their current expiry with the Voices API.
7. Worker target name is strictly `nexolaai`. Deploy the v5.9.0 single-file source only to the existing Worker named `nexolaai`; never deploy this build to `nexolaai-voice`.
