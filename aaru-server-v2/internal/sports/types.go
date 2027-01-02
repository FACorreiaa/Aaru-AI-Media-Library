// Package sports is SPT-001…002 (Sources/App/Sports): the Sports tab. What the user follows,
// their fixtures, near-live scores, results and where to watch, from TheSportsDB. Lives only in
// Sports: it never writes the library, the journal, points or activity, and no agent tool reads
// it. Off (every answer unavailable) without a provider key.
package sports

import (
	"aaru-go-api/internal/shield"
	"context"
	"strconv"
	"strings"
	"time"
)

// EntityKind is what a user can follow in Sports: a league (or promotion: UFC, WWE), a team, or
// a player (a fighter or wrestler too). Catalog data by the provider's id; never a Title.
type EntityKind string

// The three kinds.
const (
	KindLeague EntityKind = "league"
	KindTeam   EntityKind = "team"
	KindPlayer EntityKind = "player"
)

// Valid is one of the three kinds.
func (k EntityKind) Valid() bool { return k == KindLeague || k == KindTeam || k == KindPlayer }

// Entity is one league, team or player as the sports provider lists it.
type Entity struct {
	Kind EntityKind
	ID   string
	Name string
	// Sport is the provider's sport name: "Soccer", "Basketball", "American Football", "Fighting".
	Sport    string
	BadgeURL *string
	Country  *string
	// LeagueID is a team's main league; a player's team's league once known.
	LeagueID *string
	// TeamID is a player's team. A fighter's "team" is their division, which belongs to the promotion.
	TeamID   *string
	TeamName *string
}

// EventStatus is where a sport event stands, from the provider's free-text status.
type EventStatus string

// The five statuses.
const (
	StatusScheduled EventStatus = "scheduled"
	StatusLive      EventStatus = "live"
	StatusFinished  EventStatus = "finished"
	StatusPostponed EventStatus = "postponed"
	StatusCancelled EventStatus = "cancelled"
)

// Side is one side of a match. Cards (a UFC or WWE event) have no sides.
type Side struct {
	ID       *string
	Name     string
	BadgeURL *string
	Score    *int
}

// Event is SPT-002 · one match, game, race or card. Catalog data for the Sports tab only: never a
// Title, never a library row, and kept no longer than the cache.
type Event struct {
	ID             string
	Sport          string
	Name           string
	LeagueID       *string
	League         *string
	LeagueBadgeURL *string
	Home           *Side
	Away           *Side
	// StartsAt is the exact start in UTC, when the provider has a time.
	StartsAt *time.Time
	// Day is the UTC day, `YYYY-MM-DD`.
	Day    string
	Status EventStatus
	// Progress is the live clock or period as the provider says it: "67", "HT", "Q3".
	Progress *string
	Venue    *string
	Round    *string
	ImageURL *string
	// Result is the provider's free-text result. For a fight card it lists the fights (SPT-009);
	// read it through Bouts, never show it raw.
	Result *string
}

// HasSides is a match (home and away); a card (UFC, WWE, boxing) has none.
func (e Event) HasSides() bool { return e.Home != nil && e.Away != nil }

// Involves is whether this event involves the team (as home or away).
func (e Event) Involves(teamID string) bool {
	return (e.Home != nil && e.Home.ID != nil && *e.Home.ID == teamID) ||
		(e.Away != nil && e.Away.ID != nil && *e.Away.ID == teamID)
}

// Shielded is the event as Spoiler-Shield asks about it (FLD-005).
func (e Event) Shielded() shield.Match {
	m := shield.Match{ID: e.ID, LeagueID: e.LeagueID}
	m.Begun = e.Status == StatusLive || e.Status == StatusFinished || e.Progress != nil || len(cardBouts(e)) > 0
	for _, side := range []*Side{e.Home, e.Away} {
		if side != nil {
			m.Teams = append(m.Teams, side.ID)
			m.Begun = m.Begun || side.Score != nil
		}
	}
	return m
}

// PlainClock is the clock when it says nothing of the score, or nil. Extra time, penalties and
// whatever else a provider writes there mean the sides were level, so only what every match goes
// through passes: the minutes to 90, the halves, the break, four quarters and three periods.
func (e Event) PlainClock() *string {
	if e.Progress == nil {
		return nil
	}
	clock := strings.ToUpper(strings.TrimSpace(*e.Progress))
	switch clock {
	case "HT", "1H", "2H", "Q1", "Q2", "Q3", "Q4", "P1", "P2", "P3":
		return e.Progress
	}
	if minute, err := strconv.Atoi(strings.TrimSuffix(clock, "'")); err == nil && minute >= 0 && minute <= 90 {
		return e.Progress
	}
	return nil
}

// Broadcast is one channel showing an event, in one country.
type Broadcast struct {
	Channel string
	Country *string
	LogoURL *string
}

func equalPtr(a, b *string) bool {
	return (a == nil && b == nil) || (a != nil && b != nil && *a == *b)
}

func (b Broadcast) equal(o Broadcast) bool {
	return b.Channel == o.Channel && equalPtr(b.Country, o.Country) && equalPtr(b.LogoURL, o.LogoURL)
}

// ScheduleDirection is a team's or league's next or previous events.
type ScheduleDirection string

// The two directions.
const (
	Next     ScheduleDirection = "next"
	Previous ScheduleDirection = "previous"
)

// Listing is sports data from a provider (TheSportsDB today). Named for the job, not the vendor.
type Listing interface {
	// Search is up to ten matches by name.
	Search(ctx context.Context, kind EntityKind, query string) ([]Entity, error)
	// Lookup is nil when the provider does not know the id.
	Lookup(ctx context.Context, kind EntityKind, id string) (*Entity, error)
	// Schedule is a team's or league's next or previous events (kind is team or league).
	Schedule(ctx context.Context, direction ScheduleDirection, kind EntityKind, id string) ([]Event, error)
	// Events is a league's events on one UTC day (`YYYY-MM-DD`).
	Events(ctx context.Context, day, leagueID string) ([]Event, error)
	// Event is nil when the provider has no such event.
	Event(ctx context.Context, id string) (*Event, error)
	// Live is every event the provider follows live right now, all sports, with its clock and
	// score. Laid over listed events by id.
	Live(ctx context.Context) ([]Event, error)
	Broadcasts(ctx context.Context, eventID string) ([]Broadcast, error)
	// Standings is a league's current table (SPT-006): empty when the provider has none.
	Standings(ctx context.Context, leagueID string) (Table, error)
}

// Table is one league's current standings (SPT-006).
type Table struct {
	Season *string
	Rows   []StandingRow
}

// StandingRow is one team's line in a table. Counts are nil when the provider leaves them out.
type StandingRow struct {
	Rank                             int
	Team                             Side
	Group                            *string
	Played, Won, Drawn, Lost         *int
	GoalsFor, GoalsAgainst, GoalDiff *int
	Points                           *int
	Form                             *string
	Note                             *string
}

// Follow is a followed league, team or player, with what was known of it when followed so the
// list renders while the provider is down.
type Follow struct {
	Entity    Entity
	CreatedAt time.Time
}
