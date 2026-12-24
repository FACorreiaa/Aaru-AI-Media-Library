package httpapi

import (
	"aaru-go-api/internal/db/sqlc"
	"aaru-go-api/internal/provider"
	"aaru-go-api/internal/ratelimit"
	"aaru-go-api/internal/sports"
	"context"
	"fmt"
	"net/http"
	"slices"
	"strconv"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// fakeSports is a sports provider that records what it was asked. Test-only.
type fakeSports struct {
	mu         sync.Mutex
	calls      []string
	failing    bool
	latency    time.Duration
	entities   map[string]sports.Entity
	searchHits []sports.Entity
	schedules  map[string][]sports.Event
	days       map[string][]sports.Event
	events     map[string]sports.Event
	liveEvents []sports.Event
	channels   map[string][]sports.Broadcast
	tables     map[string]sports.Table
}

func (f *fakeSports) asked() []string {
	f.mu.Lock()
	defer f.mu.Unlock()
	return slices.Clone(f.calls)
}

func (f *fakeSports) fail(v bool) { f.mu.Lock(); f.failing = v; f.mu.Unlock() }

func (f *fakeSports) delay(d time.Duration) { f.mu.Lock(); f.latency = d; f.mu.Unlock() }

func (f *fakeSports) record(call string) error {
	f.mu.Lock()
	f.calls = append(f.calls, call)
	fails, wait := f.failing, f.latency
	f.mu.Unlock()
	if wait > 0 {
		time.Sleep(wait)
	}
	if fails {
		return provider.NewError("thesportsdb", provider.KindUnavailable)
	}
	return nil
}

func (f *fakeSports) Search(_ context.Context, kind sports.EntityKind, query string) ([]sports.Entity, error) {
	if err := f.record("search:" + string(kind) + ":" + query); err != nil {
		return nil, err
	}
	out := []sports.Entity{}
	for _, e := range f.searchHits {
		if e.Kind == kind {
			out = append(out, e)
		}
	}
	return out, nil
}

func (f *fakeSports) Lookup(_ context.Context, kind sports.EntityKind, id string) (*sports.Entity, error) {
	if err := f.record("lookup:" + string(kind) + ":" + id); err != nil {
		return nil, err
	}
	if e, ok := f.entities[string(kind)+":"+id]; ok {
		return &e, nil
	}
	return nil, nil // none
}

func (f *fakeSports) Schedule(_ context.Context, direction sports.ScheduleDirection, kind sports.EntityKind, id string) ([]sports.Event, error) {
	key := string(direction) + ":" + string(kind) + ":" + id
	if err := f.record("schedule:" + key); err != nil {
		return nil, err
	}
	return f.schedules[key], nil
}

func (f *fakeSports) Events(_ context.Context, day, leagueID string) ([]sports.Event, error) {
	if err := f.record("day:" + leagueID + ":" + day); err != nil {
		return nil, err
	}
	return f.days[leagueID+":"+day], nil
}

func (f *fakeSports) Event(_ context.Context, id string) (*sports.Event, error) {
	if err := f.record("event:" + id); err != nil {
		return nil, err
	}
	if e, ok := f.events[id]; ok {
		return &e, nil
	}
	return nil, nil // none
}

func (f *fakeSports) Live(context.Context) ([]sports.Event, error) {
	if err := f.record("live"); err != nil {
		return nil, err
	}
	return f.liveEvents, nil
}

func (f *fakeSports) Broadcasts(_ context.Context, eventID string) ([]sports.Broadcast, error) {
	if err := f.record("tv:" + eventID); err != nil {
		return nil, err
	}
	return f.channels[eventID], nil
}

func (f *fakeSports) Standings(_ context.Context, leagueID string) (sports.Table, error) {
	if err := f.record("table:" + leagueID); err != nil {
		return sports.Table{}, err
	}
	if t, ok := f.tables[leagueID]; ok {
		return t, nil
	}
	return sports.Table{Rows: []sports.StandingRow{}}, nil
}

func sp(s string) *string { return &s }

var (
	arsenal = sports.Entity{
		Kind: sports.KindTeam, ID: "133604", Name: "Arsenal", Sport: "Soccer",
		BadgeURL: sp("https://r2.thesportsdb.com/arsenal.png"), Country: sp("England"), LeagueID: sp("4328"),
	}
	pereira = sports.Entity{
		Kind: sports.KindPlayer, ID: "34215679", Name: "Alex Pereira", Sport: "Fighting", TeamID: sp("135481"),
		TeamName: sp("UFC Heavyweight"),
	}
	heavyweight = sports.Entity{Kind: sports.KindTeam, ID: "135481", Name: "UFC Heavyweight", Sport: "Fighting", LeagueID: sp("4443")}
	nba         = sports.Entity{Kind: sports.KindLeague, ID: "4387", Name: "NBA", Sport: "Basketball", LeagueID: sp("4387")}
)

func sportsProvider() *fakeSports {
	f := &fakeSports{
		entities: map[string]sports.Entity{}, schedules: map[string][]sports.Event{}, days: map[string][]sports.Event{},
		events: map[string]sports.Event{}, channels: map[string][]sports.Broadcast{}, tables: map[string]sports.Table{},
	}
	for _, e := range []sports.Entity{arsenal, pereira, heavyweight, nba} {
		f.entities[string(e.Kind)+":"+e.ID] = e
	}
	return f
}

func withSports(fake *fakeSports) func(*Deps) {
	return func(d *Deps) {
		d.Sports = sports.NewService(&sports.Store{Q: sqlc.New(d.Pool), Pool: d.Pool}, fake)
	}
}

// withSportsAt is withSports on a clock the test moves.
func withSportsAt(fake *fakeSports, clock *time.Time, tweak ...func(*sports.Service)) func(*Deps) {
	return func(d *Deps) {
		svc := sports.NewService(&sports.Store{Q: sqlc.New(d.Pool), Pool: d.Pool}, fake)
		svc.Now = func() time.Time { return *clock }
		for _, t := range tweak {
			t(svc)
		}
		d.Sports = svc
	}
}

func instant(s string) *time.Time {
	t, err := time.Parse(time.RFC3339, s)
	if err != nil {
		panic(err)
	}
	return &t
}

func sampleMatch(id, home, away, league, at string, status sports.EventStatus, homeScore, awayScore *int) sports.Event {
	if league == "" {
		league = "4328"
	}
	if status == "" {
		status = sports.StatusScheduled
	}
	return sports.Event{
		ID: id, Sport: "Soccer", Name: "Team " + home + " vs Team " + away, LeagueID: sp(league), League: sp("League " + league),
		Home:     &sports.Side{ID: sp(home), Name: "Team " + home, Score: homeScore},
		Away:     &sports.Side{ID: sp(away), Name: "Team " + away, Score: awayScore},
		StartsAt: instant(at), Day: at[:10], Status: status,
	}
}

func ip(i int) *int { return &i }

func TestSportsOffWithoutAProvider(t *testing.T) {
	h := newHarness(t)
	_, bearer := h.signIn()
	settings := decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/sport-settings", bearer, nil))
	assert.Equal(t, false, settings["available"])
	picks := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/suggested", bearer, nil))
	assert.Equal(t, true, picks["unavailable"])
	assert.Len(t, picks["items"], len(sports.Suggested()))
	favorites := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/favorites", bearer, nil))
	assert.Equal(t, true, favorites["unavailable"])
	search := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/search?q=arsenal", bearer, nil))
	assert.Equal(t, true, search["unavailable"])
	schedule := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/schedule?date=2026-10-24", bearer, nil))
	assert.Equal(t, true, schedule["unavailable"])
	follow := h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil)
	assert.Equal(t, http.StatusServiceUnavailable, follow.Code)
	assert.Equal(t, "sports_unavailable", decode[map[string]any](t, follow)["code"])
	_, err := h.server.Sports.PublicEvent(context.Background(), "42")
	assert.ErrorIs(t, err, sports.ErrSportsOff)
}

