package sports

import (
	"aaru-go-api/internal/db/sqlc"
	"aaru-go-api/internal/metrics"
	"aaru-go-api/internal/provider"
	"aaru-go-api/internal/push"
	"aaru-go-api/internal/safe"
	"aaru-go-api/internal/shield"
	"context"
	"errors"
	"fmt"
	"log/slog"
	"maps"
	"slices"
	"strconv"
	"strings"
	"time"

	"github.com/google/uuid"
)

// SPT-007…009 · alerts for the matches of followed teams (and followed players' teams), each
// fight result on a followed promotion's or fighter's card, and the match Live Activity. Only
// for users whose `sports` switch is on. One pass every AlertInterval reads the tab's own cached
// livescores; delays are the provider's (2-minute livescores, card results when posted).
//
// Alerts are at most once, as airing alerts: each is claimed in `sport_alerts_sent` before it
// is sent, so a failed send loses that alert rather than risking a duplicate.

const (
	// AlertInterval is how often the worker looks: the provider's livescores move every 2 minutes.
	AlertInterval = 2 * time.Minute
	// cardWindow is how long after a card's start its results are looked for.
	cardWindow = 10 * time.Hour
	// cardLead is how long before a card's start it is looked at.
	cardLead = 30 * time.Minute
	// staleMatch is how long a match the feed dropped is looked up before it is forgotten.
	staleMatch = 4 * time.Hour
	alertKeep  = 72 * time.Hour
	stateKeep  = 48 * time.Hour
	// MaxMatchActivities is how many match Live Activities one user has running at once.
	MaxMatchActivities = 2
	// matchLinger is how long an ended match stays on the Lock Screen.
	matchLinger = 15 * time.Minute
	// matchStale is when a match activity reads stale without an update.
	matchStale = 20 * time.Minute
	// matchAttributesType is the app's ActivityAttributes type for a match (SPT-008).
	matchAttributesType = "MatchActivityAttributes"

	alertActivityStart = "activity:start"
	alertActivityEnd   = "activity:end"
)

// scoreAlerts are the sports where each score is an alert. Elsewhere (basketball's every basket)
// only kick-off and full time are, and the Live Activity carries the score.
var scoreAlerts = map[string]bool{
	"Soccer": true, "Ice Hockey": true, "American Football": true, "Baseball": true, "Rugby": true,
	"Field Hockey": true,
}

// goalSports call a score a goal and their clock is in minutes.
var goalSports = map[string]bool{"Soccer": true, "Ice Hockey": true, "Field Hockey": true}

// Alerts is the worker's pass.
type Alerts struct {
	Service *Service
	Q       *sqlc.Queries
	// Push sends alerts to devices and browsers; its APNs or Web may be nil (not configured).
	Push *push.UserPush
	// Activities pushes the match Live Activity; nil without APNs.
	Activities push.LiveActivitySender
	Log        *slog.Logger
	Now        func() time.Time
}

func (a *Alerts) log() *slog.Logger {
	if a.Log != nil {
		return a.Log
	}
	return slog.Default()
}

func (a *Alerts) now() time.Time {
	if a.Now != nil {
		return a.Now()
	}
	return time.Now()
}

// cardWatcher is one user watching a promotion's cards: every fight, or one fighter's.
type cardWatcher struct {
	user    uuid.UUID
	fighter *string
}

// watching is who watches what, from the follows of users with the switch on.
type watching struct {
	// teams is a team's id → the users following it or one of its players.
	teams map[string][]uuid.UUID
	// cards is a promotion's league id → its watchers.
	cards map[string][]cardWatcher
	// matchPins is a starred match's event id → the users who starred it (SPT-015).
	matchPins map[string][]uuid.UUID
	// shields is what each of them asked not to be told (FLD-005).
	shields map[uuid.UUID]*shield.Shield
	// cardPins is a starred card's event id → its snapshot and the users who starred it.
	cardPins map[string]*pinnedCard
}

