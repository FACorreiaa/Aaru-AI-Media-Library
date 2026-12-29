package catalog

import (
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/metrics"
	"aaru-go-api/internal/provider"
	"aaru-go-api/internal/safe"
	"context"
	"log/slog"
	"sync"
	"time"

	"github.com/google/uuid"
)

// Refresher pacing.
const (
	// RefreshConcurrency is shows loaded at once within a pass. The providers are paced.
	RefreshConcurrency = 3
	// RefreshRetryAfter: a show whose refresh was attempted this recently is skipped.
	RefreshRetryAfter = time.Hour
	// GenresRetryAfter: a title the provider gave no genres is asked again after a week.
	GenresRetryAfter = 7 * 24 * time.Hour
	// AdultRetryAfter: a title whose provider gave no answer about its adult mark is asked again
	// after a day.
	AdultRetryAfter = 24 * time.Hour
	// DefaultRefreshLimit is shows, titles and books per pass.
	DefaultRefreshLimit = 40
	// MangaStatusStaleness is how often a tracked manga's status is asked again (PROG-007).
	MangaStatusStaleness = 7 * 24 * time.Hour
	// DefaultMangaLimit is manga per pass: one AniList read each, kept small because AniList's
	// limit is low and search shares it.
	DefaultMangaLimit = 10
)

// Refresher keeps tracked shows' episodes current (JOB-001's second kind). The
// hydration timestamps are the queue: each pass loads shows nobody has loaded yet
// (imports, a provider outage at add time), then shows past their CAT-006 window.
// Title detail still hydrates on read; the calendar and Up Next never do (CAL-004),
// so this is how an import's shows arrive. Each pass also fills genres for titles
// stored before CAT-018, page counts for books (APP-017), and the adult mark of titles on roadmaps
// (SHR-003).
type Refresher struct {
	Store   *Store
	Catalog *Service
	// PassLimit is shows per pass. Each costs one TMDB call per season, so this stays
	// well inside TMDB's limit while user traffic shares it.
	PassLimit int
	// GenreLimit is titles per pass whose genres are filled; one provider call each.
	GenreLimit int
	// PageCountLimit is books per pass whose page count is filled; one Open Library read each.
	PageCountLimit int
	// AdultLimit is roadmap titles per pass whose adult mark is asked for; one provider call each.
	AdultLimit int
	// MangaLimit is manga per pass whose status is checked; one AniList read each.
	MangaLimit int
	// Now defaults to time.Now.
	Now func() time.Time
	// Log defaults to slog.Default.
	Log *slog.Logger
}

func (r *Refresher) log() *slog.Logger {
	if r.Log == nil {
		return slog.Default()
	}
	return r.Log
}

// lookupFailed counts a provider lookup the pass moves past (the title is stamped and asked again
// later), so a revoked key or an outage shows on `/metrics` instead of going unnoticed (Go audit
// REL-004). A shutdown is not a failure.
func (r *Refresher) lookupFailed(ctx context.Context, step string, id uuid.UUID, err error) {
	if err == nil || ctx.Err() != nil {
		return
	}
	metrics.RefreshFailed(step)
	// A title the provider dropped is routine; anything else (a revoked key, an outage) is not.
	if provider.IsNotFound(err) {
		r.log().Debug("Catalog refresh lookup failed", "step", step, "title", id, "error", err.Error())
		return
	}
	r.log().Warn("Catalog refresh lookup failed", "step", step, "title", id, "error", err.Error())
}

// NewRefresher builds a refresher with the default limits.
func NewRefresher(store *Store, catalog *Service) *Refresher {
	return &Refresher{
		Store: store, Catalog: catalog, PassLimit: DefaultRefreshLimit, GenreLimit: DefaultRefreshLimit,
		PageCountLimit: DefaultRefreshLimit, AdultLimit: DefaultRefreshLimit, MangaLimit: DefaultMangaLimit, Now: time.Now,
	}
}

func (r *Refresher) now() time.Time {
	if r.Now == nil {
		return time.Now()
	}
	return r.Now()
}

