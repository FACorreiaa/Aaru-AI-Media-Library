package sports

import (
	"aaru-go-api/internal/db/sqlc"
	"aaru-go-api/internal/push"
	"aaru-go-api/internal/testdb"
	"context"
	"encoding/json"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// alertListing is a sports provider whose live feed, events and days the test sets. Test-only.
type alertListing struct {
	mu     sync.Mutex
	feed   []Event
	events map[string]Event
	days   map[string][]Event
}

func (l *alertListing) setFeed(events ...Event) { l.mu.Lock(); l.feed = events; l.mu.Unlock() }

func (l *alertListing) Search(context.Context, EntityKind, string) ([]Entity, error) { return nil, nil }

func (l *alertListing) Lookup(context.Context, EntityKind, string) (*Entity, error) { return nil, nil }

func (l *alertListing) Schedule(context.Context, ScheduleDirection, EntityKind, string) ([]Event, error) {
	return nil, nil
}

func (l *alertListing) Events(_ context.Context, day, leagueID string) ([]Event, error) {
	l.mu.Lock()
	defer l.mu.Unlock()
	return l.days[leagueID+":"+day], nil
}

func (l *alertListing) Event(_ context.Context, id string) (*Event, error) {
	l.mu.Lock()
	defer l.mu.Unlock()
	if e, ok := l.events[id]; ok {
		return &e, nil
	}
	return nil, nil
}

func (l *alertListing) Live(context.Context) ([]Event, error) {
	l.mu.Lock()
	defer l.mu.Unlock()
	return append([]Event(nil), l.feed...), nil
}

func (l *alertListing) Broadcasts(context.Context, string) ([]Broadcast, error) { return nil, nil }

func (l *alertListing) Standings(context.Context, string) (Table, error) { return Table{}, nil }

// recorder stands in for APNs: alerts and Live Activity pushes, by device token.
type recorder struct {
	mu         sync.Mutex
	alerts     []push.Message
	activities []struct {
		p push.LiveActivityPush
		t push.LiveActivityToken
	}
}

func (r *recorder) Send(_ context.Context, m push.Message, _ push.Device) (push.Outcome, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.alerts = append(r.alerts, m)
	return push.Sent, nil
}

func (r *recorder) SendLiveActivity(_ context.Context, p push.LiveActivityPush, t push.LiveActivityToken) (push.Outcome, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.activities = append(r.activities, struct {
		p push.LiveActivityPush
		t push.LiveActivityToken
	}{p, t})
	return push.Sent, nil
}

func (r *recorder) bodies() []string {
	r.mu.Lock()
	defer r.mu.Unlock()
	out := []string{}
	for _, m := range r.alerts {
		out = append(out, m.Title+" | "+m.Body)
	}
	return out
}

type alertEnv struct {
	t       *testing.T
	ctx     context.Context
	q       *sqlc.Queries
	exec    func(sql string, args ...any)
	listing *alertListing
	rec     *recorder
	alerts  *Alerts
	clock   time.Time
}

func newAlertEnv(t *testing.T) *alertEnv {
	t.Helper()
	pool := testdb.New(t)
	ctx := context.Background()
	e := &alertEnv{
		t: t, ctx: ctx, q: sqlc.New(pool), rec: &recorder{},
		listing: &alertListing{events: map[string]Event{}, days: map[string][]Event{}},
		clock:   time.Date(2026, 12, 13, 15, 0, 0, 0, time.UTC),
	}
	e.exec = func(sql string, args ...any) {
		_, err := pool.Exec(ctx, sql, args...)
		require.NoError(t, err)
	}
	svc := NewService(&Store{Q: e.q, Pool: pool}, e.listing)
	svc.Now = func() time.Time { return e.clock }
	e.alerts = &Alerts{
		Service: svc, Q: e.q, Push: &push.UserPush{Q: e.q, APNs: e.rec}, Activities: e.rec,
		Now: func() time.Time { return e.clock },
	}
	return e
}

// user is someone with a device, sports alerts on or off, following these entities.
func (e *alertEnv) user(alertsOn bool, follows ...Entity) uuid.UUID {
	id := uuid.New()
	e.exec(`INSERT INTO users (id) VALUES ($1)`, id)
	e.exec(`INSERT INTO apns_devices (token, user_id, environment, topic, updated_at) VALUES ($1, $2, 'production', 'com.fernandocorreia.aaru', now())`,
		strings.Repeat("a", 32)+id.String()[:8], id)
	e.exec(`INSERT INTO notification_settings (user_id, sports) VALUES ($1, $2)`, id, alertsOn)
	for i, f := range follows {
		e.exec(`INSERT INTO sport_follows (user_id, kind, provider_id, name, sport, league_id, team_id, created_at)
			VALUES ($1, $2, $3, $4, $5, $6, $7, $8)`, id, string(f.Kind), f.ID, f.Name, f.Sport, f.LeagueID, f.TeamID,
			e.clock.Add(time.Duration(i)*time.Second))
	}
	return id
}

func (e *alertEnv) pass() {
	e.t.Helper()
	_, err := e.alerts.RunOnce(e.ctx)
	require.NoError(e.t, err)
	e.clock = e.clock.Add(AlertInterval + time.Second)
}

func ptr[T any](v T) *T { return &v }

var (
	arsenal = Entity{Kind: KindTeam, ID: "133604", Name: "Arsenal", Sport: "Soccer", LeagueID: ptr("4328")}
	premier = Entity{Kind: KindLeague, ID: "4328", Name: "English Premier League", Sport: "Soccer"}
	ufc     = Entity{Kind: KindLeague, ID: "4443", Name: "UFC", Sport: "Fighting"}
	lopes   = Entity{Kind: KindPlayer, ID: "34100001", Name: "Diego Lopes", Sport: "Fighting", LeagueID: ptr("4443")}
)

func match(id string, home, away int, status EventStatus, progress string) Event {
	e := Event{
		ID: id, Sport: "Soccer", Name: "Arsenal vs Chelsea", LeagueID: ptr("4328"), League: ptr("Premier League"),
		Home: &Side{ID: ptr("133604"), Name: "Arsenal", Score: ptr(home)},
		Away: &Side{ID: ptr("133610"), Name: "Chelsea", Score: ptr(away)},
		Day:  "2026-12-13", Status: status,
	}
	if progress != "" {
		e.Progress = ptr(progress)
	}
	return e
}

func TestMatchAlertsKickOffGoalsAndFullTimeOnce(t *testing.T) {
	e := newAlertEnv(t)
	e.user(true, arsenal)
	e.user(true, premier) // a league follow alone sends nothing
	e.user(false, arsenal)

	e.listing.setFeed(match("900", 0, 0, StatusLive, "1"))
	e.pass()
	e.pass() // nothing new
	e.listing.setFeed(match("900", 1, 0, StatusLive, "23"))
	e.pass()
	e.pass()
	e.listing.setFeed(match("900", 1, 1, StatusLive, "30"))
	e.pass()
	e.listing.setFeed(match("900", 1, 0, StatusLive, "32")) // ruled out
	e.pass()
	e.listing.setFeed(match("900", 1, 1, StatusLive, "67")) // the same score again, a new goal
	e.pass()
	// The feed drops the match; its event says full time.
	e.listing.setFeed()
	e.listing.mu.Lock()
	e.listing.events["900"] = match("900", 1, 1, StatusFinished, "")
	e.listing.mu.Unlock()
	e.pass()
	e.pass()

	assert.Equal(t, []string{
		"Arsenal v Chelsea | Kick-off · Premier League",
		"Arsenal 1–0 Chelsea | Goal for Arsenal · 23′",
		"Arsenal 1–1 Chelsea | Goal for Chelsea · 30′",
		"Arsenal 1–1 Chelsea | Goal for Chelsea · 67′",
		"Arsenal 1–1 Chelsea | Full time · Premier League",
	}, e.rec.bodies())
	assert.Equal(t, "900", e.rec.alerts[0].Payload["sportEventId"], "a tap opens the match")
}

func TestAMatchAlreadyUnderWayAnnouncesOnlyWhatComesNext(t *testing.T) {
	e := newAlertEnv(t)
	e.user(true, arsenal)
	e.listing.setFeed(match("901", 2, 0, StatusLive, "55"))
	e.pass()
	e.listing.setFeed(match("901", 3, 0, StatusLive, "60"))
	e.pass()
	assert.Equal(t, []string{"Arsenal 3–0 Chelsea | Goal for Arsenal · 60′"}, e.rec.bodies())
}

func TestBasketballScoresAreNotAlerts(t *testing.T) {
	e := newAlertEnv(t)
	lakers := Entity{Kind: KindTeam, ID: "134867", Name: "Los Angeles Lakers", Sport: "Basketball", LeagueID: ptr("4387")}
	e.user(true, lakers)
	game := func(home, away int, status EventStatus) Event {
		return Event{
			ID: "77", Sport: "Basketball", Name: "Lakers vs Celtics", League: ptr("NBA"), Day: "2026-12-13", Status: status,
			Home: &Side{ID: ptr("134867"), Name: "Los Angeles Lakers", Score: ptr(home)},
			Away: &Side{ID: ptr("134860"), Name: "Boston Celtics", Score: ptr(away)}, Progress: ptr("Q1"),
		}
	}
	e.listing.setFeed(game(0, 0, StatusLive))
	e.pass()
	e.listing.setFeed(game(12, 9, StatusLive))
	e.pass()
	e.listing.setFeed(game(110, 104, StatusFinished))
	e.pass()
	assert.Equal(t, []string{
		"Los Angeles Lakers v Boston Celtics | Under way · NBA",
		"Los Angeles Lakers 110–104 Boston Celtics | Final · NBA",
	}, e.rec.bodies())
}

func TestFightResultsForAPromotionAndForOneFighter(t *testing.T) {
	e := newAlertEnv(t)
	e.user(true, ufc)
	e.user(true, lopes)
	start := e.clock.Add(-2 * time.Hour)
	card := Event{
		ID: "2601530", Sport: "Fighting", Name: "UFC 335 Oliveira vs Lopes", LeagueID: ptr("4443"),
		Day: "2026-12-13", StartsAt: &start, Status: StatusLive,
	}
	e.listing.mu.Lock()
	e.listing.days["4443:2026-12-13"] = []Event{card}
	posted := "Main card\r\nLightweight \tDiego Lopes \tdef. \tCharles Oliveira (c) \tKO (punches) \t1 \t0:58\r\n"
	card.Result = &posted
	e.listing.events[card.ID] = card
	e.listing.mu.Unlock()
	e.pass()

	e.listing.mu.Lock()
	more := posted + "Heavyweight \tAlex Pereira \tdef. \tSergei Pavlovich \tKO (punches) \t2 \t2:28\r\n"
	card.Result = &more
	e.listing.events[card.ID] = card
	e.listing.mu.Unlock()
	e.clock = e.clock.Add(6 * time.Minute) // past the event's 5-minute cache
	e.pass()
	e.pass()

	assert.ElementsMatch(t, []string{
		"UFC 335 Oliveira vs Lopes | Diego Lopes def. Charles Oliveira · KO (punches) R1 0:58",
		"UFC 335 Oliveira vs Lopes | Diego Lopes def. Charles Oliveira · KO (punches) R1 0:58",
		"UFC 335 Oliveira vs Lopes | Alex Pereira def. Sergei Pavlovich · KO (punches) R2 2:28",
	}, e.rec.bodies(), "the promotion's follower hears both fights, the fighter's follower only his, each once")
}

func TestMatchLiveActivityStartsUpdatesAndEnds(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, arsenal)
	register := func(token, kind string, event *string) {
		e.exec(`INSERT INTO live_activity_tokens (token, user_id, kind, environment, topic, updated_at, activity, event_id)
			VALUES ($1, $2, $3, 'production', 'com.fernandocorreia.aaru', now(), 'match', $4)`, token, user, kind, event)
	}
	register("starttoken", "start", nil)
	// Now playing's own tokens are not the match's.
	e.exec(`INSERT INTO live_activity_tokens (token, user_id, kind, environment, topic, updated_at)
		VALUES ('nowplaying', $1, 'start', 'production', 'com.fernandocorreia.aaru', now())`, user)

	e.listing.setFeed(match("902", 0, 0, StatusLive, "1"))
	e.pass()
	register("matchtoken", "update", ptr("902"))
	e.listing.setFeed(match("902", 1, 0, StatusLive, "10"))
	e.pass()
	e.listing.setFeed(match("902", 1, 0, StatusFinished, "FT"))
	e.pass()

	e.rec.mu.Lock()
	defer e.rec.mu.Unlock()
	require.Len(t, e.rec.activities, 3)
	start := e.rec.activities[0]
	assert.Equal(t, push.LiveActivityStart, start.p.Event)
	assert.Equal(t, "starttoken", start.t.Token)
	body, err := push.LiveActivityPayload(start.p)
	require.NoError(t, err)
	var decoded struct {
		APS struct {
			AttributesType string          `json:"attributes-type"`
			Attributes     json.RawMessage `json:"attributes"`
			ContentState   json.RawMessage `json:"content-state"`
		} `json:"aps"`
	}
	require.NoError(t, json.Unmarshal(body, &decoded))
	assert.Equal(t, "MatchActivityAttributes", decoded.APS.AttributesType)
	assert.JSONEq(t, `{"eventId":"902","sport":"Soccer","league":"Premier League","homeName":"Arsenal","awayName":"Chelsea"}`, string(decoded.APS.Attributes))
	assert.JSONEq(t, `{"homeScore":0,"awayScore":0,"progress":"1′","status":"live"}`, string(decoded.APS.ContentState))

	assert.Equal(t, push.LiveActivityUpdate, e.rec.activities[1].p.Event)
	assert.Equal(t, "matchtoken", e.rec.activities[1].t.Token)
	assert.Equal(t, push.LiveActivityEnd, e.rec.activities[2].p.Event)
	assert.Equal(t, MatchActivityContent{HomeScore: ptr(1), AwayScore: ptr(0), Status: "finished"}, e.rec.activities[2].p.Content)
}

