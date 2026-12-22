-- More to come (PROG-007, owner 2026-12-20): a finished show with a season or episode the catalog
-- lists and the user has not watched, or a manga still releasing, goes back to in progress.
-- `latest_season` is the highest regular season TMDB lists, episodes or not, so an announced
-- season with no episodes yet still counts. `status_checked_at` is the manga refresh queue: when
-- AniList was last asked for a manga's status and counts.

-- +goose Up
ALTER TABLE titles ADD COLUMN latest_season integer CHECK (latest_season >= 0);
ALTER TABLE titles ADD COLUMN status_checked_at timestamp with time zone;

-- +goose Down
ALTER TABLE titles DROP COLUMN status_checked_at;
ALTER TABLE titles DROP COLUMN latest_season;