// pinnedCard is one starred card: when it runs (from the pin's snapshot) and who starred it.
type pinnedCard struct {
	event Event
	users []uuid.UUID
}

// addPins adds the pins of users with the switch on: a starred match alerts like a followed
// team's, a starred card sends every fight's result.
func (w *watching) addPins(rows []sqlc.SportAlertPinsRow) {
	for _, r := range rows {
		if r.HasSides {
			w.matchPins[r.EventID] = append(w.matchPins[r.EventID], r.UserID)
			continue
		}
		card := w.cardPins[r.EventID]
		if card == nil {
			card = &pinnedCard{event: Event{ID: r.EventID, StartsAt: r.StartsAt, Day: dateKey(r.Day)}}
			w.cardPins[r.EventID] = card
		}
		card.users = append(card.users, r.UserID)
	}
}

// users is everyone who watches something, once.
func (w *watching) users() []uuid.UUID {
	seen := map[uuid.UUID]bool{}
	for _, lists := range []map[string][]uuid.UUID{w.teams, w.matchPins} {
		for _, users := range lists {
			for _, u := range users {
				seen[u] = true
			}
		}
	}
	for _, watchers := range w.cards {
		for _, c := range watchers {
			seen[c.user] = true
		}
	}
	for _, card := range w.cardPins {
		for _, u := range card.users {
			seen[u] = true
		}
	}
	return slices.Collect(maps.Keys(seen))
}

func watchingOf(rows []sqlc.SportAlertFollowsRow) watching {
	w := watching{
		teams: map[string][]uuid.UUID{}, cards: map[string][]cardWatcher{},
		matchPins: map[string][]uuid.UUID{}, cardPins: map[string]*pinnedCard{},
	}
	addTeam := func(team string, user uuid.UUID) {
		for _, u := range w.teams[team] {
			if u == user {
				return
			}
		}
		w.teams[team] = append(w.teams[team], user)
	}
	for _, r := range rows {
		switch {
		case teamSports[r.Sport] && r.Kind == string(KindTeam):
			addTeam(r.ProviderID, r.UserID)
		case teamSports[r.Sport] && r.Kind == string(KindPlayer) && r.TeamID != nil:
			addTeam(*r.TeamID, r.UserID)
		case teamSports[r.Sport]:
			// A league follow alone sends nothing (owner, 2026-12-14).
		case r.Kind == string(KindLeague):
			w.cards[r.ProviderID] = append(w.cards[r.ProviderID], cardWatcher{user: r.UserID})
		case r.Kind == string(KindPlayer) && r.LeagueID != nil:
			name := r.Name
			w.cards[*r.LeagueID] = append(w.cards[*r.LeagueID], cardWatcher{user: r.UserID, fighter: &name})
		}
	}
	return w
}

// RunOnce is one pass. It returns how many alerts and Live Activity pushes went out.
func (a *Alerts) RunOnce(ctx context.Context) (int, error) {
	if a.Service == nil || a.Service.Listing == nil || a.Push == nil {
		return 0, nil
	}
	if a.Push.APNs == nil && a.Push.Web == nil && a.Activities == nil {
		return 0, nil
	}
	now := a.now()
	if err := a.Q.PruneSportPins(ctx, pgDate(now.Add(-PinKeep).UTC().Format(time.DateOnly))); err != nil {
		return 0, fmt.Errorf("prune sport pins: %w", err)
	}
	if err := a.Q.PruneSportAlerts(ctx, now.Add(-alertKeep)); err != nil {
		return 0, fmt.Errorf("prune sport alerts: %w", err)
	}
	if err := a.Q.PruneSportEventStates(ctx, now.Add(-stateKeep)); err != nil {
		return 0, fmt.Errorf("prune sport states: %w", err)
	}
	rows, err := a.Q.SportAlertFollows(ctx)
	if err != nil {
		return 0, fmt.Errorf("sport alert follows: %w", err)
	}
	w := watchingOf(rows)
	pins, err := a.Q.SportAlertPins(ctx, pgDate(now.Add(-48*time.Hour).UTC().Format(time.DateOnly)))
	if err != nil {
		return 0, fmt.Errorf("sport alert pins: %w", err)
	}
	w.addPins(pins)
	// Without the shields nothing goes out: a score sent to someone who hid it cannot be taken back.
	if w.shields, err = (&shield.Store{Q: a.Q}).ForAll(ctx, w.users()); err != nil {
		return 0, fmt.Errorf("sport alert shields: %w", err)
	}
	sent := 0
	var failed []error
	if len(w.teams) > 0 || len(w.matchPins) > 0 {
		n, err := a.matches(ctx, w, now)
		sent += n
		if err != nil {
			failed = append(failed, err)
		}
	}
	if len(w.cards) > 0 || len(w.cardPins) > 0 {
		n, err := a.cards(ctx, w, now)
		sent += n
		if err != nil {
			failed = append(failed, err)
		}
	}
	return sent, errors.Join(failed...)
}

