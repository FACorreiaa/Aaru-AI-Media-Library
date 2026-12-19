-- Rewatch and reread runs (movies, TV shows, anime, books, manga).
-- `library_items.status` keeps its five values and `episode_progress` stays the canonical first
-- watch; each row in `library_runs` is a revisit (finished_at NULL while active, at most one active
-- run per library item). `library_run_episodes` stores episode ticks for show/anime rewatches.

-- +goose Up
CREATE TABLE library_runs (
    id uuid NOT NULL PRIMARY KEY,
    library_item_id uuid NOT NULL REFERENCES library_items(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    started_at timestamp with time zone NOT NULL DEFAULT now(),
    finished_at timestamp with time zone,
    finished_at_known boolean NOT NULL DEFAULT true,
    progress_page integer,
    progress_percent double precision,
    progress_chapter integer,
    progress_volume integer,
    notes text,
    source text NOT NULL DEFAULT 'live',
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT library_runs_progress_page_check CHECK ((progress_page >= 0)),
    CONSTRAINT library_runs_progress_percent_check CHECK (((progress_percent >= (0)::double precision) AND (progress_percent <= (100)::double precision))),
    CONSTRAINT library_runs_one_book_progress CHECK (((progress_page IS NULL) OR (progress_percent IS NULL))),
    CONSTRAINT library_runs_progress_chapter_check CHECK ((progress_chapter >= 0)),
    CONSTRAINT library_runs_progress_volume_check CHECK ((progress_volume >= 0)),
    CONSTRAINT library_runs_source_check CHECK ((source = ANY (ARRAY['live'::text, 'import'::text])))
);

-- At most one active (unfinished) rewatch/reread per library item.
CREATE UNIQUE INDEX library_runs_one_active
    ON library_runs (library_item_id)
    WHERE (finished_at IS NULL);

CREATE INDEX library_runs_item_started
    ON library_runs (library_item_id, started_at DESC, id DESC);

CREATE INDEX library_runs_user_finished
    ON library_runs (user_id, finished_at)
    WHERE (finished_at IS NOT NULL);

CREATE TABLE library_run_episodes (
    id uuid NOT NULL PRIMARY KEY,
    run_id uuid NOT NULL REFERENCES library_runs(id) ON DELETE CASCADE,
    season integer NOT NULL,
    episode integer NOT NULL,
    watched_at timestamp with time zone NOT NULL DEFAULT now(),
    watched_at_known boolean NOT NULL DEFAULT true,
    CONSTRAINT library_run_episodes_episode_check CHECK ((episode >= 1)),
    CONSTRAINT library_run_episodes_season_check CHECK ((season >= 0)),
    CONSTRAINT library_run_episodes_run_season_ep_key UNIQUE (run_id, season, episode)
);

CREATE INDEX library_run_episodes_run_watched
    ON library_run_episodes (run_id, watched_at);

-- +goose Down
DROP TABLE IF EXISTS library_run_episodes;
DROP TABLE IF EXISTS library_runs;
