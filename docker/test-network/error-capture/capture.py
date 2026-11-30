"""A fake Sentry endpoint for the error reporting test (docs/error-reporting.md).

Accepts every Sentry envelope request (POST /api/<project>/envelope/), un-gzips the body and
appends it as one JSON line ({"path": ..., "body": ...}) to /captures/envelopes.jsonl and the raw
envelope lines to /captures/envelopes.raw, so a test can check what surf-core sent. Answers 200
like Sentry/GlitchTip do.
"""
import gzip
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

OUT = os.environ.get("CAPTURE_FILE", "/captures/envelopes.jsonl")
RAW = os.path.join(os.path.dirname(OUT), "envelopes.raw")


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length)
        if self.headers.get("Content-Encoding") == "gzip":
            raw = gzip.decompress(raw)
        body = raw.decode("utf-8", "replace")
        with open(OUT, "a", encoding="utf-8") as out:
            out.write(json.dumps({"path": self.path, "body": body}) + "\n")
        # The raw envelope too: one JSON document per line, so the event (with its tags and
        # exception) is one greppable line.
        with open(RAW, "a", encoding="utf-8") as raw_out:
            raw_out.write(body.rstrip("\n") + "\n")
        print(f"captured {self.path} ({len(body)} bytes)", flush=True)
        answer = b'{"id":"captured"}'
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(answer)))
        self.end_headers()
        self.wfile.write(answer)

    def log_message(self, *args):
        pass


if __name__ == "__main__":
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    ThreadingHTTPServer(("0.0.0.0", 8000), Handler).serve_forever()