func TestFollowingKeepsASnapshot(t *testing.T) {
	fake := sportsProvider()
	h := newHarness(t, withSports(fake))
	_, bearer := h.signIn()
	team := decode[map[string]any](t, h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil))
	assert.Equal(t, "Arsenal", team["name"])
	assert.Equal(t, true, team["following"])
	assert.Equal(t, "4328", team["leagueId"])

	fighter := decode[map[string]any](t, h.do(http.MethodPut, "/v1/me/sport-follows/player/34215679", bearer, nil))
	assert.Equal(t, "135481", fighter["teamId"])
	assert.Equal(t, "4443", fighter["leagueId"], "the division's league: UFC")

	assert.Equal(t, http.StatusOK, h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil).Code, "following twice is fine")
	unknown := h.do(http.MethodPut, "/v1/me/sport-follows/team/999", bearer, nil)
	assert.Equal(t, http.StatusNotFound, unknown.Code)
	assert.Equal(t, "The sports provider does not know that one.", decode[map[string]any](t, unknown)["message"])
	assert.Equal(t, http.StatusNotFound, h.do(http.MethodPut, "/v1/me/sport-follows/team/abc", bearer, nil).Code)

	list := decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/sport-follows", bearer, nil))["items"].([]any)
	var ids []string
	for _, item := range list {
		ids = append(ids, item.(map[string]any)["id"].(string))
	}
	assert.Equal(t, []string{"133604", "34215679"}, ids)

	fake.fail(true)
	offline := decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/sport-follows", bearer, nil))["items"].([]any)
	assert.Equal(t, "Arsenal", offline[0].(map[string]any)["name"], "the snapshot renders while the provider is down")
	assert.NotContains(t, offline[0], "badgeUrl", "a saved badge is not served (SPT-016)")
	fake.fail(false)

	assert.Equal(t, http.StatusNoContent, h.do(http.MethodDelete, "/v1/me/sport-follows/team/133604", bearer, nil).Code)
	assert.Equal(t, http.StatusNoContent, h.do(http.MethodDelete, "/v1/me/sport-follows/team/133604", bearer, nil).Code)
	assert.Len(t, decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/sport-follows", bearer, nil))["items"], 1)
}