// MARK: Matches

type matchState struct {
	home, away *int
	status     EventStatus
	progress   *string
	seenAt     time.Time
}

func (a *Alerts) matches(ctx context.Context, w watching, now time.Time) (int, error) {
	s := a.Service
	feed, ok := Value(ctx, s.cache, liveKey, ttlLive, now, s.Listing.Live)
	if !ok {
		return 0, nil // the provider is down: the next pass looks again
	}
	rows, err := a.Q.SportEventStates(ctx)
	if err != nil {
		return 0, fmt.Errorf("sport states: %w", err)
	}
	states := map[string]matchState{}
	for _, r := range rows {
		states[r.EventID] = matchState{
			home: int32p(r.HomeScore), away: int32p(r.AwayScore), status: EventStatus(r.Status),
			progress: r.Progress, seenAt: r.SeenAt,
		}
	}
	watchers := func(e Event) []uuid.UUID {
		var out []uuid.UUID
		seen := map[uuid.UUID]bool{}
		add := func(users []uuid.UUID) {
			for _, u := range users {
				if !seen[u] {
					seen[u] = true
					out = append(out, u)
				}
			}
		}
		for _, side := range []*Side{e.Home, e.Away} {
			if side != nil && side.ID != nil {
				add(w.teams[*side.ID])
			}
		}
		add(w.matchPins[e.ID]) // SPT-015: who starred it
		return out
	}
	sent := 0
	var failed []error
	inFeed := map[string]bool{}
	for _, e := range feed {
		if !e.HasSides() || inFeed[e.ID] {
			continue
		}
		users := watchers(e)
		if len(users) == 0 {
			continue
		}
		inFeed[e.ID] = true
		var prev *matchState
		if p, ok := states[e.ID]; ok {
			prev = &p
		}
		n, err := a.match(ctx, e, prev, users, w.shields, now)
		sent += n
		if err != nil {
			failed = append(failed, err)
		}
	}
	// A match the feed dropped while live: its final is read from the event, once.
	for id, prev := range states {
		if inFeed[id] || prev.status != StatusLive {
			continue
		}
		found, _ := Value(ctx, s.cache, "event:"+id, ttlEvent, now, func(ctx context.Context) (*Event, error) {
			return s.Listing.Event(ctx, id)
		})
		switch {
		case found != nil && found.Status == StatusFinished:
			n, err := a.match(ctx, *found, &prev, watchers(*found), w.shields, now)
			sent += n
			if err != nil {
				failed = append(failed, err)
			}
		case now.Sub(prev.seenAt) > staleMatch:
			if err := a.Q.DeleteSportEventState(ctx, id); err != nil {
				failed = append(failed, fmt.Errorf("forget sport state: %w", err))
			}
		}
	}
	return sent, errors.Join(failed...)
}

