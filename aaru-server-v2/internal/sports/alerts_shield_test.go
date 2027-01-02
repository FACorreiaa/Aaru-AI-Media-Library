package sports

import (
	"aaru-go-api/internal/push"
	"aaru-go-api/internal/shield"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// Spoiler-Shield on what reaches a Lock Screen (FLD-005).

func (e *alertEnv) shields(user uuid.UUID, settings shield.Settings) {
	e.t.Helper()
	require.NoError(e.t, (&shield.Store{Q: e.q}).Save(e.ctx, user, settings, e.clock))
}

func (e *alertEnv) activityToken(user uuid.UUID, token, kind string, event *string, knowsShield bool) {
	e.exec(`INSERT INTO live_activity_tokens (token, user_id, kind, environment, topic, updated_at, activity, event_id, shield)
		VALUES ($1, $2, $3, 'production', 'com.fernandocorreia.aaru', now(), 'match', $4, $5)`, token, user, kind, event, knowsShield)
}

// play runs a match from kick-off through a goal and extra time to its end.
func (e *alertEnv) play(id string) {
	e.t.Helper()
	for _, now := range []Event{
		match(id, 0, 0, StatusLive, "1"), match(id, 1, 0, StatusLive, "23"), match(id, 1, 1, StatusLive, "90"),
		match(id, 1, 1, StatusLive, "ET"), match(id, 2, 1, StatusFinished, "AET"),
	} {
		e.listing.setFeed(now)
		e.pass()
	}
}

func TestAHiddenScoreIsInNoAlert(t *testing.T) {
	e := newAlertEnv(t)
	e.shields(e.user(true, arsenal), shield.Settings{Scores: true})
	e.play("900")
	assert.Equal(t, []string{
		"Arsenal v Chelsea | Kick-off · Premier League", "Arsenal v Chelsea | Full time · Premier League",
	}, e.rec.bodies())
}

func TestAHiddenClockLeavesTheGoal(t *testing.T) {
	e := newAlertEnv(t)
	e.shields(e.user(true, arsenal), shield.Settings{Length: true})
	e.listing.setFeed(match("900", 0, 0, StatusLive, "1"))
	e.pass()
	e.listing.setFeed(match("900", 1, 0, StatusLive, "23"))
	e.pass()
	assert.Equal(t, []string{"Arsenal v Chelsea | Kick-off · Premier League", "Arsenal 1–0 Chelsea | Goal for Arsenal"}, e.rec.bodies())
}

func TestOneUsersShieldIsNotAnothers(t *testing.T) {
	e := newAlertEnv(t)
	e.shields(e.user(true, arsenal), shield.Settings{Scores: true})
	e.user(true, arsenal)
	e.listing.setFeed(match("900", 0, 0, StatusLive, "1"))
	e.pass()
	e.listing.setFeed(match("900", 1, 0, StatusLive, "23"))
	e.pass()
	assert.Len(t, e.rec.bodies(), 3, "two kick-offs and one goal")
}

func TestHiddenFightsAreNotSentEvenOnceTheCardIsRevealed(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, ufc)
	e.shields(user, shield.Settings{Scores: true})
	start := e.clock.Add(-2 * time.Hour)
	card := Event{
		ID: "2601530", Sport: "Fighting", Name: "UFC 335", LeagueID: ptr("4443"), Day: "2026-12-13", StartsAt: &start, Status: StatusLive,
	}
	post := func(result string) {
		e.listing.mu.Lock()
		defer e.listing.mu.Unlock()
		e.listing.days["4443:2026-12-13"] = []Event{card}
		card.Result = &result
		e.listing.events[card.ID] = card
	}
	first := "Main card\r\nLightweight \tDiego Lopes \tdef. \tCharles Oliveira (c) \tKO (punches) \t1 \t0:58\r\n"
	post(first)
	e.pass()
	assert.Empty(t, e.rec.bodies())

	require.NoError(t, (&shield.Store{Q: e.q}).RevealMatch(e.ctx, user, card.ID, e.clock))
	post(first + "Heavyweight \tAlex Pereira \tdef. \tSergei Pavlovich \tKO (punches) \t2 \t2:28\r\n")
	e.clock = e.clock.Add(ttlEvent)
	e.pass()
	assert.Equal(t, []string{"UFC 335 | Alex Pereira def. Sergei Pavlovich · KO (punches) R2 2:28"}, e.rec.bodies(), "only the fight after the reveal")
}