// RunOnce refreshes one batch and returns how many shows were attempted.
func (r *Refresher) RunOnce(ctx context.Context) (int, error) {
	now := r.now()
	due, err := r.Store.StaleTrackedShows(ctx, now, now.Add(-RefreshRetryAfter), r.PassLimit)
	if err != nil {
		return 0, err
	}
	sem := make(chan struct{}, RefreshConcurrency)
	var wg sync.WaitGroup
	var mu sync.Mutex
	var firstErr error
	for _, id := range due {
		if ctx.Err() != nil {
			break
		}
		sem <- struct{}{}
		wg.Go(func() {
			defer func() { <-sem }()
			// A panic loading one show is that show's failure, not the process's (Go audit REL-001).
			err := safe.Step(func() error {
				if ctx.Err() != nil {
					return nil
				}
				// Stamped first: a show the provider no longer knows would otherwise come back every pass.
				if err := r.Store.MarkEpisodesAttempted(ctx, id, now); err != nil {
					return err
				}
				_, err := r.Catalog.Detail(ctx, id)
				r.lookupFailed(ctx, "episodes", id, err)
				return nil
			})
			if err != nil {
				mu.Lock()
				if firstErr == nil {
					firstErr = err
				}
				mu.Unlock()
			}
		})
	}
	wg.Wait()
	if err := ctx.Err(); err != nil {
		return 0, err
	}
	if firstErr != nil {
		return 0, firstErr
	}
	return len(due), nil
}

// FillGenres is the CAT-018 backfill: one provider read per title missing genres;
// every attempt is stamped. Returns how many titles were attempted.
func (r *Refresher) FillGenres(ctx context.Context) (int, error) {
	now := r.now()
	resolver := NewResolver(r.Store, r.Catalog.Providers)
	due, err := r.Store.TitlesMissingGenres(ctx, now.Add(-GenresRetryAfter), r.GenreLimit)
	if err != nil {
		return 0, err
	}
	for _, title := range due {
		if err := ctx.Err(); err != nil {
			return 0, err
		}
		genres, err := resolver.Genres(ctx, title)
		r.lookupFailed(ctx, "genres", title.ID, err)
		// A shutdown mid-call is not "no genres": leave the title unstamped for the next pass.
		if err := ctx.Err(); err != nil {
			return 0, err
		}
		if err := r.Store.FillGenres(ctx, title.ID, nonNil(genres), now); err != nil {
			return 0, err
		}
	}
	return len(due), nil
}

// FillAdultMarks asks the provider whether it marks the titles on roadmaps adult (SHR-003), one read
// each, for those stored before CAT-023 began refusing such titles. An AniList outage ends the pass
// with the title unstamped, so it is asked again next time. Returns how many were asked.
func (r *Refresher) FillAdultMarks(ctx context.Context) (int, error) {
	now := r.now()
	resolver := NewResolver(r.Store, r.Catalog.Providers)
	due, err := r.Store.TitlesMissingAdultMark(ctx, now.Add(-AdultRetryAfter), r.AdultLimit)
	if err != nil {
		return 0, err
	}
	for i, title := range due {
		record, err := resolver.Hydrate(ctx, title.IDs, title.Type)
		if err := ctx.Err(); err != nil {
			return i, err
		}
		r.lookupFailed(ctx, "adult_marks", title.ID, err)
		if provider.IsAniListOutage(err) {
			return i, nil
		}
		var adult *bool
		if err == nil && record != nil {
			adult = &record.Hit.Adult
		}
		if err := r.Store.FillAdultMark(ctx, title.ID, adult, now); err != nil {
			return i, err
		}
	}
	return len(due), nil
}

// FillPageCounts is the APP-017 backfill: a page count for shelved books stored
// before Open Library's was kept, in-progress books first. Every attempt is stamped;
// one without a count is asked again weekly.
func (r *Refresher) FillPageCounts(ctx context.Context) (int, error) {
	now := r.now()
	due, err := r.Store.BooksMissingPageCount(ctx, now.Add(-GenresRetryAfter), r.PageCountLimit)
	if err != nil {
		return 0, err
	}
	for _, book := range due {
		if err := ctx.Err(); err != nil {
			return 0, err
		}
		var pages *int
		found, err := r.Catalog.Providers.OpenLibrary.Hydrate(ctx, book.IDs, core.MediaBook)
		if err == nil && found != nil {
			pages = found.Hit.PageCount
		}
		r.lookupFailed(ctx, "page_counts", book.ID, err)
		if err := ctx.Err(); err != nil {
			return 0, err
		}
		if err := r.Store.FillPageCount(ctx, book.ID, pages, now); err != nil {
			return 0, err
		}
	}
	return len(due), nil
}

