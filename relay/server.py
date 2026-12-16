"""Reference adapter. Bind on loopback behind a TLS and rate-limiting reverse proxy."""
import hmac
import io
import json
import os
import wave
from http.server import BaseHTTPRequestHandler, HTTPServer

WAV_LENGTH = 160044

def read_voice(raw):
    if len(raw) != WAV_LENGTH:
        return False
    try:
        with wave.open(io.BytesIO(raw)) as f:
            return (f.getnchannels(), f.getsampwidth(), f.getframerate(), f.getnframes(), f.getcomptype()) == (1, 2, 16000, 80000, "NONE") and len(f.readframes(80000)) == 160000
    except (wave.Error, EOFError):
        return False

def authorized(got, expected):
    return hmac.compare_digest(got.encode("utf-8"), ("Bearer " + expected).encode("utf-8"))

def reply_for(raw):
    from openai import OpenAI
    client = OpenAI(timeout=12, max_retries=0)
    transcript = client.audio.transcriptions.create(model=os.getenv("TRANSCRIPTION_MODEL", "gpt-4o-mini-transcribe"), file=("speech.wav", raw, "audio/wav")).text
    if not transcript.strip():
        return "I didn’t catch any speech."
    response = client.responses.create(model=os.environ["ASSISTANT_MODEL"], store=False, max_output_tokens=500, instructions="Answer briefly. Do not claim that voice recording verifies the speaker's identity. No tools are available.", input=transcript)
    return response.output_text.strip()[:8000] or "No answer returned."

class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def answer(self, code, payload):
        body = json.dumps(payload).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_POST(self):
        if self.path != "/voice":
            return self.answer(404, {"error": "not_found"})
        if not authorized(self.headers.get("Authorization", ""), self.server.token):
            return self.answer(401, {"error": "unauthorized"})
        if self.headers.get("Content-Type") != "audio/wav" or self.headers.get("Content-Length") != str(WAV_LENGTH):
            return self.answer(400, {"error": "invalid_audio"})
        self.connection.settimeout(8)
        try:
            raw = self.rfile.read(WAV_LENGTH)
            if not read_voice(raw):
                return self.answer(400, {"error": "invalid_audio"})
            answer = reply_for(raw)
        except Exception:
            return self.answer(502, {"error": "upstream_request_failed"})
        return self.answer(200, {"reply": answer})

def main():
    token = os.environ.get("VOICE_GATE_TOKEN", "")
    if len(token) < 32 or not os.environ.get("OPENAI_API_KEY") or not os.environ.get("ASSISTANT_MODEL"):
        raise SystemExit("Set VOICE_GATE_TOKEN (32+ random characters), OPENAI_API_KEY, and ASSISTANT_MODEL.")
    with HTTPServer(("127.0.0.1", int(os.getenv("PORT", "8000"))), Handler) as s:
        s.token = token
        s.serve_forever()

if __name__ == "__main__":
    main()
