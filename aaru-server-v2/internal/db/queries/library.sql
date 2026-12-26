-- PostgresLibraryStore*.swift: library items, episode ticks, the action journal and undo.
-- The entry reads (an item with its title and derived show progress) are dynamic and live in
-- internal/library/entries.go.

-- MARK: Item writes (run inside the library transaction)

-- name: LibraryLockedFields :one
-- Locks the user's item row and returns its fields. Another user's item is no row.
SELECT status, rating, notes, is_owned, finished_at, book_page, book_percent, manga_chapter, manga_volume,
    status_by_hand
FROM library_items
WHERE id = @id AND user_id = @user_id FOR UPDATE;

-- name: LibrarySetFields :exec
UPDATE library_items SET status = @status, rating = sqlc.narg(rating), notes = sqlc.narg(notes),
    is_owned = @is_owned, finished_at = sqlc.narg(finished_at), book_page = sqlc.narg(book_page),
    book_percent = sqlc.narg(book_percent), manga_chapter = sqlc.narg(manga_chapter),
    manga_volume = sqlc.narg(manga_volume),
    status_by_hand = COALESCE(sqlc.narg(status_by_hand)::boolean, status_by_hand),
    reopened_at = CASE WHEN status = @status THEN reopened_at END, updated_at = now()
WHERE id = @id;

-- name: LibraryInsertItem :batchexec
INSERT INTO library_items (id, user_id, title_id, status, is_owned, rating, notes, added_at,
    updated_at, finished_at, book_page, book_percent, manga_chapter, manga_volume, status_by_hand)
VALUES (@id, @user_id, @title_id, @status, @is_owned, sqlc.narg(rating), sqlc.narg(notes), @added_at,
    now(), sqlc.narg(finished_at), sqlc.narg(book_page), sqlc.narg(book_percent), sqlc.narg(manga_chapter),
    sqlc.narg(manga_volume), @status_by_hand);

-- name: LibraryClearTombstone :batchexec
DELETE FROM library_tombstones WHERE user_id = @user_id AND library_item_id = @library_item_id;

-- name: LibraryItemTitleAndAdded :one
SELECT title_id, added_at FROM library_items WHERE id = @id;

-- name: LibraryDeleteItem :exec
DELETE FROM library_items WHERE id = @id;

-- name: LibraryWriteTombstone :exec
INSERT INTO library_tombstones (user_id, library_item_id)
VALUES (@user_id, @library_item_id)
ON CONFLICT (user_id, library_item_id) DO UPDATE SET deleted_at = now();

-- name: LibraryInsertTicks :batchexec
-- Episode ticks in one statement. `known` is false for imports and restores (GAM-006a).
INSERT INTO episode_progress (id, library_item_id, season, episode, watched_at_known)
SELECT (@ids::uuid[])[i], @library_item_id, (@seasons::int[])[i], (@episodes::int[])[i], @known::boolean
FROM generate_subscripts(@seasons::int[], 1) AS i
ON CONFLICT (library_item_id, season, episode) DO NOTHING;

-- name: LibraryDeleteTicks :exec
DELETE FROM episode_progress ep
USING generate_subscripts(@seasons::int[], 1) AS i
WHERE ep.library_item_id = @library_item_id AND ep.season = (@seasons::int[])[i]
  AND ep.episode = (@episodes::int[])[i];

-- name: LibraryTouchItem :exec
UPDATE library_items SET updated_at = now() WHERE id = @id;

-- name: LibraryMarkUndatedTicks :exec
-- `now()` is the transaction's start, so it picks out exactly the rows this write made.
UPDATE episode_progress SET watched_at_known = false
WHERE library_item_id = ANY(@item_ids::uuid[]) AND watched_at = now();

-- name: LibraryWatchedKeys :many
SELECT season, episode FROM episode_progress WHERE library_item_id = @library_item_id;

-- name: LibraryWatchedKeysOf :many
SELECT library_item_id, season, episode FROM episode_progress
WHERE library_item_id = ANY(@item_ids::uuid[]);

-- MARK: Journal

