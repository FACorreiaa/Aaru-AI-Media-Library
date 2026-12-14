package sports

import (
	"context"
	"time"

	"github.com/google/uuid"
)

// SPT-006 · league tables: the leagues a user follows, and their followed teams' leagues.

const (
	ttlStandings = time.Hour
	// StandingsLimit is how many tables the Tables tab shows at most.
	StandingsLimit = 10
)

// Standings is one league's table, as a client shows it.
type Standings struct {
	LeagueID string
	League   *string
	Sport    *string
	BadgeURL *string
	Season   *string
	Rows     []StandingRow
	// Favorites are the followed teams' ids, marked in the rows.
	Favorites   map[string]bool
	Pending     bool
	Unavailable bool
}

// StandingsList is the Tables tab.
type StandingsList struct {
	Items       []Standings
	Pending     bool
	Unavailable bool
}

func standingsKey(leagueID string) string { return "table:" + leagueID }

func (s *Service) primeStandings(ctx context.Context, leagueID string, now time.Time) string {
	key := standingsKey(leagueID)
	s.cache.prime(ctx, key, ttlStandings, now, func(ctx context.Context) (any, error) {
		return s.Listing.Standings(ctx, leagueID)
	})
	return key
}

// favoriteTeams are the ids of the teams a user follows, and of followed players' teams.
func favoriteTeams(follows []Entity) map[string]bool {
	out := map[string]bool{}
	for _, f := range follows {
		switch {
		case f.Kind == KindTeam:
			out[f.ID] = true
		case f.Kind == KindPlayer && teamSports[f.Sport] && f.TeamID != nil:
			out[*f.TeamID] = true
		}
	}
	return out
}

// tableLeagues are the leagues whose tables the Tables tab shows, in follow order, at most
// StandingsLimit: followed leagues, then followed teams' leagues. Fighting has no tables.
func tableLeagues(follows []Entity) []Entity {
	seen := map[string]bool{}
	out := []Entity{}
	add := func(id string, from Entity) {
		if seen[id] || len(out) >= StandingsLimit {
			return
		}
		seen[id] = true
		league := Entity{Kind: KindLeague, ID: id, Sport: from.Sport}
		if from.Kind == KindLeague {
			league = from
		}
		out = append(out, league)
	}
	for _, f := range follows {
		if f.Kind == KindLeague && teamSports[f.Sport] {
			add(f.ID, f)
		}
	}
	for _, f := range follows {
		if f.Kind != KindLeague && teamSports[f.Sport] && f.LeagueID != nil {
			add(*f.LeagueID, f)
		}
	}
	return out
}

// StandingsList is the tables of the user's leagues. Cold tables get Patience; the rest come
// back pending.
func (s *Service) StandingsList(ctx context.Context, userID uuid.UUID) (StandingsList, error) {
	follows, err := s.Follows(ctx, userID)
	if err != nil {
		return StandingsList{}, err
	}
	leagues := tableLeagues(follows)
	if s.Listing == nil {
		return StandingsList{Items: []Standings{}, Unavailable: true}, nil
	}
	now := s.now()
	keys := make([]string, 0, len(leagues)*2)
	for _, l := range leagues {
		keys = append(keys, s.primeStandings(ctx, l.ID, now))
		if l.Name == "" {
			id := l.ID
			key := entityKey(KindLeague, id)
			keys = append(keys, key)
			s.cache.prime(ctx, key, ttlEntity, now, func(ctx context.Context) (any, error) {
				return s.Listing.Lookup(ctx, KindLeague, id)
			})
		}
	}
	s.cache.Settle(ctx, keys, s.Patience)
	favorites := favoriteTeams(follows)
	out := StandingsList{Items: []Standings{}}
	for _, l := range leagues {
		if l.Name == "" {
			if found, ok := Cached[*Entity](s.cache, entityKey(KindLeague, l.ID)); ok && found != nil {
				l = *found
			}
		}
		table := s.standingsOf(l, favorites)
		out.Pending = out.Pending || table.Pending
		out.Items = append(out.Items, table)
	}
	return out, nil
}

// Standings is one league's table, followed teams marked.
func (s *Service) Standings(ctx context.Context, leagueID string, userID uuid.UUID) (Standings, error) {
	follows, err := s.Follows(ctx, userID)
	if err != nil {
		return Standings{}, err
	}
	if s.Listing == nil {
		return Standings{LeagueID: leagueID, Rows: []StandingRow{}, Unavailable: true}, nil
	}
	now := s.now()
	key := s.primeStandings(ctx, leagueID, now)
	s.cache.Settle(ctx, []string{key}, s.Patience)
	league := Entity{Kind: KindLeague, ID: leagueID}
	if found := s.lookup(ctx, KindLeague, leagueID, now); found != nil {
		league = *found
	}
	return s.standingsOf(league, favoriteTeams(follows)), nil
}

func (s *Service) standingsOf(league Entity, favorites map[string]bool) Standings {
	out := Standings{LeagueID: league.ID, BadgeURL: league.BadgeURL, Rows: []StandingRow{}, Favorites: favorites}
	if league.Name != "" {
		out.League = &league.Name
	}
	if league.Sport != "" {
		out.Sport = &league.Sport
	}
	table, ok := Cached[Table](s.cache, standingsKey(league.ID))
	if !ok {
		// A table still on its way is pending; one that failed is empty until the next try.
		out.Pending = s.cache.Running(standingsKey(league.ID))
		return out
	}
	out.Season, out.Rows = table.Season, table.Rows
	return out
}
