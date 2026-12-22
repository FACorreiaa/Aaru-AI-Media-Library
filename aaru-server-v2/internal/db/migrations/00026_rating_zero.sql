-- Ratings are 0–10 in half steps (LIB-009, owner 2026-12-22). 0 is a score; not rated is NULL.
-- Every rating stored so far is 1–10 already, so no row changes. Needs 00025 first.

-- +goose Up
ALTER TABLE library_items DROP CONSTRAINT library_items_rating_check;
ALTER TABLE library_items ADD CONSTRAINT library_items_rating_check
    CHECK (rating >= 0 AND rating <= 10 AND rating * 2 = floor(rating * 2));
ALTER TABLE board_posts DROP CONSTRAINT board_posts_rating_check;
ALTER TABLE board_posts ADD CONSTRAINT board_posts_rating_check
    CHECK (rating IS NULL OR (rating >= 0 AND rating <= 10));

-- +goose Down
UPDATE library_items SET rating = 1 WHERE rating < 1;
UPDATE board_posts SET rating = 1 WHERE rating < 1;
ALTER TABLE library_items DROP CONSTRAINT library_items_rating_check;
ALTER TABLE library_items ADD CONSTRAINT library_items_rating_check
    CHECK (rating >= 1 AND rating <= 10 AND rating * 2 = floor(rating * 2));
ALTER TABLE board_posts DROP CONSTRAINT board_posts_rating_check;
ALTER TABLE board_posts ADD CONSTRAINT board_posts_rating_check
    CHECK (rating IS NULL OR (rating >= 1 AND rating <= 10));
