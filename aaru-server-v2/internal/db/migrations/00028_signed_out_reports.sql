-- A shared roadmap's page is public (SHR-003), so someone signed out can report it: such a report has
-- no reporter.

-- +goose Up
ALTER TABLE social_reports ALTER COLUMN reporter_id DROP NOT NULL;

-- +goose Down
DELETE FROM social_reports WHERE reporter_id IS NULL;
ALTER TABLE social_reports ALTER COLUMN reporter_id SET NOT NULL;
