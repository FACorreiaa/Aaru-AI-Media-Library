package library

import (
	"aaru-go-api/internal/apperr"
	"aaru-go-api/internal/auth"
	"aaru-go-api/internal/catalog"
	"aaru-go-api/internal/core"
	"encoding/base64"
	"fmt"
	"strconv"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/google/uuid"
)

// Actor is who made a write. The ribbon shows it.
type Actor string

// The actors.
const (
	ActorUser          Actor = "user"
	ActorAgent         Actor = "agent"
	ActorExternalAgent Actor = "external_agent"
)

// Caller is who made a write and, for an outside caller, through which agent token (OUT-002).
// Its name prefixes the journal summary, so the ribbon says "Stremio: marked S1E2 … watched".
type Caller struct {
	Actor        Actor
	AgentTokenID *uuid.UUID
	AgentName    *string
	// Scrobbled: the write came from a player (Stremio or the browser extension); it earns the
	// scrobble bonus on top (GAM-001).
	Scrobbled bool
	// ByHand: a status this caller sets holds against imports, as the user's own tap does, whoever
	// the journal names.
	ByHand bool
}

// ChatAgentName is the name a chat with Aaru writes under (ASK-009).
const ChatAgentName = "Aaru"

// UserCaller is the signed-in user's own tap.
var UserCaller = Caller{Actor: ActorUser}

// ChatCaller is the signed-in user asking Aaru in a chat: their own say, so it holds like a tap,
// shown in the journal as Aaru. There is no agent token.
var ChatCaller = func() Caller {
	name := ChatAgentName
	return Caller{Actor: ActorAgent, ByHand: true, AgentName: &name}
}()

// AgentCaller is an outside caller through an agent token.
func AgentCaller(token auth.AgentToken) Caller {
	group := token.Kind.Group()
	id, name := token.ID, token.Name
	return Caller{
		Actor: ActorExternalAgent, AgentTokenID: &id, AgentName: &name,
		Scrobbled: group == auth.GroupStremio || group == auth.GroupScrobble,
	}
}

// setsByHand: a status this caller sets is the user's choice (`status_by_hand`).
func (c Caller) setsByHand() bool { return c.Actor == ActorUser || c.ByHand }

// Summary prefixes text with the agent's name: "Stremio: marked …".
func (c Caller) Summary(text string) string {
	if c.AgentName == nil {
		return text
	}
	first, size := utf8.DecodeRuneInString(text)
	if size == 0 {
		return *c.AgentName + ": "
	}
	return *c.AgentName + ": " + strings.ToLower(string(first)) + text[size:]
}

// ActionRecord is one row of the action journal, as the ribbon reads it.
type ActionRecord struct {
	ID        uuid.UUID
	Actor     Actor
	Kind      string
	Summary   string
	ItemIDs   []uuid.UUID
	CreatedAt time.Time
	UndoneAt  *time.Time
	UndoOf    *uuid.UUID
	// AgentName is the agent token that made it, by its name at read time; nil for the user's own.
	AgentName *string
}

// ActionConflict is an action that cannot be undone (twice, or its target changed): 409.
type ActionConflict struct{ Message string }

func (e *ActionConflict) Error() string { return e.Message }

// AppError is the 409 `conflict` (apperr.Convertible).
func (e *ActionConflict) AppError() *apperr.Error { return apperr.Conflict(e.Message) }

// StoreConflict is a duplicate (user, title): 409.
type StoreConflict struct{ Message string }

func (e *StoreConflict) Error() string { return e.Message }

// AppError is the 409 `conflict` (apperr.Convertible).
func (e *StoreConflict) AppError() *apperr.Error { return apperr.Conflict(e.Message) }

// BookPosition is a book's reading position (both nil: none).
type BookPosition struct {
	Page    *int
	Percent *float64
}

// MangaPosition is a manga's last chapter and volume read (MNG-001).
type MangaPosition struct {
	Chapter *int
	Volume  *int
}

// ProgressSummary is a show's progress. PROG-003: counts exclude specials (season 0). Aired
// counts episodes whose air time has passed, plus undated episodes of an ended or canceled show.
type ProgressSummary struct {
	WatchedCount int
	AiredCount   int
	NextEpisode  *core.EpisodeKey
}