func TestAtTheLimitANewFollowIsRefused(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()))
	userID, _ := h.signIn()
	store := h.server.Sports.Store
	ctx := context.Background()
	first, err := store.Follow(ctx, arsenal, userID, 1, time.Now())
	require.NoError(t, err)
	second, err := store.Follow(ctx, nba, userID, 1, time.Now())
	require.NoError(t, err)
	refresh, err := store.Follow(ctx, arsenal, userID, 1, time.Now())
	require.NoError(t, err)
	assert.True(t, first && !second && refresh)
}

func TestSportFavoritesLiveNextAndLast(t *testing.T) {
	fake := sportsProvider()
	now := *instant("2026-10-24T15:00:00Z")
	fake.schedules["next:team:133604"] = []sports.Event{
		sampleMatch("live1", "133604", "133615", "", "2026-10-24T14:00:00Z", "", nil, nil),
		sampleMatch("n2", "133601", "133604", "", "2026-11-01T15:00:00Z", "", nil, nil),
	}
	fake.schedules["previous:team:133604"] = []sports.Event{
		sampleMatch("p1", "133604", "1", "", "2026-10-04T15:00:00Z", "", ip(3), ip(0)),
		sampleMatch("p2", "2", "133604", "", "2026-10-18T15:00:00Z", "", ip(1), ip(1)),
	}
	line := sampleMatch("live1", "133604", "133615", "", "2026-10-24T14:00:00Z", sports.StatusLive, ip(1), ip(0))
	line.Progress = sp("67")
	fake.liveEvents = []sports.Event{line}
	card := now.Add(time.Hour)
	fake.schedules["next:league:4443"] = []sports.Event{{
		ID: "ufc333", Sport: "Fighting", Name: "UFC 333", LeagueID: sp("4443"), League: sp("UFC"), StartsAt: &card,
		Day: "2026-10-24", Status: sports.StatusScheduled,
	}}
	h := newHarness(t, withSports(fake))
	userID, _ := h.signIn()
	service := h.server.Sports
	service.Now = func() time.Time { return now }
	ctx := context.Background()
	_, err := service.Follow(ctx, sports.KindTeam, "133604", userID)
	require.NoError(t, err)
	_, err = service.Follow(ctx, sports.KindPlayer, "34215679", userID)
	require.NoError(t, err)
	favorites, err := service.Favorites(ctx, userID)
	require.NoError(t, err)
	assert.False(t, favorites.Unavailable)
	byKind := map[sports.EntityKind]sports.Favorite{}
	for _, item := range favorites.Items {
		byKind[item.Entity.Kind] = item
	}
	team := byKind[sports.KindTeam]
	require.Len(t, team.Live, 1)
	assert.Equal(t, "live1", team.Live[0].ID)
	assert.Equal(t, "67", *team.Live[0].Progress)
	assert.Equal(t, 1, *team.Live[0].Home.Score)
	assert.Equal(t, "n2", team.Next.ID, "the game being played is live, not next")
	assert.Equal(t, "p2", team.Last.ID, "the most recent result")
	assert.False(t, team.Pending)
	fighter := byKind[sports.KindPlayer]
	assert.Equal(t, "ufc333", fighter.Next.ID, "a fighter's fixtures are the promotion's cards")
	assert.Contains(t, fake.asked(), "schedule:next:league:4443")

	calls := len(fake.asked())
	_, err = service.Favorites(ctx, userID)
	require.NoError(t, err)
	assert.Len(t, fake.asked(), calls, "everything is cached")
}

func TestSlowSportFavoritesArePendingThenReady(t *testing.T) {
	fake := sportsProvider()
	fake.schedules["next:team:133604"] = []sports.Event{sampleMatch("n1", "133604", "2", "", "2099-01-01T15:00:00Z", "", nil, nil)}
	h := newHarness(t, withSports(fake))
	userID, _ := h.signIn()
	service := h.server.Sports
	service.Patience = 100 * time.Millisecond
	ctx := context.Background()
	_, err := service.Follow(ctx, sports.KindTeam, "133604", userID)
	require.NoError(t, err)
	fake.delay(400 * time.Millisecond)
	first, err := service.Favorites(ctx, userID)
	require.NoError(t, err)
	assert.True(t, first.Items[0].Pending)
	assert.Nil(t, first.Items[0].Next)
	time.Sleep(700 * time.Millisecond)
	second, err := service.Favorites(ctx, userID)
	require.NoError(t, err)
	assert.False(t, second.Items[0].Pending)
	assert.Equal(t, "n1", second.Items[0].Next.ID)
}

