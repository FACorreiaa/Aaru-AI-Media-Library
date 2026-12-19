-- Rewatch and reread runs (library_runs, library_run_episodes).

-- name: RunInsert :exec
INSERT INTO library_runs (
    id, library_item_id, user_id, started_at, finished_at, finished_at_known,
    progress_page, progress_percent, progress_chapter, progress_volume, notes, source, updated_at
)
VALUES (
    @id, @library_item_id, @user_id, @started_at, sqlc.narg(finished_at), @finished_at_known,
    sqlc.narg(progress_page), sqlc.narg(progress_percent), sqlc.narg(progress_chapter),
    sqlc.narg(progress_volume), sqlc.narg(notes), @source, now()
);

-- name: RunLock :one
SELECT id, library_item_id, started_at, finished_at, finished_at_known,
    progress_page, progress_percent, progress_chapter, progress_volume, notes, source
FROM library_runs
WHERE id = @id AND user_id = @user_id FOR UPDATE;

-- name: RunSetFields :exec
UPDATE library_runs SET
    finished_at = sqlc.narg(finished_at),
    finished_at_known = @finished_at_known,
    progress_page = sqlc.narg(progress_page),
    progress_percent = sqlc.narg(progress_percent),
    progress_chapter = sqlc.narg(progress_chapter),
    progress_volume = sqlc.narg(progress_volume),
    notes = sqlc.narg(notes),
    updated_at = now()
WHERE id = @id AND user_id = @user_id;

-- name: RunDelete :exec
DELETE FROM library_runs WHERE id = @id AND user_id = @user_id;

-- name: RunInsertTicks :batchexec
INSERT INTO library_run_episodes (id, run_id, season, episode, watched_at_known)
SELECT (@ids::uuid[])[i], @run_id, (@seasons::int[])[i], (@episodes::int[])[i], @known::boolean
FROM generate_subscripts(@seasons::int[], 1) AS i
ON CONFLICT (run_id, season, episode) DO NOTHING;

-- name: RunDeleteTicks :exec
DELETE FROM library_run_episodes re
USING generate_subscripts(@seasons::int[], 1) AS i
WHERE re.run_id = @run_id AND re.season = (@seasons::int[])[i]
  AND re.episode = (@episodes::int[])[i];

-- name: RunMarkUndatedTicks :exec
UPDATE library_run_episodes SET watched_at_known = false
WHERE run_id = @run_id AND watched_at = now();

-- name: RunTouch :exec
UPDATE library_runs SET updated_at = now() WHERE id = @id AND user_id = @user_id;

-- name: RunWatchedKeys :many
SELECT season, episode FROM library_run_episodes
WHERE run_id = @run_id
ORDER BY season, episode;

-- name: RunWatchedKeysOf :many
SELECT run_id, season, episode FROM library_run_episodes
WHERE run_id = ANY(@run_ids::uuid[])
ORDER BY run_id, season, episode;

-- name: RunsByItem :many
SELECT id, library_item_id, started_at, finished_at, finished_at_known,
    progress_page, progress_percent, progress_chapter, progress_volume, notes, source
FROM library_runs
WHERE library_item_id = @library_item_id AND user_id = @user_id
ORDER BY started_at DESC, id DESC;

-- name: RunActiveByItem :many
SELECT id, library_item_id, started_at, finished_at, finished_at_known,
    progress_page, progress_percent, progress_chapter, progress_volume, notes, source
FROM library_runs
WHERE library_item_id = @library_item_id AND user_id = @user_id AND finished_at IS NULL
LIMIT 1;

-- name: RunSeasonComplete :one
SELECT count(*)::int AS aired, (count(*) FILTER (WHERE re.id IS NULL))::int AS missing
FROM show_episodes se JOIN titles t ON t.id = se.title_id
LEFT JOIN library_run_episodes re ON re.run_id = sqlc.arg(run_id)
    AND re.season = se.season AND re.episode = se.episode
WHERE se.title_id = sqlc.arg(title_id) AND se.season = sqlc.arg(season)
  AND (se.airs_at <= now() OR (se.airs_at IS NULL AND t.status IN ('ended', 'canceled')));

-- name: RunShowAllAiredComplete :one
SELECT count(*)::int AS aired, (count(*) FILTER (WHERE re.id IS NULL))::int AS missing
FROM show_episodes se JOIN titles t ON t.id = se.title_id
LEFT JOIN library_run_episodes re ON re.run_id = sqlc.arg(run_id)
    AND re.season = se.season AND re.episode = se.episode
WHERE se.title_id = sqlc.arg(title_id) AND se.season > 0
  AND (se.airs_at <= now() OR (se.airs_at IS NULL AND t.status IN ('ended', 'canceled')));
