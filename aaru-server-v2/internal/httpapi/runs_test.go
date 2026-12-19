package httpapi

import (
	"aaru-go-api/internal/catalog"
	"context"
	"net/http"
	"testing"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// pointsOf is the user's net points for one ledger kind (revokes are negative rows).
func (e *libEnv) pointsOf(kind string) int {
	e.t.Helper()
	var n int
	require.NoError(e.t, e.pool.QueryRow(context.Background(),
		`SELECT COALESCE(sum(points), 0)::int FROM points_events WHERE user_id = $1 AND kind = $2`, e.user, kind).Scan(&n))
	return n
}

// hasBadge is true while the user holds the badge at any tier.
func (e *libEnv) hasBadge(badge string) bool {
	e.t.Helper()
	var n int
	require.NoError(e.t, e.pool.QueryRow(context.Background(),
		`SELECT count(*)::int FROM user_badges WHERE user_id = $1 AND badge = $2`, e.user, badge).Scan(&n))
	return n > 0
}

func (e *libEnv) undo(actionID string) {
	e.t.Helper()
	rec := e.send(http.MethodPost, "/v1/actions/"+actionID+"/undo", nil)
	require.Equal(e.t, http.StatusOK, rec.Code, rec.Body.String())
}

func (e *libEnv) runAction(rec interface{ Header() http.Header }) string {
	e.t.Helper()
	id := rec.Header().Get("Aaru-Action")
	require.NotEmpty(e.t, id)
	return id
}

func TestLoggingAFilmRewatchEarnsAndUndoTakesItBack(t *testing.T) {
	env := newLibEnv(t)
	env.evaluated(env.user)
	item := env.add("movie", env.stubMovie("Arrival"), "finished")

	rec := env.send(http.MethodPost, "/v1/library/items/"+item+"/runs", map[string]any{"mode": "log"})
	require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	entry := decode[map[string]any](t, rec)
	assert.EqualValues(t, 1, entry["revisitCount"])
	assert.Nil(t, entry["activeRun"])
	assert.Len(t, entry["runs"], 1)
	assert.Equal(t, "finished", entry["status"], "a rewatch never moves the item's status")
	assert.Equal(t, 15, env.pointsOf("rewatch_finished"))
	assert.True(t, env.hasBadge("first_rewatch_film"))

	env.undo(env.runAction(rec))
	got := env.json(http.MethodGet, "/v1/library/items/"+item, nil)
	assert.EqualValues(t, 0, got["revisitCount"])
	assert.Nil(t, got["runs"])
	assert.Equal(t, 0, env.pointsOf("rewatch_finished"))
	assert.False(t, env.hasBadge("first_rewatch_film"))
}

func TestARunNeedsAFinishedTitleAndOnlyOneIsOpen(t *testing.T) {
	env := newLibEnv(t)
	unfinished := env.add("movie", env.stubMovie("Heat"), "in_progress")
	rec := env.send(http.MethodPost, "/v1/library/items/"+unfinished+"/runs", map[string]any{"mode": "log"})
	assert.Equal(t, http.StatusUnprocessableEntity, rec.Code, rec.Body.String())

	show := env.add("show", env.stubShow("Dark", catalog.StatusEnded, 1, 3, false), "in_progress")
	env.json(http.MethodPost, "/v1/library/items/"+show+"/watched", nil)
	env.json(http.MethodPost, "/v1/library/items/"+show+"/runs", map[string]any{})
	rec = env.send(http.MethodPost, "/v1/library/items/"+show+"/runs", map[string]any{"mode": "start"})
	assert.Equal(t, http.StatusConflict, rec.Code, rec.Body.String())
	// Logging a past rewatch while one is open is fine.
	rec = env.send(http.MethodPost, "/v1/library/items/"+show+"/runs", map[string]any{"mode": "log"})
	assert.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
}

func TestAShowRewatchTicksItsOwnEpisodesAndFinishesOnTheLast(t *testing.T) {
	env := newLibEnv(t)
	env.evaluated(env.user)
	item := env.add("show", env.stubShow("Severance", catalog.StatusEnded, 1, 3, false), "in_progress")
	env.json(http.MethodPost, "/v1/library/items/"+item+"/watched", nil)
	require.Equal(t, 3, env.watchedCount(item))

	started := env.json(http.MethodPost, "/v1/library/items/"+item+"/runs", map[string]any{"mode": "start"})
	runID := started["activeRun"].(map[string]any)["id"].(string)
	path := "/v1/library/items/" + item + "/runs/" + runID + "/episodes/1/"

	env.json(http.MethodPut, path+"1", map[string]any{"watched": true})
	entry := env.json(http.MethodPut, path+"2", map[string]any{"watched": true})
	progress := entry["activeRun"].(map[string]any)["progress"].(map[string]any)
	assert.EqualValues(t, 2, progress["watchedCount"])
	assert.EqualValues(t, 3, progress["airedCount"])
	assert.Equal(t, 3, env.watchedCount(item), "the first watch's ticks stay as they were")
	assert.Equal(t, 10, env.pointsOf("rewatch_episode"))

	rec := env.send(http.MethodPut, path+"3", map[string]any{"watched": true})
	require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	entry = decode[map[string]any](t, rec)
	assert.Nil(t, entry["activeRun"], "the last aired episode finishes the run")
	assert.EqualValues(t, 1, entry["revisitCount"])
	assert.Equal(t, 15, env.pointsOf("rewatch_finished"))
	assert.True(t, env.hasBadge("first_rewatch_show"))

	// One undo takes back the last tick and the finish together.
	env.undo(env.runAction(rec))
	got := env.json(http.MethodGet, "/v1/library/items/"+item, nil)
	require.NotNil(t, got["activeRun"])
	assert.EqualValues(t, 0, got["revisitCount"])
	assert.EqualValues(t, 2, got["activeRun"].(map[string]any)["progress"].(map[string]any)["watchedCount"])
	assert.Equal(t, 10, env.pointsOf("rewatch_episode"))
	assert.Equal(t, 0, env.pointsOf("rewatch_finished"))
	assert.False(t, env.hasBadge("first_rewatch_show"))
}

func TestDeletingARunIsUndoneWithItsTicks(t *testing.T) {
	env := newLibEnv(t)
	item := env.add("show", env.stubShow("Fargo", catalog.StatusEnded, 2, 2, false), "in_progress")
	env.json(http.MethodPost, "/v1/library/items/"+item+"/watched", nil)
	started := env.json(http.MethodPost, "/v1/library/items/"+item+"/runs", map[string]any{"mode": "start"})
	runID := started["activeRun"].(map[string]any)["id"].(string)
	env.json(http.MethodPost, "/v1/library/items/"+item+"/runs/"+runID+"/seasons/1/watched", nil)
	assert.Equal(t, 10, env.pointsOf("rewatch_episode"))

	rec := env.send(http.MethodDelete, "/v1/library/items/"+item+"/runs/"+runID, nil)
	require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	assert.Nil(t, decode[map[string]any](t, rec)["activeRun"])
	assert.Equal(t, 0, env.pointsOf("rewatch_episode"))

	env.undo(env.runAction(rec))
	got := env.json(http.MethodGet, "/v1/library/items/"+item, nil)
	active := got["activeRun"].(map[string]any)
	assert.Equal(t, runID, active["id"])
	assert.EqualValues(t, 2, active["progress"].(map[string]any)["watchedCount"])
	assert.Equal(t, 10, env.pointsOf("rewatch_episode"))
	var ticks int
	require.NoError(t, env.pool.QueryRow(context.Background(),
		`SELECT count(*)::int FROM library_run_episodes WHERE run_id = $1`, uuid.MustParse(runID)).Scan(&ticks))
	assert.Equal(t, 2, ticks)
}