// match compares one watched match with what the last pass saw, saves it, and sends what changed.
func (a *Alerts) match(ctx context.Context, e Event, prev *matchState, users []uuid.UUID, shields map[uuid.UUID]*shield.Shield, now time.Time) (int, error) {
	home, away := e.Home.Score, e.Away.Score
	if err := a.Q.SaveSportEventState(ctx, sqlc.SaveSportEventStateParams{
		EventID: e.ID, HomeScore: int32ptr(home), AwayScore: int32ptr(away), Status: string(e.Status),
		Progress: e.Progress, SeenAt: now,
	}); err != nil {
		return 0, fmt.Errorf("save sport state: %w", err)
	}
	var news matchNews
	changed := false
	if prev == nil {
		// First sight. A match already under way when first seen (a restart, a new follow)
		// announces nothing; its later goals do.
		if e.Status == StatusLive && orZero(home)+orZero(away) == 0 && justStarted(e) {
			news.kickoff = true
		}
		changed = e.Status == StatusLive
	} else {
		changed = !samePtr(prev.home, home) || !samePtr(prev.away, away) || !equalPtr(prev.progress, e.Progress) ||
			prev.status != e.Status
		if scoreAlerts[e.Sport] && prev.home != nil && prev.away != nil && home != nil && away != nil &&
			*home+*away > *prev.home+*prev.away {
			news.homeScored, news.awayScored = *home > *prev.home, *away > *prev.away
		}
		if prev.status != StatusFinished && e.Status == StatusFinished {
			news.final = true
		}
	}
	sent := 0
	var failed []error
	m := e.Shielded()
	for _, user := range users {
		hides := hidden{score: shields[user].HidesScore(m), length: shields[user].HidesLength(m)}
		alerts := news.alerts(e, hides)
		for _, alert := range alerts {
			n, err := a.send(ctx, user, e.ID, alert)
			sent += n
			if err != nil {
				failed = append(failed, err)
			}
		}
		if a.Activities != nil && (changed || e.Status == StatusFinished) {
			n, err := a.activity(ctx, user, e, hides, now, len(alerts) > 0)
			sent += n
			if err != nil {
				failed = append(failed, err)
			}
		}
	}
	return sent, errors.Join(failed...)
}

// MARK: Cards

func (a *Alerts) cards(ctx context.Context, w watching, now time.Time) (int, error) {
	s := a.Service
	sent := 0
	var failed []error
	days := []string{now.UTC().Add(-24 * time.Hour).Format(time.DateOnly), now.UTC().Format(time.DateOnly)}
	for league, watchers := range w.cards {
		for _, day := range days {
			events, _ := Value(ctx, s.cache, "day:"+league+":"+day, ttlDay, now, func(ctx context.Context) ([]Event, error) {
				return s.Listing.Events(ctx, day, league)
			})
			for _, e := range events {
				if e.HasSides() || !cardRunning(e, now) {
					continue
				}
				id := e.ID
				card, _ := Value(ctx, s.cache, "event:"+id, ttlEvent, now, func(ctx context.Context) (*Event, error) {
					return s.Listing.Event(ctx, id)
				})
				if card == nil {
					continue
				}
				for _, bout := range Bouts(card.Result) {
					for _, c := range watchers {
						if c.fighter != nil && !bout.Involves(*c.fighter) {
							continue
						}
						n, err := a.sendBout(ctx, c.user, w.shields[c.user], *card, bout)
						sent += n
						if err != nil {
							failed = append(failed, err)
						}
					}
				}
			}
		}
	}
	// SPT-015: a starred card sends every fight's result to who starred it, read by its id, so
	// its promotion need not be followed. The claim keeps a fight already sent from going twice.
	for id, pinned := range w.cardPins {
		if !cardRunning(pinned.event, now) {
			continue
		}
		card, _ := Value(ctx, s.cache, "event:"+id, ttlEvent, now, func(ctx context.Context) (*Event, error) {
			return s.Listing.Event(ctx, id)
		})
		if card == nil || card.HasSides() {
			continue
		}
		for _, bout := range Bouts(card.Result) {
			for _, user := range pinned.users {
				n, err := a.sendBout(ctx, user, w.shields[user], *card, bout)
				sent += n
				if err != nil {
					failed = append(failed, err)
				}
			}
		}
	}
	return sent, errors.Join(failed...)
}

