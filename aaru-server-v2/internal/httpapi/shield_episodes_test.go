package httpapi

import (
	"context"
	"net/http"
	"strconv"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// Spoiler-Shield on episodes (FLD-005): one not watched keeps its name, synopsis and still on the
// server, whichever route, tool or addon asks.

// shieldedShow is a show in progress: episode 1 watched, 2 and 3 out, 4 tonight, 5 next week.
// Each is named "Twist n", its synopsis is "Ending n" and its still is frame-n.
func shieldedShow(t *testing.T, tweak ...func(*Deps)) (*libEnv, uuid.UUID) {
	t.Helper()
	e, _ := newMCPEnv(t, tweak...)
	show := e.seedShow("Andor", false, "returning", 50, -20, -10, -1, 0.1, 6)
	_, err := e.pool.Exec(context.Background(), `UPDATE show_episodes SET name = 'Twist ' || episode, overview = 'Ending ' || episode,
		still_url = 'https://image.tmdb.org/frame-' || episode || '.jpg' WHERE title_id = $1`, show)
	require.NoError(t, err)
	item := e.harness.addItem(e.user, show, "in_progress", true)
	e.harness.tick(item, 1, 1, true)
	return e, show
}

// episodeAnswers is everything that speaks of the show's episodes: the routes, the tools an
// outside agent calls, and the Stremio addon.
func (e *libEnv) episodeAnswers(show uuid.UUID) map[string]string {
	e.t.Helper()
	out := map[string]string{}
	get := func(name, path string) {
		rec := e.send(http.MethodGet, path, nil)
		require.Equal(e.t, http.StatusOK, rec.Code, name+": "+rec.Body.String())
		out[name] = rec.Body.String()
	}
	id := show.String()
	now := time.Now()
	get("title", "/v1/titles/"+id)
	get("calendar", calendarPath(now.Add(-30*day), now.Add(10*day)))
	get("up next", "/v1/up-next")
	get("watching", "/v1/library/watching")
	get("tonight", "/v1/tonight?tz=UTC")

	resolved := e.send(http.MethodPost, "/v1/titles/resolve", map[string]any{"titleId": id, "type": "show", "title": "Andor", "ids": map[string]any{}})
	require.Equal(e.t, http.StatusOK, resolved.Code, resolved.Body.String())
	out["resolve"] = resolved.Body.String()

	list := e.json(http.MethodPost, "/v1/lists", map[string]any{"name": "Star Wars"})["id"].(string)
	added := e.send(http.MethodPost, "/v1/lists/"+list+"/items", map[string]any{"mediaRef": map[string]any{"titleId": id, "type": "show", "title": "Andor", "ids": map[string]any{}}})
	require.Equal(e.t, http.StatusOK, added.Code, added.Body.String())
	out["added to a list"] = added.Body.String()
	get("list", "/v1/lists/"+list)

	token := e.connect(nil)
	for name, call := range map[string]struct {
		tool string
		args map[string]any
	}{
		"mcp title": {"search_titles", map[string]any{"titleId": id}}, "mcp airs": {"list_airs", map[string]any{}},
		"mcp up next": {"list_airs", map[string]any{"view": "up_next"}},
	} {
		rec := e.send(http.MethodPost, "/v1/mcp", map[string]any{
			"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": map[string]any{"name": call.tool, "arguments": call.args},
		}, token)
		require.Equal(e.t, http.StatusOK, rec.Code, rec.Body.String())
		require.NotContains(e.t, rec.Body.String(), `"isError":true`, name)
		out[name] = rec.Body.String()
	}
	secret, _ := e.connectStremio(false)
	meta := e.stremioGet("/stremio/" + secret + "/meta/series/aaru%3A" + id + ".json")
	require.Equal(e.t, http.StatusOK, meta.Code, meta.Body.String())
	out["stremio"] = meta.Body.String()
	return out
}

func tells(body string, episode int) bool {
	n := strconv.Itoa(episode)
	return strings.Contains(body, "Twist "+n) || strings.Contains(body, "Ending "+n) || strings.Contains(body, "frame-"+n)
}

func TestNothingTellsOfAnEpisodeNotWatched(t *testing.T) {
	e, show := shieldedShow(t)
	for name, body := range e.episodeAnswers(show) {
		told := false
		for episode := 2; episode <= 5; episode++ {
			told = told || tells(body, episode)
		}
		assert.True(t, told, "the rig has something to hide in "+name)
		assert.NotContains(t, strings.ToLower(body), `hidden"`, name)
	}

	e.shieldOn(e.bearer, false, false, true)
	hidden := e.episodeAnswers(show)
	for name, body := range hidden {
		for episode := 2; episode <= 5; episode++ {
			assert.False(t, tells(body, episode), "%s tells of episode %d", name, episode)
		}
	}
	for _, name := range []string{"title", "resolve", "calendar", "mcp title", "stremio"} {
		assert.True(t, tells(hidden[name], 1), "the watched one stays in "+name)
	}
	assert.Contains(t, hidden["stremio"], "Episode 2", "a player still needs something to show")
	for name, mark := range map[string]string{
		"title": `"hidden":true`, "calendar": `"hidden":true`, "list": `"hidden":true`, "up next": `"nextHidden":true`,
		"watching": `"nextHidden":true`, "tonight": `"episodeHidden":true`,
	} {
		assert.Contains(t, hidden[name], mark, name)
	}
}

func TestARevealShowsOneEpisodeAndNoOther(t *testing.T) {
	e, show := shieldedShow(t)
	e.shieldOn(e.bearer, false, false, true)
	path := "/v1/titles/" + show.String() + "/episodes/1/"
	for range 2 {
		shown := e.json(http.MethodPost, path+"2/reveal", nil)
		assert.Equal(t, "Twist 2", shown["name"])
		assert.Equal(t, "Ending 2", shown["overview"])
		assert.NotContains(t, shown, "hidden")
	}
	page := e.send(http.MethodGet, "/v1/titles/"+show.String(), nil).Body.String()
	assert.True(t, tells(page, 2), "it stays revealed")
	assert.False(t, tells(page, 3))
	assert.Equal(t, http.StatusNotFound, e.send(http.MethodPost, path+"99/reveal", nil).Code)
	assert.Equal(t, http.StatusNotFound, e.send(http.MethodPost, "/v1/titles/"+uuid.NewString()+"/episodes/1/1/reveal", nil).Code)
}

func TestOneShowIsHiddenOrShownApartFromTheRest(t *testing.T) {
	e, show := shieldedShow(t)
	page := func() string { return e.send(http.MethodGet, "/v1/titles/"+show.String(), nil).Body.String() }
	apart := func(hide bool) {
		rec := e.send(http.MethodPut, shieldPath+"/overrides/show/"+show.String(), map[string]any{"hide": hide})
		require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	}
	apart(true)
	assert.False(t, tells(page(), 2), "hidden with every switch off")
	e.shieldOn(e.bearer, false, false, true)
	apart(false)
	assert.True(t, tells(page(), 2), "shown with the switch on")
}

func TestAFinishedShowHidesNothingThoughNoEpisodeIsTicked(t *testing.T) {
	e, _ := shieldedShow(t)
	done := e.seedShow("Heat", false, "ended", 50, -20, -10)
	e.harness.addItem(e.user, done, "finished", false) // as an import leaves it
	e.shieldOn(e.bearer, false, false, true)
	assert.Contains(t, e.send(http.MethodGet, "/v1/titles/"+done.String(), nil).Body.String(), `"name":"Heat 2"`)
}
