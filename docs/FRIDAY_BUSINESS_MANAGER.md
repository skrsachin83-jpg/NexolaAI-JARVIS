# Friday Business Manager — secure integration plan

## Ownership
- Friday owns SANDAR COLLECTION business operations.
- Jarvis remains the personal secretary / chat-study assistant.
- The shared business action layer is callable only by an authenticated owner session.

## What the current SANDAR website actually exposes
The supplied website ZIP contains `/api.php` with these documented routes:
- Read: `ping`, `products`, `product`, `categories`, `orders`, `order`.
- Write: `stock`, `product`, `products` (bulk), `order_status`, `delete` (soft-delete/hide).
- API keys are created in Admin → API & Apps. The API expects `X-API-Key`.
- Product API fields include name, price, category, stock, descriptions, SEO fields and image URLs.
- The current API does not expose an image-upload endpoint, a sales-analytics endpoint, or customer CRUD. Do not pretend those operations are available.

## Bridge module
`cloudflare/friday-business-bridge.js` is a fail-closed proxy module. It:
- keeps the SANDAR API key in a Cloudflare Worker secret;
- requires an injected `authorizeUser(request, env)` callback and rejects requests if it is absent;
- allowlists routes, methods and query parameters;
- requires `confirmed: true` for every write;
- validates stock/order status/product essentials;
- never exposes the upstream API key to Android;
- does not support hard-delete.

## Required deployment configuration (not performed)
Set Worker variables/secrets only after reviewing the existing Worker router:
- `SANDAR_API_BASE=https://sandar.wuaze.com/api.php`
- secret `SANDAR_API_KEY`: create a dedicated API key in SANDAR Admin → API & Apps, with Products read/write and Orders permissions only if Friday needs order access.

Do not use database credentials, Razorpay secrets, or the admin password. Rotate any credentials that were included in the shared website ZIP.

## Worker integration status
The current live Worker source has now been synchronized into `cloudflare/worker.js` and the Friday router is wired in the tracked source. The routes are still **not deployed**. The router uses a dedicated owner token to issue a short-lived HMAC session; it does not trust the Android-generated `userId` and does not reuse Voice Studio `ADMIN_TOKEN`. Never place the SANDAR API key or owner token in source code or the APK.

## Voice workflow and safety
1. Friday interprets the spoken request into a typed business intent.
2. Read actions fetch current data first.
3. For writes, Friday resolves the exact SKU/order and reads current state.
4. Friday states the exact proposed change and asks for confirmation.
5. Only a confirmed action is sent with `confirmed: true`.
6. Friday reads the API result back and reports success/failure; no success claim before the API confirms it.

Examples:
- “Friday, black tee ko out of stock karo” → find candidates → disambiguate if multiple → propose stock=0 → confirm → call stock route.
- “Friday, pending orders batao” → read orders with filters; no write.
- “Friday, naya product bana do” → image understanding and AI copy are a separate generation stage. Price, SKU, stock and product identity must be supplied or explicitly confirmed; AI must not invent commercial facts.

## Remaining work
- Deploy the prepared Worker only after the required secrets are configured and the owner explicitly approves deployment.
- Implement structured voice-intent execution that can safely resolve live product/order records, propose changes, and invoke the existing confirmed-write controls.
- Phone gallery image upload/storage and AI image-to-listing recognition (the website API has no image-upload route; only remote image URLs are currently accepted).
- Dashboard analytics and customer management (the website API does not currently expose these).
- Runtime tests against the live store. No live API request or deployment was performed.


## Android Friday Business screen
- Adds a Friday Business Manager entry on the Nexula home screen, quick business prompts and Hindi speech-to-text.
- Adds a dedicated owner-token login field, Products/Orders read controls, an AI-assisted SEO listing editor, and confirmed stock/order/delete controls.
- Stores only the 20-minute session token encrypted with Android Keystore AES-GCM; the owner token is not persisted.
- Live reads will work only after the prepared Worker source is deployed and all required secrets are configured.
- Product listing, stock, order-status and safe soft-delete controls are exposed; the bridge rejects every write without `confirmed: true`. Voice commands still require a separate structured-intent execution layer.


## Dedicated owner authentication (prepared; not deployed)
- Secret `BUSINESS_OWNER_TOKEN`: high-entropy owner credential, at least 32 characters. Do not reuse `ADMIN_TOKEN`.
- Secret `BUSINESS_SESSION_SECRET`: independent random HMAC signing secret, at least 32 characters.
- Secret `SANDAR_API_KEY`: SANDAR website API key; never place it in Android or source control.
- Variable `SANDAR_API_BASE=https://sandar.wuaze.com/api.php`.
- `POST /business/auth` with JSON `{ "ownerToken": "..." }` returns a signed 20-minute Bearer session.
- `GET /business/v1/products`, `/orders`, `/categories`, and `/ping` require that session.
- `POST /business/v1/stock`, `/product`, `/products`, `/order_status`, and `/delete` require that session and `confirmed: true`.
- Login attempts are throttled in D1. Sessions use HMAC-SHA256 and validate issuer, audience, issue time and expiry.
- The app's locally generated `userId` is not proof of ownership. Business authorization does not rely on it. Voice Studio `ADMIN_TOKEN` remains separate.