func TestAHiddenMatchActivitySaysSoAndNeverLightsThePhone(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, arsenal)
	e.shields(user, shield.Settings{Scores: true})
	e.activityToken(user, "start", "start", nil, true)
	e.activityToken(user, "update", "update", ptr("902"), true)
	e.play("902")

	var clocks []string
	for i, sent := range e.rec.activities {
		content := sent.p.Content.(MatchActivityContent)
		assert.Nil(t, content.HomeScore)
		assert.Nil(t, content.AwayScore)
		assert.True(t, content.Hidden)
		if sent.p.Event == push.LiveActivityUpdate {
			assert.True(t, sent.p.Considerate, i)
		}
		clocks = append(clocks, orEmpty(content.Progress))
	}
	assert.Equal(t, []string{"1′", "23′", "90′", "", ""}, clocks, "extra time would say the sides were level")
}

func TestAnAppThatCannotHideAScoreIsSentNoActivity(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, arsenal)
	e.shields(user, shield.Settings{Scores: true})
	e.activityToken(user, "old", "start", nil, false)
	e.play("903")
	assert.Empty(t, e.rec.activities)
}

func TestTurningTheShieldOnTakesAnOldAppsMatchOffTheLockScreen(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, arsenal)
	e.activityToken(user, "old", "start", nil, false)
	e.listing.setFeed(match("904", 0, 0, StatusLive, "1"))
	e.pass()
	e.activityToken(user, "oldmatch", "update", ptr("904"), false)
	e.shields(user, shield.Settings{Scores: true})
	e.listing.setFeed(match("904", 1, 0, StatusLive, "23"))
	e.pass()
	require.Len(t, e.rec.activities, 2, "the start, and the end as soon as the score is hidden")
	end := e.rec.activities[1].p
	assert.Equal(t, push.LiveActivityEnd, end.Event)
	assert.Equal(t, end.Timestamp, end.Dismissal)
	assert.Nil(t, end.Content.(MatchActivityContent).HomeScore)

	e.listing.setFeed(match("904", 2, 0, StatusLive, "40"))
	e.pass()
	e.listing.setFeed(match("904", 2, 0, StatusFinished, ""))
	e.pass()
	assert.Len(t, e.rec.activities, 2, "it is over on that phone, once")
}

func TestAnOldAppShowsAMatchWhoseClockAloneIsHidden(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, arsenal)
	e.shields(user, shield.Settings{Length: true})
	e.activityToken(user, "old", "start", nil, false)
	e.listing.setFeed(match("905", 1, 0, StatusLive, "23"))
	e.pass()
	require.Len(t, e.rec.activities, 1)
	content := e.rec.activities[0].p.Content.(MatchActivityContent)
	assert.Equal(t, 1, *content.HomeScore)
	assert.Nil(t, content.Progress)
}

func TestAHiddenLengthLeavesAFightsRoundAndTimeOut(t *testing.T) {
	e := newAlertEnv(t)
	user := e.user(true, ufc)
	e.shields(user, shield.Settings{Length: true})
	start := e.clock.Add(-2 * time.Hour)
	result := "Main card\r\nLightweight \tDiego Lopes \tdef. \tCharles Oliveira (c) \tKO (punches) \t1 \t0:58\r\n"
	card := Event{
		ID: "2601531", Sport: "Fighting", Name: "UFC 336", LeagueID: ptr("4443"), Day: "2026-12-13", StartsAt: &start, Status: StatusLive,
		Result: &result,
	}
	e.listing.mu.Lock()
	e.listing.days["4443:2026-12-13"] = []Event{card}
	e.listing.events[card.ID] = card
	e.listing.mu.Unlock()
	e.pass()
	assert.Equal(t, []string{"UFC 336 | Diego Lopes def. Charles Oliveira · KO (punches)"}, e.rec.bodies())
}