// cardRunning is whether a card's results are being looked for: from just before its start
// until cardWindow after. A card with no time runs its whole UTC day and the night after.
func cardRunning(e Event, now time.Time) bool {
	if e.Status == StatusCancelled || e.Status == StatusPostponed {
		return false
	}
	start := e.StartsAt
	if start == nil {
		day, err := time.Parse(time.DateOnly, e.Day)
		if err != nil {
			return false
		}
		return !now.Before(day) && now.Before(day.Add(24*time.Hour+cardWindow))
	}
	return !now.Before(start.Add(-cardLead)) && now.Before(start.Add(cardWindow))
}

// MARK: Sending

type sportAlert struct {
	key     string
	message push.Message
}

// hidden is what one user's shield hides of one match.
type hidden struct{ score, length bool }

func (h hidden) any() bool { return h.score || h.length }

// matchNews is what one pass saw happen in a match.
type matchNews struct{ kickoff, homeScored, awayScored, final bool }

// alerts is what one user is told of it. Nobody who hid the score hears that there was a goal.
func (n matchNews) alerts(e Event, h hidden) []sportAlert {
	var out []sportAlert
	if n.kickoff {
		out = append(out, kickoffAlert(e))
	}
	if (n.homeScored || n.awayScored) && !h.score {
		out = append(out, scoreAlert(e, n.homeScored, n.awayScored, h.length))
	}
	if n.final {
		out = append(out, finalAlert(e, h.score))
	}
	return out
}

// sendBout tells one user of one fight. One whose shield hides the card is told nothing, and the
// fight is claimed all the same: a card lists every fight so far, so revealing it would otherwise
// send them all at once.
func (a *Alerts) sendBout(ctx context.Context, user uuid.UUID, mine *shield.Shield, card Event, b Bout) (int, error) {
	if mine.HidesLength(card.Shielded()) {
		b = b.WithoutLength()
	}
	alert := boutAlert(card, b)
	if !mine.HidesScore(card.Shielded()) {
		return a.send(ctx, user, card.ID, alert)
	}
	_, err := a.Q.ClaimSportAlert(ctx, sqlc.ClaimSportAlertParams{UserID: user, EventID: card.ID, Alert: alert.key, SentAt: a.now()})
	return 0, wrapErr("claim hidden fight", err)
}

// send claims one alert for one user and delivers it; 0 when it went out before.
func (a *Alerts) send(ctx context.Context, user uuid.UUID, eventID string, alert sportAlert) (int, error) {
	if a.Push.APNs == nil && a.Push.Web == nil {
		return 0, nil
	}
	claimed, err := a.Q.ClaimSportAlert(ctx, sqlc.ClaimSportAlertParams{
		UserID: user, EventID: eventID, Alert: alert.key, SentAt: a.now(),
	})
	if err != nil {
		return 0, fmt.Errorf("claim sport alert: %w", err)
	}
	if len(claimed) == 0 {
		return 0, nil
	}
	n, err := a.Push.Deliver(ctx, alert.message, user)
	if err != nil {
		// Claimed already: this alert is lost (at most once).
		return n, fmt.Errorf("deliver sport alert: %w", err)
	}
	return n, nil
}

func alertKey(prefix, rest string) string {
	key := prefix + ":" + rest
	if len(key) > 300 {
		key = key[:300]
	}
	return key
}

func payload(eventID string) map[string]string { return map[string]string{"sportEventId": eventID} }

func scoreLine(e Event) string {
	return e.Home.Name + " " + scoreText(e.Home.Score) + "–" + scoreText(e.Away.Score) + " " + e.Away.Name
}

