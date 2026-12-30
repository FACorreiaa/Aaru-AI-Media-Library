#!/usr/bin/env python3
"""Asks for library changes as an outside agent would, for requests.yaml: four requests, the last first on Home.

Against a server on this machine that has the review account (REVIEW_EMAIL and REVIEW_CODE):
  python3 maestro/tools/ask-as-agent.py http://127.0.0.1:8080 reviewer@example.com 424242
Each adds two manga, so it waits for an answer. The first two share one: applying either puts the other out of date.
"""

import json
import sys
import urllib.request

server, email, code = sys.argv[1:]


def post(path, body, bearer=None):
    asked = urllib.request.Request(server + path, json.dumps(body).encode(), {"Content-Type": "application/json"})
    if bearer:
        asked.add_header("Authorization", f"Bearer {bearer}")
    with urllib.request.urlopen(asked, timeout=60) as answer:
        said = answer.read()
    return json.loads(said) if said else None


def ask(secret, *anilist):
    changes = [{"op": "add", "mediaRef": {"type": "manga", "ids": {"anilist": str(number)}}} for number in anilist]
    call = {"name": "apply_library_patch", "arguments": {"changes": changes}}
    said = post("/v1/mcp", {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": call}, secret)
    answer = json.loads(said["result"]["content"][0]["text"]) if not said["result"]["isError"] else sys.exit(said)
    print("waits for an answer:", answer["planId"])


post("/v1/auth/email/link", {"email": email})
session = post("/v1/auth/email/verify", {"email": email, "code": code})
token = post("/v1/agent/tokens", {"kind": "claude_code", "name": "Claude", "allowLibraryWrites": True}, session["token"])
for asked in ((30013, 30656), (30013, 30002), (30642, 30051), (30642, 30051)):
    ask(token["secret"], *asked)
