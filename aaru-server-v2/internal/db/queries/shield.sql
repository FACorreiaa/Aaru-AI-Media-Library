-- FLD-005: Spoiler-Shield's switches, overrides and reveals.

-- Every user asked for that has a shield at all: one with no row has everything shown. The alert
-- worker asks for many at once.
-- name: SpoilerShields :many
SELECT user_id, hide_scores, hide_length, hide_episodes FROM spoiler_shields
WHERE user_id = ANY(sqlc.arg(users)::uuid[]);

-- name: SpoilerOverrides :many
SELECT user_id, kind, ref, name, hide FROM spoiler_shield_overrides
WHERE user_id = ANY(sqlc.arg(users)::uuid[])
ORDER BY user_id, kind, lower(name), ref;

-- name: SpoilerReveals :many
SELECT user_id, kind, ref, revealed_at FROM spoiler_reveals
WHERE user_id = ANY(sqlc.arg(users)::uuid[])
ORDER BY user_id, revealed_at, kind, ref;

-- name: SaveSpoilerShield :exec
INSERT INTO spoiler_shields (user_id, hide_scores, hide_length, hide_episodes, updated_at)
VALUES (sqlc.arg(user_id), sqlc.arg(hide_scores), sqlc.arg(hide_length), sqlc.arg(hide_episodes),
    sqlc.arg(updated_at))
ON CONFLICT (user_id) DO UPDATE SET hide_scores = EXCLUDED.hide_scores,
    hide_length = EXCLUDED.hide_length, hide_episodes = EXCLUDED.hide_episodes,
    updated_at = EXCLUDED.updated_at;

-- One writer per user at a time, so two overrides racing at the limit cannot both pass.
-- name: LockUserForSpoilerOverride :exec
SELECT 1 FROM users WHERE id = $1 FOR UPDATE;

-- name: SpoilerOverrideCounts :one
SELECT count(*)::int AS count,
    (count(*) FILTER (WHERE kind = sqlc.arg(kind) AND ref = sqlc.arg(ref)))::int AS existing
FROM spoiler_shield_overrides WHERE user_id = sqlc.arg(user_id);

-- name: SaveSpoilerOverride :exec
INSERT INTO spoiler_shield_overrides (user_id, kind, ref, name, hide, updated_at)
VALUES (sqlc.arg(user_id), sqlc.arg(kind), sqlc.arg(ref), sqlc.arg(name), sqlc.arg(hide),
    sqlc.arg(updated_at))
ON CONFLICT (user_id, kind, ref) DO UPDATE SET name = EXCLUDED.name, hide = EXCLUDED.hide,
    updated_at = EXCLUDED.updated_at;

-- name: DeleteSpoilerOverride :exec
DELETE FROM spoiler_shield_overrides WHERE user_id = $1 AND kind = $2 AND ref = $3;

-- name: SaveSpoilerReveal :exec
INSERT INTO spoiler_reveals (user_id, kind, ref, revealed_at)
VALUES (sqlc.arg(user_id), sqlc.arg(kind), sqlc.arg(ref), sqlc.arg(revealed_at))
ON CONFLICT DO NOTHING;

-- The episodes of one title the user has ticked: those are never hidden.
-- name: SpoilerWatchedEpisodes :many
SELECT ep.season, ep.episode FROM episode_progress ep
JOIN library_items li ON li.id = ep.library_item_id
WHERE li.user_id = sqlc.arg(user_id) AND li.title_id = sqlc.arg(title_id);

-- A finished title has nothing left to spoil, ticked or not: an import can finish a show without one.
-- name: SpoilerTitleFinished :one
SELECT EXISTS (SELECT 1 FROM library_items
    WHERE user_id = sqlc.arg(user_id) AND title_id = sqlc.arg(title_id) AND status = 'finished')::boolean AS finished;

-- The shows behind a provider's ids, so that an override or a reveal is found for a show on a public row.
-- name: SpoilerShowsByTMDB :many
SELECT id, tmdb FROM titles WHERE type = 'show' AND tmdb = ANY(sqlc.arg(tmdb)::text[]);
