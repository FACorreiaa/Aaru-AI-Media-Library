package httpapi

import (
	"aaru-go-api/internal/catalog"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/shield"
	"context"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// Spoiler-Shield (FLD-005): the switches, what is set apart from them, and the export.

const shieldPath = "/v1/me/spoiler-shield"

func TestTheShieldIsOffUntilItIsTurnedOn(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()))
	_, bearer := h.signIn()
	_, other := h.signIn()
	off := map[string]any{"hideScores": false, "hideLength": false, "hideEpisodes": false, "overrides": []any{}}
	assert.Equal(t, off, decode[map[string]any](t, h.do(http.MethodGet, shieldPath, bearer, nil)))

	rec := h.do(http.MethodPut, shieldPath, bearer, map[string]any{"hideScores": true, "hideLength": false, "hideEpisodes": true})
	require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	on := map[string]any{"hideScores": true, "hideLength": false, "hideEpisodes": true, "overrides": []any{}}
	assert.Equal(t, on, decode[map[string]any](t, rec))
	assert.Equal(t, on, decode[map[string]any](t, h.do(http.MethodGet, shieldPath, bearer, nil)))
	assert.Equal(t, off, decode[map[string]any](t, h.do(http.MethodGet, shieldPath, other, nil)), "another account's is its own")

	assert.Equal(t, http.StatusBadRequest, h.do(http.MethodPut, shieldPath, bearer, map[string]any{"hideScores": true}).Code)
	assert.Equal(t, http.StatusUnauthorized, h.do(http.MethodGet, shieldPath, "nope", nil).Code)
}

func TestAShowATeamAndALeagueAreSetApart(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()), func(d *Deps) { d.Catalog = catalog.NewKit(d.Pool, catalog.Providers{}, d.Log) })
	_, bearer := h.signIn()
	show, film := h.seedShow("Severance", false, "returning", 50, -1), h.seedTitle("movie", "Arrival")
	put := func(path string, hide bool) (int, map[string]any) {
		rec := h.do(http.MethodPut, shieldPath+"/overrides/"+path, bearer, map[string]any{"hide": hide})
		return rec.Code, decode[map[string]any](t, rec)
	}
	code, saved := put("team/133604", false)
	assert.Equal(t, http.StatusOK, code)
	assert.Equal(t, map[string]any{"kind": "team", "ref": "133604", "name": "Arsenal", "hide": false}, saved)
	code, _ = put("league/4387", true)
	assert.Equal(t, http.StatusOK, code)
	code, _ = put("show/"+strings.ToUpper(show.String()), true)
	assert.Equal(t, http.StatusOK, code)
	code, _ = put("show/"+strings.ReplaceAll(show.String(), "-", ""), true)
	assert.Equal(t, http.StatusOK, code)
	code, _ = put("show/"+show.String(), false)
	assert.Equal(t, http.StatusOK, code, "the same show, however its id is written")

	names := func() []string {
		var out []string
		for _, o := range decode[map[string]any](t, h.do(http.MethodGet, shieldPath, bearer, nil))["overrides"].([]any) {
			o := o.(map[string]any)
			word := " shown"
			if o["hide"].(bool) {
				word = " hidden"
			}
			out = append(out, o["name"].(string)+word)
		}
		return out
	}
	assert.Equal(t, []string{"NBA hidden", "Severance shown", "Arsenal shown"}, names())

	for _, unknown := range []string{"team/999", "team/abc", "show/" + uuid.NewString(), "show/abc", "show/" + film.String()} {
		code, _ := put(unknown, true)
		assert.Equal(t, http.StatusNotFound, code, unknown)
	}
	code, _ = put("player/34215679", true)
	assert.Equal(t, http.StatusBadRequest, code, "a player is not set apart")

	for range 2 {
		assert.Equal(t, http.StatusNoContent, h.do(http.MethodDelete, shieldPath+"/overrides/show/"+show.String(), bearer, nil).Code)
	}
	assert.Equal(t, []string{"NBA hidden", "Arsenal shown"}, names())
}

func TestATeamCannotBeSetApartWithSportsOff(t *testing.T) {
	h := newHarness(t)
	_, bearer := h.signIn()
	rec := h.do(http.MethodPut, shieldPath+"/overrides/team/133604", bearer, map[string]any{"hide": true})
	assert.Equal(t, http.StatusServiceUnavailable, rec.Code)
}

