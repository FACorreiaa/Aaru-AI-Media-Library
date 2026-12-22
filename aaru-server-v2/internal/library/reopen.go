package library

import (
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/db/sqlc"
	"aaru-go-api/internal/metrics"
	"context"
	"fmt"
	"log/slog"
	"time"

	"github.com/google/uuid"
)

const (
	// ReopenInterval is how often finished items are checked for more to come. Shorter than the
	// airing notifier's ten minutes, so a reopened show is in progress before its alert is due.
	ReopenInterval = 5 * time.Minute
	// ReopenWindow is how far back an airing counts as new. Longer than the week a running show's
	// episodes may age before the refresher reloads them (catalog.RunningStaleness), so an episode
	// that arrives already aired is still caught.
	ReopenWindow = 14 * 24 * time.Hour
)

// Reopen moves finished items with more to come back to in progress (PROG-007; owner 2026-10-30,
// widened to "announced" 2026-12-20): a show with an episode the user has not ticked that aired
// since it was finished or is still to air, or a season the catalog lists with no episodes yet,
// and a manga still releasing. Watched on a running show means caught up. Not a user's write, so
// it is not journaled. Returns the items that moved.
func (s *Store) Reopen(ctx context.Context, now time.Time) ([]uuid.UUID, error) {
	return s.reopen(ctx, now, nil)
}

// ReopenItems is Reopen for these items only: run after a write that may have finished them (a
// user's own tap, an import), so the item never reads Watched until the next pass.
func (s *Store) ReopenItems(ctx context.Context, ids []uuid.UUID) ([]uuid.UUID, error) {
	if len(ids) == 0 {
		return nil, nil
	}
	return s.reopen(ctx, s.now(), ids)
}

func (s *Store) reopen(ctx context.Context, now time.Time, ids []uuid.UUID) ([]uuid.UUID, error) {
	due, err := s.moreToCome(ctx, now, ids, []string{string(core.StatusFinished)})
	if err != nil || len(due) == 0 {
		return nil, err
	}
	moved, err := s.q.LibraryReopen(ctx, sqlc.LibraryReopenParams{Now: &now, ItemIds: due})
	if err != nil {
		return nil, fmt.Errorf("reopen finished items: %w", err)
	}
	return moved, nil
}

// moreToCome is which of these items (every item when ids is nil) in one of statuses has more to
// come (LibraryMoreToCome).
func (s *Store) moreToCome(ctx context.Context, now time.Time, ids []uuid.UUID, statuses []string) ([]uuid.UUID, error) {
	since := now.Add(-ReopenWindow)
	due, err := s.q.LibraryMoreToCome(ctx, sqlc.LibraryMoreToComeParams{
		Statuses: statuses, ItemIds: ids, Since: &since, Now: &now,
	})
	if err != nil {
		return nil, fmt.Errorf("items with more to come: %w", err)
	}
	return due, nil
}

// ReopenWorker runs Reopen every five minutes in the API process.
type ReopenWorker struct {
	Store    *Store
	Log      *slog.Logger
	Interval time.Duration
}

// NewReopenWorker is the worker with the five-minute interval.
func NewReopenWorker(store *Store, log *slog.Logger) *ReopenWorker {
	return &ReopenWorker{Store: store, Log: log, Interval: ReopenInterval}
}

// Name is the worker's log name.
func (w *ReopenWorker) Name() string { return "library-reopen" }

// Run loops until ctx is cancelled. A failed pass is logged and the loop goes on.
func (w *ReopenWorker) Run(ctx context.Context) error {
	log := w.Log
	if log == nil {
		log = slog.Default()
	}
	for ctx.Err() == nil {
		moved, err := w.Store.Reopen(ctx, w.Store.now())
		if ctx.Err() == nil {
			metrics.WorkerPass(w.Name(), err)
		}
		switch {
		case err != nil && ctx.Err() != nil:
			return nil
		case err != nil:
			log.Error("Library reopen pass failed", "error", err.Error())
		case len(moved) > 0:
			log.Info("Finished items reopened", "count", len(moved))
		}
		select {
		case <-ctx.Done():
		case <-time.After(w.Interval):
		}
	}
	return nil
}
