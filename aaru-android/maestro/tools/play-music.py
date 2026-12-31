#!/usr/bin/env python3
"""Plays music as a scrobbler would, and puts In Rainbows in the library, for listens.yaml.

Against a server on this machine that has the review account (REVIEW_EMAIL and REVIEW_CODE):
  python3 maestro/tools/play-music.py http://127.0.0.1:8080 reviewer@example.com 424242
The server needs MusicBrainz for the album. The three newest plays are minutes old, so each run adds them again.
"""

import json
import sys
import time
import urllib.request

server, email, code = sys.argv[1:]
HOUR, DAY = 3600, 86400


def call(method, path, body=None, authorization=None):
    data = json.dumps(body).encode() if body is not None else None
    asked = urllib.request.Request(server + path, data, {"Content-Type": "application/json"}, method=method)
    if authorization:
        asked.add_header("Authorization", authorization)
    with urllib.request.urlopen(asked, timeout=60) as answer:
        said = answer.read()
    return json.loads(said) if said else None


def play(at, artist, track, album, group=None):
    about = {"music_service_name": "Navidrome"}
    if group:
        about["release_group_mbid"] = group
    words = {"artist_name": artist, "track_name": track, "additional_info": about}
    if album:
        words["release_name"] = album
    return {"listened_at": int(at), "track_metadata": words}


call("POST", "/v1/auth/email/link", {"email": email})
user = "Bearer " + call("POST", "/v1/auth/email/verify", {"email": email, "code": code})["token"]
rainbows = "6e335887-60ba-38f0-95af-fae7774336bf"
album = {"mediaRef": {"type": "album", "ids": {"musicbrainz": rainbows}}, "status": "in_progress"}
print("in the library:", call("POST", "/v1/library/items", album, user)["title"]["title"])

music = call("POST", "/v1/agent/tokens", {"kind": "music", "name": "Walk"}, user)["secret"]
now = time.time()
midday = now - now % DAY - DAY + 12 * HOUR  # Yesterday, so that every play is in the past.
plays = [
    play(now - 600, "Radiohead", "Nude", "In Rainbows", rainbows),
    play(now - 900, "Lorde", "Royals", "Pure Heroine"),
    play(now - 1200, "Sigur Rós", "Hoppípolla", None),
]
# More than one page of fifty, over the weeks before.
plays += [play(midday - n * 10 * HOUR, "Radiohead", f"Track {n}", "In Rainbows", rainbows) for n in range(60)]
plays.append(play(midday - 400 * DAY, "Arcade Fire", "Wake Up", "Funeral"))
call("POST", "/listenbrainz/1/submit-listens", {"listen_type": "import", "payload": plays}, f"Token {music}")
print("played:", len(plays))
