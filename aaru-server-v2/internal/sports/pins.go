package sports

import (
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/db/sqlc"
	"context"
	"errors"
	"fmt"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgtype"
)

// SPT-014: a sport pin is one match or card a user starred, kept as the server's own snapshot
// until PinKeep after its day.

const (
	// PinLimit is how many events one user may pin at once.
	PinLimit = 50
	// PinKeep is how long after its day a pin stays.
	PinKeep = 7 * 24 * time.Hour
)

// ErrTooManyPins is a new pin past PinLimit.
var ErrTooManyPins = errors.New("sports: too many pins")

// Pin is one starred event's snapshot.
type Pin struct {
	EventID  string
	Name     string
	Sport    string
	LeagueID *string
	League   *string
	HasSides bool
	StartsAt *time.Time
	// Day is the event's UTC day, `YYYY-MM-DD`: set even when the provider has no time.
	Day       string
	CreatedAt time.Time
}

// pinOf is the snapshot of an event the provider returned.
func pinOf(e Event, now time.Time) (Pin, bool) {
	day := e.Day
	if e.StartsAt != nil {
		day = e.StartsAt.UTC().Format(time.DateOnly)
	}
	if _, err := time.Parse(time.DateOnly, day); err != nil {
		return Pin{}, false
	}
	return Pin{
		EventID: e.ID, Name: core.Prefix(e.Name, 300), Sport: core.Prefix(e.Sport, 100), LeagueID: e.LeagueID,
		League: prefixPtr(e.League, 300), HasSides: e.HasSides(), StartsAt: e.StartsAt, Day: day, CreatedAt: now,
	}, true
}

func pgDate(day string) pgtype.Date {
	t, err := time.Parse(time.DateOnly, day)
	if err != nil {
		return pgtype.Date{}
	}
	return pgtype.Date{Time: t, Valid: true}
}

func dateKey(d pgtype.Date) string {
	if !d.Valid {
		return ""
	}
	return d.Time.Format(time.DateOnly)
}

// MARK: Store

// Pins is the user's pins, soonest first.
func (s *Store) Pins(ctx context.Context, userID uuid.UUID) ([]Pin, error) {
	rows, err := s.Q.SportPins(ctx, userID)
	if err != nil {
		return nil, fmt.Errorf("sport pins: %w", err)
	}
	out := make([]Pin, 0, len(rows))
	for _, r := range rows {
		out = append(out, Pin{
			EventID: r.EventID, Name: r.Name, Sport: r.Sport, LeagueID: r.LeagueID, League: r.League,
			HasSides: r.HasSides, StartsAt: r.StartsAt, Day: dateKey(r.Day), CreatedAt: r.CreatedAt,
		})
	}
	return out, nil
}

// Pin saves or refreshes a pin. False when the user is at limit and this one is new.
func (s *Store) Pin(ctx context.Context, pin Pin, userID uuid.UUID, limit int) (bool, error) {
	saved := false
	err := pgx.BeginFunc(ctx, s.Pool, func(tx pgx.Tx) error {
		q := s.Q.WithTx(tx)
		// The follows' lock: one writer per user, so two pins racing at the limit cannot both pass.
		if err := q.LockUserForSportFollow(ctx, userID); err != nil {
			return err
		}
		counts, err := q.SportPinCounts(ctx, sqlc.SportPinCountsParams{EventID: pin.EventID, UserID: userID})
		if err != nil && !errors.Is(err, pgx.ErrNoRows) {
			return err
		}
		if counts.Existing == 0 && int(counts.Count) >= limit {
			return nil
		}
		if err := q.UpsertSportPin(ctx, sqlc.UpsertSportPinParams{
			UserID: userID, EventID: pin.EventID, Name: pin.Name, Sport: pin.Sport, LeagueID: pin.LeagueID,
			League: pin.League, HasSides: pin.HasSides, StartsAt: pin.StartsAt, Day: pgDate(pin.Day),
			CreatedAt: pin.CreatedAt,
		}); err != nil {
			return err
		}
		saved = true
		return nil
	})
	if err != nil {
		return false, fmt.Errorf("sport pin: %w", err)
	}
	return saved, nil
}