func scoreText(n *int) string {
	if n == nil {
		return "0"
	}
	return strconv.Itoa(*n)
}

// clock is the live clock as a fan reads it: football's minutes with a prime, others as sent.
func clock(e Event) string {
	if e.Progress == nil {
		return ""
	}
	p := strings.TrimSpace(*e.Progress)
	if _, err := strconv.Atoi(p); err == nil && goalSports[e.Sport] {
		return p + "′"
	}
	return p
}

func withLeague(text string, e Event) string {
	if e.League != nil {
		return text + " · " + *e.League
	}
	return text
}

func sides(e Event) string { return e.Home.Name + " v " + e.Away.Name }

func kickoffAlert(e Event) sportAlert {
	word := "Under way"
	if e.Sport == "Soccer" {
		word = "Kick-off"
	}
	return sportAlert{key: "kickoff", message: push.Message{
		Title: sides(e), Body: withLeague(word, e), Payload: payload(e.ID),
	}}
}

func scoreAlert(e Event, homeScored, awayScored, hidesClock bool) sportAlert {
	word := "Score"
	if goalSports[e.Sport] {
		word = "Goal"
	}
	body := word
	switch {
	case homeScored && !awayScored:
		body = word + " for " + e.Home.Name
	case awayScored && !homeScored:
		body = word + " for " + e.Away.Name
	}
	if c := clock(e); c != "" && !hidesClock {
		body += " · " + c
	}
	return sportAlert{
		// The clock too: a goal ruled out and another scored later reach the same score twice.
		key:     alertKey("score", scoreText(e.Home.Score)+"-"+scoreText(e.Away.Score)+"@"+orEmpty(e.Progress)),
		message: push.Message{Title: scoreLine(e), Body: body, Payload: payload(e.ID)},
	}
}

func finalAlert(e Event, hidesScore bool) sportAlert {
	word := "Final"
	if e.Sport == "Soccer" {
		word = "Full time"
	}
	title := scoreLine(e)
	if hidesScore {
		title = sides(e)
	}
	return sportAlert{key: "final", message: push.Message{Title: title, Body: withLeague(word, e), Payload: payload(e.ID)}}
}

func boutAlert(card Event, b Bout) sportAlert {
	return sportAlert{key: alertKey("bout", b.Key()), message: push.Message{Title: card.Name, Body: b.Line(), Payload: payload(card.ID)}}
}

// MARK: Live Activity (SPT-008)

// MatchActivityContent is `MatchActivityAttributes.ContentState` as the app decodes it.
type MatchActivityContent struct {
	HomeScore *int    `json:"homeScore,omitempty"`
	AwayScore *int    `json:"awayScore,omitempty"`
	Progress  *string `json:"progress,omitempty"`
	// Status is `live` or `finished`.
	Status string `json:"status"`
	// Hidden is true when the user's shield left out the score or the clock (FLD-005).
	Hidden bool `json:"hidden,omitempty"`
}

// MatchActivityAttributes are a match activity's fixed attributes, as the app decodes them.
type MatchActivityAttributes struct {
	EventID      string  `json:"eventId"`
	Sport        string  `json:"sport"`
	League       *string `json:"league,omitempty"`
	HomeName     string  `json:"homeName"`
	AwayName     string  `json:"awayName"`
	HomeBadgeURL *string `json:"homeBadgeUrl,omitempty"`
	AwayBadgeURL *string `json:"awayBadgeUrl,omitempty"`
}

func matchContent(e Event, h hidden) MatchActivityContent {
	status := "live"
	if e.Status == StatusFinished {
		status = "finished"
	}
	home, away := e.Home.Score, e.Away.Score
	if h.score {
		home, away, e.Progress = nil, nil, e.PlainClock()
	}
	var progress *string
	if c := clock(e); c != "" && e.Status == StatusLive && !h.length {
		progress = &c
	}
	return MatchActivityContent{HomeScore: home, AwayScore: away, Progress: progress, Status: status, Hidden: h.any()}
}