func TestAtMostTwoMatchActivitiesAtOnce(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, arsenal)
	e.exec(`INSERT INTO live_activity_tokens (token, user_id, kind, environment, topic, updated_at, activity)
		VALUES ('starttoken', $1, 'start', 'production', 'com.fernandocorreia.aaru', now(), 'match')`, user)
	for _, id := range []string{"1", "2", "3"} {
		_, err := e.q.ClaimSportAlert(e.ctx, sqlc.ClaimSportAlertParams{UserID: user, EventID: "old" + id, Alert: alertActivityStart, SentAt: e.clock})
		require.NoError(t, err)
		if id == "3" {
			_, err = e.q.ClaimSportAlert(e.ctx, sqlc.ClaimSportAlertParams{UserID: user, EventID: "old" + id, Alert: alertActivityEnd, SentAt: e.clock})
			require.NoError(t, err)
		}
	}
	e.listing.setFeed(match("903", 0, 0, StatusLive, "1"))
	e.pass()
	e.rec.mu.Lock()
	defer e.rec.mu.Unlock()
	assert.Empty(t, e.rec.activities, "two running already: no third")
	assert.Len(t, e.rec.alerts, 1, "the kick-off alert still goes")
}

// pin stars an event for a user, as PUT /v1/me/sport-pins would.
func (e *alertEnv) pin(user uuid.UUID, ev Event) {
	e.t.Helper()
	p, ok := pinOf(ev, e.clock)
	require.True(e.t, ok)
	e.exec(`INSERT INTO sport_event_pins (user_id, event_id, name, sport, league_id, has_sides, starts_at, day, created_at)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)`, user, p.EventID, p.Name, p.Sport, p.LeagueID, p.HasSides,
		p.StartsAt, p.Day, p.CreatedAt)
}

