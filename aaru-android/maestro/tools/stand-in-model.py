#!/usr/bin/env python3
"""A stand-in for the model on this machine, for capture.yaml: whatever it is sent, it names two titles.

Run it, and start the server with ANTHROPIC_BASE_URL=http://127.0.0.1:8091 and any ANTHROPIC_API_KEY.
Give it another port if that one is taken. It prints what each call held, so nothing of a test goes to a real provider.
"""

import json
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer

TITLES = [
    {"title": "Berserk", "type": "manga", "year": 1989},
    {"title": "Zzqx Nonesuch Vvk", "type": "manga"},
]
ANSWER = json.dumps(
    {
        "content": [{"type": "tool_use", "id": "t1", "name": "report_titles", "input": {"titles": TITLES}}],
        "stop_reason": "tool_use",
        "usage": {"input_tokens": 10, "output_tokens": 4},
    }
).encode()


class Model(BaseHTTPRequestHandler):
    def do_POST(self):
        asked = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        content = asked["messages"][0]["content"]
        print([part["type"] for part in content] if isinstance(content, list) else ["text"], flush=True)
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(ANSWER)))
        self.end_headers()
        self.wfile.write(ANSWER)

    def log_message(self, *args):
        pass


HTTPServer(("127.0.0.1", int(sys.argv[1]) if len(sys.argv) > 1 else 8091), Model).serve_forever()
