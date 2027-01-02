package httpapi

import (
	"aaru-go-api/internal/sports"
	"net/http"
	"testing"
	"time"

	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// Spoiler-Shield on the Sports tab (FLD-005): what tells a result leaves no route until it is
// revealed.

// spoilers are what no answer may hold while scores and length are hidden: the keys that carry
// them, and the one winner the rig knows.
var spoilers = []string{`"score"`, `"progress"`, `"points"`, `"winner"`, "Zed Winnerson"}

var sportRoutes = []string{
	"/v1/sports/favorites", "/v1/sports/schedule?date=2026-10-24", "/v1/sports/events/501", "/v1/sports/events/502",
	"/v1/sports/events/503", "/v1/sports/entities/team/133604", "/v1/sports/entities/league/4328",
	"/v1/sports/standings", "/v1/sports/leagues/4328/standings", "/v1/me/sport-pins",
}

// Scores and points no other number in an answer could be.
const (
	liveScore   = 7341
	finalScore  = 8652
	tablePoints = 9753
)

// shieldedDay is a provider on a day with a match being played (501), one over (502), a card with a
// fight posted (503) and a match to come (504), and the clock it is that day by.
func shieldedDay() (*fakeSports, *time.Time) {
	fake := sportsProvider()
	now := instant("2026-10-24T15:00:00Z")
	league := sports.Entity{Kind: sports.KindLeague, ID: "4328", Name: "Premier League", Sport: "Soccer", LeagueID: sp("4328")}
	ufc := sports.Entity{Kind: sports.KindLeague, ID: "4443", Name: "UFC", Sport: "Fighting", LeagueID: sp("4443")}
	fake.entities["league:4328"], fake.entities["league:4443"] = league, ufc
	live := sampleMatch("501", "133604", "133615", "", "2026-10-24T14:00:00Z", sports.StatusLive, ip(liveScore), ip(0))
	live.Progress = sp("67")
	over := sampleMatch("502", "2", "133604", "", "2026-10-24T10:00:00Z", sports.StatusFinished, ip(finalScore), ip(finalScore))
	fights := "Main card\r\nLightweight \tZed Winnerson \tdef. \tMax Loserman \tKO (punches) \t1 \t0:58\r\n"
	card := sports.Event{
		ID: "503", Sport: "Fighting", Name: "UFC 333", LeagueID: sp("4443"), League: sp("UFC"),
		StartsAt: instant("2026-10-24T12:00:00Z"), Day: "2026-10-24", Status: sports.StatusLive, Result: &fights,
	}
	next := sampleMatch("504", "133604", "9", "", "2026-11-01T15:00:00Z", "", nil, nil)
	for _, e := range []sports.Event{live, over, card, next} {
		fake.events[e.ID] = e
	}
	fake.liveEvents = []sports.Event{live}
	fake.days["4328:2026-10-24"] = []sports.Event{live, over}
	fake.days["4443:2026-10-24"] = []sports.Event{card}
	for _, of := range []string{"team:133604", "league:4328"} {
		fake.schedules["next:"+of] = []sports.Event{live, next}
		fake.schedules["previous:"+of] = []sports.Event{over}
	}
	fake.tables["4328"] = sports.Table{Rows: []sports.StandingRow{{Rank: 1, Team: sports.Side{ID: sp("133604"), Name: "Arsenal"}, Points: ip(tablePoints)}}}
	return fake, now
}

// shieldedSports is a signed-in user who follows Arsenal, its league and the UFC on that day.
func shieldedSports(t *testing.T) (*harness, string) {
	t.Helper()
	h := newHarness(t, withSportsAt(shieldedDay()))
	_, bearer := h.signIn()
	h.followShieldedDay(bearer)
	return h, bearer
}

func (h *harness) followShieldedDay(bearer string) {
	h.t.Helper()
	for _, follow := range []string{"team/133604", "league/4328", "league/4443"} {
		rec := h.do(http.MethodPut, "/v1/me/sport-follows/"+follow, bearer, nil)
		require.Equal(h.t, http.StatusOK, rec.Code, rec.Body.String())
	}
	require.Equal(h.t, http.StatusOK, h.do(http.MethodPut, "/v1/me/sport-pins/501", bearer, nil).Code)
}

func (h *harness) shieldOn(bearer string, scores, length, episodes bool) {
	h.t.Helper()
	rec := h.do(http.MethodPut, shieldPath, bearer, map[string]any{"hideScores": scores, "hideLength": length, "hideEpisodes": episodes})
	require.Equal(h.t, http.StatusOK, rec.Code, rec.Body.String())
}

// sportAnswers is every sports route's answer, once nothing in it is still being fetched.
func (h *harness) sportAnswers(bearer string) map[string]string {
	h.t.Helper()
	out := map[string]string{}
	for _, route := range sportRoutes {
		require.Eventually(h.t, func() bool {
			rec := h.do(http.MethodGet, route, bearer, nil)
			require.Equal(h.t, http.StatusOK, rec.Code, route+": "+rec.Body.String())
			out[route] = rec.Body.String()
			return !assert.ObjectsAreEqual(true, decode[map[string]any](h.t, rec)["pending"])
		}, 5*time.Second, 200*time.Millisecond, route)
	}
	return out
}

func TestNoSportsRouteTellsAResultWhileTheShieldIsOn(t *testing.T) {
	h, bearer := shieldedSports(t)
	before := h.sportAnswers(bearer)
	all := ""
	for _, body := range before {
		assert.NotContains(t, body, `"hidden"`)
		all += body
	}
	for _, s := range spoilers {
		require.Contains(t, all, s, "the rig has something to hide")
	}

	h.shieldOn(bearer, true, true, false)
	for route, body := range h.sportAnswers(bearer) {
		for _, s := range spoilers {
			assert.NotContains(t, body, s, route)
		}
	}
	for _, id := range []string{"501", "502", "503"} {
		event := h.sportEvent(bearer, id)["event"].(map[string]any)
		assert.Equal(t, true, event["hidden"], id)
		assert.NotEmpty(t, event["status"], "whether it is over is not a spoiler")
	}
	assert.NotContains(t, h.sportEvent(bearer, "504")["event"], "hidden", "it has not begun")

	h.shieldOn(bearer, false, false, false)
	assert.Equal(t, before, h.sportAnswers(bearer), "off is exactly as it was")
}

func (h *harness) sportEvent(bearer, id string) map[string]any {
	h.t.Helper()
	rec := h.do(http.MethodGet, "/v1/sports/events/"+id, bearer, nil)
	require.Equal(h.t, http.StatusOK, rec.Code, rec.Body.String())
	return decode[map[string]any](h.t, rec)
}

func TestARevealShowsOneMatchAndNoOther(t *testing.T) {
	h, bearer := shieldedSports(t)
	h.shieldOn(bearer, true, true, false)
	for range 2 {
		rec := h.do(http.MethodPost, "/v1/sports/events/502/reveal", bearer, nil)
		require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
		event := decode[map[string]any](t, rec)["event"].(map[string]any)
		assert.InDelta(t, finalScore, event["home"].(map[string]any)["score"], 0)
		assert.NotContains(t, event, "hidden")
	}
	assert.NotContains(t, h.sportEvent(bearer, "502")["event"], "hidden", "it stays revealed")
	assert.Equal(t, true, h.sportEvent(bearer, "501")["event"].(map[string]any)["hidden"])

	card := decode[map[string]any](t, h.do(http.MethodPost, "/v1/sports/events/503/reveal", bearer, nil))
	assert.Len(t, card["bouts"], 1)

	require.Equal(t, http.StatusOK, h.do(http.MethodPost, "/v1/sports/events/504/reveal", bearer, nil).Code)
	assert.Equal(t, 2, h.rowCount("SELECT count(*) FROM spoiler_reveals"), "nothing to show yet, so nothing is remembered")
	assert.Equal(t, http.StatusNotFound, h.do(http.MethodPost, "/v1/sports/events/999/reveal", bearer, nil).Code)
	assert.Equal(t, http.StatusNotFound, h.do(http.MethodPost, "/v1/sports/events/abc/reveal", bearer, nil).Code)
}

func TestScoresHiddenAloneKeepTheClock(t *testing.T) {
	h, bearer := shieldedSports(t)
	h.shieldOn(bearer, true, false, false)
	event := h.sportEvent(bearer, "501")["event"].(map[string]any)
	assert.Equal(t, "67", event["progress"])
	assert.NotContains(t, event["home"], "score")

	h.shieldOn(bearer, false, true, false)
	event = h.sportEvent(bearer, "501")["event"].(map[string]any)
	assert.NotContains(t, event, "progress")
	assert.InDelta(t, liveScore, event["home"].(map[string]any)["score"], 0)
	assert.Equal(t, true, event["hidden"])
}

func TestALeagueShownShowsItsTableAndMatches(t *testing.T) {
	h, bearer := shieldedSports(t)
	h.shieldOn(bearer, true, true, false)
	table := func() map[string]any {
		return decode[map[string]any](t, h.do(http.MethodGet, "/v1/sports/leagues/4328/standings", bearer, nil))
	}
	assert.Equal(t, true, table()["hidden"])
	assert.Empty(t, table()["rows"])
	require.Equal(t, http.StatusOK, h.do(http.MethodPut, shieldPath+"/overrides/league/4328", bearer, map[string]any{"hide": false}).Code)
	assert.NotContains(t, table(), "hidden")
	assert.Len(t, table()["rows"], 1)
	assert.NotContains(t, h.sportEvent(bearer, "502")["event"], "hidden")
	assert.Equal(t, true, h.sportEvent(bearer, "503")["event"].(map[string]any)["hidden"], "another league's stays hidden")
}

func TestAHiddenLengthLeavesAFightsRoundAndTimeOut(t *testing.T) {
	h, bearer := shieldedSports(t)
	bout := func() map[string]any {
		rec := h.do(http.MethodGet, "/v1/sports/events/503", bearer, nil)
		require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
		return decode[map[string]any](t, rec)["bouts"].([]any)[0].(map[string]any)
	}
	assert.Contains(t, bout(), "round")
	h.shieldOn(bearer, false, true, false)
	fight := bout()
	assert.Equal(t, "Zed Winnerson", fight["winner"])
	assert.NotContains(t, fight, "round")
	assert.NotContains(t, fight, "time")
}
