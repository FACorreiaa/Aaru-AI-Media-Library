package catalog

import (
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/provider"
	"aaru-go-api/internal/testdb"
	"context"
	"slices"
	"strconv"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// Show episode refresh (JOB-001 refresh kind), genres (CAT-018), page counts (APP-017).

const day = 24 * time.Hour

type refreshEnv struct {
	t     *testing.T
	ctx   context.Context
	pool  *pgxpool.Pool
	store *Store
	user  uuid.UUID
	n     int
}

func newRefreshEnv(t *testing.T) *refreshEnv {
	pool := testdb.New(t)
	env := &refreshEnv{t: t, ctx: context.Background(), pool: pool, store: NewStore(pool), user: uuid.New()}
	_, err := pool.Exec(env.ctx, `INSERT INTO users (id) VALUES ($1)`, env.user)
	require.NoError(t, err)
	return env
}

// title stores a title and returns it.
func (e *refreshEnv) title(mediaType core.MediaType, name string, ids core.ExternalIDs) core.Title {
	e.t.Helper()
	title := core.Title{ID: uuid.New(), Type: mediaType, Title: name, Year: ptr(2020), IDs: ids}
	require.NoError(e.t, e.store.Insert(e.ctx, title, nil, nil, nil))
	return title
}

// track puts the title in the user's library.
func (e *refreshEnv) track(id uuid.UUID, status string) {
	e.t.Helper()
	_, err := e.pool.Exec(e.ctx, `INSERT INTO library_items (id, user_id, title_id, status, added_at, updated_at)
		VALUES ($1, $2, $3, $4, now(), now())`, uuid.New(), e.user, id, status)
	require.NoError(e.t, err)
}

// show stores a tracked show whose six episodes were loaded at hydratedAt.
func (e *refreshEnv) show(name, status string, hydratedAt time.Time) core.Title {
	e.n++
	title := e.title(core.MediaShow, name, core.ExternalIDs{TMDB: strconv.Itoa(1000 + e.n)})
	require.NoError(e.t, e.store.SaveEpisodes(e.ctx, title.ID, sixEpisodes(StatusEnded, nil), hydratedAt))
	e.track(title.ID, status)
	return title
}

func sixEpisodes(status TitleStatus, airsAt *time.Time) Episodes {
	e := Episodes{Status: &status}
	for i := range 6 {
		e.Episodes = append(e.Episodes, Episode{Season: 1, Episode: i + 1, Name: ptr("Episode " + strconv.Itoa(i+1)), AirsAt: airsAt})
	}
	return e
}

func (e *refreshEnv) setState(id uuid.UUID, hydratedAt, attemptedAt *time.Time) {
	e.t.Helper()
	_, err := e.pool.Exec(e.ctx, `UPDATE titles SET episodes_hydrated_at = $2, episodes_attempted_at = $3 WHERE id = $1`, id, hydratedAt, attemptedAt)
	require.NoError(e.t, err)
}

func (e *refreshEnv) state(id uuid.UUID) (hydrated, attempted *time.Time) {
	e.t.Helper()
	require.NoError(e.t, e.pool.QueryRow(e.ctx, `SELECT episodes_hydrated_at, episodes_attempted_at FROM titles WHERE id = $1`, id).
		Scan(&hydrated, &attempted))
	return hydrated, attempted
}

func (e *refreshEnv) due(now time.Time) []uuid.UUID {
	e.t.Helper()
	ids, err := e.store.StaleTrackedShows(e.ctx, now, now.Add(-RefreshRetryAfter), 100_000)
	require.NoError(e.t, err)
	return ids
}

func TestRefreshPass(t *testing.T) {
	env := newRefreshEnv(t)
	now := time.Now().UTC().Truncate(time.Second)
	fresh := env.show("Fresh", "wishlist", now)
	stale := env.show("Stale", "in_progress", now)
	imported := env.show("Imported", "wishlist", now)
	gone := env.show("Gone", "wishlist", now)
	dropped := env.show("Dropped", "dropped", now)
	env.setState(stale.ID, ptr(now.Add(-40*day)), nil)
	env.setState(imported.ID, nil, nil)
	env.setState(dropped.ID, nil, nil)
	// Its last refresh attempt failed ten minutes ago.
	env.setState(gone.ID, ptr(now.Add(-40*day)), ptr(now.Add(-10*time.Minute)))

	due := env.due(now)
	assert.Contains(t, due, stale.ID)
	assert.Contains(t, due, imported.ID)
	assert.NotContains(t, due, gone.ID, "attempted within the hour: backs off")
	assert.NotContains(t, due, fresh.ID, "inside its window")
	assert.NotContains(t, due, dropped.ID, "not tracked")
	assert.Less(t, slices.Index(due, imported.ID), slices.Index(due, stale.ID), "never-loaded first")

	fake := newFake()
	for _, show := range []core.Title{fresh, stale, imported, gone, dropped} {
		fake.stubEpisodes(show.IDs.TMDB, sixEpisodes(StatusEnded, nil))
	}
	refresher := NewRefresher(env.store, NewService(env.store, fake.providers()))
	refresher.Now = func() time.Time { return now }
	refresher.PassLimit = 100_000
	_, err := refresher.RunOnce(env.ctx)
	require.NoError(t, err)
	hydrated, attempted := env.state(imported.ID)
	assert.NotNil(t, hydrated)
	episodes, err := env.store.ShowEpisodes(env.ctx, imported.ID)
	require.NoError(t, err)
	assert.Len(t, episodes, 6)
	staleHydrated, _ := env.state(stale.ID)
	assert.True(t, staleHydrated.After(now.Add(-day)))
	assert.True(t, attempted.Equal(now), "every attempt is stamped")

	again := env.due(now)
	assert.NotContains(t, again, imported.ID)
	assert.NotContains(t, again, stale.ID)
	assert.Contains(t, env.due(now.Add(RefreshRetryAfter)), gone.ID, "retried once the hour is up")
}

func TestShowOnlyOnAListIsRefreshed(t *testing.T) {
	env := newRefreshEnv(t)
	now := time.Now().UTC()
	show := env.title(core.MediaShow, "Listed", core.ExternalIDs{TMDB: "55"})
	list := uuid.New()
	_, err := env.pool.Exec(env.ctx, `INSERT INTO lists (id, user_id, name, created_at, updated_at) VALUES ($1, $2, 'Later', now(), now())`, list, env.user)
	require.NoError(t, err)
	_, err = env.pool.Exec(env.ctx, `INSERT INTO list_items (id, list_id, title_id, position) VALUES ($1, $2, $3, 0)`, uuid.New(), list, show.ID)
	require.NoError(t, err)
	assert.Contains(t, env.due(now), show.ID)
}

func TestAiringShowIsStaleAfterADay(t *testing.T) {
	env := newRefreshEnv(t)
	now := time.Now().UTC().Truncate(time.Second)
	airing := env.title(core.MediaShow, "Airing", core.ExternalIDs{TMDB: "66"})
	require.NoError(t, env.store.SaveEpisodes(env.ctx, airing.ID, sixEpisodes(StatusReturning, ptr(now.Add(7*day))), now))
	env.track(airing.ID, "in_progress")
	env.setState(airing.ID, ptr(now.Add(-2*day)), nil)
	assert.Contains(t, env.due(now), airing.ID)
}

func TestSaveEpisodesUpsertsAndNeverDeletes(t *testing.T) {
	env := newRefreshEnv(t)
	now := time.Now().UTC()
	title := env.title(core.MediaShow, "Repeat", core.ExternalIDs{TMDB: "77"})
	require.NoError(t, env.store.SaveEpisodes(env.ctx, title.ID, Episodes{Status: ptr(StatusReturning), Episodes: []Episode{
		{Season: 1, Episode: 1, Name: ptr("Pilot")}, {Season: 1, Episode: 2, Name: ptr("Old")}, {Season: 1, Episode: 2, Name: ptr("New")},
	}}, now))
	require.NoError(t, env.store.SaveEpisodes(env.ctx, title.ID, Episodes{Status: ptr(StatusEnded), Episodes: []Episode{
		{Season: 1, Episode: 1, Name: ptr("Pilot (renamed)")},
	}}, now))
	saved, err := env.store.ShowEpisodes(env.ctx, title.ID)
	require.NoError(t, err)
	require.Len(t, saved, 2)
	assert.Equal(t, []string{"Pilot (renamed)", "New"}, []string{*saved[0].Name, *saved[1].Name})
	state, err := env.store.State(env.ctx, title.ID)
	require.NoError(t, err)
	assert.Equal(t, StatusEnded, *state.Status)
}

func genreRecord(mediaType core.MediaType, name string, ids core.ExternalIDs, anime bool, genres []string) Record {
	return Record{Hit: Hit{Type: mediaType, Title: name, Year: ptr(2020), IDs: ids, IsAnime: anime}, Genres: genres}
}

func TestGenresAreStoredAtHydration(t *testing.T) {
	ctx := context.Background()
	store := NewStore(testdb.New(t))
	fake := newFake()
	movie, show, anime := core.ExternalIDs{TMDB: "1"}, core.ExternalIDs{TMDB: "2"}, core.ExternalIDs{AniList: "3"}
	fake.stubTitle(genreRecord(core.MediaMovie, "Arrival", movie, false, []string{"Drama", "Science Fiction"}))
	fake.stubTitle(genreRecord(core.MediaShow, "Severance", show, false, []string{"Drama", "Mystery"}))
	fake.stubTitle(genreRecord(core.MediaShow, "Frieren", anime, true, []string{"Adventure", "Fantasy"}))
	resolver := NewResolver(store, fake.providers())
	var genres [][]string
	for _, ref := range []core.MediaRef{
		{Type: core.MediaMovie, IDs: movie}, {Type: core.MediaShow, IDs: show}, {Type: core.MediaShow, IDs: anime},
	} {
		title, err := resolver.Resolve(ctx, ref, nil)
		require.NoError(t, err)
		g, err := store.Genres(ctx, title.ID)
		require.NoError(t, err)
		genres = append(genres, g)
	}
	assert.Equal(t, [][]string{{"Drama", "Science Fiction"}, {"Drama", "Mystery"}, {"Adventure", "Fantasy"}}, genres)
}

func TestGenreBackfill(t *testing.T) {
	env := newRefreshEnv(t)
	// Stored before genres were: none.
	heat := env.title(core.MediaMovie, "Heat", core.ExternalIDs{TMDB: "949"})
	silent := env.title(core.MediaMovie, "Silent", core.ExternalIDs{TMDB: "950"})
	book := env.title(core.MediaBook, "Emma", core.ExternalIDs{ISBN: "9780141439587"})
	for _, id := range []uuid.UUID{heat.ID, silent.ID, book.ID} {
		env.track(id, "wishlist")
	}
	// The provider now lists Heat's genres; it still has none for Silent.
	later := newFake()
	later.stubTitle(genreRecord(core.MediaMovie, "Heat", heat.IDs, false, []string{"Crime"}))
	later.stubTitle(genreRecord(core.MediaMovie, "Silent", silent.IDs, false, nil))
	now := time.Now()
	refresher := NewRefresher(env.store, NewService(env.store, later.providers()))
	refresher.Now = func() time.Time { return now }
	refresher.GenreLimit = 100_000
	_, err := refresher.FillGenres(env.ctx)
	require.NoError(t, err)
	genres := func(id uuid.UUID) []string {
		g, err := env.store.Genres(env.ctx, id)
		require.NoError(t, err)
		return g
	}
	assert.Equal(t, []string{"Crime"}, genres(heat.ID))
	assert.Empty(t, genres(silent.ID))
	ids := func(titles []core.Title) []uuid.UUID {
		out := []uuid.UUID{}
		for _, t := range titles {
			out = append(out, t.ID)
		}
		return out
	}
	due, err := env.store.TitlesMissingGenres(env.ctx, now.Add(-GenresRetryAfter), 100_000)
	require.NoError(t, err)
	assert.NotContains(t, ids(due), heat.ID, "stamped: not asked again this week")
	assert.NotContains(t, ids(due), silent.ID)
	nextWeek, err := env.store.TitlesMissingGenres(env.ctx, now.Add(time.Second), 100_000)
	require.NoError(t, err)
	assert.Contains(t, ids(nextWeek), silent.ID)
	assert.NotContains(t, ids(nextWeek), heat.ID)
	require.NoError(t, env.store.FillGenres(env.ctx, heat.ID, []string{"Drama"}, now))
	assert.Equal(t, []string{"Crime"}, genres(heat.ID), "fill-empty-only")
	assert.NotContains(t, ids(nextWeek), book.ID, "books have no genres to fill")
}

func TestPageCountBackfill(t *testing.T) {
	env := newRefreshEnv(t)
	emma := env.title(core.MediaBook, "Emma", core.ExternalIDs{ISBN: "9780141439587"})
	env.track(emma.ID, "in_progress")
	later := newFake()
	later.stubTitle(Record{Hit: Hit{Type: core.MediaBook, Title: "Emma", IDs: emma.IDs, PageCount: ptr(474)}})
	refresher := NewRefresher(env.store, NewService(env.store, later.providers()))
	refresher.PageCountLimit = 100_000
	n, err := refresher.FillPageCounts(env.ctx)
	require.NoError(t, err)
	assert.GreaterOrEqual(t, n, 1)
	stored, err := env.store.Title(env.ctx, emma.ID)
	require.NoError(t, err)
	assert.Equal(t, 474, *stored.PageCount)
	again, err := env.store.BooksMissingPageCount(env.ctx, time.Now(), 100_000)
	require.NoError(t, err)
	for _, b := range again {
		assert.NotEqual(t, emma.ID, b.ID, "filled, so never asked again")
	}
}

func TestRefreshWorkerStopsOnCancel(t *testing.T) {
	env := newRefreshEnv(t)
	worker := NewRefreshWorker(NewRefresher(env.store, NewService(env.store, newFake().providers())), nil)
	worker.Interval = time.Millisecond
	ctx, cancel := context.WithTimeout(env.ctx, 50*time.Millisecond)
	defer cancel()
	assert.NoError(t, worker.Run(ctx))
	assert.Equal(t, "catalog-refresh", worker.Name())
}

func TestFinishedShowIsRefreshedAfterTrackedOnes(t *testing.T) { // PROG-007
	env := newRefreshEnv(t)
	now := time.Now().UTC().Truncate(time.Second)
	finished := env.show("Slow Horses", "finished", now)
	tracked := env.show("Watching", "in_progress", now)
	env.setState(finished.ID, nil, nil)
	env.setState(tracked.ID, ptr(now.Add(-40*day)), nil)
	due := env.due(now)
	require.Contains(t, due, finished.ID, "a finished show is refreshed so its next season can reopen it")
	assert.Less(t, slices.Index(due, tracked.ID), slices.Index(due, finished.ID),
		"tracked shows first, even when a finished one was never loaded")
}

func TestRunningShowIsStaleAfterAWeek(t *testing.T) { // PROG-007
	env := newRefreshEnv(t)
	now := time.Now().UTC().Truncate(time.Second)
	running := env.title(core.MediaShow, "Running", core.ExternalIDs{TMDB: "77"})
	require.NoError(t, env.store.SaveEpisodes(env.ctx, running.ID, sixEpisodes(StatusReturning, ptr(now.Add(-100*day))), now))
	env.track(running.ID, "finished")
	ended := env.show("Ended", "finished", now)
	env.setState(running.ID, ptr(now.Add(-8*day)), nil)
	env.setState(ended.ID, ptr(now.Add(-8*day)), nil)
	due := env.due(now)
	assert.Contains(t, due, running.ID)
	assert.NotContains(t, due, ended.ID, "an ended show waits its 30 days")

	svc := NewService(env.store, newFake().providers())
	svc.Now = func() time.Time { return now }
	returning := StatusReturning
	assert.True(t, svc.NeedsHydration(State{Status: &returning, EpisodesHydratedAt: ptr(now.Add(-8 * day))}, nil),
		"the title read agrees, or the refresher would skip the fetch")
}

func TestAnnouncedSeasonIsStored(t *testing.T) { // PROG-007
	env := newRefreshEnv(t)
	now := time.Now().UTC().Truncate(time.Second)
	show := env.title(core.MediaShow, "Slow Horses", core.ExternalIDs{TMDB: "88"})
	eps := sixEpisodes(StatusReturning, ptr(now.Add(-100*day)))
	eps.LatestSeason = ptr(7)
	require.NoError(t, env.store.SaveEpisodes(env.ctx, show.ID, eps, now))
	eps.LatestSeason = nil
	require.NoError(t, env.store.SaveEpisodes(env.ctx, show.ID, eps, now), "a source without seasons keeps the last count")
	var latest *int32
	require.NoError(t, env.pool.QueryRow(env.ctx, `SELECT latest_season FROM titles WHERE id = $1`, show.ID).Scan(&latest))
	require.NotNil(t, latest)
	assert.EqualValues(t, 7, *latest)
}

func TestMangaStatusRefresh(t *testing.T) { // PROG-007
	env := newRefreshEnv(t)
	now := time.Now().UTC().Truncate(time.Second)
	releasing := env.title(core.MediaManga, "One Piece", core.ExternalIDs{AniList: "30013"})
	env.track(releasing.ID, "finished")
	planned := env.title(core.MediaManga, "Planned", core.ExternalIDs{AniList: "30014"})
	env.track(planned.ID, "wishlist")
	fake := newFake()
	status := StatusReturning
	fake.stubTitle(Record{Hit: Hit{Type: core.MediaManga, Title: "One Piece", IDs: releasing.IDs, VolumeCount: ptr(110)}, Status: &status})
	refresher := NewRefresher(env.store, NewService(env.store, fake.providers()))
	refresher.Now = func() time.Time { return now }
	refresher.MangaLimit = 100_000

	n, err := refresher.RefreshManga(env.ctx)
	require.NoError(t, err)
	assert.Equal(t, 1, n, "only manga someone is reading or has read")
	var stored *string
	var volumes *int32
	var checked *time.Time
	require.NoError(t, env.pool.QueryRow(env.ctx, `SELECT status, volume_count, status_checked_at FROM titles WHERE id = $1`,
		releasing.ID).Scan(&stored, &volumes, &checked))
	require.NotNil(t, stored)
	assert.Equal(t, "returning", *stored)
	assert.EqualValues(t, 110, *volumes)
	assert.True(t, checked.Equal(now))

	n, err = refresher.RefreshManga(env.ctx)
	require.NoError(t, err)
	assert.Zero(t, n, "checked this week")

	refresher.Now = func() time.Time { return now.Add(MangaStatusStaleness + time.Minute) }
	fake.fail(provider.NewError("anilist", provider.KindUnavailable))
	n, err = refresher.RefreshManga(env.ctx)
	require.NoError(t, err, "an AniList outage is not a failed pass")
	assert.Equal(t, 1, n)
	require.NoError(t, env.pool.QueryRow(env.ctx, `SELECT status FROM titles WHERE id = $1`, releasing.ID).Scan(&stored))
	assert.Equal(t, "returning", *stored, "an outage keeps what was known")
}

func TestAdultMarksAreAskedForTitlesOnRoadmaps(t *testing.T) { // SHR-003
	env := newRefreshEnv(t)
	now := time.Now().UTC().Truncate(time.Second)
	plain := env.title(core.MediaMovie, "Plain", core.ExternalIDs{TMDB: "901"})
	marked := env.title(core.MediaMovie, "Marked", core.ExternalIDs{TMDB: "902"})
	unknown := env.title(core.MediaMovie, "Unknown", core.ExternalIDs{TMDB: "903"})
	elsewhere := env.title(core.MediaMovie, "Elsewhere", core.ExternalIDs{TMDB: "904"})
	fresh := env.title(core.MediaMovie, "Fresh", core.ExternalIDs{TMDB: "905"})
	old := []uuid.UUID{plain.ID, marked.ID, unknown.ID, elsewhere.ID}
	_, err := env.pool.Exec(env.ctx, `UPDATE titles SET adult = NULL WHERE id = ANY($1)`, old)
	require.NoError(t, err)
	list := uuid.New()
	_, err = env.pool.Exec(env.ctx, `INSERT INTO lists (id, user_id, name, created_at, updated_at) VALUES ($1, $2, 'Steps', now(), now())`, list, env.user)
	require.NoError(t, err)
	_, err = env.pool.Exec(env.ctx, `INSERT INTO list_roadmaps (list_id, roadmap) VALUES ($1, '{"steps":[]}')`, list)
	require.NoError(t, err)
	for i, id := range []uuid.UUID{plain.ID, marked.ID, unknown.ID, fresh.ID} {
		_, err = env.pool.Exec(env.ctx, `INSERT INTO list_items (id, list_id, title_id, position) VALUES ($1, $2, $3, $4)`, uuid.New(), list, id, i)
		require.NoError(t, err)
	}

	fake := newFake()
	fake.stubTitle(Record{Hit: Hit{Type: core.MediaMovie, Title: "Plain", IDs: plain.IDs}})
	fake.stubTitle(Record{Hit: Hit{Type: core.MediaMovie, Title: "Marked", IDs: marked.IDs, Adult: true}})
	refresher := NewRefresher(env.store, NewService(env.store, fake.providers()))
	refresher.Now = func() time.Time { return now }
	asked, err := refresher.FillAdultMarks(env.ctx)
	require.NoError(t, err)
	assert.Equal(t, 3, asked, "a new title is known at the door, and one on no roadmap is not asked")

	marks, err := env.store.AdultMarks(env.ctx, append(old, fresh.ID))
	require.NoError(t, err)
	assert.Equal(t, map[uuid.UUID]bool{plain.ID: false, marked.ID: true, fresh.ID: false}, marks)
	again, err := refresher.FillAdultMarks(env.ctx)
	require.NoError(t, err)
	assert.Zero(t, again, "no answer: asked again tomorrow, not every pass")
	refresher.Now = func() time.Time { return now.Add(AdultRetryAfter + time.Second) }
	tomorrow, err := refresher.FillAdultMarks(env.ctx)
	require.NoError(t, err)
	assert.Equal(t, 1, tomorrow)
}