// activity starts, updates or ends one user's Live Activity for a match. An update that only
// moves the clock goes at low priority, which Apple does not count against the app's budget. So
// does every one while something is hidden, or the phone lighting up would tell of a goal.
func (a *Alerts) activity(ctx context.Context, user uuid.UUID, e Event, h hidden, now time.Time, scored bool) (int, error) {
	started, err := a.Q.SportAlertSent(ctx, sqlc.SportAlertSentParams{UserID: user, EventID: e.ID, Alert: alertActivityStart})
	if err != nil {
		return 0, fmt.Errorf("match activity: %w", err)
	}
	switch {
	case !started && e.Status == StatusLive:
		return a.startActivity(ctx, user, e, h, now)
	case started && e.Status == StatusFinished:
		claimed, err := a.Q.ClaimSportAlert(ctx, sqlc.ClaimSportAlertParams{UserID: user, EventID: e.ID, Alert: alertActivityEnd, SentAt: now})
		if err != nil || len(claimed) == 0 {
			return 0, wrapErr("claim match activity end", err)
		}
		return a.pushActivity(ctx, user, e.ID, push.LiveActivityTokenUpdate, h, push.LiveActivityPush{
			Event: push.LiveActivityEnd, Content: matchContent(e, h), Dismissal: now.Add(matchLinger), Timestamp: now,
		})
	case started:
		stale := now.Add(matchStale)
		return a.pushActivity(ctx, user, e.ID, push.LiveActivityTokenUpdate, h, push.LiveActivityPush{
			Event: push.LiveActivityUpdate, Content: matchContent(e, h), StaleDate: &stale, Timestamp: now,
			Considerate: !scored || h.score,
		})
	}
	return 0, nil
}

func (a *Alerts) startActivity(ctx context.Context, user uuid.UUID, e Event, h hidden, now time.Time) (int, error) {
	running, err := a.Q.RunningMatchActivities(ctx, user)
	if err != nil {
		return 0, fmt.Errorf("running match activities: %w", err)
	}
	if len(running) >= MaxMatchActivities {
		return 0, nil
	}
	tokens, err := a.Q.MatchActivityTokens(ctx, sqlc.MatchActivityTokensParams{UserID: user, Kind: string(push.LiveActivityTokenStart)})
	able := slices.ContainsFunc(tokens, func(t sqlc.MatchActivityTokensRow) bool { return t.Shield || !h.score })
	if err != nil || !able {
		return 0, wrapErr("match activity tokens", err)
	}
	claimed, err := a.Q.ClaimSportAlert(ctx, sqlc.ClaimSportAlertParams{UserID: user, EventID: e.ID, Alert: alertActivityStart, SentAt: now})
	if err != nil || len(claimed) == 0 {
		return 0, wrapErr("claim match activity start", err)
	}
	stale := now.Add(matchStale)
	return a.pushActivity(ctx, user, e.ID, push.LiveActivityTokenStart, h, push.LiveActivityPush{
		Event: push.LiveActivityStart, AlertTitle: sides(e), AlertBody: withLeague("Live", e),
		Content: matchContent(e, h), StaleDate: &stale, Timestamp: now, AttributesType: matchAttributesType,
		Attributes: MatchActivityAttributes{
			EventID: e.ID, Sport: e.Sport, League: e.League, HomeName: e.Home.Name, AwayName: e.Away.Name,
			HomeBadgeURL: e.Home.BadgeURL, AwayBadgeURL: e.Away.BadgeURL,
		},
	})
}

