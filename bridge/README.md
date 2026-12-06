# Agente IA free bridge

Small Node.js proxy for the Android app. It routes OpenAI-compatible chat requests to Google Gemini API (`gemini-4-hydrogen`) using the API key stored only as a Render environment secret. The Android app prefers this bridge, then falls back to its existing free providers if Render/Gemini is unavailable.

## Render deployment

Create a free Node Web Service from this repository, root directory `bridge`, build command `npm install`, start command `npm start`. Set these environment variables in Render's dashboard (never commit them):

- `APP_TOKEN`: must match `BRIDGE_APP_TOKEN` in the app source. This is an abuse deterrent only: the APK and public repository expose it.
- `GEMINI_API_KEY`: API key from Google AI Studio. Do not put it in source or client APK.
- Optional `GEMINI_MODEL` (default `gemini-4-hydrogen`).

Health check path: `/health`. Render Free may sleep when idle, and its instance-memory rate limiter resets after restarts. Limits: 100 requests/IP/hour and 500 service-wide/hour while the process is running, 20 KiB/request, 12 messages, maximum 10,000 chars/message. These are safeguards, not strong abuse prevention; an extracted app token can be copied and IPs can be rotated. Disable the service or rotate provider API key if abuse occurs.

## Privacy and cost

Chat messages include the task and browser-page text/state; the app sends them to this service, which forwards them to Google Gemini. This service does not intentionally persist prompt contents, but Google processes requests under its Gemini API data terms; free-tier prompts may be used to improve products/reviewed. Do not use it for passwords, payment details, private messages, or sensitive information. Render and the AI provider are third parties. Google Gemini API has a free tier, but quotas and model availability can change; this bridge has no paid fallback. The Android app's direct free-provider fallbacks also receive the same conversation content when used.