// RunSummary is the currently active rewatch or reread run, summarized for lists and Now.
type RunSummary struct {
	ID            uuid.UUID
	StartedAt     time.Time
	Progress      *ProgressSummary
	BookProgress  *BookPosition
	MangaProgress *MangaPosition
	Notes         *string
}

// Run is one rewatch or reread run after the original watch or read.
type Run struct {
	ID              uuid.UUID
	ItemID          uuid.UUID
	StartedAt       time.Time
	FinishedAt      *time.Time
	FinishedAtKnown bool
	Progress        *ProgressSummary
	BookProgress    *BookPosition
	MangaProgress   *MangaPosition
	Notes           *string
	Source          string
	Watched         []core.EpisodeKey
}

// Entry is a library item with the title it points at and derived progress (LibraryEntry).
type Entry struct {
	Item  core.LibraryItem
	Title core.Title
	// BookProgress is set for books only.
	BookProgress *BookPosition
	// Progress is set for shows only.
	Progress *ProgressSummary
	// MangaProgress is set for manga only.
	MangaProgress *MangaPosition
	// LastWatchedAt is the newest episode tick made live in Aaru; imported, pulled and restored
	// ticks do not count.
	LastWatchedAt *time.Time
	// NextAiredAt is when a show's next unwatched episode aired; nil when it has none, or when the
	// provider never dated it.
	NextAiredAt *time.Time
	// StatusByHand: the status was chosen by a tap, not an import.
	StatusByHand bool
	// Reopened: the item was finished, and Aaru moved it back to in progress because more is to
	// come (PROG-007). The status has not changed since.
	Reopened bool
	// RevisitCount is the number of completed rewatch or reread runs after the first finish.
	RevisitCount int
	// ActiveRun is the in-progress rewatch or reread run, if any.
	ActiveRun *RunSummary
}

// InBacklog (APP-018; every Watching kind since APP-019, owner 2026-12-25) is a film, show or anime
// in progress the user never touched in Aaru: an imported status, no live tick, no rewatch. A show
// they had begun is not one while it has news for them: Aaru reopened it, its next episode aired
// after it was added, or it is caught up. Derived, never stored, never a status.
// ScheduleContinueWatching holds the same rule in SQL.
func (e Entry) InBacklog() bool {
	if e.Title.Type != core.MediaMovie && e.Title.Type != core.MediaShow {
		return false
	}
	if e.Item.Status != core.StatusInProgress || e.StatusByHand || e.LastWatchedAt != nil || e.Reopened || e.ActiveRun != nil {
		return false
	}
	if p := e.Progress; p != nil && p.WatchedCount > 0 && p.AiredCount > 0 {
		return p.NextEpisode != nil && (e.NextAiredAt == nil || !e.NextAiredAt.After(e.Item.AddedAt))
	}
	return true
}

// CanRevisit is whether a rewatch or reread can start (LIB-008): a finished title, or one in
// progress only because more is to come (owner, 2026-12-22). A show says so itself, with every
// aired regular episode ticked; a manga by having been finished (Reopened), since nobody knows how
// many chapters are out. Albums have listens instead.
func (e Entry) CanRevisit() bool {
	switch {
	case e.Title.Type == core.MediaAlbum:
		return false
	case e.Item.Status == core.StatusFinished:
		return true
	case e.Item.Status != core.StatusInProgress:
		return false
	case e.Title.Type == core.MediaShow:
		return e.Progress != nil && e.Progress.AiredCount > 0 && e.Progress.NextEpisode == nil
	}
	return e.Title.Type == core.MediaManga && e.Reopened
}

// Fields are the entry's editable fields. StatusByHand stays nil, so a write built from them
// leaves the stored flag alone.
func (e Entry) Fields() ItemFields {
	f := ItemFields{
		Status: e.Item.Status, Notes: e.Item.Notes, IsOwned: e.Item.IsOwned, FinishedAt: e.Item.FinishedAt,
	}
	if e.Item.Rating != nil {
		v := e.Item.Rating.Value()
		f.Rating = &v
	}
	if e.BookProgress != nil {
		f.BookPage, f.BookPercent = e.BookProgress.Page, e.BookProgress.Percent
	}
	if e.MangaProgress != nil {
		f.MangaChapter, f.MangaVolume = e.MangaProgress.Chapter, e.MangaProgress.Volume
	}
	return f
}