func TestSavingTheSwitchesKeepsWhatIsApartAndWhatWasRevealed(t *testing.T) {
	h := newHarness(t)
	user, _ := h.signIn()
	other, _ := h.signIn()
	ctx, store, now := context.Background(), h.server.Shield, time.Now()
	episode := shield.Episode{Title: uuid.New(), Key: core.EpisodeKey{Season: 1, Episode: 2}}
	require.NoError(t, store.Save(ctx, user, shield.Settings{Scores: true, Episodes: true}, now))
	require.NoError(t, store.SetApart(ctx, user, shield.Override{Kind: shield.KindLeague, Ref: "9", Name: "League", Hide: false}, now))
	for range 2 {
		require.NoError(t, store.RevealMatch(ctx, user, "42", now))
		require.NoError(t, store.RevealEpisode(ctx, user, episode, now))
	}
	require.NoError(t, store.Save(ctx, user, shield.Settings{}, now))
	require.NoError(t, store.Save(ctx, user, shield.Settings{Scores: true, Episodes: true}, now))

	all, err := store.ForAll(ctx, []uuid.UUID{user, other})
	require.NoError(t, err)
	mine := all[user]
	assert.False(t, mine.HidesScore(shield.Match{ID: "42", Begun: true}), "still revealed")
	assert.True(t, mine.HidesScore(shield.Match{ID: "43", Begun: true}))
	assert.False(t, mine.HidesTable("9"), "still set apart")
	assert.False(t, mine.HidesEpisode(episode, false))
	assert.Nil(t, all[other], "nothing stored hides nothing")
	reveals, err := store.Reveals(ctx, user)
	require.NoError(t, err)
	assert.Len(t, reveals, 2, "revealing twice is one reveal")
}

func TestPastTheLimitNothingMoreIsSetApart(t *testing.T) {
	h := newHarness(t)
	user, _ := h.signIn()
	ctx, store, now := context.Background(), h.server.Shield, time.Now()
	_, err := h.pool.Exec(ctx, `INSERT INTO spoiler_shield_overrides (user_id, kind, ref, name, hide, updated_at)
SELECT $1, 'team', n::text, 'Team', true, now() FROM generate_series(1, $2::int) n`, user, shield.OverrideLimit)
	require.NoError(t, err)
	err = store.SetApart(ctx, user, shield.Override{Kind: shield.KindLeague, Ref: "1", Name: "League", Hide: true}, now)
	require.ErrorIs(t, err, shield.ErrTooManyOverrides)
	assert.NoError(t, store.SetApart(ctx, user, shield.Override{Kind: shield.KindTeam, Ref: "1", Name: "Team", Hide: false}, now), "one that is there can change")
}

func TestTheShieldIsInTheExportAndGoesWithTheAccount(t *testing.T) {
	h := newHarness(t, withSports(sportsProvider()))
	user, bearer := h.signIn()
	ctx, store, now := context.Background(), h.server.Shield, time.Now()
	title := uuid.New()
	require.NoError(t, store.Save(ctx, user, shield.Settings{Length: true}, now))
	require.NoError(t, store.SetApart(ctx, user, shield.Override{Kind: shield.KindTeam, Ref: "133604", Name: "Arsenal", Hide: true}, now))
	require.NoError(t, store.RevealMatch(ctx, user, "42", now))
	require.NoError(t, store.RevealEpisode(ctx, user, shield.Episode{Title: title, Key: core.EpisodeKey{Season: 3, Episode: 7}}, now.Add(time.Second)))

	rec := h.do(http.MethodGet, "/v1/me/export?format=json", bearer, nil)
	require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	out := decode[map[string]any](t, rec)["spoilerShield"].(map[string]any)
	kept := out["shield"].(map[string]any)
	assert.Equal(t, true, kept["hideLength"])
	assert.Len(t, kept["overrides"], 1)
	reveals := out["reveals"].([]any)
	require.Len(t, reveals, 2)
	assert.Equal(t, "42", reveals[0].(map[string]any)["sportEventId"])
	episode := reveals[1].(map[string]any)
	assert.Equal(t, strings.ToUpper(title.String()), strings.ToUpper(episode["titleId"].(string)))
	assert.Equal(t, []any{3.0, 7.0}, []any{episode["season"], episode["episode"]})

	_, err := h.pool.Exec(ctx, `DELETE FROM users WHERE id = $1`, user)
	require.NoError(t, err)
	for _, table := range []string{"spoiler_shields", "spoiler_shield_overrides", "spoiler_reveals"} {
		assert.Zero(t, h.rowCount("SELECT count(*) FROM "+table+" WHERE user_id = $1", user), table)
	}
}
