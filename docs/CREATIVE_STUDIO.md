# Nexula Creative Studio

## Android interface
The existing Vision screen now supports:
- Image understanding through `POST /vision`.
- Text-to-image generation through `POST /creative`.
- Reference-photo editing through `POST /creative`.
- Gallery and camera input, prompt entry, generated-image preview, and explicit request/error status.

## Provider routing
- Vision: NVIDIA Nemotron 3.5 Super VL is attempted first when `NVIDIA_API_KEY` is configured. Gemini Vision is the explicit backup. A failed NVIDIA request is not reported as a successful NVIDIA result.
- Image generation/editing: NVIDIA FLUX.2 Klein 4B is used through the NVIDIA API Catalog endpoint.
- The Android APK never contains provider API keys. All provider calls are made by the Cloudflare Worker.
- The Worker reports provider/model in successful Vision responses and model/mode in Creative responses.

## Worker configuration
Required secret:
- `NVIDIA_API_KEY`

Optional Worker variables:
- `NVIDIA_VISION_MODEL` (default: `nvidia/nemotron-3.5-super-vl-120b-a12b`)
- `NVIDIA_IMAGE_MODEL` (reported model label; default: `black-forest-labs/flux.2-klein-4b`)
- `NVIDIA_IMAGE_ENDPOINT` (defaults to the official NVIDIA API Catalog endpoint; custom values are restricted to `https://ai.api.nvidia.com/`)

Existing `GEMINI_API_KEY` is retained as the Vision backup.

## API contract
`POST /creative` accepts JSON:
- `mode`: `generate` or `edit`
- `prompt`: required instruction
- `imageBase64` and `mimeType`: required only for edit mode

Successful response returns `imageBase64`, `mimeType`, `mode`, `model`, and `finishReason`.

The endpoint has its own rate limit (default 8 requests/hour/IP), validates image MIME/base64, caps input size, and never falls back from edit to text-only generation. The existing `/vision` rate limit remains separate.

## Important validation limits
- CI can validate Kotlin compilation, JVM tests, and Worker JavaScript syntax; it cannot validate provider account access or paid/trial quota.
- NVIDIA API trial availability, model access, image-edit payload acceptance, response latency, and image quality require a live Worker request after deployment.
- The FLUX.2 Klein hosted API may reject image-edit requests if its current hosted preview contract differs from the downloadable NIM contract. In that case the app displays the actual API error rather than claiming an edit succeeded.
- No Worker deployment is performed by this PR. Do not deploy until the PR's CI passes and a live API smoke test is explicitly authorized.
- Image models can misspell small poster text. For business-critical poster copy, review the final image before publishing.
