-- Sport pins (SPT-014, owner 2026-12-19): one match or card a user starred, by the provider's
-- event id, with a snapshot the server took when it was pinned (never the client's). `day` is
-- the event's UTC day, set even when the provider has no time, so every pin is pruned 7 days
-- after it. 50 a user, checked under the user-row lock the follows use. Needs 00022 first.

-- +goose Up
CREATE TABLE sport_event_pins (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_id text NOT NULL CHECK (char_length(event_id) BETWEEN 1 AND 40),
    name text NOT NULL CHECK (char_length(name) <= 300),
    sport text NOT NULL CHECK (char_length(sport) <= 100),
    league_id text CHECK (char_length(league_id) <= 40),
    league text CHECK (char_length(league) <= 300),
    has_sides boolean NOT NULL,
    starts_at timestamp with time zone,
    day date NOT NULL,
    created_at timestamp with time zone NOT NULL,
    PRIMARY KEY (user_id, event_id)
);
CREATE INDEX sport_event_pins_day ON sport_event_pins (day);
CREATE INDEX sport_event_pins_event ON sport_event_pins (event_id);

-- +goose Down
DROP TABLE sport_event_pins;
