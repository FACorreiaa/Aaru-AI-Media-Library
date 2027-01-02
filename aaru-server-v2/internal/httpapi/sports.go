package httpapi

import (
	"aaru-go-api/internal/api"
	"aaru-go-api/internal/apitime"
	"aaru-go-api/internal/apperr"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/shield"
	"aaru-go-api/internal/sports"
	"context"
	"errors"
	"net/http"
	"strconv"
	"strings"
	"time"
	"unicode"

	"github.com/google/uuid"
	openapi_types "github.com/oapi-codegen/runtime/types"
)

// SportsHandlers.swift: SPT-002 · the Sports tab: follows, favorites, one day's schedule, one
// event and where to watch it. Sports only: nothing here touches the library, the journal or friends.

var errSportsOff = apperr.Unavailable("sports_unavailable", "Sports are not set up yet.")

func (s *Server) GetSportSuggestions(ctx context.Context, _ api.GetSportSuggestionsRequestObject) (api.GetSportSuggestionsResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	following, err := s.followedSports(ctx, userID)
	if err != nil {
		return nil, err
	}
	picks := s.Sports.Suggestions(ctx)
	return api.GetSportSuggestions200JSONResponse{Items: sportEntityDTOs(picks, following), Unavailable: !s.Sports.IsAvailable()}, nil
}

