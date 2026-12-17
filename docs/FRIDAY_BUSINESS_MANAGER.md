# Friday Business Manager — secure integration plan

## Ownership
- Friday owns SANDAR COLLECTION business operations.
- Jarvis remains the personal secretary / chat-study assistant.
- The shared business action layer is callable only by an authenticated owner session.

## What the current SANDAR website actually exposes
The supplied website ZIP contains `/api.php` with these documented routes:
- Read: `ping`, `products`, `product`, `categories`, `orders`, `order`.
- Write: `stock`, `product`, `order_status`.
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

## Integration is intentionally not wired/deployed yet
The repository's current tracked Cloudflare directory contains route modules but not the live Worker entrypoint/router or its owner-authentication implementation. Therefore this PR adds a reusable bridge module and contract only. Before exposing `/business/v1/*`, the maintainer must connect the existing authenticated owner-session check to `authorizeUser` in the actual Worker router. Never replace that callback with a static token embedded in the Android APK.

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

## Not yet implemented
- Android Friday Business screen and voice-intent execution.
- Existing Worker router integration and authenticated session adapter.
- Image upload/storage and AI image-to-listing generation.
- Dashboard analytics and customer management (the website API does not currently expose these).
- Runtime tests against the live store. No live API request or deployment was performed.


## Android preview UI (PR: Friday Business UI)
- Adds a Friday Business Manager entry on the Nexula home screen.
- Includes quick prompts for products, orders, stock, listing drafts and sales availability.
- Uses Android speech recognition to transcribe a spoken command, then lets the owner review it before handing it to Friday's Chat prompt.
- This is a preview/draft workflow only. It does not make live store API calls or modify the website.
- The prompt explicitly prevents claims of successful reads/writes while the Worker route/auth adapter is not connected.
- Photo upload, image-to-listing generation, live product/order reads and confirmed write execution remain blocked on the server integration stage.