## Setup checklist (before deployment)
1. In SANDAR Admin → API & Apps, create a dedicated API key with Products read/write and Orders access. Copy it once; do not use the website database password, admin password or Razorpay credentials.
2. In Cloudflare Worker `nexolaai`, configure secret `SANDAR_API_KEY`.
3. Configure a new high-entropy secret `BUSINESS_OWNER_TOKEN` (32+ characters). This is the separate credential the owner types into Friday's secure login field.
4. Configure an independent random secret `BUSINESS_SESSION_SECRET` (32+ characters). Do not reuse any other NexolaAI secret.
5. Preserve the existing `ALLOWED_ORIGINS`, `GEMINI_TTS_MODEL`, Workers AI and D1 bindings. `SANDAR_API_BASE` is already present in the prepared Wrangler config.
6. Review the exact PR and explicitly approve deployment before the Worker is uploaded. Until then, the live Worker and website remain unchanged.
7. After deployment and secret setup, connect Friday from the Android screen, test Products and Orders first, then test each confirmed write with a non-critical product/order.


## Confirmed listing and store actions (branch: feat/friday-seo-listing-confirmed-actions)
- Adds an AI copy/SEO draft action through the existing Worker `/chat` endpoint. The prompt explicitly forbids inventing commercial/product facts. It drafts product title, short/full description, SEO title and SEO meta description as JSON.
- The Android editor requires a real product name, positive price and non-negative stock. The owner reviews the draft and then confirms before the product API call.
- Adds confirmed stock updates, order-status changes and product removal controls.
- The SANDAR API contract is POST-based for writes. The bridge sends POST for `product`, `stock`, `order_status` and `delete`; order status is sent as `order_status` (not `status`).
- Product removal is a safe soft-delete/hide operation (`hard=false`). Permanent database deletion is not exposed.
- SEO values map to the website's `meta_title` and `meta_description` fields through its existing `seo_title` / `seo_description` aliases.
- The website API can fetch and store remote image URLs, but it does not provide a phone-photo upload endpoint. The Android editor accepts up to five remote image URLs (one per line); direct gallery-photo upload and image-based product recognition remain pending a website upload/storage endpoint.
- The AI draft stage does not set price, stock, SKU, size, color or material. The form also captures category, size, color, MRP, stock, descriptions and up to five remote image URLs. The owner must provide/verify these before saving.
- These changes are source-only. No Worker deployment, Cloudflare secret configuration, live SANDAR write, or device test is performed by this PR.


## Structured voice actions
- Friday parses a small, explicit set of Hindi/English business commands locally.
- Supported voice intents: set stock by exact Product ID/SKU (including zero = sold out), change order status by exact Order ID, hide a product by exact ID/SKU, and open the new-listing editor.
- Examples: "stock SKU ABC-12 to 4"; "order 123 shipped"; "delete product id 456"; "new product listing".
- The voice parser never guesses a product from a display name and never executes a write immediately. It displays a confirmation dialog; the existing owner session and Worker-side `confirmed: true` check remain mandatory.
- Unrecognized or ambiguous speech stays as text for the Friday chat hand-off; no store write is attempted.
- This does not yet support conversational name-based product resolution, photo upload, or image recognition. Those require a verified product search flow and a website upload/storage API.

## Product-name stock voice resolution
- Stock commands may identify a product by its spoken display name, for example: "stock Black T-shirt to 0" or "Black T-shirt ka stock 0 kar do".
- Friday searches the authenticated `/business/v1/products` endpoint and accepts only a normalized exact product-name match; partial/fuzzy matches never trigger a write.
- No exact match means no action. Multiple exact-name records are shown as an explicit choice list; the owner must select one.
- The selected product's API-returned ID/SKU and proposed quantity are shown in the existing final confirmation dialog. The stock write still requires the owner session and Worker-side `confirmed: true`.
- Product search is limited to the first 100 API results returned by the current query. If the store API does not return a matching product in that page, use its exact ID/SKU instead.
- No Worker deployment, secrets change, live store write, or physical-device test is part of this source change.

## Photo-assisted product listing draft
- Friday's product editor can open the Android system photo picker and send a resized JPEG to the existing Worker `/vision` endpoint.
- The vision prompt requests a strict JSON draft for visible title/category/color/descriptions and explicitly forbids guessing material, size, brand, price, stock, SKU, origin, quality, or certifications.
- Returned visual fields fill only empty editor fields. The owner must review them, supply commercial facts, generate SEO if desired, and use the existing Preview plus final confirmation before saving.
- This is photo analysis only: the image itself is not uploaded to SANDAR or attached to the saved product because the current SANDAR API has no image-file upload/storage endpoint. Product image URLs remain a separate field.
- The image is downscaled and JPEG-compressed on-device before transmission. No image is persisted by this Android feature.
- No Worker deployment, secrets changes, live SANDAR writes, or physical-device testing are included.