// Unpin forgets a pin; unknown ones are fine.
func (s *Store) Unpin(ctx context.Context, eventID string, userID uuid.UUID) error {
	if err := s.Q.DeleteSportPin(ctx, sqlc.DeleteSportPinParams{UserID: userID, EventID: eventID}); err != nil {
		return fmt.Errorf("sport unpin: %w", err)
	}
	return nil
}

// MARK: Service

// Pins is the user's pins still kept: a pin past PinKeep is gone even before the prune runs.
func (s *Service) Pins(ctx context.Context, userID uuid.UUID) ([]Pin, error) {
	pins, err := s.Store.Pins(ctx, userID)
	if err != nil {
		return nil, err
	}
	since := s.now().Add(-PinKeep).UTC().Format(time.DateOnly)
	out := pins[:0]
	for _, p := range pins {
		if p.Day >= since {
			out = append(out, p)
		}
	}
	return out, nil
}

// PinnedIDs is the set of the user's pinned event ids.
func (s *Service) PinnedIDs(ctx context.Context, userID uuid.UUID) (map[string]bool, error) {
	pins, err := s.Pins(ctx, userID)
	if err != nil {
		return nil, err
	}
	out := make(map[string]bool, len(pins))
	for _, p := range pins {
		out[p.EventID] = true
	}
	return out, nil
}

// Pin stars an event by the provider's id, after looking it up: the snapshot is the server's.
func (s *Service) Pin(ctx context.Context, eventID string, userID uuid.UUID) (Pin, error) {
	if s.Listing == nil {
		return Pin{}, ErrSportsOff
	}
	now := s.now()
	found, _ := Value(ctx, s.cache, "event:"+eventID, ttlEvent, now, func(ctx context.Context) (*Event, error) {
		return s.Listing.Event(ctx, eventID)
	})
	if found == nil {
		return Pin{}, ErrUnknownEntity
	}
	pin, ok := pinOf(*found, now)
	if !ok {
		return Pin{}, ErrUnknownEntity
	}
	saved, err := s.Store.Pin(ctx, pin, userID, PinLimit)
	if err != nil {
		return Pin{}, err
	}
	if !saved {
		return Pin{}, ErrTooManyPins
	}
	return pin, nil
}

// Unpin removes a star.
func (s *Service) Unpin(ctx context.Context, eventID string, userID uuid.UUID) error {
	return s.Store.Unpin(ctx, eventID, userID)
}

// pinnedOnDays is the pinned events on these UTC days that the leagues fetched did not bring,
// read through the event cache: all asked at once, then waited on together like the league
// days. A pin whose event is not held yet is pending.
func (s *Service) pinnedOnDays(ctx context.Context, pins []Pin, days []string, have map[string]bool, now time.Time) ([]Event, bool) {
	var keys []string
	for _, p := range pins {
		if have[p.EventID] || !containsDay(days, p.Day) {
			continue
		}
		id := p.EventID
		key := "event:" + id
		keys = append(keys, key)
		s.cache.prime(ctx, key, ttlEvent, now, func(ctx context.Context) (any, error) {
			return s.Listing.Event(ctx, id)
		})
	}
	if len(keys) == 0 {
		return nil, false
	}
	s.cache.Settle(ctx, keys, s.Patience)
	var out []Event
	pending := false
	for _, key := range keys {
		found, ok := Cached[*Event](s.cache, key)
		switch {
		case ok && found != nil:
			out = append(out, *found)
		case !ok:
			pending = true
		}
	}
	return out, pending
}

func containsDay(days []string, day string) bool {
	for _, d := range days {
		if d == day {
			return true
		}
	}
	return false
}