func TestSportScheduleOneLocalDay(t *testing.T) {
	fake := sportsProvider()
	// Lisbon is UTC+1 on 2026-10-24 (summer time ends the next day): the local day runs from
	// 23:00Z on the 23rd to 23:00Z on the 24th.
	fake.days["4328:2026-10-23"] = []sports.Event{
		sampleMatch("late", "133604", "5", "", "2026-10-23T23:30:00Z", "", nil, nil),
		sampleMatch("before", "6", "7", "", "2026-10-23T20:00:00Z", "", nil, nil),
	}
	fake.days["4328:2026-10-24"] = []sports.Event{
		sampleMatch("noon", "8", "9", "", "2026-10-24T12:00:00Z", "", nil, nil),
		sampleMatch("after", "8", "9", "", "2026-10-24T23:30:00Z", "", nil, nil),
	}
	fake.days["4387:2026-10-24"] = []sports.Event{{
		ID: "nba1", Sport: "Basketball", Name: "Lakers vs Celtics", LeagueID: sp("4387"), League: sp("NBA"),
		StartsAt: instant("2026-10-24T01:00:00Z"), Day: "2026-10-24", Status: sports.StatusScheduled,
	}}
	fake.schedules["next:team:133604"] = []sports.Event{sampleMatch("cup", "133604", "3", "4480", "2026-10-24T19:00:00Z", "", nil, nil)}
	clock := *instant("2026-10-24T10:00:00Z")
	h := newHarness(t, withSportsAt(fake, &clock))
	_, bearer := h.signIn()
	h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil)
	h.do(http.MethodPut, "/v1/me/sport-follows/league/4387", bearer, nil)
	day := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/schedule?date=2026-10-24&tz=Europe/Lisbon", bearer, nil))
	assert.Equal(t, false, day["pending"])
	groups := day["groups"].([]any)
	var leagues []string
	for _, g := range groups {
		leagues = append(leagues, g.(map[string]any)["leagueId"].(string))
	}
	assert.Equal(t, []string{"4328", "4480", "4387"}, leagues, "leagues with a followed team first, then by name")
	premier := groups[0].(map[string]any)["events"].([]any)
	var ids []string
	for _, e := range premier {
		ids = append(ids, e.(map[string]any)["id"].(string))
	}
	assert.Equal(t, []string{"late", "noon"}, ids, "only the local day, in order")
	assert.Equal(t, true, premier[0].(map[string]any)["isFavorite"])
	assert.Contains(t, fake.asked(), "day:4328:2026-10-23")
	assert.Contains(t, fake.asked(), "day:4328:2026-10-24")

	assert.Equal(t, http.StatusUnprocessableEntity, h.do(http.MethodGet, "/v1/sports/schedule?date=2026-02-30", bearer, nil).Code)
	assert.Equal(t, http.StatusUnprocessableEntity, h.do(http.MethodGet, "/v1/sports/schedule?date=2026-10-24&tz=Mars/Base", bearer, nil).Code)
}

// SPT-010: the Favorites scope keeps a followed team's games, a followed fighter's promotion's
// cards and a followed league's events, and nothing else of the leagues fetched.
func TestSportScheduleFavoritesScope(t *testing.T) {
	fake := sportsProvider()
	fake.days["4328:2026-12-19"] = []sports.Event{
		sampleMatch("ours", "133604", "5", "", "2026-12-19T15:00:00Z", "", nil, nil),
		sampleMatch("theirs", "6", "7", "", "2026-12-19T17:30:00Z", "", nil, nil),
	}
	fake.days["4443:2026-12-19"] = []sports.Event{{
		ID: "ufc", Sport: "Fighting", Name: "UFC 999", LeagueID: sp("4443"), League: sp("UFC"),
		StartsAt: instant("2026-12-19T22:00:00Z"), Day: "2026-12-19", Status: sports.StatusScheduled,
	}}
	fake.days["4387:2026-12-19"] = []sports.Event{{
		ID: "nba1", Sport: "Basketball", Name: "Lakers vs Celtics", LeagueID: sp("4387"), League: sp("NBA"),
		Home: &sports.Side{ID: sp("1"), Name: "Lakers"}, Away: &sports.Side{ID: sp("2"), Name: "Celtics"},
		StartsAt: instant("2026-12-19T20:00:00Z"), Day: "2026-12-19", Status: sports.StatusScheduled,
	}}
	clock := *instant("2026-12-19T10:00:00Z")
	h := newHarness(t, withSportsAt(fake, &clock))
	_, bearer := h.signIn()
	for _, path := range []string{"team/133604", "player/34215679", "league/4387"} {
		require.Equal(t, http.StatusOK, h.do(http.MethodPut, "/v1/me/sport-follows/"+path, bearer, nil).Code, path)
	}
	marks := func(scope string) map[string]bool {
		day := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/schedule?date=2026-12-19&tz=UTC"+scope, bearer, nil))
		out := map[string]bool{}
		for _, g := range day["groups"].([]any) {
			for _, e := range g.(map[string]any)["events"].([]any) {
				event := e.(map[string]any)
				out[event["id"].(string)] = event["isFavorite"].(bool)
			}
		}
		return out
	}
	assert.Equal(t, map[string]bool{"ours": true, "theirs": false, "ufc": true, "nba1": false}, marks(""),
		"all: the fighter's promotion's card is marked as a team's game is")
	assert.Equal(t, map[string]bool{"ours": true, "ufc": true, "nba1": false}, marks("&scope=favorites"),
		"favorites: the followed league stays, unmarked; another team's game goes")
	assert.Equal(t, http.StatusBadRequest, h.do(http.MethodGet, "/v1/sports/schedule?date=2026-12-19&scope=mine", bearer, nil).Code)
}