// pushActivity sends p to the user's match tokens of that kind; dead tokens are forgotten. An app
// too old to know a hidden score would draw 0–0, so while the score is hidden its match is never
// started there, and one already running is taken off the Lock Screen at once.
func (a *Alerts) pushActivity(ctx context.Context, user uuid.UUID, eventID string, kind push.LiveActivityTokenKind, h hidden, p push.LiveActivityPush) (int, error) {
	tokens, err := a.Q.MatchActivityTokens(ctx, sqlc.MatchActivityTokensParams{UserID: user, Kind: string(kind), EventID: eventID})
	if err != nil {
		return 0, fmt.Errorf("match activity tokens: %w", err)
	}
	sent := 0
	for _, t := range tokens {
		p := p
		ended := false
		if h.score && !t.Shield {
			if kind == push.LiveActivityTokenStart {
				continue
			}
			ended = p.Event != push.LiveActivityEnd
			p.Event, p.Dismissal, p.StaleDate = push.LiveActivityEnd, p.Timestamp, nil
		}
		token := push.LiveActivityToken{
			Token: t.Token, Kind: kind, Environment: push.Environment(t.Environment), Topic: t.Topic,
			Activity: push.MatchActivity,
		}
		outcome, err := a.Activities.SendLiveActivity(ctx, p, token)
		push.RecordOutcome("live_activity", outcome, err)
		switch {
		case err != nil:
			a.log().Warn("Match activity push failed", "error", err.Error())
		case outcome == push.Sent && !ended:
			sent++
		case outcome == push.Sent, outcome == push.DeadToken:
			// An activity that was ended early is over: its token is of no more use.
			if err := a.Q.ForgetLiveActivityToken(ctx, t.Token); err != nil {
				return sent, fmt.Errorf("forget match activity token: %w", err)
			}
		}
	}
	if p.Event == push.LiveActivityEnd {
		if err := a.Q.ForgetMatchActivityUpdates(ctx, sqlc.ForgetMatchActivityUpdatesParams{UserID: user, EventID: eventID}); err != nil {
			return sent, fmt.Errorf("forget ended match tokens: %w", err)
		}
	}
	return sent, nil
}

// MARK: Worker

// AlertWorker runs Alerts every AlertInterval.
type AlertWorker struct {
	Alerts   *Alerts
	Interval time.Duration
}

// Name is the worker's metrics label.
func (w *AlertWorker) Name() string { return "sport-alerts" }

// Run passes until ctx is cancelled. A failed pass is logged and the next one tries again.
func (w *AlertWorker) Run(ctx context.Context) error {
	interval := w.Interval
	if interval <= 0 {
		interval = AlertInterval
	}
	for ctx.Err() == nil {
		var sent int
		err := safe.Step(func() error {
			var err error
			sent, err = w.Alerts.RunOnce(ctx)
			return err
		})
		if ctx.Err() == nil {
			metrics.WorkerPass(w.Name(), err)
		}
		switch {
		case errors.Is(err, context.Canceled) || ctx.Err() != nil:
			return nil
		case err != nil:
			w.Alerts.log().Error("Sport alert pass failed", "error", err.Error())
		case sent > 0:
			w.Alerts.log().Info("Sport alerts sent", "count", sent)
		}
		if err := provider.Sleep(ctx, interval); err != nil {
			return nil
		}
	}
	return nil
}

// MARK: Helpers

// justStarted is a live match early enough for a kick-off alert: a minute clock past 15 is not.
func justStarted(e Event) bool {
	if e.Progress == nil {
		return true
	}
	minute, err := strconv.Atoi(strings.TrimSpace(*e.Progress))
	return err != nil || minute <= 15
}

func wrapErr(what string, err error) error {
	if err == nil {
		return nil
	}
	return fmt.Errorf("%s: %w", what, err)
}

func orEmpty(s *string) string {
	if s == nil {
		return ""
	}
	return *s
}

func orZero(n *int) int {
	if n == nil {
		return 0
	}
	return *n
}

func samePtr(a, b *int) bool { return (a == nil && b == nil) || (a != nil && b != nil && *a == *b) }

func int32p(n *int32) *int {
	if n == nil {
		return nil
	}
	v := int(*n)
	return &v
}

func int32ptr(n *int) *int32 {
	if n == nil {
		return nil
	}
	v := int32(*n) //nolint:gosec // a match score
	return &v
}