func (s *Server) SearchSports(ctx context.Context, req api.SearchSportsRequestObject) (api.SearchSportsResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	query := strings.TrimSpace(req.Params.Q)
	if n := core.Length(query); n < 2 || n > 100 {
		return nil, apperr.Validation("q", "Type 2 to 100 characters.")
	}
	if !s.Sports.IsAvailable() {
		return api.SearchSports200JSONResponse{Items: []api.SportEntity{}, Unavailable: true}, nil
	}
	if err := s.Sports.AllowSearch(userID); err != nil {
		return nil, err
	}
	var kind sports.EntityKind
	if req.Params.Kind != nil {
		kind = sports.EntityKind(*req.Params.Kind)
	}
	found, err := s.Sports.Search(ctx, query, kind)
	if err != nil {
		return nil, err
	}
	following, err := s.followedSports(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.SearchSports200JSONResponse{Items: sportEntityDTOs(found, following)}, nil
}

func (s *Server) GetSportFavorites(ctx context.Context, _ api.GetSportFavoritesRequestObject) (api.GetSportFavoritesResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	favorites, err := s.Sports.Favorites(ctx, userID)
	if err != nil {
		return nil, err
	}
	pinned, err := s.Sports.PinnedIDs(ctx, userID)
	if err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	items := make([]api.SportFavorite, 0, len(favorites.Items))
	for _, f := range favorites.Items {
		live := make([]api.SportEvent, 0, len(f.Live))
		for _, e := range f.Live {
			live = append(live, pinnedEventDTO(e, false, pinned, mine))
		}
		item := api.SportFavorite{
			Entity: sportEntityDTO(f.Entity, map[string]bool{sportFollowKey(f.Entity): true}),
			Live:   live, Pending: f.Pending,
		}
		if f.Next != nil {
			next := pinnedEventDTO(*f.Next, false, pinned, mine)
			item.Next = &next
		}
		if f.Last != nil {
			last := pinnedEventDTO(*f.Last, false, pinned, mine)
			item.Last = &last
		}
		items = append(items, item)
	}
	return api.GetSportFavorites200JSONResponse{Items: items, Unavailable: favorites.Unavailable}, nil
}

func (s *Server) GetSportSchedule(ctx context.Context, req api.GetSportScheduleRequestObject) (api.GetSportScheduleResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	zone := time.UTC
	if name := req.Params.Tz; name != nil {
		given, err := time.LoadLocation(*name)
		if err != nil || *name == "" || *name == "Local" {
			return nil, apperr.Validation("tz", "An IANA time zone, like Europe/Lisbon.")
		}
		zone = given
	}
	if _, ok := sports.StartOfDay(req.Params.Date, zone); !ok {
		return nil, apperr.Validation("date", "A day as YYYY-MM-DD.")
	}
	scope := sports.ScopeAll // an unknown scope is a 400 from the generated binding
	if given := req.Params.Scope; given != nil {
		scope = sports.ScheduleScope(*given)
	}
	schedule, err := s.Sports.Schedule(ctx, userID, req.Params.Date, zone, scope)
	if err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	groups := make([]api.SportScheduleGroup, 0, len(schedule.Groups))
	for _, g := range schedule.Groups {
		events := make([]api.SportEvent, 0, len(g.Events))
		for _, e := range g.Events {
			dto := sportEventDTO(e.Event, e.IsFavorite, mine)
			dto.IsPinned = &e.IsPinned
			events = append(events, dto)
		}
		groups = append(groups, api.SportScheduleGroup{LeagueId: g.LeagueID, League: g.League, Sport: g.Sport, BadgeUrl: g.BadgeURL, Events: events})
	}
	return api.GetSportSchedule200JSONResponse{
		Date: schedule.Date, Groups: groups, Pending: schedule.Pending, Unavailable: schedule.Unavailable,
	}, nil
}

func (s *Server) GetSportEvent(ctx context.Context, req api.GetSportEventRequestObject) (api.GetSportEventResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	detail, err := s.sportEvent(ctx, req.Id, userID)
	if err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.GetSportEvent200JSONResponse(sportEventDetailDTO(*detail, mine)), nil
}

// RevealSportEvent is POST /v1/sports/events/{id}/reveal: the user asked to see this one (FLD-005).
func (s *Server) RevealSportEvent(ctx context.Context, req api.RevealSportEventRequestObject) (api.RevealSportEventResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	detail, err := s.sportEvent(ctx, req.Id, userID)
	if err != nil {
		return nil, err
	}
	if detail.Event.Shielded().Begun {
		if err := s.Shield.RevealMatch(ctx, userID, detail.Event.ID, time.Now()); err != nil {
			return nil, err
		}
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.RevealSportEvent200JSONResponse(sportEventDetailDTO(*detail, mine)), nil
}

// sportEvent is one event for its page, or the error to answer with.
func (s *Server) sportEvent(ctx context.Context, id string, userID uuid.UUID) (*sports.EventDetail, error) {
	if !isSportsProviderID(id) {
		return nil, apperr.NotFound()
	}
	if err := s.Sports.AllowEvent(userID); err != nil {
		return nil, err
	}
	detail, err := s.Sports.Event(ctx, id, userID)
	if errors.Is(err, sports.ErrSportsOff) {
		return nil, errSportsOff
	}
	if err != nil {
		return nil, err
	}
	if detail == nil {
		return nil, apperr.NotFound("No such event.")
	}
	return detail, nil
}

func sportEventDetailDTO(detail sports.EventDetail, mine *shield.Shield) api.SportEventDetail {
	if mine.HidesLength(detail.Event.Shielded()) {
		short := make([]sports.Bout, 0, len(detail.Bouts))
		for _, b := range detail.Bouts {
			short = append(short, b.WithoutLength())
		}
		detail.Bouts = short
	}
	bouts := sportBoutDTOs(detail.Bouts)
	if mine.HidesScore(detail.Event.Shielded()) {
		bouts = []api.SportBout{}
	}
	event := sportEventDTO(detail.Event, detail.IsFavorite, mine)
	event.IsPinned = &detail.IsPinned
	return api.SportEventDetail{
		Event: event, InYourCountry: sportBroadcastDTOs(detail.InYourCountry),
		Elsewhere: sportBroadcastDTOs(detail.Elsewhere), WatchCountryCode: detail.WatchCountryCode,
		Bouts: &bouts,
	}
}

// GetSportEntity is one league, team or player's page (SPT-013).
func (s *Server) GetSportEntity(ctx context.Context, req api.GetSportEntityRequestObject) (api.GetSportEntityResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	kind := sports.EntityKind(req.Kind)
	if !kind.Valid() || !isSportsProviderID(req.Id) {
		return nil, apperr.NotFound()
	}
	if err := s.Sports.AllowEvent(userID); err != nil {
		return nil, err
	}
	page, err := s.Sports.EntityPage(ctx, kind, req.Id, userID)
	if errors.Is(err, sports.ErrSportsOff) {
		return api.GetSportEntity200JSONResponse{
			Entity: api.SportEntity{Kind: req.Kind, Id: req.Id}, Live: []api.SportEvent{}, Next: []api.SportEvent{},
			Previous: []api.SportEvent{}, Unavailable: true,
		}, nil
	}
	if err != nil {
		return nil, err
	}
	if page == nil {
		return nil, apperr.NotFound("No such league, team or player.")
	}
	following := map[string]bool{sportFollowKey(page.Entity): page.Following}
	pinned, err := s.Sports.PinnedIDs(ctx, userID)
	if err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	events := func(list []sports.Event) []api.SportEvent {
		out := make([]api.SportEvent, 0, len(list))
		for _, e := range list {
			out = append(out, pinnedEventDTO(e, false, pinned, mine))
		}
		return out
	}
	return api.GetSportEntity200JSONResponse{
		Entity: sportEntityDTO(page.Entity, following), Live: events(page.Live), Next: events(page.Next),
		Previous: events(page.Previous), Pending: page.Pending,
	}, nil
}

// GetSportStandingsList is the Tables tab: the user's leagues' tables (SPT-006).
func (s *Server) GetSportStandingsList(ctx context.Context, _ api.GetSportStandingsListRequestObject) (api.GetSportStandingsListResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	list, err := s.Sports.StandingsList(ctx, userID)
	if err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	items := make([]api.SportStandings, 0, len(list.Items))
	for _, t := range list.Items {
		items = append(items, sportStandingsDTO(t, mine))
	}
	return api.GetSportStandingsList200JSONResponse{Items: items, Pending: list.Pending, Unavailable: list.Unavailable}, nil
}

// GetSportStandings is one league's table (SPT-006).
func (s *Server) GetSportStandings(ctx context.Context, req api.GetSportStandingsRequestObject) (api.GetSportStandingsResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	if !isSportsProviderID(req.Id) {
		return nil, apperr.NotFound()
	}
	if err := s.Sports.AllowEvent(userID); err != nil {
		return nil, err
	}
	table, err := s.Sports.Standings(ctx, req.Id, userID)
	if err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.GetSportStandings200JSONResponse(sportStandingsDTO(table, mine)), nil
}

// sportStandingsDTO is a league's table, without its rows when the shield hides them: points tell
// results.
func sportStandingsDTO(t sports.Standings, mine *shield.Shield) api.SportStandings {
	hidden := len(t.Rows) > 0 && mine.HidesTable(t.LeagueID)
	if hidden {
		t.Rows = nil
	}
	rows := make([]api.SportStandingRow, 0, len(t.Rows))
	for _, r := range t.Rows {
		rows = append(rows, api.SportStandingRow{
			Rank: r.Rank, Team: *sportSideDTO(&r.Team), Group: r.Group, Played: r.Played, Won: r.Won, Drawn: r.Drawn,
			Lost: r.Lost, GoalsFor: r.GoalsFor, GoalsAgainst: r.GoalsAgainst, GoalDifference: r.GoalDiff,
			Points: r.Points, Form: r.Form, Note: r.Note, IsFavorite: r.Team.ID != nil && t.Favorites[*r.Team.ID],
		})
	}
	out := api.SportStandings{
		LeagueId: t.LeagueID, League: t.League, Sport: t.Sport, BadgeUrl: t.BadgeURL, Season: t.Season,
		Rows: rows, Pending: t.Pending, Unavailable: t.Unavailable,
	}
	if hidden {
		out.Hidden = &hidden
	}
	return out
}

func sportBoutDTOs(list []sports.Bout) []api.SportBout {
	out := make([]api.SportBout, 0, len(list))
	for _, b := range list {
		out = append(out, api.SportBout{
			Segment: b.Segment, WeightClass: b.WeightClass, Winner: b.Winner, Loser: b.Loser,
			Outcome: api.SportBoutOutcome(b.Outcome), Method: b.Method, Round: b.Round, Time: b.Time,
		})
	}
	return out
}

func (s *Server) ListSportFollows(ctx context.Context, _ api.ListSportFollowsRequestObject) (api.ListSportFollowsResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	follows, err := s.Sports.Follows(ctx, userID)
	if err != nil {
		return nil, err
	}
	items := make([]api.SportEntity, 0, len(follows))
	for _, f := range follows {
		items = append(items, sportEntityDTO(f, map[string]bool{sportFollowKey(f): true}))
	}
	return api.ListSportFollows200JSONResponse{Items: items}, nil
}

func (s *Server) FollowSport(ctx context.Context, req api.FollowSportRequestObject) (api.FollowSportResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	if !isSportsProviderID(req.ProviderId) {
		return nil, apperr.NotFound()
	}
	// Any id is a provider lookup, on the shared budget (CON-001).
	if err := s.Sports.AllowEvent(userID); err != nil {
		return nil, err
	}
	entity, err := s.Sports.Follow(ctx, sports.EntityKind(req.Kind), req.ProviderId, userID)
	switch {
	case errors.Is(err, sports.ErrSportsOff):
		return nil, errSportsOff
	case errors.Is(err, sports.ErrUnknownEntity):
		return nil, apperr.NotFound("The sports provider does not know that one.")
	case errors.Is(err, sports.ErrTooManyFollows):
		return nil, apperr.New(http.StatusConflict, "too_many_follows",
			"You can follow up to "+strconv.Itoa(sports.FollowLimit)+" in Sports. Unfollow one first.")
	case err != nil:
		return nil, err
	}
	return api.FollowSport200JSONResponse(sportEntityDTO(entity, map[string]bool{sportFollowKey(entity): true})), nil
}

func (s *Server) UnfollowSport(ctx context.Context, req api.UnfollowSportRequestObject) (api.UnfollowSportResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.Sports.Unfollow(ctx, sports.EntityKind(req.Kind), req.ProviderId, userID); err != nil {
		return nil, err
	}
	return api.UnfollowSport204Response{}, nil
}

func (s *Server) GetSportSettings(ctx context.Context, _ api.GetSportSettingsRequestObject) (api.GetSportSettingsResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	code, err := s.Sports.WatchCountry(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.GetSportSettings200JSONResponse{WatchCountryCode: code, Available: s.Sports.IsAvailable()}, nil
}

func (s *Server) SaveSportSettings(ctx context.Context, req api.SaveSportSettingsRequestObject) (api.SaveSportSettingsResponseObject, error) {
	if req.Body == nil {
		return nil, apperr.BadRequest()
	}
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	var chosen *string
	if req.Body.WatchCountryCode != nil {
		if code := strings.ToUpper(strings.Trim(*req.Body.WatchCountryCode, " \t")); code != "" {
			chosen = &code
		}
	}
	if chosen != nil && (len(*chosen) != 2 || !isASCIILetters(*chosen)) {
		return nil, apperr.Validation("watchCountryCode", "Two letters, as ISO 3166-1.")
	}
	if err := s.Sports.SaveWatchCountry(ctx, chosen, userID); err != nil {
		return nil, err
	}
	saved, err := s.Sports.WatchCountry(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.SaveSportSettings200JSONResponse{WatchCountryCode: saved, Available: s.Sports.IsAvailable()}, nil
}

func (s *Server) followedSports(ctx context.Context, userID uuid.UUID) (map[string]bool, error) {
	follows, err := s.Sports.Follows(ctx, userID)
	if err != nil {
		return nil, err
	}
	out := make(map[string]bool, len(follows))
	for _, f := range follows {
		out[sportFollowKey(f)] = true
	}
	return out, nil
}

func sportFollowKey(entity sports.Entity) string { return string(entity.Kind) + ":" + entity.ID }

// isSportsProviderID is a TheSportsDB id: 1 to 40 digits.
func isSportsProviderID(id string) bool {
	if n := core.Length(id); n < 1 || n > 40 {
		return false
	}
	for _, r := range id {
		if !unicode.IsNumber(r) {
			return false
		}
	}
	return true
}

func isASCIILetters(s string) bool {
	for _, r := range s {
		if r > unicode.MaxASCII || !unicode.IsLetter(r) {
			return false
		}
	}
	return true
}

func sportEntityDTOs(list []sports.Entity, following map[string]bool) []api.SportEntity {
	out := make([]api.SportEntity, 0, len(list))
	for _, e := range list {
		out = append(out, sportEntityDTO(e, following))
	}
	return out
}

func sportEntityDTO(e sports.Entity, following map[string]bool) api.SportEntity {
	return api.SportEntity{
		Kind: api.SportEntityKind(e.Kind), Id: e.ID, Name: e.Name, Sport: e.Sport, BadgeUrl: e.BadgeURL,
		Country: e.Country, LeagueId: e.LeagueID, TeamId: e.TeamID, TeamName: e.TeamName,
		Following: following[sportFollowKey(e)],
	}
}

func sportSideDTO(side *sports.Side) *api.SportSide {
	if side == nil {
		return nil
	}
	return &api.SportSide{Id: side.ID, Name: side.Name, BadgeUrl: side.BadgeURL, Score: side.Score}
}

// sportEventDTO is an event as one viewer may see it: what their shield hides is left out here, so
// every caller has to say whose shield it is (FLD-005).
func sportEventDTO(e sports.Event, isFavorite bool, mine *shield.Shield) api.SportEvent {
	dto := api.SportEvent{
		Id: e.ID, Sport: e.Sport, Name: e.Name, LeagueId: e.LeagueID, League: e.League, LeagueBadgeUrl: e.LeagueBadgeURL,
		Home: sportSideDTO(e.Home), Away: sportSideDTO(e.Away), Day: e.Day, Status: api.SportEventStatus(e.Status),
		Progress: e.Progress, Venue: e.Venue, Round: e.Round, ImageUrl: e.ImageURL, IsFavorite: isFavorite,
	}
	if e.StartsAt != nil {
		t := apitime.From(*e.StartsAt)
		dto.StartsAt = &t
	}
	m := e.Shielded()
	hidesScore, hidesLength := mine.HidesScore(m), mine.HidesLength(m)
	if hidesScore {
		for _, side := range []*api.SportSide{dto.Home, dto.Away} {
			if side != nil {
				side.Score = nil
			}
		}
		dto.Progress = e.PlainClock()
	}
	if hidesLength {
		dto.Progress = nil
	}
	if hidesScore || hidesLength {
		left := true
		dto.Hidden = &left
	}
	return dto
}

// pinnedEventDTO is a signed-in user's event, with whether they starred it (SPT-014). A share
// link's preview uses sportEventDTO, which leaves isPinned out.
func pinnedEventDTO(e sports.Event, isFavorite bool, pinned map[string]bool, mine *shield.Shield) api.SportEvent {
	dto := sportEventDTO(e, isFavorite, mine)
	is := pinned[e.ID]
	dto.IsPinned = &is
	return dto
}

// MARK: Pins (SPT-014)

func (s *Server) ListSportPins(ctx context.Context, _ api.ListSportPinsRequestObject) (api.ListSportPinsResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	pins, err := s.Sports.Pins(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.ListSportPins200JSONResponse{Items: sportPinDTOs(pins)}, nil
}

func (s *Server) PinSportEvent(ctx context.Context, req api.PinSportEventRequestObject) (api.PinSportEventResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	if !isSportsProviderID(req.EventId) {
		return nil, apperr.NotFound()
	}
	// Any id is a provider lookup, on the shared budget (CON-001).
	if err := s.Sports.AllowEvent(userID); err != nil {
		return nil, err
	}
	pin, err := s.Sports.Pin(ctx, req.EventId, userID)
	switch {
	case errors.Is(err, sports.ErrSportsOff):
		return nil, errSportsOff
	case errors.Is(err, sports.ErrUnknownEntity):
		return nil, apperr.NotFound("No such event.")
	case errors.Is(err, sports.ErrTooManyPins):
		return nil, apperr.New(http.StatusConflict, "too_many_pins",
			"You can star up to "+strconv.Itoa(sports.PinLimit)+" matches and cards. Unstar one first.")
	case err != nil:
		return nil, err
	}
	return api.PinSportEvent200JSONResponse(sportPinDTO(pin)), nil
}

func (s *Server) UnpinSportEvent(ctx context.Context, req api.UnpinSportEventRequestObject) (api.UnpinSportEventResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.Sports.Unpin(ctx, req.EventId, userID); err != nil {
		return nil, err
	}
	return api.UnpinSportEvent204Response{}, nil
}

func sportPinDTOs(pins []sports.Pin) []api.SportPin {
	out := make([]api.SportPin, 0, len(pins))
	for _, p := range pins {
		out = append(out, sportPinDTO(p))
	}
	return out
}

func sportPinDTO(p sports.Pin) api.SportPin {
	day, _ := time.Parse(time.DateOnly, p.Day)
	dto := api.SportPin{
		EventId: p.EventID, Name: p.Name, Sport: p.Sport, LeagueId: p.LeagueID, League: p.League,
		HasSides: p.HasSides, Day: openapi_types.Date{Time: day}, CreatedAt: apitime.From(p.CreatedAt),
	}
	if p.StartsAt != nil {
		t := apitime.From(*p.StartsAt)
		dto.StartsAt = &t
	}
	return dto
}

func sportBroadcastDTOs(list []sports.Broadcast) []api.SportBroadcast {
	out := make([]api.SportBroadcast, 0, len(list))
	for _, b := range list {
		out = append(out, api.SportBroadcast{Channel: b.Channel, Country: b.Country, LogoUrl: b.LogoURL})
	}
	return out
}