// SPT-010: any day within a year either way, and nothing past it.
func TestSportScheduleWindowIsAYear(t *testing.T) {
	clock := *instant("2026-12-19T10:00:00Z")
	h := newHarness(t, withSportsAt(sportsProvider(), &clock))
	_, bearer := h.signIn()
	for date, want := range map[string]int{
		"2027-12-20": http.StatusOK, "2025-12-18": http.StatusOK,
		"2027-12-21": http.StatusUnprocessableEntity, "2025-12-17": http.StatusUnprocessableEntity,
	} {
		assert.Equal(t, want, h.do(http.MethodGet, "/v1/sports/schedule?date="+date+"&tz=UTC", bearer, nil).Code, date)
	}
}

// SPT-010: league-days share one budget. Past it a day is pending, not fetched; a settled day
// is kept a day, a recent one a quarter of an hour.
func TestSportScheduleDaysShareABudgetAndSettledDaysKeep(t *testing.T) {
	fake := sportsProvider()
	clock := *instant("2026-12-19T10:00:00Z")
	h := newHarness(t, withSportsAt(fake, &clock, func(s *sports.Service) {
		s.DayFetches = ratelimit.New(2, time.Minute)
	}))
	_, bearer := h.signIn()
	h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil)
	h.do(http.MethodPut, "/v1/me/sport-follows/league/4387", bearer, nil)
	dayCalls := func() int {
		n := 0
		for _, c := range fake.asked() {
			if strings.HasPrefix(c, "day:") {
				n++
			}
		}
		return n
	}
	ask := func(date string) map[string]any {
		return decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/schedule?date="+date+"&tz=UTC", bearer, nil))
	}
	assert.Equal(t, false, ask("2026-12-01")["pending"], "two leagues, one UTC day: two fetches, within budget")
	assert.Equal(t, 2, dayCalls())
	assert.Equal(t, true, ask("2026-12-02")["pending"], "the budget is spent")
	assert.Equal(t, 2, dayCalls())

	clock = clock.Add(time.Hour)
	ask("2026-12-01")
	assert.Equal(t, 2, dayCalls(), "a settled day is held a day")
	assert.Equal(t, false, ask("2026-12-02")["pending"], "a new minute, a new budget")
	assert.Equal(t, 4, dayCalls())
	clock = clock.Add(time.Minute)
	ask("2026-12-19")
	assert.Equal(t, 6, dayCalls())
	clock = clock.Add(20 * time.Minute)
	ask("2026-12-19")
	assert.Equal(t, 8, dayCalls(), "today is fetched again after a quarter of an hour")
}

// SPT-013: a team's page has its live game, next fixtures soonest first and results latest
// first, its other games left out; a fighter's are their promotion's cards.
func TestSportEntityPages(t *testing.T) {
	fake := sportsProvider()
	fake.schedules["next:team:133604"] = []sports.Event{
		sampleMatch("later", "133604", "3", "", "2026-12-28T15:00:00Z", "", nil, nil),
		sampleMatch("soon", "4", "133604", "", "2026-12-21T15:00:00Z", "", nil, nil),
		sampleMatch("now", "133604", "9", "", "2026-12-19T09:30:00Z", sports.StatusLive, ip(1), ip(0)),
	}
	fake.schedules["previous:team:133604"] = []sports.Event{
		sampleMatch("old", "133604", "5", "", "2026-12-06T15:00:00Z", sports.StatusFinished, ip(2), ip(2)),
		sampleMatch("recent", "6", "133604", "", "2026-12-13T15:00:00Z", sports.StatusFinished, ip(0), ip(3)),
		sampleMatch("stray", "6", "7", "", "2026-12-14T15:00:00Z", sports.StatusFinished, ip(1), ip(1)),
	}
	fake.schedules["next:league:4443"] = []sports.Event{{
		ID: "ufc", Sport: "Fighting", Name: "UFC 999", LeagueID: sp("4443"), League: sp("UFC"),
		StartsAt: instant("2027-01-10T03:00:00Z"), Day: "2027-01-10", Status: sports.StatusScheduled,
	}}
	clock := *instant("2026-12-19T10:00:00Z")
	h := newHarness(t, withSportsAt(fake, &clock))
	_, bearer := h.signIn()
	h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil)

	ids := func(list any) []string {
		var out []string
		for _, e := range list.([]any) {
			out = append(out, e.(map[string]any)["id"].(string))
		}
		return out
	}
	team := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/entities/team/133604", bearer, nil))
	assert.Equal(t, true, team["entity"].(map[string]any)["following"])
	assert.Equal(t, []string{"now"}, ids(team["live"]))
	assert.Equal(t, []string{"soon", "later"}, ids(team["next"]))
	assert.Equal(t, []string{"recent", "old"}, ids(team["previous"]))
	assert.Equal(t, false, team["pending"])

	fighter := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/entities/player/34215679", bearer, nil))
	assert.Equal(t, false, fighter["entity"].(map[string]any)["following"])
	assert.Equal(t, "4443", fighter["entity"].(map[string]any)["leagueId"], "a fighter's promotion, through their division")
	assert.Equal(t, []string{"ufc"}, ids(fighter["next"]))

	assert.Equal(t, http.StatusNotFound, h.do(http.MethodGet, "/v1/sports/entities/team/999", bearer, nil).Code)
	assert.Equal(t, http.StatusNotFound, h.do(http.MethodGet, "/v1/sports/entities/team/abc", bearer, nil).Code)
}

