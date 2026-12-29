-- Public links to a roadmap (SHR-003). `shared_lists` is the copy a link shows: the list's name and
-- steps as they stood when it was made or last updated. It goes with the list, and so with the
-- account, and the link goes with it: the words are the person's own.
--
-- `titles.adult` is the provider's own mark (CAT-023), so a public page can leave a marked title out
-- without asking anyone. NULL is not known yet: the catalog refresher asks for the titles on
-- roadmaps. Books and albums have no such mark, and a new title is refused at the door when marked.

-- +goose Up
CREATE TABLE shared_lists (
    list_id uuid PRIMARY KEY REFERENCES lists(id) ON DELETE CASCADE,
    snapshot jsonb NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

ALTER TABLE shares ADD COLUMN shared_list_id uuid UNIQUE REFERENCES shared_lists(list_id) ON DELETE CASCADE;
ALTER TABLE shares DROP CONSTRAINT shares_check;
ALTER TABLE shares ADD CONSTRAINT shares_check CHECK (
    (kind = 'title') = (title_id IS NOT NULL)
    AND (kind = 'sport_event') = (sport_event_id IS NOT NULL)
    AND (kind = 'concert') = (concert_id IS NOT NULL)
    AND (kind = 'list') = (shared_list_id IS NOT NULL));
ALTER TABLE shares DROP CONSTRAINT shares_kind_check;
ALTER TABLE shares ADD CONSTRAINT shares_kind_check CHECK (kind IN ('title', 'sport_event', 'concert', 'list'));

ALTER TABLE titles ADD COLUMN adult boolean;
ALTER TABLE titles ADD COLUMN adult_attempted_at timestamp with time zone;
UPDATE titles SET adult = false WHERE type IN ('book', 'album');

-- +goose Down
ALTER TABLE titles DROP COLUMN adult_attempted_at;
ALTER TABLE titles DROP COLUMN adult;
DELETE FROM shares WHERE kind = 'list';
ALTER TABLE shares DROP CONSTRAINT shares_kind_check;
ALTER TABLE shares ADD CONSTRAINT shares_kind_check CHECK (kind IN ('title', 'sport_event', 'concert'));
ALTER TABLE shares DROP CONSTRAINT shares_check;
ALTER TABLE shares ADD CONSTRAINT shares_check CHECK (
    (kind = 'title') = (title_id IS NOT NULL)
    AND (kind = 'sport_event') = (sport_event_id IS NOT NULL)
    AND (kind = 'concert') = (concert_id IS NOT NULL));
ALTER TABLE shares DROP COLUMN shared_list_id;
DROP TABLE shared_lists;