-- name: LibraryJournal :one
INSERT INTO actions (id, user_id, actor, kind, summary, item_ids, inverse, undo_of, agent_token_id)
VALUES (@id, @user_id, @actor, @kind, @summary, @item_ids::uuid[], @inverse, sqlc.narg(undo_of),
    sqlc.narg(agent_token_id))
RETURNING created_at;

-- name: LibraryLockAction :one
SELECT summary, inverse, item_ids, undone_at FROM actions
WHERE id = @id AND user_id = @user_id FOR UPDATE;

-- name: LibraryMarkUndone :exec
UPDATE actions SET undone_at = now() WHERE id = @id;

-- name: LibraryActions :many
SELECT a.id, a.actor, a.kind, a.summary, a.item_ids, a.created_at, a.undone_at, a.undo_of,
       t.name AS agent_name
FROM actions a LEFT JOIN agent_tokens t ON t.id = a.agent_token_id
WHERE a.user_id = @user_id
ORDER BY a.created_at DESC, a.id DESC LIMIT @row_limit;

-- The clock actions.created_at is stamped by.
-- name: LibraryJournalClock :one
SELECT now()::pg_catalog.timestamptz AS now;

-- The user's newest action on an item since a time on the journal's clock.
-- name: LibraryLatestActionOnItem :one
SELECT id FROM actions
WHERE user_id = @user_id AND @item_id::uuid = ANY(item_ids) AND created_at >= @since::pg_catalog.timestamptz
ORDER BY created_at DESC, id DESC LIMIT 1;

-- MARK: Reads

-- name: LibraryTombstonesSince :many
SELECT library_item_id FROM library_tombstones
WHERE user_id = @user_id AND deleted_at > @since;

-- name: LibraryImportStates :many
SELECT id, title_id, status, rating, notes, is_owned, finished_at, book_page, book_percent, manga_chapter,
    manga_volume, status_by_hand
FROM library_items
WHERE user_id = @user_id AND title_id = ANY(@title_ids::uuid[]);

-- name: LibraryStatusByHand :many
SELECT status_by_hand FROM library_items WHERE id = @id;

-- name: LibraryMoreToCome :many
-- Items with more to come (PROG-007, narrowed to dated episodes by PROG-008, owner 2026-12-25), the
-- one statement of the rule: the reopen worker asks it for finished items, an import for the items
-- it may finish (so it never finishes one only to see it reopened). More to come is any of:
--   A. a regular episode the item has not ticked aired after it finished, since `since` (so an
--      old gap in an imported show never reopens it). With no known finish date it goes by
--      `since` alone; so does an item not finished yet, which an import would finish now;
--   B. a regular episode it has not ticked is dated after now;
--   C. a manga still releasing.
-- A season with no episodes yet, and an episode with no date, are not news: the show stays Watched
-- until the provider dates one.
-- `item_ids` narrows it to those items; null is every item in one of `statuses`.
SELECT li.id FROM library_items li
JOIN titles t ON t.id = li.title_id
WHERE li.status = ANY(sqlc.arg(statuses)::text[])
  AND (sqlc.narg(item_ids)::uuid[] IS NULL OR li.id = ANY(sqlc.narg(item_ids)::uuid[]))
  AND (
    (t.type = 'manga' AND t.status = 'returning')
    OR (t.type = 'show' AND EXISTS (
      SELECT 1 FROM show_episodes se
      WHERE se.title_id = t.id AND se.season > 0
        AND (
          se.airs_at > sqlc.arg(now)
          OR (se.airs_at > sqlc.arg(since) AND se.airs_at <= sqlc.arg(now)
              AND (li.finished_at IS NULL OR se.airs_at > li.finished_at)))
        AND NOT EXISTS (SELECT 1 FROM episode_progress ep WHERE ep.library_item_id = li.id
                        AND ep.season = se.season AND ep.episode = se.episode)))
  );

