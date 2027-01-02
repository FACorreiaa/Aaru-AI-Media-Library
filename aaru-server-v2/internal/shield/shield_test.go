package shield

import (
	"aaru-go-api/internal/core"
	"strings"
	"testing"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
)

func match(begun bool, league string, teams ...string) Match {
	m := Match{ID: "1", Begun: begun}
	if league != "" {
		m.LeagueID = &league
	}
	for _, t := range teams {
		m.Teams = append(m.Teams, &t)
	}
	return m
}

func team(id string, hide bool) Override { return Override{Kind: KindTeam, Ref: id, Hide: hide} }

func league(id string, hide bool) Override { return Override{Kind: KindLeague, Ref: id, Hide: hide} }

func TestAMatchIsHiddenByTheNearestSwitch(t *testing.T) {
	on := Settings{Scores: true, Length: true}
	for name, c := range map[string]struct {
		settings  Settings
		overrides []Override
		revealed  []string
		match     Match
		want      bool
	}{
		"nothing is on":                        {Settings{}, nil, nil, match(true, "9", "1", "2"), false},
		"the account hides":                    {on, nil, nil, match(true, "9", "1", "2"), true},
		"it has not begun":                     {on, nil, nil, match(false, "9", "1", "2"), false},
		"it was revealed":                      {on, nil, []string{"1"}, match(true, "9", "1", "2"), false},
		"another was revealed":                 {on, nil, []string{"2"}, match(true, "9", "1", "2"), true},
		"its league is shown":                  {on, []Override{league("9", false)}, nil, match(true, "9", "1", "2"), false},
		"its league is hidden, the rest not":   {Settings{}, []Override{league("9", true)}, nil, match(true, "9", "1", "2"), true},
		"a team beats its league":              {on, []Override{league("9", true), team("1", false)}, nil, match(true, "9", "1", "2"), false},
		"teams disagree, so it is hidden":      {Settings{}, []Override{team("1", false), team("2", true)}, nil, match(true, "9", "1", "2"), true},
		"another team is hidden":               {Settings{}, []Override{team("3", true)}, nil, match(true, "9", "1", "2"), false},
		"a card has no teams, its league says": {Settings{}, []Override{league("9", true)}, nil, match(true, "9"), true},
		"the provider has no ids at all":       {on, []Override{league("9", false)}, nil, Match{ID: "1", Begun: true, Teams: []*string{nil, nil}}, true},
	} {
		t.Run(name, func(t *testing.T) {
			s := New(c.settings, c.overrides, c.revealed, nil)
			assert.Equal(t, c.want, s.HidesScore(c.match), "score")
			assert.Equal(t, c.want, s.HidesLength(c.match), "length")
		})
	}
}

func TestScoresAndLengthAreTwoSwitches(t *testing.T) {
	m := match(true, "9", "1", "2")
	scores := New(Settings{Scores: true}, nil, nil, nil)
	assert.True(t, scores.HidesScore(m))
	assert.False(t, scores.HidesLength(m))
	length := New(Settings{Length: true}, nil, nil, nil)
	assert.False(t, length.HidesScore(m))
	assert.True(t, length.HidesLength(m))
}

func TestATableFollowsItsLeagueAndNeverATeam(t *testing.T) {
	assert.True(t, New(Settings{Scores: true}, nil, nil, nil).HidesTable("9"))
	assert.False(t, New(Settings{Length: true}, nil, nil, nil).HidesTable("9"))
	assert.False(t, New(Settings{Scores: true}, []Override{league("9", false)}, nil, nil).HidesTable("9"))
	assert.True(t, New(Settings{Scores: true}, []Override{team("1", false)}, nil, nil).HidesTable("9"))
	assert.True(t, New(Settings{}, []Override{league("9", true)}, nil, nil).HidesTable("9"))
}

func TestAnEpisodeIsHiddenUntilItIsWatchedOrRevealed(t *testing.T) {
	show, other := uuid.New(), uuid.New()
	at := func(title uuid.UUID, number int) Episode {
		return Episode{Title: title, Key: core.EpisodeKey{Season: 1, Episode: number}}
	}
	s := New(Settings{Episodes: true}, nil, nil, []Episode{at(show, 2)})
	assert.True(t, s.HidesEpisode(at(show, 1), false))
	assert.False(t, s.HidesEpisode(at(show, 1), true), "watched")
	assert.False(t, s.HidesEpisode(at(show, 2), false), "revealed")
	assert.True(t, s.HidesEpisode(at(show, 3), false), "the next one stays hidden")
	assert.True(t, s.HidesEpisode(at(other, 2), false), "so does another show's")

	// A client may write the title id in capitals.
	shown := New(Settings{Episodes: true}, []Override{{Kind: KindShow, Ref: strings.ToUpper(show.String()), Hide: false}}, nil, nil)
	assert.False(t, shown.HidesEpisode(at(show, 1), false))
	assert.True(t, shown.HidesEpisode(at(other, 1), false))
	hidden := New(Settings{}, []Override{{Kind: KindShow, Ref: show.String(), Hide: true}}, nil, nil)
	assert.True(t, hidden.HidesEpisode(at(show, 1), false))
	assert.False(t, hidden.HidesEpisode(at(other, 1), false))
}

func TestWhetherAnyEpisodeCouldBeHidden(t *testing.T) {
	show := uuid.New().String()
	assert.False(t, New(Settings{Scores: true}, []Override{team("1", true)}, nil, nil).HidesAnyEpisode())
	assert.False(t, New(Settings{}, []Override{{Kind: KindShow, Ref: show}}, nil, nil).HidesAnyEpisode())
	assert.True(t, New(Settings{}, []Override{{Kind: KindShow, Ref: show, Hide: true}}, nil, nil).HidesAnyEpisode())
	assert.True(t, New(Settings{Episodes: true}, nil, nil, nil).HidesAnyEpisode())
}

func TestWhetherAnyScoreCouldBeHidden(t *testing.T) {
	show := Override{Kind: KindShow, Ref: uuid.NewString(), Hide: true}
	assert.False(t, New(Settings{Episodes: true, Length: true}, []Override{show, team("1", false)}, nil, nil).HidesAnyScore())
	assert.True(t, New(Settings{}, []Override{league("9", true)}, nil, nil).HidesAnyScore())
	assert.True(t, New(Settings{Scores: true}, nil, nil, nil).HidesAnyScore())
}

func TestNoShieldHidesNothing(t *testing.T) {
	var s *Shield
	assert.False(t, s.HidesScore(match(true, "9", "1", "2")))
	assert.False(t, s.HidesLength(match(true, "9", "1", "2")))
	assert.False(t, s.HidesTable("9"))
	assert.False(t, s.HidesEpisode(Episode{Title: uuid.New()}, false))
	assert.False(t, s.HidesAnyEpisode())
	assert.False(t, s.HidesAnyScore())
}

func TestAnEpisodesRefReadsBack(t *testing.T) {
	e := Episode{Title: uuid.New(), Key: core.EpisodeKey{Season: 0, Episode: 12}}
	back, ok := parseEpisode(e.ref())
	assert.True(t, ok)
	assert.Equal(t, e, back)
	for _, bad := range []string{"", "x", e.Title.String(), e.Title.String() + ":1", "x:1:2"} {
		_, ok := parseEpisode(bad)
		assert.False(t, ok, bad)
	}
}
