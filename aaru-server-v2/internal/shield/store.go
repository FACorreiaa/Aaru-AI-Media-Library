package shield

import (
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/db/sqlc"
	"context"
	"errors"
	"fmt"
	"strings"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

// OverrideLimit is how many shows, teams and leagues a user can set apart.
const OverrideLimit = 500

// ErrTooManyOverrides is a new override past the limit.
var ErrTooManyOverrides = errors.New("too many spoiler overrides")

const (
	revealMatch   = "match"
	revealEpisode = "episode"
)

// Reveal is one thing the user asked to see, as the export tells it.
type Reveal struct {
	// EventID is set for a match, Episode for an episode.
	EventID    *string
	Episode    *Episode
	RevealedAt time.Time
}

// Store keeps the switches, overrides and reveals.
type Store struct {
	Q    *sqlc.Queries
	Pool *pgxpool.Pool
}

// NewStore is the store over a pool.
func NewStore(pool *pgxpool.Pool) *Store { return &Store{Q: sqlc.New(pool), Pool: pool} }

// For is one user's shield.
func (s *Store) For(ctx context.Context, user uuid.UUID) (*Shield, error) {
	all, err := s.ForAll(ctx, []uuid.UUID{user})
	if err != nil {
		return nil, err
	}
	return all[user], nil
}

// ForAll is each user's shield. A user with nothing stored has none, which hides nothing.
func (s *Store) ForAll(ctx context.Context, users []uuid.UUID) (map[uuid.UUID]*Shield, error) {
	out := map[uuid.UUID]*Shield{}
	if len(users) == 0 {
		return out, nil
	}
	rows, err := s.Q.SpoilerShields(ctx, users)
	if err != nil {
		return nil, fmt.Errorf("spoiler shields: %w", err)
	}
	overrides, err := s.Q.SpoilerOverrides(ctx, users)
	if err != nil {
		return nil, fmt.Errorf("spoiler overrides: %w", err)
	}
	if len(rows) == 0 && len(overrides) == 0 {
		return out, nil // nothing is hidden, so nothing can be revealed
	}
	reveals, err := s.Q.SpoilerReveals(ctx, users)
	if err != nil {
		return nil, fmt.Errorf("spoiler reveals: %w", err)
	}
	settings := map[uuid.UUID]Settings{}
	for _, r := range rows {
		settings[r.UserID] = Settings{Scores: r.HideScores, Length: r.HideLength, Episodes: r.HideEpisodes}
	}
	apart := map[uuid.UUID][]Override{}
	for _, o := range overrides {
		apart[o.UserID] = append(apart[o.UserID], Override{Kind: Kind(o.Kind), Ref: o.Ref, Name: o.Name, Hide: o.Hide})
	}
	matches, episodes := map[uuid.UUID][]string{}, map[uuid.UUID][]Episode{}
	for _, r := range reveals {
		if r.Kind == revealMatch {
			matches[r.UserID] = append(matches[r.UserID], r.Ref)
		} else if e, ok := parseEpisode(r.Ref); ok {
			episodes[r.UserID] = append(episodes[r.UserID], e)
		}
	}
	for _, user := range users {
		_, has := settings[user]
		if has || len(apart[user]) > 0 {
			out[user] = New(settings[user], apart[user], matches[user], episodes[user])
		}
	}
	return out, nil
}

// Episodes says which of one title's episodes are hidden from a user. It is nil, which hides none,
// when there is nothing to hide, so most title pages cost no second read, and for a finished title.
func (s *Store) Episodes(ctx context.Context, user, title uuid.UUID) (Hides, error) {
	mine, err := s.For(ctx, user)
	if err != nil || !mine.HidesAnyEpisode() {
		return nil, err
	}
	finished, err := s.Q.SpoilerTitleFinished(ctx, sqlc.SpoilerTitleFinishedParams{UserID: user, TitleID: title})
	if err != nil {
		return nil, fmt.Errorf("finished title: %w", err)
	}
	if finished {
		return nil, nil
	}
	rows, err := s.Q.SpoilerWatchedEpisodes(ctx, sqlc.SpoilerWatchedEpisodesParams{UserID: user, TitleID: title})
	if err != nil {
		return nil, fmt.Errorf("watched episodes: %w", err)
	}
	watched := make(map[core.EpisodeKey]bool, len(rows))
	for _, r := range rows {
		watched[core.EpisodeKey{Season: int(r.Season), Episode: int(r.Episode)}] = true
	}
	return func(key core.EpisodeKey) bool {
		return mine.HidesEpisode(Episode{Title: title, Key: key}, watched[key])
	}, nil
}

// ShowsByTMDB are the titles of these TMDB shows, where Aaru has one.
func (s *Store) ShowsByTMDB(ctx context.Context, ids []string) (map[string]uuid.UUID, error) {
	rows, err := s.Q.SpoilerShowsByTMDB(ctx, ids)
	if err != nil {
		return nil, fmt.Errorf("shows by tmdb id: %w", err)
	}
	out := make(map[string]uuid.UUID, len(rows))
	for _, r := range rows {
		if r.Tmdb != nil {
			out[*r.Tmdb] = r.ID
		}
	}
	return out, nil
}

// Reveals is everything the user asked to see, oldest first.
func (s *Store) Reveals(ctx context.Context, user uuid.UUID) ([]Reveal, error) {
	rows, err := s.Q.SpoilerReveals(ctx, []uuid.UUID{user})
	if err != nil {
		return nil, fmt.Errorf("spoiler reveals: %w", err)
	}
	out := make([]Reveal, 0, len(rows))
	for _, r := range rows {
		if r.Kind == revealMatch {
			out = append(out, Reveal{EventID: &r.Ref, RevealedAt: r.RevealedAt})
		} else if e, ok := parseEpisode(r.Ref); ok {
			out = append(out, Reveal{Episode: &e, RevealedAt: r.RevealedAt})
		}
	}
	return out, nil
}

func parseEpisode(ref string) (Episode, bool) {
	title, key, ok := strings.Cut(ref, ":")
	id, err := uuid.Parse(title)
	if !ok || err != nil {
		return Episode{}, false
	}
	var k core.EpisodeKey
	if _, err := fmt.Sscanf(key, "%d:%d", &k.Season, &k.Episode); err != nil {
		return Episode{}, false
	}
	return Episode{Title: id, Key: k}, true
}

// Save keeps the account's switches. Overrides and reveals stay as they are.
func (s *Store) Save(ctx context.Context, user uuid.UUID, settings Settings, now time.Time) error {
	if err := s.Q.SaveSpoilerShield(ctx, sqlc.SaveSpoilerShieldParams{
		UserID: user, HideScores: settings.Scores, HideLength: settings.Length, HideEpisodes: settings.Episodes, UpdatedAt: now,
	}); err != nil {
		return fmt.Errorf("save spoiler shield: %w", err)
	}
	return nil
}

// SetApart saves one override, or answers ErrTooManyOverrides.
func (s *Store) SetApart(ctx context.Context, user uuid.UUID, o Override, now time.Time) error {
	err := pgx.BeginFunc(ctx, s.Pool, func(tx pgx.Tx) error {
		q := s.Q.WithTx(tx)
		if err := q.LockUserForSpoilerOverride(ctx, user); err != nil {
			return fmt.Errorf("lock: %w", err)
		}
		ref := normal(o.Kind, o.Ref)
		counts, err := q.SpoilerOverrideCounts(ctx, sqlc.SpoilerOverrideCountsParams{Kind: string(o.Kind), Ref: ref, UserID: user})
		if err != nil {
			return fmt.Errorf("count: %w", err)
		}
		if counts.Existing == 0 && int(counts.Count) >= OverrideLimit {
			return ErrTooManyOverrides
		}
		return q.SaveSpoilerOverride(ctx, sqlc.SaveSpoilerOverrideParams{
			UserID: user, Kind: string(o.Kind), Ref: ref, Name: core.Prefix(o.Name, 300), Hide: o.Hide, UpdatedAt: now,
		})
	})
	if err != nil {
		return fmt.Errorf("save spoiler override: %w", err)
	}
	return nil
}

// Forget puts one show, team or league back under the account's switches. Idempotent.
func (s *Store) Forget(ctx context.Context, user uuid.UUID, kind Kind, ref string) error {
	if err := s.Q.DeleteSpoilerOverride(ctx, sqlc.DeleteSpoilerOverrideParams{UserID: user, Kind: string(kind), Ref: normal(kind, ref)}); err != nil {
		return fmt.Errorf("forget spoiler override: %w", err)
	}
	return nil
}

// RevealMatch remembers that the user asked to see one match or card. Idempotent.
func (s *Store) RevealMatch(ctx context.Context, user uuid.UUID, eventID string, now time.Time) error {
	return s.reveal(ctx, user, revealMatch, eventID, now)
}

// RevealEpisode remembers that the user asked to see one episode. Idempotent.
func (s *Store) RevealEpisode(ctx context.Context, user uuid.UUID, e Episode, now time.Time) error {
	return s.reveal(ctx, user, revealEpisode, e.ref(), now)
}

func (s *Store) reveal(ctx context.Context, user uuid.UUID, kind, ref string, now time.Time) error {
	if err := s.Q.SaveSpoilerReveal(ctx, sqlc.SaveSpoilerRevealParams{UserID: user, Kind: kind, Ref: ref, RevealedAt: now}); err != nil {
		return fmt.Errorf("save spoiler reveal: %w", err)
	}
	return nil
}