// SPT-015: a starred match alerts like a followed team's; a user who both follows and starred
// it hears each alert once; a star with the switch off is silent.
func TestPinnedMatchAlertsOnceAndOnlyWithTheSwitch(t *testing.T) {
	e := newAlertEnv(t)
	other := match("901", 0, 0, StatusLive, "1")
	other.Home = &Side{ID: ptr("1"), Name: "Lazio", Score: ptr(0)}
	other.Away = &Side{ID: ptr("2"), Name: "Roma", Score: ptr(0)}
	other.Name = "Lazio vs Roma"
	starred := e.user(true)
	e.pin(starred, other)
	both := e.user(true, arsenal)
	e.pin(both, match("900", 0, 0, StatusScheduled, ""))
	silent := e.user(false)
	e.pin(silent, other)

	e.listing.setFeed(other, match("900", 0, 0, StatusLive, "1"))
	e.pass()
	e.pass()

	assert.ElementsMatch(t, []string{
		"Lazio v Roma | Kick-off · Premier League",
		"Arsenal v Chelsea | Kick-off · Premier League",
	}, e.rec.bodies(), "one kick-off each: the starred match, and the followed-and-starred one once")
}

// SPT-015: a starred card of a promotion nobody follows sends every fight's result, once.
func TestPinnedCardSendsEveryFight(t *testing.T) {
	e := newAlertEnv(t)
	start := e.clock.Add(-2 * time.Hour)
	card := Event{
		ID: "2601599", Sport: "Fighting", Name: "PFL 12", LeagueID: ptr("5555"),
		Day: "2026-12-13", StartsAt: &start, Status: StatusLive,
	}
	starred := e.user(true)
	e.pin(starred, card)
	posted := "Main card\r\nLightweight \tA Fighter \tdef. \tB Fighter \tSub (choke) \t2 \t1:10\r\n" +
		"Heavyweight \tC Fighter \tdef. \tD Fighter \tDecision (unanimous) \t3 \t5:00\r\n"
	card.Result = &posted
	e.listing.mu.Lock()
	e.listing.events[card.ID] = card
	e.listing.mu.Unlock()
	e.pass()
	e.pass()

	assert.ElementsMatch(t, []string{
		"PFL 12 | A Fighter def. B Fighter · Sub (choke) R2 1:10",
		"PFL 12 | C Fighter def. D Fighter · Decision (unanimous) R3 5:00",
	}, e.rec.bodies())
}

// SPT-014: the worker drops pins a week past their day.
func TestPinsArePrunedAWeekAfterTheirDay(t *testing.T) {
	e := newAlertEnv(t)
	u := e.user(true)
	old := match("800", 0, 0, StatusFinished, "")
	old.Day = "2026-12-01"
	e.pin(u, old)
	e.pin(u, match("900", 0, 0, StatusScheduled, ""))
	e.pass()
	rows, err := e.q.SportPins(e.ctx, u)
	require.NoError(t, err)
	require.Len(t, rows, 1)
	assert.Equal(t, "900", rows[0].EventID)
}
