package library

import (
	"aaru-go-api/internal/apperr"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/db"
	"aaru-go-api/internal/db/sqlc"
	"context"
	"fmt"
	"slices"
	"strconv"
	"time"

	"github.com/google/uuid"
)

// RunClearable names the optional run fields a patch may clear.
type RunClearable string

// The run fields a patch may clear.
const (
	RunClearNotes         RunClearable = "notes"
	RunClearBookProgress  RunClearable = "bookProgress"
	RunClearMangaProgress RunClearable = "mangaProgress"
)

// RunPatch is an update to a rewatch or reread run.
type RunPatch struct {
	Finished     *bool
	FinishedAt   *time.Time
	BookPage     *int
	BookPercent  *float64
	MangaChapter *int
	MangaVolume  *int
	Notes        *string
	Clear        map[RunClearable]bool
}

// StartRunRequest starts an active rewatch/reread run or immediately logs a completed one.
type StartRunRequest struct {
	Log        bool
	StartedAt  *time.Time
	FinishedAt *time.Time
	Notes      *string
}

// RunShowWatched is the result of marking every aired regular episode rewatched in a run.
type RunShowWatched struct {
	Entry    Entry
	Action   *ActionRecord
	Episodes int
}

// MARK: Service methods

// StartRun opens an active rewatch/reread run (mode=start) or logs a completed one (mode=log).
// The library item must be finished, or caught up with more to come (Entry.CanRevisit), and cannot
// be an album.
func (s *Service) StartRun(ctx context.Context, itemID, user uuid.UUID, req StartRunRequest, caller Caller) (ItemWrite, error) {
	current, err := s.Entry(ctx, itemID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	if current.Title.Type == core.MediaAlbum {
		return ItemWrite{}, validation("run", "Albums use listens instead of rewatches.")
	}
	if !current.CanRevisit() {
		verb := "rewatch"
		if current.Title.Type == core.MediaBook || current.Title.Type == core.MediaManga {
			verb = "reread"
		}
		return ItemWrite{}, validation("run", "Finish this title before logging a "+verb+".")
	}
	if !req.Log && current.ActiveRun != nil {
		return ItemWrite{}, &StoreConflict{Message: "A rewatch or reread is already in progress."}
	}
	now := s.now()
	startedAt := now
	if req.StartedAt != nil {
		startedAt = req.StartedAt.UTC()
	}
	fields := RunFields{Notes: nilIfBlankPtr(req.Notes), FinishedAtKnown: true}
	summary := startRunSummary(current.Title, req.Log)
	if req.Log {
		finishedAt := now
		if req.FinishedAt != nil {
			finishedAt = req.FinishedAt.UTC()
		}
		fields.FinishedAt = &finishedAt
		if req.StartedAt == nil {
			startedAt = finishedAt
		}
	}
	snap := RunSnapshot{
		ID: uuid.New(), ItemID: itemID, StartedAt: startedAt,
		Fields: fields, Source: "live", Watched: []core.EpisodeKey{},
	}
	write := PreparedWrite{
		Op: InsertRun(snap), Kind: "run", Summary: summary, ItemID: itemID, Title: current.Title,
	}
	action, err := s.Commit(ctx, write, user, caller)
	if err != nil {
		return ItemWrite{}, err
	}
	entry, err := s.Entry(ctx, itemID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	return ItemWrite{Entry: entry, Action: &action}, nil
}

// PatchRun finishes, reopens, or updates notes/reading progress on a run.
func (s *Service) PatchRun(ctx context.Context, itemID, runID, user uuid.UUID, patch RunPatch, caller Caller) (ItemWrite, error) {
	current, err := s.Entry(ctx, itemID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	run, err := s.Store.RunByID(ctx, itemID, runID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	if run == nil {
		return ItemWrite{}, apperr.NotFound("No such rewatch or reread run.")
	}
	prev := run.fields()
	next := prev
	if patch.Finished != nil {
		if *patch.Finished {
			if next.FinishedAt == nil || patch.FinishedAt != nil {
				t := s.now()
				if patch.FinishedAt != nil {
					t = patch.FinishedAt.UTC()
				}
				next.FinishedAt = &t
				next.FinishedAtKnown = true
			}
		} else {
			if current.ActiveRun != nil && current.ActiveRun.ID != runID {
				return ItemWrite{}, &StoreConflict{Message: "Another rewatch or reread is already in progress."}
			}
			next.FinishedAt = nil
			next.FinishedAtKnown = true
		}
	} else if patch.FinishedAt != nil && next.FinishedAt != nil {
		t := patch.FinishedAt.UTC()
		next.FinishedAt = &t
		next.FinishedAtKnown = true
	}
	if patch.Clear[RunClearNotes] {
		next.Notes = nil
	} else if patch.Notes != nil {
		next.Notes = nilIfBlank(*patch.Notes)
	}
	if err := applyRunBookProgress(patch, &next, current.Title.Type); err != nil {
		return ItemWrite{}, err
	}
	if err := applyRunMangaProgress(patch, &next, current.Title.Type); err != nil {
		return ItemWrite{}, err
	}
	if next.Equal(prev) {
		return ItemWrite{Entry: current}, nil
	}
	summary := patchRunSummary(current.Title, prev, next)
	write := PreparedWrite{
		Op: SetRunFields(itemID, runID, next), Kind: "run", Summary: summary, ItemID: itemID, Title: current.Title,
	}
	action, err := s.Commit(ctx, write, user, caller)
	if err != nil {
		return ItemWrite{}, err
	}
	entry, err := s.Entry(ctx, itemID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	return ItemWrite{Entry: entry, Action: &action}, nil
}

// DeleteRun cancels an active run or deletes a logged rewatch/reread run as one undoable action.
func (s *Service) DeleteRun(ctx context.Context, itemID, runID, user uuid.UUID, caller Caller) (ItemWrite, error) {
	current, err := s.Entry(ctx, itemID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	run, err := s.Store.RunByID(ctx, itemID, runID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	if run == nil {
		return ItemWrite{}, apperr.NotFound("No such rewatch or reread run.")
	}
	verb := "rewatch"
	if current.Title.Type == core.MediaBook || current.Title.Type == core.MediaManga {
		verb = "reread"
	}
	summary := "Removed " + verb + " of " + current.Title.Title
	if run.FinishedAt == nil {
		summary = "Canceled " + verb + " of " + current.Title.Title
	}
	write := PreparedWrite{
		Op: DeleteRun(itemID, runID), Kind: "run", Summary: summary, ItemID: itemID, Title: current.Title,
	}
	action, err := s.Commit(ctx, write, user, caller)
	if err != nil {
		return ItemWrite{}, err
	}
	entry, err := s.Entry(ctx, itemID, user)
	if err != nil {
		return ItemWrite{}, err
	}
	return ItemWrite{Entry: entry, Action: &action}, nil
}

// SetRunEpisode ticks or unticks one episode in a show/anime rewatch run. Ticking the last aired
// regular episode finishes the run inside the same undoable action.
func (s *Service) SetRunEpisode(ctx context.Context, itemID, runID, user uuid.UUID, key core.EpisodeKey, watched bool, caller Caller) (ProgressWrite, error) {
	show, err := s.ShowContext(ctx, itemID, user)
	if err != nil {
		return ProgressWrite{}, err
	}
	run, err := s.Store.RunByID(ctx, itemID, runID, user)
	if err != nil {
		return ProgressWrite{}, err
	}
	if run == nil {
		return ProgressWrite{}, apperr.NotFound("No such rewatch run.")
	}
	known := false
	for _, ep := range show.Episodes {
		if ep.Season == key.Season && ep.Episode == key.Episode {
			known = true
			break
		}
	}
	if !known {
		return ProgressWrite{}, &core.ValidationError{Kind: core.InvalidEpisodeNumber, Season: key.Season, Episode: key.Episode}
	}
	verb := "unwatched"
	var watch, unwatch []core.EpisodeKey
	if watched {
		verb = "rewatched"
		watch = []core.EpisodeKey{key}
	} else {
		unwatch = []core.EpisodeKey{key}
	}
	write, err := s.prepareRunProgress(watch, unwatch, show, *run, "run_episode",
		"Marked "+key.String()+" of "+show.Entry.Title.Title+" "+verb)
	if err != nil {
		return ProgressWrite{}, err
	}
	return s.commitProgress(ctx, write, itemID, user, caller)
}

// MarkRunSeasonWatched marks every aired episode of a season rewatched in one undoable action.
func (s *Service) MarkRunSeasonWatched(ctx context.Context, itemID, runID, user uuid.UUID, season int, caller Caller) (ProgressWrite, error) {
	show, err := s.ShowContext(ctx, itemID, user)
	if err != nil {
		return ProgressWrite{}, err
	}
	run, err := s.Store.RunByID(ctx, itemID, runID, user)
	if err != nil {
		return ProgressWrite{}, err
	}
	if run == nil {
		return ProgressWrite{}, apperr.NotFound("No such rewatch run.")
	}
	now := s.now()
	var keys []core.EpisodeKey
	for _, ep := range show.Episodes {
		if ep.Season == season && HasAired(ep, show.Status, now) {
			if k, err := core.NewEpisodeKey(ep.Season, ep.Episode); err == nil {
				keys = append(keys, k)
			}
		}
	}
	if len(keys) == 0 {
		return ProgressWrite{}, validation("season", "No aired episodes in season "+strconv.Itoa(season)+".")
	}
	summary := "Marked season " + strconv.Itoa(season) + " of " + show.Entry.Title.Title + " rewatched"
	write, err := s.prepareRunProgress(keys, nil, show, *run, "run_season", summary)
	if err != nil {
		return ProgressWrite{}, err
	}
	return s.commitProgress(ctx, write, itemID, user, caller)
}

// MarkRunShowWatched marks every aired regular episode rewatched in this run and finishes the run
// in one undoable action with watch dates unknown.
func (s *Service) MarkRunShowWatched(ctx context.Context, itemID, runID, user uuid.UUID, caller Caller) (RunShowWatched, error) {
	show, err := s.ShowContext(ctx, itemID, user)
	if err != nil {
		return RunShowWatched{}, err
	}
	run, err := s.Store.RunByID(ctx, itemID, runID, user)
	if err != nil {
		return RunShowWatched{}, err
	}
	if run == nil {
		return RunShowWatched{}, apperr.NotFound("No such rewatch run.")
	}
	current := map[core.EpisodeKey]bool{}
	for _, k := range run.Watched {
		current[k] = true
	}
	now := s.now()
	airedRegular := 0
	var unwatched []core.EpisodeKey
	for _, ep := range show.Episodes {
		if ep.Season <= 0 || !HasAired(ep, show.Status, now) {
			continue
		}
		airedRegular++
		if k, err := core.NewEpisodeKey(ep.Season, ep.Episode); err == nil && !current[k] {
			unwatched = append(unwatched, k)
		}
	}
	ops := []Op{}
	if len(unwatched) > 0 {
		ops = append(ops, SetRunEpisodes(itemID, runID, unwatched, nil))
	}
	if run.FinishedAt == nil {
		fields := run.fields()
		fields.FinishedAt = &now
		fields.FinishedAtKnown = true
		ops = append(ops, SetRunFields(itemID, runID, fields))
	}
	if len(ops) == 0 {
		return RunShowWatched{Entry: show.Entry}, nil
	}
	summary := "Marked rewatch of " + show.Entry.Title.Title + " finished (" + strconv.Itoa(len(unwatched)) + " episodes)"
	write := PreparedWrite{
		Op: Batch(ops...), Kind: "run_show", Summary: summary, ItemID: itemID, Title: show.Entry.Title,
		Episodes: len(unwatched),
	}
	action, err := s.Commit(ctx, write, user, caller)
	if err != nil {
		return RunShowWatched{}, err
	}
	entry, err := s.Entry(ctx, itemID, user)
	if err != nil {
		return RunShowWatched{}, err
	}
	return RunShowWatched{Entry: entry, Action: &action, Episodes: len(unwatched)}, nil
}

func (s *Service) prepareRunProgress(watch, unwatch []core.EpisodeKey, show ShowContext, run Run, kind, summary string) (PreparedWrite, error) {
	itemID := show.Entry.Item.ID
	watched := map[core.EpisodeKey]bool{}
	for _, k := range run.Watched {
		watched[k] = true
	}
	for _, k := range watch {
		watched[k] = true
	}
	for _, k := range unwatch {
		delete(watched, k)
	}
	ops := []Op{SetRunEpisodes(itemID, run.ID, watch, unwatch)}
	now := s.now()
	airedRegular, allWatched := 0, true
	for _, ep := range show.Episodes {
		if ep.Season <= 0 || !HasAired(ep, show.Status, now) {
			continue
		}
		airedRegular++
		if !watched[core.EpisodeKey{Season: ep.Season, Episode: ep.Episode}] {
			allWatched = false
		}
	}
	if airedRegular > 0 && allWatched && run.FinishedAt == nil && len(watch) > 0 {
		fields := run.fields()
		fields.FinishedAt = &now
		fields.FinishedAtKnown = true
		ops = append(ops, SetRunFields(itemID, run.ID, fields))
	}
	return PreparedWrite{
		Op: Batch(ops...), Kind: kind, Summary: summary, ItemID: itemID, Title: show.Entry.Title,
		Episodes: len(watch) + len(unwatch),
	}, nil
}

func (r Run) fields() RunFields {
	f := RunFields{FinishedAt: r.FinishedAt, FinishedAtKnown: r.FinishedAtKnown, Notes: r.Notes}
	if r.BookProgress != nil {
		f.ProgressPage = r.BookProgress.Page
		f.ProgressPercent = r.BookProgress.Percent
	}
	if r.MangaProgress != nil {
		f.ProgressChapter = r.MangaProgress.Chapter
		f.ProgressVolume = r.MangaProgress.Volume
	}
	return f
}

func nilIfBlankPtr(s *string) *string {
	if s == nil {
		return nil
	}
	return nilIfBlank(*s)
}

func startRunSummary(t core.Title, logged bool) string {
	verb := "rewatch"
	if t.Type == core.MediaBook || t.Type == core.MediaManga {
		verb = "reread"
	}
	if logged {
		return "Logged " + verb + " of " + t.Title
	}
	return "Started " + verb + " of " + t.Title
}

func patchRunSummary(t core.Title, prev, next RunFields) string {
	verb := "rewatch"
	if t.Type == core.MediaBook || t.Type == core.MediaManga {
		verb = "reread"
	}
	switch {
	case prev.FinishedAt == nil && next.FinishedAt != nil:
		return "Finished " + verb + " of " + t.Title
	case prev.FinishedAt != nil && next.FinishedAt == nil:
		return "Reopened " + verb + " of " + t.Title
	}
	return "Updated " + verb + " of " + t.Title
}

func applyRunBookProgress(patch RunPatch, fields *RunFields, mediaType core.MediaType) error {
	if patch.Clear[RunClearBookProgress] {
		fields.ProgressPage, fields.ProgressPercent = nil, nil
		return nil
	}
	if patch.BookPage == nil && patch.BookPercent == nil {
		return nil
	}
	if mediaType != core.MediaBook {
		return validation("bookProgress", "Only books have page progress.")
	}
	if patch.BookPage != nil && patch.BookPercent != nil {
		return validation("bookProgress", "Send either page or percent, not both.")
	}
	if patch.BookPage != nil {
		if *patch.BookPage < 0 {
			return validation("bookPage", "Page must be 0 or greater.")
		}
		v := *patch.BookPage
		fields.ProgressPage, fields.ProgressPercent = &v, nil
	}
	if patch.BookPercent != nil {
		if *patch.BookPercent < 0 || *patch.BookPercent > 100 {
			return validation("bookPercent", "Percent must be between 0 and 100.")
		}
		v := *patch.BookPercent
		fields.ProgressPage, fields.ProgressPercent = nil, &v
	}
	return nil
}

func applyRunMangaProgress(patch RunPatch, fields *RunFields, mediaType core.MediaType) error {
	if patch.Clear[RunClearMangaProgress] {
		fields.ProgressChapter, fields.ProgressVolume = nil, nil
		return nil
	}
	if patch.MangaChapter == nil && patch.MangaVolume == nil {
		return nil
	}
	if mediaType != core.MediaManga {
		return validation("mangaProgress", "Only manga has chapter or volume progress.")
	}
	if patch.MangaChapter != nil {
		if *patch.MangaChapter < 0 {
			return validation("mangaChapter", "Chapter must be 0 or greater.")
		}
		v := *patch.MangaChapter
		fields.ProgressChapter = &v
	}
	if patch.MangaVolume != nil {
		if *patch.MangaVolume < 0 {
			return validation("mangaVolume", "Volume must be 0 or greater.")
		}
		v := *patch.MangaVolume
		fields.ProgressVolume = &v
	}
	return nil
}

// MARK: Store helpers

// Runs returns all runs for an item, newest first, with watched episodes attached for shows.
func (s *Store) Runs(ctx context.Context, itemID, user uuid.UUID) ([]Run, error) {
	rows, err := s.q.RunsByItem(ctx, sqlc.RunsByItemParams{LibraryItemID: itemID, UserID: user})
	if err != nil {
		return nil, fmt.Errorf("runs by item: %w", err)
	}
	if len(rows) == 0 {
		return []Run{}, nil
	}
	runIDs := make([]uuid.UUID, len(rows))
	for i, r := range rows {
		runIDs[i] = r.ID
	}
	epRows, err := s.q.RunWatchedKeysOf(ctx, runIDs)
	if err != nil {
		return nil, fmt.Errorf("run watched keys: %w", err)
	}
	byRun := map[uuid.UUID][]core.EpisodeKey{}
	for _, ep := range epRows {
		if k, err := core.NewEpisodeKey(int(ep.Season), int(ep.Episode)); err == nil {
			byRun[ep.RunID] = append(byRun[ep.RunID], k)
		}
	}
	out := make([]Run, len(rows))
	for i, r := range rows {
		run := Run{
			ID: r.ID, ItemID: r.LibraryItemID, StartedAt: r.StartedAt.UTC(), FinishedAt: utcPtr(r.FinishedAt),
			FinishedAtKnown: r.FinishedAtKnown, Notes: r.Notes, Source: r.Source, Watched: byRun[r.ID],
		}
		if r.ProgressPage != nil || r.ProgressPercent != nil {
			run.BookProgress = &BookPosition{Page: iptr(r.ProgressPage), Percent: r.ProgressPercent}
		}
		if r.ProgressChapter != nil || r.ProgressVolume != nil {
			run.MangaProgress = &MangaPosition{Chapter: iptr(r.ProgressChapter), Volume: iptr(r.ProgressVolume)}
		}
		out[i] = run
	}
	return out, nil
}

// RunByID returns one run belonging to the item and user, or nil.
func (s *Store) RunByID(ctx context.Context, itemID, runID, user uuid.UUID) (*Run, error) {
	runs, err := s.Runs(ctx, itemID, user)
	if err != nil {
		return nil, err
	}
	for i := range runs {
		if runs[i].ID == runID {
			return &runs[i], nil
		}
	}
	return nil, nil
}

// MARK: Op execution

func insertRun(ctx context.Context, q *sqlc.Queries, snap RunSnapshot, user uuid.UUID) (Op, error) {
	if _, err := lockedFields(ctx, q, snap.ItemID, user); err != nil {
		return Op{}, err
	}
	source := snap.Source
	if source == "" {
		source = "live"
	}
	err := q.RunInsert(ctx, sqlc.RunInsertParams{
		ID: snap.ID, LibraryItemID: snap.ItemID, UserID: user, StartedAt: snap.StartedAt,
		FinishedAt: snap.Fields.FinishedAt, FinishedAtKnown: snap.Fields.FinishedAtKnown,
		ProgressPage: i32(snap.Fields.ProgressPage), ProgressPercent: snap.Fields.ProgressPercent,
		ProgressChapter: i32(snap.Fields.ProgressChapter), ProgressVolume: i32(snap.Fields.ProgressVolume),
		Notes: snap.Fields.Notes, Source: source,
	})
	if err != nil {
		return Op{}, fmt.Errorf("insert run: %w", err)
	}
	if err := insertRunTicks(ctx, q, snap.ID, snap.Watched, true); err != nil {
		return Op{}, err
	}
	if err := q.LibraryTouchItem(ctx, snap.ItemID); err != nil {
		return Op{}, fmt.Errorf("touch item: %w", err)
	}
	return DeleteRun(snap.ItemID, snap.ID), nil
}

func deleteRun(ctx context.Context, q *sqlc.Queries, itemID, runID, user uuid.UUID) (Op, error) {
	row, err := q.RunLock(ctx, sqlc.RunLockParams{ID: runID, UserID: user})
	if db.IsNoRows(err) {
		return Op{}, apperr.NotFound("No such rewatch or reread run.")
	}
	if err != nil {
		return Op{}, fmt.Errorf("lock run: %w", err)
	}
	if row.LibraryItemID != itemID {
		return Op{}, apperr.NotFound("No such rewatch or reread run.")
	}
	keysRows, err := q.RunWatchedKeys(ctx, runID)
	if err != nil {
		return Op{}, fmt.Errorf("run watched keys: %w", err)
	}
	watched := make([]core.EpisodeKey, 0, len(keysRows))
	for _, r := range keysRows {
		if k, err := core.NewEpisodeKey(int(r.Season), int(r.Episode)); err == nil {
			watched = append(watched, k)
		}
	}
	if err := q.RunDelete(ctx, sqlc.RunDeleteParams{ID: runID, UserID: user}); err != nil {
		return Op{}, fmt.Errorf("delete run: %w", err)
	}
	if err := q.LibraryTouchItem(ctx, itemID); err != nil {
		return Op{}, fmt.Errorf("touch item: %w", err)
	}
	return InsertRun(RunSnapshot{
		ID: row.ID, ItemID: row.LibraryItemID, StartedAt: row.StartedAt.UTC(),
		Fields: RunFields{
			FinishedAt: utcPtr(row.FinishedAt), FinishedAtKnown: row.FinishedAtKnown,
			ProgressPage: iptr(row.ProgressPage), ProgressPercent: row.ProgressPercent,
			ProgressChapter: iptr(row.ProgressChapter), ProgressVolume: iptr(row.ProgressVolume),
			Notes: row.Notes,
		},
		Source: row.Source, Watched: watched,
	}), nil
}

func setRunFields(ctx context.Context, q *sqlc.Queries, itemID, runID uuid.UUID, f RunFields, user uuid.UUID) (Op, error) {
	row, err := q.RunLock(ctx, sqlc.RunLockParams{ID: runID, UserID: user})
	if db.IsNoRows(err) {
		return Op{}, apperr.NotFound("No such rewatch or reread run.")
	}
	if err != nil {
		return Op{}, fmt.Errorf("lock run: %w", err)
	}
	if row.LibraryItemID != itemID {
		return Op{}, apperr.NotFound("No such rewatch or reread run.")
	}
	prev := RunFields{
		FinishedAt: utcPtr(row.FinishedAt), FinishedAtKnown: row.FinishedAtKnown,
		ProgressPage: iptr(row.ProgressPage), ProgressPercent: row.ProgressPercent,
		ProgressChapter: iptr(row.ProgressChapter), ProgressVolume: iptr(row.ProgressVolume),
		Notes: row.Notes,
	}
	err = q.RunSetFields(ctx, sqlc.RunSetFieldsParams{
		ID: runID, UserID: user, FinishedAt: f.FinishedAt, FinishedAtKnown: f.FinishedAtKnown,
		ProgressPage: i32(f.ProgressPage), ProgressPercent: f.ProgressPercent,
		ProgressChapter: i32(f.ProgressChapter), ProgressVolume: i32(f.ProgressVolume),
		Notes: f.Notes,
	})
	if err != nil {
		return Op{}, fmt.Errorf("set run fields: %w", err)
	}
	if err := q.LibraryTouchItem(ctx, itemID); err != nil {
		return Op{}, fmt.Errorf("touch item: %w", err)
	}
	return SetRunFields(itemID, runID, prev), nil
}

func setRunEpisodes(ctx context.Context, q *sqlc.Queries, itemID, runID uuid.UUID, watch, unwatch []core.EpisodeKey, user uuid.UUID) (Op, error) {
	row, err := q.RunLock(ctx, sqlc.RunLockParams{ID: runID, UserID: user})
	if db.IsNoRows(err) {
		return Op{}, apperr.NotFound("No such rewatch or reread run.")
	}
	if err != nil {
		return Op{}, fmt.Errorf("lock run: %w", err)
	}
	if row.LibraryItemID != itemID {
		return Op{}, apperr.NotFound("No such rewatch or reread run.")
	}
	keysRows, err := q.RunWatchedKeys(ctx, runID)
	if err != nil {
		return Op{}, fmt.Errorf("run watched keys: %w", err)
	}
	current := map[core.EpisodeKey]bool{}
	for _, r := range keysRows {
		if k, err := core.NewEpisodeKey(int(r.Season), int(r.Episode)); err == nil {
			current[k] = true
		}
	}
	var added, removed []core.EpisodeKey
	for _, k := range watch {
		if !current[k] {
			added = append(added, k)
			current[k] = true
		}
	}
	for _, k := range unwatch {
		if current[k] {
			removed = append(removed, k)
			delete(current, k)
		}
	}
	if err := insertRunTicks(ctx, q, runID, added, true); err != nil {
		return Op{}, err
	}
	if len(removed) > 0 {
		seasons, episodes := splitKeys(removed)
		if err := q.RunDeleteTicks(ctx, sqlc.RunDeleteTicksParams{
			RunID: runID, Seasons: seasons, Episodes: episodes,
		}); err != nil {
			return Op{}, fmt.Errorf("delete run ticks: %w", err)
		}
	}
	if err := q.RunTouch(ctx, sqlc.RunTouchParams{ID: runID, UserID: user}); err != nil {
		return Op{}, fmt.Errorf("touch run: %w", err)
	}
	if err := q.LibraryTouchItem(ctx, itemID); err != nil {
		return Op{}, fmt.Errorf("touch item: %w", err)
	}
	return SetRunEpisodes(itemID, runID, removed, added), nil
}

func insertRunTicks(ctx context.Context, q *sqlc.Queries, runID uuid.UUID, keys []core.EpisodeKey, known bool) error {
	if len(keys) == 0 {
		return nil
	}
	for chunk := range slices.Chunk(keys, insertBatch) {
		ids := make([]uuid.UUID, len(chunk))
		seasons := make([]int32, len(chunk))
		episodes := make([]int32, len(chunk))
		for i, k := range chunk {
			ids[i] = uuid.New()
			seasons[i] = int32(k.Season)   //nolint:gosec // validated episode key
			episodes[i] = int32(k.Episode) //nolint:gosec // validated episode key
		}
		if err := finishBatch(q.RunInsertTicks(ctx, []sqlc.RunInsertTicksParams{{
			Ids: ids, RunID: runID, Seasons: seasons, Episodes: episodes, Known: known,
		}})); err != nil {
			return fmt.Errorf("insert run ticks: %w", err)
		}
	}
	return nil
}

func markUndatedRunTicks(ctx context.Context, q *sqlc.Queries, op Op) error {
	switch op.Kind {
	case OpBatch:
		for _, child := range op.Ops {
			if err := markUndatedRunTicks(ctx, q, child); err != nil {
				return err
			}
		}
	case OpSetRunEpisodes:
		return q.RunMarkUndatedTicks(ctx, op.Run)
	case OpInsertRun:
		return q.RunMarkUndatedTicks(ctx, op.RunSnapshot.ID)
	}
	return nil
}