-- name: LibraryCaughtUp :many
-- Shows in progress with nothing left to watch and nothing coming (PROG-008), the mirror of
-- LibraryMoreToCome and the same rule as library.ShowContext.CaughtUp: every regular episode that
-- aired is ticked (by episode, not by count) and at least one has, none is dated after now, and the
-- show is over or its newest episode aired before `quiet_since` (a weekly show whose next date is
-- not listed yet is not over). `item_ids` narrows it to those items; null is everyone's.
SELECT li.id FROM library_items li
JOIN titles t ON t.id = li.title_id
WHERE li.status = 'in_progress' AND t.type = 'show'
  AND (sqlc.narg(item_ids)::uuid[] IS NULL OR li.id = ANY(sqlc.narg(item_ids)::uuid[]))
  AND EXISTS (
    SELECT 1 FROM show_episodes se
    WHERE se.title_id = t.id AND se.season > 0
      AND (se.airs_at <= sqlc.arg(now) OR (se.airs_at IS NULL AND t.status IN ('ended', 'canceled'))))
  AND NOT EXISTS (
    SELECT 1 FROM show_episodes se
    WHERE se.title_id = t.id AND se.season > 0
      AND (
        se.airs_at > sqlc.arg(now)
        OR (se.airs_at >= sqlc.arg(quiet_since) AND COALESCE(t.status, '') NOT IN ('ended', 'canceled'))
        OR ((se.airs_at IS NOT NULL OR t.status IN ('ended', 'canceled'))
            AND NOT EXISTS (SELECT 1 FROM episode_progress ep WHERE ep.library_item_id = li.id
                            AND ep.season = se.season AND ep.episode = se.episode))));

-- name: LibraryReopenLapsed :many
-- Shows a reopen moved to in progress whose reason is gone (PROG-008): nothing ticked since, and no
-- unticked regular episode that aired within ReopenWindow before the reopen or any time after, dated
-- ahead included. The provider withdrew a date, or the reopen was PROG-007's for a season with no
-- dated episode. They were Watched before it, so they go back, old gaps and all. A pass in the
-- worker and not a migration: while a release rolls out, the older version's worker reopens them.
SELECT li.id FROM library_items li
JOIN titles t ON t.id = li.title_id
WHERE li.status = 'in_progress' AND li.reopened_at IS NOT NULL AND t.type = 'show'
  AND NOT EXISTS (SELECT 1 FROM episode_progress ep
                  WHERE ep.library_item_id = li.id AND ep.watched_at > li.reopened_at)
  AND NOT EXISTS (
    SELECT 1 FROM show_episodes se
    WHERE se.title_id = t.id AND se.season > 0
      AND se.airs_at > li.reopened_at - make_interval(secs => sqlc.arg(window_seconds)::float8)
      AND NOT EXISTS (SELECT 1 FROM episode_progress ep WHERE ep.library_item_id = li.id
                      AND ep.season = se.season AND ep.episode = se.episode));

-- name: LibraryFinishCaughtUp :many
-- Moves these items, if still in progress, to finished (LibraryCaughtUp or
-- LibraryReopenLapsed chose them), on the day
-- their last episode was ticked in Aaru. When an import ticked it the day is unknown and stays
-- empty, so no Recap counts an old show as today's. Not a user's write: not journaled, status_by_hand kept.
UPDATE library_items li
SET status = 'finished', reopened_at = NULL, updated_at = sqlc.arg(now),
    finished_at = (SELECT CASE WHEN ep.watched_at_known THEN ep.watched_at END FROM episode_progress ep
                   WHERE ep.library_item_id = li.id AND ep.season > 0
                   ORDER BY ep.season DESC, ep.episode DESC LIMIT 1)
WHERE li.id = ANY(sqlc.arg(item_ids)::uuid[]) AND li.status = 'in_progress'
RETURNING li.id;

-- name: LibraryReopen :many
-- Moves these items, if still finished, back to in progress (LibraryMoreToCome chose them). Not a
-- user's write: not journaled, status_by_hand kept.
UPDATE library_items
SET status = 'in_progress', finished_at = NULL, reopened_at = sqlc.arg(now), updated_at = sqlc.arg(now)
WHERE id = ANY(sqlc.arg(item_ids)::uuid[]) AND status = 'finished'
RETURNING id;
