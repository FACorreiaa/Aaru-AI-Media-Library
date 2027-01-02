-- Spoiler-Shield (FLD-005, owner 2027-01-02): what a user asked not to be told, and what they then
-- chose to see. No row in `spoiler_shields` means everything is shown, so this changes nothing for
-- an account until it turns it on. An override is one show (by title id), team or league (by the
-- provider's id) set apart from the account's switches, with the name the server found for it. A
-- reveal is one match (by event id) or episode (`title id:season:number`) the user asked to see. A
-- show or an event that is gone leaves a row that matches nothing. A Live Activity token says
-- whether the app that sent it can show a match with its score hidden: one that cannot would draw
-- 0–0, so it is sent nothing while the match is hidden.

-- +goose Up
CREATE TABLE spoiler_shields (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    hide_scores boolean NOT NULL,
    hide_length boolean NOT NULL,
    hide_episodes boolean NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

CREATE TABLE spoiler_shield_overrides (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind text NOT NULL CHECK (kind IN ('show', 'team', 'league')),
    ref text NOT NULL CHECK (char_length(ref) BETWEEN 1 AND 40),
    name text NOT NULL CHECK (char_length(name) <= 300),
    hide boolean NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    PRIMARY KEY (user_id, kind, ref)
);

CREATE TABLE spoiler_reveals (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind text NOT NULL CHECK (kind IN ('match', 'episode')),
    ref text NOT NULL CHECK (char_length(ref) BETWEEN 1 AND 80),
    revealed_at timestamp with time zone NOT NULL,
    PRIMARY KEY (user_id, kind, ref)
);

ALTER TABLE live_activity_tokens ADD COLUMN shield boolean NOT NULL DEFAULT false;

-- +goose Down
ALTER TABLE live_activity_tokens DROP COLUMN shield;
DROP TABLE spoiler_reveals;
DROP TABLE spoiler_shield_overrides;
DROP TABLE spoiler_shields;
