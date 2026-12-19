package gamification

import (
	"aaru-go-api/internal/core"

	"github.com/google/uuid"
)

// LiveKinds are the journal kinds that are live writes. Imports, approved plans and list edits
// earn nothing per item.
var LiveKinds = map[string]bool{
	"add": true, "update": true, "remove": true, "episode": true, "season": true,
	"run": true, "run_episode": true, "run_season": true, "undo": true,
}

// RunRef identifies one rewatch or reread run on a library item.
type RunRef struct {
	ItemID uuid.UUID
	RunID  uuid.UUID
}

// RunProgressFields are the run fields points read.
type RunProgressFields struct {
	Finished        bool
	ProgressPage    *int
	ProgressPercent *float64
	ProgressChapter *int
	ProgressVolume  *int
}

// WriteFacts is what one library write changed that points care about (LibraryWriteFacts),
// read from the op and the inverse the store computed for it. The inverse holds exactly what
// changed (the ticks added and removed, the previous fields), so the journal needs no finer kinds.
//
// The library package fills it while walking its op and inverse together (Swift's
// `LibraryWriteFacts.derive`): start with NewWriteFacts(kind), then for each (op, inverse) pair
// call Episodes, Fields, Inserted, RunInserted, RunDeleted, RunFields or RunEpisodes. A batch's
// inverses come back reversed, so pair `ops[i]` with `inverses[len-1-i]`. Every method is a no-op
// for a kind that is not live.
type WriteFacts struct {
	kind          string
	live          bool
	order         []uuid.UUID
	seen          map[uuid.UUID]bool
	runOrder      []RunRef
	seenRun       map[RunRef]bool
	Ticked        map[uuid.UUID][]core.EpisodeKey
	Unticked      map[uuid.UUID][]core.EpisodeKey
	Finished      map[uuid.UUID]bool
	Unfinished    map[uuid.UUID]bool
	BookForward   map[uuid.UUID]bool
	RunTicked     map[RunRef][]core.EpisodeKey
	RunUnticked   map[RunRef][]core.EpisodeKey
	RunFinished   map[RunRef]bool
	RunUnfinished map[RunRef]bool
	RereadForward map[RunRef]bool
}

// ProgressFields are the item fields points read (a subset of the library's ItemFields).
type ProgressFields struct {
	Status       core.LibraryStatus
	BookPage     *int
	BookPercent  *float64
	MangaChapter *int
	MangaVolume  *int
}

// NewWriteFacts starts the facts for a write of the journal kind.
func NewWriteFacts(kind string) *WriteFacts {
	return &WriteFacts{
		kind: kind, live: LiveKinds[kind], seen: map[uuid.UUID]bool{}, seenRun: map[RunRef]bool{},
		Ticked: map[uuid.UUID][]core.EpisodeKey{}, Unticked: map[uuid.UUID][]core.EpisodeKey{},
		Finished: map[uuid.UUID]bool{}, Unfinished: map[uuid.UUID]bool{}, BookForward: map[uuid.UUID]bool{},
		RunTicked: map[RunRef][]core.EpisodeKey{}, RunUnticked: map[RunRef][]core.EpisodeKey{},
		RunFinished: map[RunRef]bool{}, RunUnfinished: map[RunRef]bool{}, RereadForward: map[RunRef]bool{},
	}
}

func (f *WriteFacts) seeRun(ref RunRef) {
	f.see(ref.ItemID)
	if f.seenRun[ref] {
		return
	}
	f.seenRun[ref] = true
	f.runOrder = append(f.runOrder, ref)
}

// see keeps the items in first-seen order, in constant time per op: a batch or undo sees many
// (PERF-006).
func (f *WriteFacts) see(item uuid.UUID) {
	if f.seen[item] {
		return
	}
	f.seen[item] = true
	f.order = append(f.order, item)
}

// Episodes is a `setEpisodes` op whose inverse is `setEpisodes(_, watch: removed, unwatch: added)`:
// pass the inverse's unwatch list as added and its watch list as removed.
func (f *WriteFacts) Episodes(item uuid.UUID, added, removed []core.EpisodeKey) {
	if !f.live {
		return
	}
	if len(added) > 0 {
		f.see(item)
		f.Ticked[item] = append(f.Ticked[item], added...)
	}
	if len(removed) > 0 {
		f.see(item)
		f.Unticked[item] = append(f.Unticked[item], removed...)
	}
}