func TestSportEventWhereToWatch(t *testing.T) {
	fake := sportsProvider()
	fake.events["42"] = sampleMatch("42", "133604", "133615", "", "2026-10-18T14:00:00Z", "", ip(2), ip(0))
	fake.channels["42"] = []sports.Broadcast{
		{Channel: "Sport TV1", Country: sp("Portugal")},
		{Channel: "Sky Sports", Country: sp("United Kingdom")},
		{Channel: "Peacock", Country: sp("USA")},
	}
	h := newHarness(t, withSports(fake))
	_, bearer := h.signIn()
	detail := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/events/42", bearer, nil))
	assert.Equal(t, []any{}, detail["inYourCountry"], "no country chosen yet")
	assert.Len(t, detail["elsewhere"], 3)
	assert.Equal(t, "finished", detail["event"].(map[string]any)["status"], "a past event with a score is finished")

	saved := decode[map[string]any](t, h.do(http.MethodPut, "/v1/me/sport-settings", bearer, map[string]any{"watchCountryCode": "us"}))
	assert.Equal(t, "US", saved["watchCountryCode"])
	assert.Equal(t, true, saved["available"])
	detail = decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/events/42", bearer, nil))
	channels := func(key string) []string {
		var out []string
		for _, b := range detail[key].([]any) {
			out = append(out, b.(map[string]any)["channel"].(string))
		}
		return out
	}
	assert.Equal(t, []string{"Peacock"}, channels("inYourCountry"), "USA matches US")
	assert.Equal(t, []string{"Sport TV1", "Sky Sports"}, channels("elsewhere"))

	assert.Equal(t, http.StatusUnprocessableEntity, h.do(http.MethodPut, "/v1/me/sport-settings", bearer, map[string]any{"watchCountryCode": "USA"}).Code)
	cleared := decode[map[string]any](t, h.do(http.MethodPut, "/v1/me/sport-settings", bearer, map[string]any{}))
	assert.NotContains(t, cleared, "watchCountryCode")
	assert.Equal(t, http.StatusNotFound, h.do(http.MethodGet, "/v1/sports/events/7", bearer, nil).Code)
}

func TestSportSearchAllThreeKindsInOrder(t *testing.T) {
	fake := sportsProvider()
	fake.searchHits = []sports.Entity{arsenal, {Kind: sports.KindLeague, ID: "1", Name: "Arsenal League", Sport: "Soccer"}}
	h := newHarness(t, withSports(fake))
	_, bearer := h.signIn()
	h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil)
	found := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/search?q=Arsenal", bearer, nil))["items"].([]any)
	require.Len(t, found, 2)
	assert.Equal(t, "league", found[0].(map[string]any)["kind"])
	assert.Equal(t, "team", found[1].(map[string]any)["kind"])
	assert.Equal(t, true, found[1].(map[string]any)["following"])
	assert.Equal(t, false, found[0].(map[string]any)["following"])
	assert.Equal(t, http.StatusUnprocessableEntity, h.do(http.MethodGet, "/v1/sports/search?q=a", bearer, nil).Code)
	teamsOnly := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/search?q=Arsenal&kind=team", bearer, nil))["items"].([]any)
	assert.Len(t, teamsOnly, 1)
}

func TestSportSearchIsRateLimitedPerUser(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()))
	_, bearer := h.signIn()
	for range sports.SearchesPerMinute {
		require.Equal(t, http.StatusOK, h.do(http.MethodGet, "/v1/sports/search?q=Arsenal", bearer, nil).Code)
	}
	limited := h.do(http.MethodGet, "/v1/sports/search?q=Arsenal", bearer, nil)
	assert.Equal(t, http.StatusTooManyRequests, limited.Code)
	assert.Equal(t, "rate_limited", decode[map[string]any](t, limited)["code"])
	_, other := h.signIn()
	assert.Equal(t, http.StatusOK, h.do(http.MethodGet, "/v1/sports/search?q=Arsenal", other, nil).Code)
}

func TestAPublicSportEventNeedsNoUserAndSharesTheCache(t *testing.T) {
	fake := sportsProvider()
	fake.events["42"] = sampleMatch("42", "133604", "133615", "", "2026-10-18T14:00:00Z", "", ip(2), ip(1))
	h := newHarness(t, withSports(fake))
	ctx := context.Background()
	event, err := h.server.Sports.PublicEvent(ctx, "42")
	require.NoError(t, err)
	require.NotNil(t, event)
	assert.Equal(t, 2, *event.Home.Score)
	assert.Equal(t, 1, *event.Away.Score)
	assert.Equal(t, sports.StatusFinished, event.Status, "a past event with a score is finished")
	_, err = h.server.Sports.PublicEvent(ctx, "42")
	require.NoError(t, err)
	count := 0
	for _, call := range fake.asked() {
		if call == "event:42" {
			count++
		}
	}
	assert.Equal(t, 1, count, "the second open is served from the cache")
	missing, err := h.server.Sports.PublicEvent(ctx, "999")
	require.NoError(t, err)
	assert.Nil(t, missing)
}

