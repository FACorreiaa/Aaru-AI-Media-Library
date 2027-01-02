// Package shield is Spoiler-Shield (FLD-005): what a user asked not to be told, and the one place
// that says whether a score, a clock or an episode is hidden from them. Handlers, pushes and the
// assistant ask it and leave out what it hides; none of them decides for itself.
//
// Hidden things never leave the server, so a screen reader, a page's source and the lock screen
// cannot give them away. The nil Shield hides nothing: it is what someone signed out, or a user
// who never turned it on, has.
package shield

import (
	"aaru-go-api/internal/core"
	"fmt"

	"github.com/google/uuid"
)

// Settings are the account's own switches. All off is the default.
type Settings struct {
	// Scores hides what tells a result: scores, fights, tables.
	Scores bool
	// Length hides a match's clock, which tells how close or how long it was.
	Length bool
	// Episodes hides the name, synopsis and still of an episode that is not watched.
	Episodes bool
}

// Kind is what an override is about.
type Kind string

// The three kinds. A show goes by its title id, a team and a league by the sports provider's.
const (
	KindShow   Kind = "show"
	KindTeam   Kind = "team"
	KindLeague Kind = "league"
)

// Valid is one of the three kinds.
func (k Kind) Valid() bool { return k == KindShow || k == KindTeam || k == KindLeague }

// Override sets one show, team or league apart from the account's switches: hide it, or show it.
type Override struct {
	Kind Kind
	Ref  string
	Name string
	Hide bool
}

// Episode is one episode of one show.
type Episode struct {
	Title uuid.UUID
	Key   core.EpisodeKey
}

// ref is an episode as `spoiler_reveals` keeps it.
func (e Episode) ref() string { return fmt.Sprintf("%s:%d:%d", e.Title, e.Key.Season, e.Key.Episode) }

// Match is what the shield needs to know of a match or a card.
type Match struct {
	ID       string
	LeagueID *string
	// Teams are the sides' ids, where the provider has them.
	Teams []*string
	// Begun is under way or over. Before that there is nothing to give away.
	Begun bool
}

// All hides everything. It is for what goes to people Aaru does not know, as a shared match does.
func All() *Shield {
	return New(Settings{Scores: true, Length: true, Episodes: true}, nil, nil, nil)
}

type target struct {
	kind Kind
	ref  string
}

// Shield is one user's settings, overrides and reveals, read once for a request.
type Shield struct {
	Settings  Settings
	Overrides []Override
	set       map[target]bool
	matches   map[string]bool
	episodes  map[string]bool
}

// New builds a shield. Reveals are the events' ids, and the episodes.
func New(settings Settings, overrides []Override, matches []string, episodes []Episode) *Shield {
	s := &Shield{
		Settings: settings, Overrides: overrides, set: map[target]bool{},
		matches: map[string]bool{}, episodes: map[string]bool{},
	}
	for _, o := range overrides {
		s.set[target{o.Kind, normal(o.Kind, o.Ref)}] = o.Hide
	}
	for _, id := range matches {
		s.matches[id] = true
	}
	for _, e := range episodes {
		s.episodes[e.ref()] = true
	}
	return s
}

// normal is a ref as it is kept and compared: a title id can be written in several ways.
func normal(kind Kind, ref string) string {
	if kind == KindShow {
		if id, err := uuid.Parse(ref); err == nil {
			return id.String()
		}
	}
	return ref
}

// sport is a match's answer for one of the account's switches: a team's override beats its
// league's, which beats the switch. When the two teams disagree, hiding wins.
func (s *Shield) sport(m Match, account bool) bool {
	if s == nil || !m.Begun || s.matches[m.ID] {
		return false
	}
	said, hide := false, false
	for _, id := range m.Teams {
		if id == nil {
			continue
		}
		if h, ok := s.set[target{KindTeam, *id}]; ok {
			said, hide = true, hide || h
		}
	}
	if said {
		return hide
	}
	return s.league(m.LeagueID, account)
}

func (s *Shield) league(id *string, account bool) bool {
	if id != nil {
		if h, ok := s.set[target{KindLeague, *id}]; ok {
			return h
		}
	}
	return account
}

// HidesScore is whether a match's score and its fights' results are left out.
func (s *Shield) HidesScore(m Match) bool { return s != nil && s.sport(m, s.Settings.Scores) }

// HidesLength is whether a match's clock is left out.
func (s *Shield) HidesLength(m Match) bool { return s != nil && s.sport(m, s.Settings.Length) }

// HidesTable is whether a league's table is left out: its points give results away. A team's
// override does not count, because a table is about every team in it.
func (s *Shield) HidesTable(leagueID string) bool {
	return s != nil && s.league(&leagueID, s.Settings.Scores)
}

// HidesEpisode is whether an episode's name, synopsis and still are left out. A watched one never is.
func (s *Shield) HidesEpisode(e Episode, watched bool) bool {
	if s == nil || watched || s.episodes[e.ref()] {
		return false
	}
	if h, ok := s.set[target{KindShow, e.Title.String()}]; ok {
		return h
	}
	return s.Settings.Episodes
}

// Hides is whether one title's episode is hidden. Nil hides none.
type Hides func(core.EpisodeKey) bool

// Episode is whether this one is hidden.
func (h Hides) Episode(season, number int) bool {
	return h != nil && h(core.EpisodeKey{Season: season, Episode: number})
}

// HidesNext is HidesEpisode for one that is next to watch or to air, so not watched.
func (s *Shield) HidesNext(title uuid.UUID, season, number int) bool {
	return s.HidesEpisode(Episode{Title: title, Key: core.EpisodeKey{Season: season, Episode: number}}, false)
}

// HidesAnyScore is whether any match at all could have its result hidden.
func (s *Shield) HidesAnyScore() bool {
	if s == nil {
		return false
	}
	if s.Settings.Scores {
		return true
	}
	for t, hide := range s.set {
		if t.kind != KindShow && hide {
			return true
		}
	}
	return false
}

// HidesAnyEpisode is whether any episode at all could be hidden, so that a caller who would have to
// read the ticks first can tell when there is no need.
func (s *Shield) HidesAnyEpisode() bool {
	if s == nil {
		return false
	}
	if s.Settings.Episodes {
		return true
	}
	for t, hide := range s.set {
		if t.kind == KindShow && hide {
			return true
		}
	}
	return false
}
