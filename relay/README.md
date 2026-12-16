# Optional OpenAI relay

Install the `openai` Python package in a virtual environment. Set `OPENAI_API_KEY` only on the server, set `ASSISTANT_MODEL` to a Responses API model available on that account, and set `VOICE_GATE_TOKEN` to a random secret (for example, generate it with `openssl rand -hex 32`). Run `python3 relay/server.py`.

Put a TLS reverse proxy in front of loopback port 8000. Limit request size to 160,044 bytes and set a conservative per-client request limit. Use HTTPS with a trusted certificate. Disable logging for request bodies and Authorization headers. In the Android app, enter the HTTPS URL ending in /voice and its relay token, not your OpenAI API key. Accepted recordings and their transcripts go to the API provider; charges may apply. Keep forwarding off to avoid uploading audio. This reference relay is intentionally stateless and provides no access to personal accounts or tools.

API references: https://developers.openai.com/api/docs/guides/speech-to-text and https://developers.openai.com/api/reference/responses/create .