// Fields is a `setFields(item, updated)` op whose inverse is `setFields(item, previous)`.
func (f *WriteFacts) Fields(item uuid.UUID, updated, previous ProgressFields) {
	if !f.live {
		return
	}
	switch {
	case updated.Status == core.StatusFinished && previous.Status != core.StatusFinished:
		f.see(item)
		f.Finished[item] = true
	case previous.Status == core.StatusFinished && updated.Status != core.StatusFinished:
		f.see(item)
		f.Unfinished[item] = true
	}
	if intOr0(updated.BookPage) > intOr0(previous.BookPage) || floatOr0(updated.BookPercent) > floatOr0(previous.BookPercent) ||
		intOr0(updated.MangaChapter) > intOr0(previous.MangaChapter) || intOr0(updated.MangaVolume) > intOr0(previous.MangaVolume) {
		f.see(item)
		f.BookForward[item] = true
	}
}

// Inserted is an `insertItem(snapshot)` op. A new item added as finished counts; an undo
// restoring a removed item does not (its finish was never revoked). Restored ticks are not
// activity either.
func (f *WriteFacts) Inserted(item uuid.UUID, status core.LibraryStatus) {
	if !f.live {
		return
	}
	if f.kind == "add" && status == core.StatusFinished {
		f.see(item)
		f.Finished[item] = true
	}
}

// RunInserted is an `insertRun(snapshot)` op: a logged completed run, or an undo restoring a
// deleted run (whose delete revoked its points, so undo restores them).
func (f *WriteFacts) RunInserted(ref RunRef, finished bool, watched []core.EpisodeKey) {
	if !f.live {
		return
	}
	if finished {
		f.seeRun(ref)
		f.RunFinished[ref] = true
	}
	if f.kind == "undo" && len(watched) > 0 {
		f.seeRun(ref)
		f.RunTicked[ref] = append(f.RunTicked[ref], watched...)
	}
}

// RunDeleted is a `deleteRun` op whose inverse is `insertRun(snapshot)`.
func (f *WriteFacts) RunDeleted(ref RunRef, finished bool, watched []core.EpisodeKey) {
	if !f.live {
		return
	}
	if finished {
		f.seeRun(ref)
		f.RunUnfinished[ref] = true
	}
	if len(watched) > 0 {
		f.seeRun(ref)
		f.RunUnticked[ref] = append(f.RunUnticked[ref], watched...)
	}
}

// RunFields is a `setRunFields` op whose inverse holds the previous run fields.
func (f *WriteFacts) RunFields(ref RunRef, updated, previous RunProgressFields) {
	if !f.live {
		return
	}
	switch {
	case updated.Finished && !previous.Finished:
		f.seeRun(ref)
		f.RunFinished[ref] = true
	case previous.Finished && !updated.Finished:
		f.seeRun(ref)
		f.RunUnfinished[ref] = true
	}
	if intOr0(updated.ProgressPage) > intOr0(previous.ProgressPage) ||
		floatOr0(updated.ProgressPercent) > floatOr0(previous.ProgressPercent) ||
		intOr0(updated.ProgressChapter) > intOr0(previous.ProgressChapter) ||
		intOr0(updated.ProgressVolume) > intOr0(previous.ProgressVolume) {
		f.seeRun(ref)
		f.RereadForward[ref] = true
	}
}

// RunEpisodes is a `setRunEpisodes` op whose inverse flips watch/unwatch.
func (f *WriteFacts) RunEpisodes(ref RunRef, added, removed []core.EpisodeKey) {
	if !f.live {
		return
	}
	if len(added) > 0 {
		f.seeRun(ref)
		f.RunTicked[ref] = append(f.RunTicked[ref], added...)
	}
	if len(removed) > 0 {
		f.seeRun(ref)
		f.RunUnticked[ref] = append(f.RunUnticked[ref], removed...)
	}
}

// IsEmpty is true when the write earns and revokes nothing.
func (f *WriteFacts) IsEmpty() bool {
	return len(f.Ticked) == 0 && len(f.Unticked) == 0 && len(f.Finished) == 0 && len(f.Unfinished) == 0 &&
		len(f.BookForward) == 0 && len(f.RunTicked) == 0 && len(f.RunUnticked) == 0 &&
		len(f.RunFinished) == 0 && len(f.RunUnfinished) == 0 && len(f.RereadForward) == 0
}

// ItemIDs are the items the facts name, first seen first.
func (f *WriteFacts) ItemIDs() []uuid.UUID {
	return append([]uuid.UUID(nil), f.order...)
}

func intOr0(v *int) int {
	if v == nil {
		return 0
	}
	return *v
}

func floatOr0(v *float64) float64 {
	if v == nil {
		return 0
	}
	return *v
}