// Filter is the grammar `GET /v1/library/items` accepts. Shelves store exactly this.
type Filter struct {
	Type    *core.MediaType     `json:"type,omitempty"`
	IsAnime *bool               `json:"isAnime,omitempty"`
	Status  *core.LibraryStatus `json:"status,omitempty"`
	IsOwned *bool               `json:"isOwned,omitempty"`
	ListID  *swiftUUID          `json:"listID,omitempty"`
	// Query narrows to titles whose name (or original name) contains it, any case. Only the agent's
	// library read sets it (ASK-010); a shelf never stores it.
	Query string `json:"-"`
}

// WithList is the filter narrowed to a list's members.
func (f Filter) WithList(id *uuid.UUID) Filter {
	if id == nil {
		f.ListID = nil
	} else {
		u := swiftUUID(*id)
		f.ListID = &u
	}
	return f
}

// List is the list the filter narrows to, if any.
func (f Filter) List() *uuid.UUID {
	if f.ListID == nil {
		return nil
	}
	id := uuid.UUID(*f.ListID)
	return &id
}

// Cursor is a keyset cursor over `(updated_at, id)` descending.
type Cursor struct {
	UpdatedAtMicros int64
	ID              uuid.UUID
}

// Token is the opaque wire form: base64 of "micros|UUID".
func (c Cursor) Token() string {
	return base64.StdEncoding.EncodeToString([]byte(fmt.Sprintf("%d|%s", c.UpdatedAtMicros, strings.ToUpper(c.ID.String()))))
}

// ParseCursor reads a token; false when it is not one.
func ParseCursor(token string) (Cursor, bool) {
	data, err := base64.StdEncoding.DecodeString(token)
	if err != nil || !utf8.Valid(data) {
		return Cursor{}, false
	}
	// Swift's split drops empty pieces.
	var parts []string
	for _, p := range strings.Split(string(data), "|") {
		if p != "" {
			parts = append(parts, p)
		}
	}
	if len(parts) != 2 {
		return Cursor{}, false
	}
	micros, err := strconv.ParseInt(parts[0], 10, 64)
	if err != nil {
		return Cursor{}, false
	}
	id, ok := parseUUIDString(parts[1])
	if !ok {
		return Cursor{}, false
	}
	return Cursor{UpdatedAtMicros: micros, ID: id}, true
}

// parseUUIDString is Foundation's UUID(uuidString:): the 36-character hyphenated form only.
func parseUUIDString(s string) (uuid.UUID, bool) {
	if len(s) != 36 {
		return uuid.Nil, false
	}
	id, err := uuid.Parse(s)
	return id, err == nil
}

// StatusLabel is the status as people read it, per kind (APP-014). The stored value never
// changes: films and shows read Plan to watch / Watching / Watched; books and manga Plan to read
// / Reading / Read; albums Plan to listen / Listening / Listened (MUS-001). On hold reads the same
// for every kind (LIB-007).
func StatusLabel(status core.LibraryStatus, mediaType core.MediaType) string {
	planned, active, done := "Plan to watch", "Watching", "Watched"
	switch mediaType {
	case core.MediaBook, core.MediaManga:
		planned, active, done = "Plan to read", "Reading", "Read"
	case core.MediaAlbum:
		planned, active, done = "Plan to listen", "Listening", "Listened"
	}
	switch status {
	case core.StatusWishlist:
		return planned
	case core.StatusInProgress:
		return active
	case core.StatusOnHold:
		return "On hold"
	case core.StatusFinished:
		return done
	case core.StatusDropped:
		return "Dropped"
	}
	return string(status)
}

// HasAired reports whether an episode aired. One with an air time has aired once it passed; an undated one has aired when
// the show ended or was canceled.
func HasAired(ep catalog.Episode, titleStatus *catalog.TitleStatus, now time.Time) bool {
	if ep.AirsAt != nil {
		return !ep.AirsAt.After(now)
	}
	return endedOrCanceled(titleStatus)
}

func endedOrCanceled(s *catalog.TitleStatus) bool {
	return s != nil && (*s == catalog.StatusEnded || *s == catalog.StatusCanceled)
}
