# NVIDIA NIM integration — Worker v5.9.7

## What changed
- Adds NVIDIA NIM as an optional chat provider using the OpenAI-compatible endpoint `https://integrate.api.nvidia.com/v1/chat/completions`.
- Uses `nvidia/nemotron-3-super-120b-a12b` for code, math and long-form reasoning routes by default.
- Uses `nvidia/nemotron-3.5-lightning-30b-a3b` as the default NVIDIA model for ordinary chat/search fallback.
- Keeps the existing Gemini, Claude, OpenAI and Cloudflare Workers AI providers as fallback engines.
- Exposes only a boolean `configured.nvidia` in `GET /status`; never returns the secret.
- Adds an NVIDIA daily request ceiling (default 40) using the existing D1 provider-usage counter.

## Cloudflare configuration
1. Keep the existing secret name `NVIDIA_API_KEY`; do not put its value in source control.
2. Optional Worker variables:
   - `NVIDIA_MODEL`: override the model for all NVIDIA requests.
   - `NVIDIA_DAILY_LIMIT`: daily request cap; defaults to `40`.
3. Deploy only after reviewing this candidate and explicitly approving the deployment.

## Smoke test after deployment
- Open `GET /status`; confirm `configured.nvidia` is `true`.
- Send a normal `/chat` request whose last user message asks for a code or math explanation. The response should identify `engine: "nvidia"` when the NVIDIA call succeeds.
- Force NVIDIA with `engine: "nvidia"` or a message prefixed with `nvidia:`.
- Verify fallback by temporarily using a test environment with an invalid NVIDIA key; the next configured provider should answer. Do not replace the production secret for this test.
- Confirm `configured.nvidia` is false when the secret is absent and that other providers continue to work.

## Notes
- NVIDIA calls may consume NVIDIA API credits/quota. This PR does not test the live key or deploy the Worker.
- The heavy/light model defaults are documented in NVIDIA's current API catalog. If NVIDIA changes model availability for the account, set `NVIDIA_MODEL` to an enabled model.
