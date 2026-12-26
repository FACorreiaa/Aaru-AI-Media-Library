package httpapi

import (
	"aaru-go-api/internal/catalog"
	"aaru-go-api/internal/core"
	"context"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// PROG-008 (owner, 2026-12-25): a show with nothing left to watch and no dated episode coming is
// Watched, however it got there; it goes back to Watching when a new episode has an air date.

func (e *libEnv) tick(item, season, episode string, watched bool) map[string]any {
	e.t.Helper()
	return e.json(http.MethodPut, patchPath(item)+"/episodes/"+season+"/"+episode, map[string]any{"watched": watched})
}

// settle is one pass of the library-reopen worker's finishing half at now.
func (e *libEnv) settle(now time.Time) int {
	e.t.Helper()
	moved, err := e.server.Library.Store.FinishCaughtUp(context.Background(), now)
	require.NoError(e.t, err)
	return len(moved)
}

// loadEpisodes is the catalog refresh an imported show waits for: its import knows no episode list.
func (e *libEnv) loadEpisodes(item string) {
	e.t.Helper()
	_, err := e.server.Library.ShowContext(context.Background(), uuid.MustParse(item), e.user)
	require.NoError(e.t, err)
}

func (e *libEnv) finishedAt(item string) *time.Time {
	e.t.Helper()
	var at *time.Time
	require.NoError(e.t, e.pool.QueryRow(context.Background(),
		`SELECT finished_at FROM library_items WHERE id = $1`, uuid.MustParse(item)).Scan(&at))
	return at
}

func TestTheLastTickOfARunningShowFinishesIt(t *testing.T) { // Slow Horses as it was, 2026-12-25
	env := newLibEnv(t)
	show := env.add("show", env.stubShow("Slow Horses", catalog.StatusReturning, 1, 3, false))
	env.tick(show, "1", "1", true)
	env.tick(show, "1", "2", true)
	assert.Equal(t, "in_progress", env.status(show))
	env.tick(show, "1", "3", true)
	assert.Equal(t, "finished", env.status(show), "nobody tapped Watched: the last tick does it")
	require.NotNil(t, env.finishedAt(show))

	env.undo(env.latestAction())
	assert.Equal(t, "in_progress", env.status(show), "one action: Undo takes the tick and the status back")
	assert.Equal(t, 2, env.watchedCount(show))

	env.json(http.MethodPost, patchPath(show)+"/seasons/1/watched", nil)
	assert.Equal(t, "finished", env.status(show), "a season tick too")
}

func TestAShowWithADatedEpisodeOrAFreshOneStaysWatching(t *testing.T) { // PROG-008
	env := newLibEnv(t)
	dated := env.add("show", env.stubShowDaysParity("Dated", false, -30, -23, 200))
	env.tick(dated, "1", "1", true)
	env.tick(dated, "1", "2", true)
	assert.Equal(t, "in_progress", env.status(dated), "S1E3 has a date")

	// Weekly, and the provider has not listed next week yet.
	weekly := env.add("show", env.stubShowDaysParity("Weekly", false, -9, -2))
	env.tick(weekly, "1", "1", true)
	env.tick(weekly, "1", "2", true)
	assert.Equal(t, "in_progress", env.status(weekly))
	assert.Zero(t, env.settle(time.Now().Add(7*24*time.Hour)), "nine days after the newest episode")
	assert.Equal(t, 1, env.settle(time.Now().Add(9*24*time.Hour)), "eleven days after it, with nothing listed")
	assert.Equal(t, "finished", env.status(weekly))
	assert.Equal(t, "in_progress", env.status(dated))

	// Saying Watched yourself does not wait.
	fresh := env.add("show", env.stubShowDaysParity("Finale", false, -9, -2))
	reply := env.json(http.MethodPatch, patchPath(fresh), map[string]any{"status": "finished"})
	assert.Equal(t, "finished", reply["status"])
	assert.Zero(t, env.reopen(time.Now()))
}

func TestUntickingAFinishedShowPutsItBack(t *testing.T) { // PROG-008
	env := newLibEnv(t)
	show := env.add("show", env.stubShow("Lioness", catalog.StatusReturning, 1, 2, false), "finished")
	require.Equal(t, "finished", env.status(show))
	env.tick(show, "1", "2", false)
	assert.Equal(t, "in_progress", env.status(show))
	assert.Nil(t, env.finishedAt(show))

	env.tick(show, "1", "2", true)
	require.Equal(t, "finished", env.status(show))
	assert.Equal(t, "finished", env.json(http.MethodPatch, patchPath(show), map[string]any{"status": "in_progress"})["status"],
		"Watching means something is left; watching it again is a rewatch")

	// Finished with an old gap: saying again that the gap is unwatched changes nothing.
	env.exec(`DELETE FROM episode_progress WHERE library_item_id = $1 AND episode = 1`, uuid.MustParse(show))
	env.tick(show, "1", "1", false)
	assert.Equal(t, "finished", env.status(show))
}

func TestAnImportWithEveryEpisodeWatchedIsFinished(t *testing.T) { // The Wire, 60 of 60 and Watching
	env := newLibEnv(t)
	wire := env.importShowParity(env.stubShowDaysParity("The Wire", false, -300, -293), 1, 2)
	env.loadEpisodes(wire)
	points := env.pointsG6()
	assert.Equal(t, 1, env.settle(time.Now()))
	assert.Equal(t, "finished", env.status(wire))
	assert.Nil(t, env.finishedAt(wire), "when is unknown, so no Recap counts it as today")
	assert.Equal(t, points, env.pointsG6(), "settling earns nothing")

	// Onto a show whose episodes are already loaded, it settles with the import.
	known := env.stubShowDaysParity("Disclaimer", false, -300, -293)
	item := env.add("show", known)
	assert.Equal(t, strings.ToLower(item), env.importShowParity(known, 1, 2))
	assert.Equal(t, "finished", env.status(item))
	assert.Nil(t, env.finishedAt(item))

	partly := env.importShowParity(env.stubShowDaysParity("The Terror", false, -300, -293), 1)
	env.loadEpisodes(partly)
	assert.Zero(t, env.settle(time.Now()))
	assert.Equal(t, "in_progress", env.status(partly))
}

func TestSettlingWhatIsAlreadyThere(t *testing.T) { // PROG-008
	env := newLibEnv(t)
	stuck := func(name string, status catalog.TitleStatus, itemStatus string) string {
		item := env.add("show", env.stubShow(name, status, 1, 2, false), "finished")
		env.exec(`UPDATE library_items SET status = $2, finished_at = NULL, status_by_hand = true WHERE id = $1`,
			uuid.MustParse(item), itemStatus)
		return item
	}
	running := stuck("Lupin", catalog.StatusReturning, "in_progress")
	ended := stuck("House", catalog.StatusEnded, "in_progress")
	held := stuck("Held", catalog.StatusEnded, "on_hold")
	dropped := stuck("Dropped", catalog.StatusEnded, "dropped")
	// House: one more tick than there are episodes, and an old episode the provider never dated.
	env.exec(`INSERT INTO episode_progress (id, library_item_id, season, episode, watched_at_known) VALUES ($1, $2, 1, 9, false)`,
		uuid.New(), uuid.MustParse(ended))
	env.addEpisode(running, 2, 1, nil)
	// As many ticks as episodes, but not the same ones.
	mismatched := stuck("MASHLE", catalog.StatusReturning, "in_progress")
	env.exec(`UPDATE episode_progress SET season = 2 WHERE library_item_id = $1 AND episode = 2`, uuid.MustParse(mismatched))
	// The last episode was ticked in Aaru on a day that is known.
	watched := time.Now().Add(-60 * 24 * time.Hour).UTC().Truncate(time.Second)
	env.exec(`UPDATE episode_progress SET watched_at = $2, watched_at_known = true WHERE library_item_id = $1 AND episode = 2`,
		uuid.MustParse(running), watched)
	actions := env.actionCount()

	assert.Equal(t, 2, env.settle(time.Now()))
	assert.Equal(t, "finished", env.status(running), "set to Watching by hand or not")
	assert.Equal(t, "finished", env.status(ended))
	assert.Equal(t, "in_progress", env.status(mismatched))
	assert.Equal(t, "on_hold", env.status(held))
	assert.Equal(t, "dropped", env.status(dropped))
	require.NotNil(t, env.finishedAt(running))
	assert.WithinDuration(t, watched, *env.finishedAt(running), time.Second)
	assert.Nil(t, env.finishedAt(ended))
	assert.Equal(t, actions, env.actionCount(), "not a user's write")
	assert.Zero(t, env.settle(time.Now()))
	assert.Zero(t, env.reopen(time.Now()), "the two halves never disagree")
}

func TestAFinishedShowWithNoKnownDateStillReopens(t *testing.T) { // PROG-008
	env := newLibEnv(t)
	show := env.importShowParity(env.stubShowDaysParity("Severance", false, -300, -293), 1, 2)
	env.loadEpisodes(show)
	require.Equal(t, 1, env.settle(time.Now()))
	require.Nil(t, env.finishedAt(show))
	// A season dropped at once, already aired when the weekly refresh finds it.
	aired := time.Now().Add(-3 * 24 * time.Hour)
	env.addEpisode(show, 2, 1, &aired)
	assert.Equal(t, 1, env.reopen(time.Now()))
	assert.Equal(t, "in_progress", env.status(show))
}

// The tap's rule (library.CaughtUp) and the worker's (LibraryCaughtUp) are one rule in two languages.
func TestTheTapAndTheWorkerAgree(t *testing.T) { // PROG-008
	env := newLibEnv(t)
	now := time.Now()
	for name, days := range map[string][]float64{
		"long over": {-100, -93}, "fresh": {-9, -2}, "just past": {-20, -10.1}, "just short": {-20, -9.9},
		"dated": {-100, 5}, "gap": {-100, -93, -86}, "nothing aired": {5, 12},
	} {
		for _, status := range []catalog.TitleStatus{catalog.StatusReturning, catalog.StatusEnded} {
			item := env.add("show", env.stubShowDaysParity(name, false, days...), "in_progress")
			env.exec(`UPDATE titles SET status = $2 FROM library_items li WHERE li.title_id = titles.id AND li.id = $1`,
				uuid.MustParse(item), string(status))
			env.exec(`INSERT INTO episode_progress (id, library_item_id, season, episode, watched_at_known)
				SELECT gen_random_uuid(), $1, 1, n, false FROM generate_series(1, 2) n`, uuid.MustParse(item))
			show, err := env.server.Library.ShowContext(context.Background(), uuid.MustParse(item), env.user)
			require.NoError(t, err)
			ticks := map[core.EpisodeKey]bool{{Season: 1, Episode: 1}: true, {Season: 1, Episode: 2}: true}
			assert.Equal(t, show.CaughtUp(ticks, now), env.settle(now) == 1, "%s, %s", name, status)
		}
	}
}

// PROG-007 reopened shows for a season with no dated episode. They go back to Watched, gaps and all;
// one with a dated episode, one ticked since, and one the user started stay.
func TestAReopenWithNoReasonLeftGoesBack(t *testing.T) { // PROG-008
	env := newLibEnv(t)
	now := time.Now()
	day := 24 * time.Hour
	reopened := now.Add(-3 * day)
	// Three episodes: the first ticked long ago, the second an old gap, the third airing on `third`.
	show := func(name string, third float64, reopenedAt any, ticked time.Duration) string {
		item := env.add("show", env.stubShowDaysParity(name, true, -900, -800, third), "in_progress")
		env.loadEpisodes(item)
		env.exec(`INSERT INTO episode_progress (id, library_item_id, season, episode, watched_at) VALUES ($1, $2, 1, 1, $3)`,
			uuid.New(), uuid.MustParse(item), now.Add(ticked))
		env.exec(`UPDATE library_items SET reopened_at = $2 WHERE id = $1`, uuid.MustParse(item), reopenedAt)
		return item
	}
	announced := show("Kingdom", -700, reopened, -100*day)
	dated := show("One-Punch Man", 15, reopened, -100*day)
	aired := show("Aired just before", -5, reopened, -100*day)
	ticked := show("Ticked since", -700, reopened, -day)
	started := show("Started by hand", -700, nil, -100*day)
	actions := env.actionCount()

	assert.Equal(t, 1, env.settle(now))
	assert.Equal(t, "finished", env.status(announced))
	require.NotNil(t, env.finishedAt(announced))
	assert.WithinDuration(t, now.Add(-100*day), *env.finishedAt(announced), time.Second)
	for _, item := range []string{dated, aired, ticked, started} {
		assert.Equal(t, "in_progress", env.status(item), env.itemTitle(item))
	}
	assert.Equal(t, actions, env.actionCount())
	assert.Zero(t, env.settle(now))
	assert.Zero(t, env.reopen(now))

	// A date the provider takes back is no reason either.
	env.exec(`UPDATE show_episodes SET airs_at = NULL FROM library_items li
		WHERE li.id = $1 AND show_episodes.title_id = li.title_id AND episode = 3`, uuid.MustParse(dated))
	assert.Equal(t, 1, env.settle(now))
	assert.Equal(t, "finished", env.status(dated))
}
