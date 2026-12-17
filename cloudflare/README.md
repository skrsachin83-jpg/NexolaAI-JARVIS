# Nexula Cloudflare Worker — Vision route

The Android app now sends image analysis requests to `POST /vision`. The API key remains on Cloudflare; it is never embedded in the APK.

## Add the route to the existing Worker

1. Add `vision-route.js` beside your existing Worker entry file.
2. In the existing module Worker entry file, import:

```js
import { handleVisionRequest } from "./vision-route.js";
```

3. Inside the existing `fetch(request, env, ctx)` handler, after you parse the URL and before the 404 fallback, add:

```js
if (url.pathname === "/vision") {
  return handleVisionRequest(request, env);
}
```

Keep your existing `/chat`, `/status`, CORS, D1, and fallback-provider logic unchanged.

## Cloudflare variables

- Reuse the existing secret `GEMINI_API_KEY`.
- Optional Worker variable: `GEMINI_VISION_MODEL=gemini-flash-latest`.
- Ensure `ALLOWED_ORIGINS` contains the app origin currently sent by Android: `https://nexolaai.web1337.net`.

## Request contract

```json
{
  "imageBase64": "BASE64_WITHOUT_DATA_URL_PREFIX",
  "mimeType": "image/jpeg",
  "question": "What is in this picture?"
}
```

Success response: `{ "ok": true, "reply": "...", "model": "..." }`.

Do not publish `GEMINI_API_KEY` in Android source, app assets, or GitHub.


## Add PDF document analysis

The Android file analysis screen supports plain text, Markdown, CSV, JSON, XML and PDF. Text files are sent through the existing `/chat` route; PDF files use `POST /document`.

1. Add `document-route.js` beside the existing Worker entry file.
2. Add this import:

```js
import { handleDocumentRequest } from "./document-route.js";
```

3. Add this route before the existing 404 fallback:

```js
if (url.pathname === "/document") {
  return handleDocumentRequest(request, env);
}
```

The route reuses `GEMINI_API_KEY` and `ALLOWED_ORIGINS`; optional model override: `GEMINI_DOCUMENT_MODEL`. Keep the PDF limit at 5 MB in the Android client.


## Friday Business Manager Worker integration
- `worker.js` is synchronized from the currently deployed NexolaAI Worker source before adding the Friday route.
- `friday-business-router.js` dispatches `POST /business/auth` and `/business/v1/*`.
- `friday-business-auth.js` exchanges a dedicated owner token for a 20-minute HMAC-signed session, with D1-backed login throttling. It does not reuse Voice Studio `ADMIN_TOKEN`.
- `friday-business-bridge.js` proxies only allowlisted SANDAR API routes. Every write requires `confirmed: true`.
- Required Worker secrets: `BUSINESS_OWNER_TOKEN` (32+ chars), `BUSINESS_SESSION_SECRET` (32+ chars), and `SANDAR_API_KEY`. Required variable: `SANDAR_API_BASE=https://sandar.wuaze.com/api.php`.
- Do not deploy until secrets are configured and deployment is explicitly approved. Existing D1 and Workers AI bindings, compatibility date and other API routes are preserved.