func TestSportEventIsRateLimitedPerUser(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()))
	_, bearer := h.signIn()
	for range sports.EventsPerMinute {
		require.NotEqual(t, http.StatusTooManyRequests, h.do(http.MethodGet, "/v1/sports/events/42", bearer, nil).Code)
	}
	limited := h.do(http.MethodGet, "/v1/sports/events/42", bearer, nil)
	assert.Equal(t, http.StatusTooManyRequests, limited.Code)
	assert.Equal(t, "rate_limited", decode[map[string]any](t, limited)["code"])
}

// CON-001: following looks the id up at the provider, so it spends the same budget as an event.
func TestSportFollowIsRateLimitedPerUser(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()))
	_, bearer := h.signIn()
	for i := range sports.EventsPerMinute {
		code := h.do(http.MethodPut, fmt.Sprintf("/v1/me/sport-follows/team/%d", 900000+i), bearer, nil).Code
		require.NotEqual(t, http.StatusTooManyRequests, code)
	}
	assert.Equal(t, http.StatusTooManyRequests, h.do(http.MethodPut, "/v1/me/sport-follows/team/42", bearer, nil).Code)
}

func TestSportStandingsMarkFollowedTeams(t *testing.T) {
	fake := sportsProvider()
	premier := sports.Entity{Kind: sports.KindLeague, ID: "4328", Name: "English Premier League", Sport: "Soccer"}
	fake.entities["league:4328"] = premier
	fake.tables["4328"] = sports.Table{Season: sp("2026-2027"), Rows: []sports.StandingRow{
		{Rank: 1, Team: sports.Side{ID: sp("133604"), Name: "Arsenal"}, Points: ip(40), Note: sp("Promotion - Champions League")},
		{Rank: 2, Team: sports.Side{ID: sp("133613"), Name: "Manchester City"}, Points: ip(37)},
	}}
	h := newHarness(t, withSports(fake))
	_, bearer := h.signIn()
	require.Equal(t, http.StatusOK, h.do(http.MethodPut, "/v1/me/sport-follows/team/133604", bearer, nil).Code)
	require.Equal(t, http.StatusOK, h.do(http.MethodPut, "/v1/me/sport-follows/league/4387", bearer, nil).Code)
	require.Equal(t, http.StatusOK, h.do(http.MethodPut, "/v1/me/sport-follows/player/34215679", bearer, nil).Code)

	list := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/standings", bearer, nil))
	items := list["items"].([]any)
	var leagues []string
	for _, item := range items {
		leagues = append(leagues, item.(map[string]any)["leagueId"].(string))
	}
	assert.Equal(t, []string{"4387", "4328"}, leagues, "followed leagues first, then followed teams' leagues; no table for UFC")
	nbaTable := items[0].(map[string]any)
	assert.Equal(t, []any{}, nbaTable["rows"], "a league with no table is an empty one")
	table := items[1].(map[string]any)
	assert.Equal(t, "English Premier League", table["league"], "a team's league is named from its lookup")
	assert.Equal(t, "2026-2027", table["season"])
	rows := table["rows"].([]any)
	require.Len(t, rows, 2)
	assert.Equal(t, true, rows[0].(map[string]any)["isFavorite"])
	assert.Equal(t, false, rows[1].(map[string]any)["isFavorite"])
	assert.Equal(t, "Promotion - Champions League", rows[0].(map[string]any)["note"])

	one := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/leagues/4328/standings", bearer, nil))
	assert.Len(t, one["rows"], 2)
	assert.Equal(t, http.StatusNotFound, h.do(http.MethodGet, "/v1/sports/leagues/abc/standings", bearer, nil).Code)
}

func TestSportEventReadsACardsResults(t *testing.T) {
	fake := sportsProvider()
	result := "Main card\r\nWeight class \t\tMethod \tRound \tTime\r\n" +
		"Lightweight \tDiego Lopes \tdef. \tCharles Oliveira (c) \tKO (punches) \t1 \t0:58 \t\r\n" +
		"Heavyweight \tAlex Pereira \tvs. \tSergei Pavlovich \t\t\t"
	fake.events["2601530"] = sports.Event{
		ID: "2601530", Sport: "Fighting", Name: "UFC 335 Oliveira vs Lopes", LeagueID: sp("4443"), League: sp("UFC"),
		Day: "2026-12-12", Status: sports.StatusFinished, Result: &result,
	}
	fake.events["42"] = sampleMatch("42", "133604", "133615", "", "2026-10-18T14:00:00Z", "", ip(2), ip(0))
	h := newHarness(t, withSports(fake))
	_, bearer := h.signIn()
	card := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/events/2601530", bearer, nil))
	bouts := card["bouts"].([]any)
	require.Len(t, bouts, 1, "the fight not fought yet is not a result")
	bout := bouts[0].(map[string]any)
	assert.Equal(t, "Diego Lopes", bout["winner"])
	assert.Equal(t, "Charles Oliveira", bout["loser"], "the champion's mark is dropped")
	assert.Equal(t, "win", bout["outcome"])
	assert.Equal(t, "Main card", bout["segment"])
	assert.EqualValues(t, 1, bout["round"])

	match := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/events/42", bearer, nil))
	assert.Equal(t, []any{}, match["bouts"], "a match has no bouts")
}

