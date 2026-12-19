# NexolaAI Cloudflare Worker

**Source of truth:** [worker.js](./worker.js) is the complete, currently deployed single-file Cloudflare Worker. Make Worker code changes there first, review them, then deploy that exact file to the `nexolaai` Worker.

## Deploy

From the repository root, with Wrangler authenticated to the correct Cloudflare account:

```sh
npx wrangler deploy cloudflare/worker.js --name nexolaai
```

If using the Cloudflare Dashboard, open Workers & Pages → `nexolaai` → Edit code, replace the editor contents with `cloudflare/worker.js`, and deploy. Keep the existing bindings, variables, and secrets configured in Cloudflare; never commit secret values.

The Worker expects the existing `AI` Workers AI binding, `DB` D1 binding, plain-text `ALLOWED_ORIGINS` variable, and configured secret bindings. This repository file contains no secret values.

## Additional route references

- `vision-route.js` and `document-route.js` are historical standalone route implementations retained for reference. Their handlers are already integrated in `worker.js`; do not separately add duplicate routes.


## Version 5.9.0 quota-fallback candidate

This is a separate review candidate at [nexolaai-worker-v5.9.0.js](./nexolaai-worker-v5.9.0.js). It does not replace `worker.js` and has not been deployed.

### Manual Cloudflare Dashboard deployment (only after approval)

1. Open Cloudflare Dashboard → **Workers & Pages** → **nexolaai**.
2. Open **Edit code**.
3. Replace the editor contents with the complete contents of `cloudflare/nexolaai-worker-v5.9.0.js`.
4. Save and deploy. Keep existing D1/AI bindings and secrets; never paste secret values into source code.
5. Open `https://nexolaai.skrsachin83.workers.dev/status` and confirm the JSON contains `"version":"5.9.0"`.
6. For a controlled test deployment only, set `TTS_DAILY_LIMIT=1`. Default: 100 outbound Gemini TTS calls per IST day. Preflight rejections do not count; a request that receives an upstream Gemini response does count.

**Rollback:** In the same Dashboard editor, paste the previous `cloudflare/worker.js` contents and deploy that prior version again.


## Character-personality Worker v5.9.8 candidate

Candidate: `nexolaai-worker-v5.9.8.js` is copied from v5.9.7 and adds avatar-aware chat prompts and routing. It does not change Voice Studio, strict voice lock, voice routing/fallback, wake word, orb/overlay, STT, secrets, or older Worker files.

### Manual deploy (only after separate explicit approval)
1. Open Cloudflare Dashboard → Workers & Pages → `nexolaai` → Edit code.
2. Save a recoverable copy of the currently deployed source.
3. Replace the editor contents with the complete `cloudflare/nexolaai-worker-v5.9.8.js` candidate.
4. Preserve existing D1/AI bindings, variables, and secrets. Never paste secret values into source or GitHub.
5. Deploy, then verify `/status` reports version `5.9.8` and `characterPersona: true`.
6. Test each character and confirm the response JSON includes the normalized `avatar`.

### Rollback
1. Cloudflare Dashboard → Workers & Pages → `nexolaai` → Deployments; select the last known-good deployment and choose Rollback.
2. If rollback is unavailable, restore the saved previous Worker source in Edit code and deploy it.
3. Verify the prior version in `/status`, then run one harmless chat smoke test.
4. Keep all existing bindings and secrets unchanged.

CI does not deploy this candidate. Production deployment and live tests require separate explicit approval.


## Friday Business Manager Worker integration
- `worker.js` includes the Friday Business route dispatcher.
- `friday-business-router.js` dispatches `POST /business/auth` and `/business/v1/*`.
- `friday-business-auth.js` exchanges a dedicated owner token for a 20-minute HMAC-signed session, with D1-backed login throttling. It does not reuse Voice Studio `ADMIN_TOKEN`.
- `friday-business-bridge.js` proxies only allowlisted SANDAR API routes. Every write requires `confirmed: true`.
- Required Worker secrets: `BUSINESS_OWNER_TOKEN` (32+ chars), `BUSINESS_SESSION_SECRET` (32+ chars), and `SANDAR_API_KEY`. Required variable: `SANDAR_API_BASE=https://sandar.wuaze.com/api.php`.
- Do not deploy until secrets are configured and deployment is explicitly approved. Existing D1 and Workers AI bindings, compatibility date and other API routes are preserved.