// RefreshManga keeps tracked manga's status current (PROG-007): a finished manga still releasing
// goes back to in progress, so AniList is asked weekly for each one someone is reading or has
// read. Every attempt is stamped first, so a manga AniList no longer knows is not asked every
// pass. While AniList is down the pass stops at the first failure. Returns how many were checked.
func (r *Refresher) RefreshManga(ctx context.Context) (int, error) {
	if r.Catalog.Providers.AniList == nil || r.MangaLimit <= 0 {
		return 0, nil
	}
	now := r.now()
	due, err := r.Store.StaleTrackedManga(ctx, now.Add(-MangaStatusStaleness), r.MangaLimit)
	if err != nil {
		return 0, err
	}
	checked := 0
	for _, manga := range due {
		if err := ctx.Err(); err != nil {
			return checked, err
		}
		if err := r.Store.MarkStatusChecked(ctx, manga.ID, now); err != nil {
			return checked, err
		}
		checked++
		found, err := r.Catalog.Providers.AniList.Hydrate(ctx, manga.IDs, core.MediaManga)
		r.lookupFailed(ctx, "manga_status", manga.ID, err)
		if provider.IsAniListOutage(err) {
			break
		}
		if err != nil || found == nil {
			continue
		}
		if err := r.Store.SaveMangaStatus(ctx, manga.ID, found.Status, found.Hit.ChapterCount, found.Hit.VolumeCount, now); err != nil {
			return checked, err
		}
	}
	return checked, nil
}

// RefreshWorker runs the refresher in the API process: every minute, and again
// after a short pause while a full pass says more shows are waiting (an import's
// backlog clears in minutes).
type RefreshWorker struct {
	Refresher       *Refresher
	Log             *slog.Logger
	Interval        time.Duration
	BacklogInterval time.Duration
}

// NewRefreshWorker is the worker with the 60 s / 5 s pauses.
func NewRefreshWorker(refresher *Refresher, log *slog.Logger) *RefreshWorker {
	if refresher != nil && refresher.Log == nil {
		refresher.Log = log
	}
	return &RefreshWorker{Refresher: refresher, Log: log, Interval: 60 * time.Second, BacklogInterval: 5 * time.Second}
}

// Name names the worker in logs.
func (w *RefreshWorker) Name() string { return "catalog-refresh" }

// Run loops until ctx is cancelled.
func (w *RefreshWorker) Run(ctx context.Context) error {
	log := w.Log
	if log == nil {
		log = slog.Default()
	}
	for ctx.Err() == nil {
		pause := w.Interval
		err := safe.Step(func() error { return w.pass(ctx, log, &pause) })
		if ctx.Err() == nil {
			metrics.WorkerPass(w.Name(), err)
		}
		if err != nil {
			if ctx.Err() != nil {
				return nil
			}
			log.Error("Show refresh pass failed", "error", err.Error())
		}
		timer := time.NewTimer(pause)
		select {
		case <-ctx.Done():
			timer.Stop()
			return nil
		case <-timer.C:
		}
	}
	return nil
}

func (w *RefreshWorker) pass(ctx context.Context, log *slog.Logger, pause *time.Duration) error {
	attempted, err := w.Refresher.RunOnce(ctx)
	if err != nil {
		return err
	}
	if attempted >= w.Refresher.PassLimit {
		*pause = w.BacklogInterval
	}
	if attempted > 0 {
		log.Info("Show episodes refreshed", "count", attempted)
	}
	genres, err := w.Refresher.FillGenres(ctx)
	if err != nil {
		return err
	}
	if genres > 0 {
		log.Info("Title genres filled", "count", genres)
	}
	marks, err := w.Refresher.FillAdultMarks(ctx)
	if err != nil {
		return err
	}
	if marks > 0 {
		log.Info("Title adult marks asked", "count", marks)
	}
	pages, err := w.Refresher.FillPageCounts(ctx)
	if err != nil {
		return err
	}
	if pages > 0 {
		log.Info("Book page counts filled", "count", pages)
	}
	manga, err := w.Refresher.RefreshManga(ctx)
	if err != nil {
		return err
	}
	if manga > 0 {
		log.Info("Manga status checked", "count", manga)
	}
	return nil
}
