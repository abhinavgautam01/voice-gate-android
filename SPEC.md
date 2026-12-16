# Voice Gate 0.1 specification

## Scope

Android arm64, Android 8+; a single local enrollable speaker and independent five-second foreground recordings. Offline by default. Optionally send accepted PCM WAV audio to a user-configured HTTPS relay for transcription and a text answer, optionally spoken with an offline English Android voice. Continuous listening, voice identification inside an existing ChatGPT call, unknown-speaker enrollment, external tool execution, and high-stakes authentication are out of scope.

## Local pipeline

1. Enrollment or deletion requires Android's device-credential confirmation. Enrollment takes three samples and rejects inconsistent embeddings. Only the normalized average is kept, encrypted under an Android Keystore AES-GCM key in the app's no-backup directory. Never export a sample, template or signing key.
2. AudioRecord provides 16 kHz mono PCM; reject missing input, low-energy segments, and clipped samples. Do not save the PCM. Clear arrays on the normal exit path; Java does not guarantee secure memory erasure.
3. Run sherpa-onnx's native speaker embeddings. Compare the full clip and its two halves to the local template. Each cosine score must be at least 0.70; enrollment similarity has a provisional 0.60 floor. Unknown, missing and malformed inputs fail closed. Thresholds are engineering defaults, not calibrated security guarantees.
4. While forwarding is off, no network request is made. With forwarding enabled, the same foreground capture must still be active, and the URL must be HTTPS. Use system certificate verification, 9/15-second connection/read limits, no redirects, and a bounded response. A relay must use its own token and rate limits. Do not accept sensitive instructions based on a voice match. A submitted clip cannot be recalled if the app is backgrounded after upload.

## Relay contract

POST to an explicit HTTPS URL. Authorization: Bearer with a user-controlled secret, Content-Type: audio/wav. Body: canonical 16-bit, mono, 16 kHz, five-second WAV, 160,044 bytes. HTTP 200 returns UTF-8 JSON: {"reply":"..."}. Non-200 is an error. The companion relay binds to loopback by default, leaving TLS and rate limits to the deployment owner. A client gate can be bypassed by a caller with the relay token, so the relay is explicitly not a privileged execution endpoint.

## Test plan

- Host: cosine decisions, malformed samples, low energy, boundary WAV structure; relay token/format rejection using synthetic audio, no paid API calls.
- Build: compilation, archive inspection, signature verification and alignment.
- On phone: enroll three varied samples; test enrolled/new utterances and a consenting guest; try silence, clipped input, noisy/mixed speech, recordings and synthesized speech; deny mic permission; verify cancellation on background and deletion across restart.
- Test no-network offline/rejected paths with network inspection before relying on them. Test a known HTTPS relay and failure cases separately; do not use real credentials or private recordings as fixtures.

## Open risks

False matches and false rejects occur, especially with replay, overlapping talk, noise, accents, or a different microphone. There is no liveness detection, calibrated error rate, trusted device attestation, server history, or continuous speaker separation. The prototype never authorizes account access or consequential actions.
