-- SHR-002 share links (PostgresShareStore.swift): `shares`, one row per link.

-- name: ShareCreate :exec
INSERT INTO shares (code, sender_id, kind, title_id, sport_event_id, concert_id, note, created_at)
VALUES ($1, $2, $3, $4, $5, $6, $7, $8);

-- name: ShareByCode :one
SELECT code, sender_id, kind, title_id, sport_event_id, concert_id, note, created_at, shared_list_id
FROM shares WHERE code = $1;

-- name: ShareExisting :one
-- The sender's newest link to this target with exactly this note (nil matches nil).
SELECT code, sender_id, kind, title_id, sport_event_id, concert_id, note, created_at, shared_list_id FROM shares
WHERE sender_id = sqlc.arg(sender_id)::uuid AND kind = sqlc.arg(kind)::text
  AND title_id IS NOT DISTINCT FROM sqlc.narg(title_id)::uuid
  AND sport_event_id IS NOT DISTINCT FROM sqlc.narg(sport_event_id)::text
  AND concert_id IS NOT DISTINCT FROM sqlc.narg(concert_id)::text
  AND note IS NOT DISTINCT FROM sqlc.narg(note)::text
ORDER BY created_at DESC LIMIT 1;

-- MARK: Roadmap links (SHR-003)

-- name: SharedListPut :exec
INSERT INTO shared_lists (list_id, snapshot, updated_at) VALUES (@list_id, @snapshot, @updated_at)
ON CONFLICT (list_id) DO UPDATE SET snapshot = EXCLUDED.snapshot, updated_at = EXCLUDED.updated_at;

-- name: SharedListLink :execrows
-- One link per list: a list that has one keeps it. A taken code changes nothing either, and the
-- caller tries another.
INSERT INTO shares (code, sender_id, kind, shared_list_id, created_at)
VALUES (@code, @sender_id::uuid, 'list', @list_id::uuid, @created_at)
ON CONFLICT DO NOTHING;

-- name: SharedListByList :one
SELECT s.code, l.snapshot, l.updated_at FROM shared_lists l
JOIN shares s ON s.shared_list_id = l.list_id
WHERE l.list_id = @list_id;

-- name: SharedListSnapshot :one
SELECT snapshot FROM shared_lists WHERE list_id = @list_id;

-- name: SharedListDelete :exec
DELETE FROM shared_lists sl USING lists l
WHERE sl.list_id = @list_id AND l.id = sl.list_id AND l.user_id = @user_id;

-- name: ShareViewerSince :one
SELECT created_at FROM users WHERE id = $1;
