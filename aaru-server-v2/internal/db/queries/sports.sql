-- PostgresSportsStore.swift: follows and the "Where to watch" country (SPT-001).

-- name: SportFollows :many
SELECT kind, provider_id, name, sport, badge_url, country, league_id, team_id, team_name, created_at
FROM sport_follows WHERE user_id = $1
ORDER BY created_at, kind, provider_id;

-- One writer per user at a time, so two follows racing at the limit cannot both pass.
-- name: LockUserForSportFollow :exec
SELECT 1 FROM users WHERE id = $1 FOR UPDATE;

-- name: SportFollowCounts :one
SELECT count(*)::int AS count,
    (count(*) FILTER (WHERE kind = sqlc.arg(kind) AND provider_id = sqlc.arg(provider_id)))::int AS existing
FROM sport_follows WHERE user_id = sqlc.arg(user_id);

-- name: UpsertSportFollow :exec
INSERT INTO sport_follows (user_id, kind, provider_id, name, sport, badge_url, country, league_id,
    team_id, team_name, created_at)
VALUES (sqlc.arg(user_id), sqlc.arg(kind), sqlc.arg(provider_id), sqlc.arg(name), sqlc.arg(sport),
    sqlc.narg(badge_url), sqlc.narg(country), sqlc.narg(league_id), sqlc.narg(team_id), sqlc.narg(team_name),
    sqlc.arg(created_at))
ON CONFLICT (user_id, kind, provider_id) DO UPDATE SET name = EXCLUDED.name, sport = EXCLUDED.sport,
    badge_url = EXCLUDED.badge_url, country = EXCLUDED.country, league_id = EXCLUDED.league_id,
    team_id = EXCLUDED.team_id, team_name = EXCLUDED.team_name;

-- name: DeleteSportFollow :exec
DELETE FROM sport_follows WHERE user_id = $1 AND kind = $2 AND provider_id = $3;

-- name: SportWatchCountry :one
SELECT watch_country_code FROM sport_settings WHERE user_id = $1;

-- name: SaveSportWatchCountry :exec
INSERT INTO sport_settings (user_id, watch_country_code, updated_at)
VALUES (sqlc.arg(user_id), sqlc.narg(watch_country_code), sqlc.arg(updated_at))
ON CONFLICT (user_id) DO UPDATE SET watch_country_code = EXCLUDED.watch_country_code,
    updated_at = EXCLUDED.updated_at;

-- SPT-007…009 · the alert worker.

-- Every follow of a user with sports alerts on that can alert: teams, players, and leagues of
-- sports without sides (a card's promotion). A league follow of a team sport alerts nothing.
-- name: SportAlertFollows :many
SELECT sf.user_id, sf.kind, sf.provider_id, sf.name, sf.sport, sf.league_id, sf.team_id
FROM sport_follows sf
JOIN notification_settings ns ON ns.user_id = sf.user_id AND ns.sports
ORDER BY sf.user_id, sf.created_at;

-- name: SportEventStates :many
SELECT event_id, home_score, away_score, status, progress, seen_at FROM sport_event_states;

-- name: SaveSportEventState :exec
INSERT INTO sport_event_states (event_id, home_score, away_score, status, progress, seen_at)
VALUES (sqlc.arg(event_id), sqlc.narg(home_score), sqlc.narg(away_score), sqlc.arg(status),
    sqlc.narg(progress), sqlc.arg(seen_at))
ON CONFLICT (event_id) DO UPDATE SET home_score = EXCLUDED.home_score, away_score = EXCLUDED.away_score,
    status = EXCLUDED.status, progress = EXCLUDED.progress, seen_at = EXCLUDED.seen_at;

-- name: DeleteSportEventState :exec
DELETE FROM sport_event_states WHERE event_id = $1;

-- Claims one alert for one user; no row back means it was sent already.
-- name: ClaimSportAlert :many
INSERT INTO sport_alerts_sent (user_id, event_id, alert, sent_at)
VALUES (sqlc.arg(user_id), sqlc.arg(event_id), sqlc.arg(alert), sqlc.arg(sent_at))
ON CONFLICT DO NOTHING
RETURNING alert;

-- name: SportAlertSent :one
SELECT EXISTS (SELECT 1 FROM sport_alerts_sent
    WHERE user_id = sqlc.arg(user_id) AND event_id = sqlc.arg(event_id) AND alert = sqlc.arg(alert))::bool;

-- The matches whose Live Activity a user has running: started and not ended.
-- name: RunningMatchActivities :many
SELECT s.event_id FROM sport_alerts_sent s
WHERE s.user_id = $1 AND s.alert = 'activity:start'
  AND NOT EXISTS (SELECT 1 FROM sport_alerts_sent e
      WHERE e.user_id = s.user_id AND e.event_id = s.event_id AND e.alert = 'activity:end');

-- name: PruneSportAlerts :exec
DELETE FROM sport_alerts_sent WHERE sent_at < sqlc.arg(before);

-- name: PruneSportEventStates :exec
DELETE FROM sport_event_states WHERE seen_at < sqlc.arg(before);

-- name: MatchActivityTokens :many
-- A user's push-to-start token for the match activity (kind start), or one match's own (update).
SELECT token, kind, environment, topic, shield FROM live_activity_tokens
WHERE user_id = sqlc.arg(user_id)::uuid AND activity = 'match' AND kind = sqlc.arg(kind)::text
  AND (sqlc.arg(kind)::text = 'start' OR event_id = sqlc.arg(event_id)::text);

-- SPT-014 · pins.

-- name: SportPins :many
SELECT event_id, name, sport, league_id, league, has_sides, starts_at, day, created_at
FROM sport_event_pins WHERE user_id = $1
ORDER BY day, starts_at NULLS LAST, event_id;

-- name: SportPinCounts :one
SELECT count(*)::int AS count,
    (count(*) FILTER (WHERE event_id = sqlc.arg(event_id)))::int AS existing
FROM sport_event_pins WHERE user_id = sqlc.arg(user_id);

-- name: UpsertSportPin :exec
INSERT INTO sport_event_pins (user_id, event_id, name, sport, league_id, league, has_sides,
    starts_at, day, created_at)
VALUES (sqlc.arg(user_id), sqlc.arg(event_id), sqlc.arg(name), sqlc.arg(sport), sqlc.narg(league_id),
    sqlc.narg(league), sqlc.arg(has_sides), sqlc.narg(starts_at), sqlc.arg(day), sqlc.arg(created_at))
ON CONFLICT (user_id, event_id) DO UPDATE SET name = EXCLUDED.name, sport = EXCLUDED.sport,
    league_id = EXCLUDED.league_id, league = EXCLUDED.league, has_sides = EXCLUDED.has_sides,
    starts_at = EXCLUDED.starts_at, day = EXCLUDED.day;

-- name: DeleteSportPin :exec
DELETE FROM sport_event_pins WHERE user_id = $1 AND event_id = $2;

-- Pins 7 days past their day go (SPT-014); the alert worker calls it each pass.
-- name: PruneSportPins :exec
DELETE FROM sport_event_pins WHERE day < sqlc.arg(before)::date;

-- Every pin of a user with sports alerts on, from a few days back (SPT-015).
-- name: SportAlertPins :many
SELECT p.user_id, p.event_id, p.league_id, p.has_sides, p.starts_at, p.day
FROM sport_event_pins p
JOIN notification_settings ns ON ns.user_id = p.user_id AND ns.sports
WHERE p.day >= sqlc.arg(since)::date
ORDER BY p.user_id, p.event_id;
