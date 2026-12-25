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
	// FinaleQuiet is how long after its newest episode a running show with nothing dated ahead
	// waits before it counts as caught up for good (PROG-008). Longer than a week, so a weekly show
	// whose next date is not listed yet does not flip to Watched and back with every episode.
	FinaleQuiet = 10 * 24 * time.Hour
)

// Reopen moves finished items with more to come back to in progress (PROG-007, narrowed by
// PROG-008, owner 2026-12-25): a show with an episode the user has not ticked that aired since it
// was finished or has a date ahead, and a manga still releasing. A season with no episodes, or
// episodes with no date, are not enough. Not a user's write, so it is not journaled. Returns the
// items that moved.
func (s *Store) Reopen(ctx context.Context, now time.Time) ([]uuid.UUID, error) {
	return s.reopen(ctx, now, nil)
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

// FinishCaughtUp is Reopen's mirror (PROG-008): shows in progress with every aired episode ticked and
// nothing dated ahead become finished, whoever set them to in progress. Imports land some like that,
// and a show ticked to its last episode in the week of its finale waits here for FinaleQuiet. So do
// shows a reopen moved whose reason is gone and that were not ticked since. Not journaled. Returns
// the items that moved.
func (s *Store) FinishCaughtUp(ctx context.Context, now time.Time) ([]uuid.UUID, error) {
	lapsed, err := s.q.LibraryReopenLapsed(ctx, ReopenWindow.Seconds())
	if err != nil {
		return nil, fmt.Errorf("lapsed reopens: %w", err)
	}
	caughtUp, err := s.caughtUp(ctx, now, nil)
	if err != nil {
		return nil, err
	}
	return s.finish(ctx, now, append(lapsed, caughtUp...))
}

func (s *Store) caughtUp(ctx context.Context, now time.Time, ids []uuid.UUID) ([]uuid.UUID, error) {
	quiet := now.Add(-FinaleQuiet)
	due, err := s.q.LibraryCaughtUp(ctx, sqlc.LibraryCaughtUpParams{ItemIds: ids, Now: &now, QuietSince: &quiet})
	if err != nil {
		return nil, fmt.Errorf("caught-up items: %w", err)
	}
	return due, nil
}

func (s *Store) finish(ctx context.Context, now time.Time, ids []uuid.UUID) ([]uuid.UUID, error) {
	if len(ids) == 0 {
		return nil, nil
	}
	moved, err := s.q.LibraryFinishCaughtUp(ctx, sqlc.LibraryFinishCaughtUpParams{Now: now, ItemIds: ids})
	if err != nil {
		return nil, fmt.Errorf("finish caught-up items: %w", err)
	}
	return moved, nil
}

// SettleItems moves these items only, whichever way they belong: run after a write that may have
// left them on the wrong side (a user's own tap, an import), so none waits for the next pass.
func (s *Store) SettleItems(ctx context.Context, ids []uuid.UUID) error {
	if len(ids) == 0 {
		return nil
	}
	now := s.now()
	if _, err := s.reopen(ctx, now, ids); err != nil {
		return err
	}
	due, err := s.caughtUp(ctx, now, ids)
	if err != nil {
		return err
	}
	_, err = s.finish(ctx, now, due)
	return err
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

// ReopenWorker runs Reopen and FinishCaughtUp every five minutes in the API process.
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
		now := w.Store.now()
		moved, err := w.Store.Reopen(ctx, now)
		var finished []uuid.UUID
		if err == nil {
			finished, err = w.Store.FinishCaughtUp(ctx, now)
		}
		if ctx.Err() == nil {
			metrics.WorkerPass(w.Name(), err)
		}
		switch {
		case err != nil && ctx.Err() != nil:
			return nil
		case err != nil:
			log.Error("Library reopen pass failed", "error", err.Error())
		case len(moved)+len(finished) > 0:
			log.Info("Library items settled", "reopened", len(moved), "finished", len(finished))
		}
		select {
		case <-ctx.Done():
		case <-time.After(w.Interval):
		}
	}
	return nil
}
