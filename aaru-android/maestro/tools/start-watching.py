#!/usr/bin/env python3
"""Puts two anime in progress with nothing watched yet, for watching.yaml.

Against a server on this machine that has the review account (REVIEW_EMAIL and REVIEW_CODE):
  python3 maestro/tools/start-watching.py http://127.0.0.1:8080 reviewer@example.com 424242
Run it again before the flow is: it takes both out first, with what was ticked.
"""

import json
import sys
import urllib.request

server, email, code = sys.argv[1:]


def call(method, path, body=None, bearer=None):
    data = json.dumps(body).encode() if body is not None else None
    asked = urllib.request.Request(server + path, data, {"Content-Type": "application/json"}, method=method)
    if bearer:
        asked.add_header("Authorization", f"Bearer {bearer}")
    with urllib.request.urlopen(asked, timeout=60) as answer:
        said = answer.read()
    return json.loads(said) if said else None


call("POST", "/v1/auth/email/link", {"email": email})
token = call("POST", "/v1/auth/email/verify", {"email": email, "code": code})["token"]
wanted = {"154587": "Frieren", "20605": "Tokyo Ghoul"}
for item in call("GET", "/v1/library/sync", bearer=token)["items"]:
    if item["title"]["ids"].get("anilist") in wanted:
        call("DELETE", f"/v1/library/items/{item['id']}", bearer=token)
for number, name in wanted.items():
    show = {"mediaRef": {"type": "show", "ids": {"anilist": number}}, "status": "in_progress"}
    call("POST", "/v1/library/items", show, token)
    print("in progress:", name)
