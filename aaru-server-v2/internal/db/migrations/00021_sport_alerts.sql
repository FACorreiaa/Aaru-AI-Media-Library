-- Sports alerts and the match Live Activity (SPT-007…009, owner 2026-12-14).
-- `notification_settings.sports` is the one switch, off by default. `sport_event_states` is the
-- last score and status the alert worker saw for a match it watches (catalog data, no user):
-- what a new pass compares against. `sport_alerts_sent` claims each alert (and each match Live
-- Activity's start and end) for one user before it goes out, so it goes out once; pruned after
-- three days. A Live Activity token now says which activity it belongs to, and a match
-- activity's own token which match.

-- +goose Up
ALTER TABLE notification_settings ADD COLUMN sports boolean NOT NULL DEFAULT false;

ALTER TABLE live_activity_tokens ADD COLUMN activity text NOT NULL DEFAULT 'now_playing'
    CONSTRAINT live_activity_tokens_activity_check CHECK (activity IN ('now_playing', 'match'));
ALTER TABLE live_activity_tokens ADD COLUMN event_id text
    CONSTRAINT live_activity_tokens_event_id_check CHECK (char_length(event_id) <= 40);

CREATE TABLE sport_event_states (
    event_id text PRIMARY KEY CHECK (char_length(event_id) BETWEEN 1 AND 40),
    home_score integer,
    away_score integer,
    status text NOT NULL CHECK (char_length(status) <= 20),
    progress text CHECK (char_length(progress) <= 40),
    seen_at timestamp with time zone NOT NULL
);

CREATE TABLE sport_alerts_sent (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_id text NOT NULL CHECK (char_length(event_id) BETWEEN 1 AND 40),
    alert text NOT NULL CHECK (char_length(alert) BETWEEN 1 AND 300),
    sent_at timestamp with time zone NOT NULL,
    PRIMARY KEY (user_id, event_id, alert)
);
CREATE INDEX sport_alerts_sent_sent_at ON sport_alerts_sent (sent_at);

-- +goose Down
DROP TABLE sport_alerts_sent;
DROP TABLE sport_event_states;
ALTER TABLE live_activity_tokens DROP COLUMN event_id;
ALTER TABLE live_activity_tokens DROP COLUMN activity;
ALTER TABLE notification_settings DROP COLUMN sports;