func TestSportAlertsSwitch(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()))
	_, bearer := h.signIn()
	settings := decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/notifications", bearer, nil))
	assert.Equal(t, false, settings["sports"], "off until turned on")
	require.Equal(t, http.StatusOK, h.do(http.MethodPut, "/v1/me/notifications", bearer, map[string]any{"airing": true}).Code)
	settings = decode[map[string]any](t, h.do(http.MethodPut, "/v1/me/notifications", bearer, map[string]any{"sports": true}))
	assert.Equal(t, true, settings["sports"])
	assert.Equal(t, true, settings["airing"], "a switch left out keeps its value")
}

// SPT-014: a pinned match shows in Favorites on its day even in a league nobody follows, is
// marked on every signed-in view of it, and goes with an unpin. Pins stop at 50.
func TestSportPins(t *testing.T) {
	fake := sportsProvider()
	match := sampleMatch("2001", "41", "42", "4999", "2026-12-20T15:00:00Z", "", nil, nil)
	fake.events["2001"] = match
	for i := range sports.PinLimit {
		id := strconv.Itoa(3000 + i)
		fake.events[id] = sampleMatch(id, "51", "52", "4999", "2027-01-05T15:00:00Z", "", nil, nil)
	}
	fake.events["4000"] = sampleMatch("4000", "51", "52", "4999", "2027-01-06T15:00:00Z", "", nil, nil)
	clock := *instant("2026-12-19T10:00:00Z")
	h := newHarness(t, withSportsAt(fake, &clock))
	_, bearer := h.signIn()

	pinned := h.do(http.MethodPut, "/v1/me/sport-pins/2001", bearer, nil)
	require.Equal(t, http.StatusOK, pinned.Code, pinned.Body.String())
	pin := decode[map[string]any](t, pinned)
	assert.Equal(t, "Team 41 vs Team 42", pin["name"])
	assert.Equal(t, "2026-12-20", pin["day"])
	assert.Equal(t, true, pin["hasSides"])
	assert.Equal(t, http.StatusOK, h.do(http.MethodPut, "/v1/me/sport-pins/2001", bearer, nil).Code, "idempotent")

	day := decode[map[string]any](t, h.do(http.MethodGet,
		"/v1/sports/schedule?date=2026-12-20&tz=UTC&scope=favorites", bearer, nil))
	groups := day["groups"].([]any)
	require.Len(t, groups, 1, "a user with no follows still sees the match they starred")
	event := groups[0].(map[string]any)["events"].([]any)[0].(map[string]any)
	assert.Equal(t, "2001", event["id"])
	assert.Equal(t, true, event["isPinned"])
	assert.Equal(t, false, event["isFavorite"])

	detail := decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/events/2001", bearer, nil))
	assert.Equal(t, true, detail["event"].(map[string]any)["isPinned"])

	list := decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/sport-pins", bearer, nil))
	assert.Len(t, list["items"], 1)

	export := decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/export?format=json", bearer, nil))
	assert.Len(t, export["sports"].(map[string]any)["pins"], 1, "the export carries pins")

	assert.Equal(t, http.StatusNotFound, h.do(http.MethodPut, "/v1/me/sport-pins/9999", bearer, nil).Code)
	assert.Equal(t, http.StatusNotFound, h.do(http.MethodPut, "/v1/me/sport-pins/abc", bearer, nil).Code)

	// Fill to the limit (one is already pinned), then one more is refused.
	for i := range sports.PinLimit - 1 {
		res := h.do(http.MethodPut, "/v1/me/sport-pins/"+strconv.Itoa(3000+i), bearer, nil)
		require.Equal(t, http.StatusOK, res.Code, res.Body.String())
		clock = clock.Add(2 * time.Second) // the per-user event limit
	}
	over := h.do(http.MethodPut, "/v1/me/sport-pins/4000", bearer, nil)
	assert.Equal(t, http.StatusConflict, over.Code)
	assert.Contains(t, over.Body.String(), "too_many_pins")

	assert.Equal(t, http.StatusNoContent, h.do(http.MethodDelete, "/v1/me/sport-pins/2001", bearer, nil).Code)
	detail = decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/events/2001", bearer, nil))
	assert.Equal(t, false, detail["event"].(map[string]any)["isPinned"])

	// A week after its day a pin is gone, before the prune runs.
	clock = *instant("2027-01-14T10:00:00Z")
	list = decode[map[string]any](t, h.do(http.MethodGet, "/v1/me/sport-pins", bearer, nil))
	assert.Empty(t, list["items"])
}
