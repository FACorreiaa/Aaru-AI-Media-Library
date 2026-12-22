-- Rewatch when caught up (LIB-008, owner 2026-12-22): when Aaru last moved this finished item back
-- to in progress because more is to come (PROG-007). A show says it is caught up by its ticks; a
-- manga cannot, because AniList gives no chapter count while it releases, so this is how a reread
-- knows the manga was read once. Cleared when the status changes.

-- +goose Up
ALTER TABLE library_items ADD COLUMN reopened_at timestamp with time zone;

-- +goose Down
ALTER TABLE library_items DROP COLUMN reopened_at;
