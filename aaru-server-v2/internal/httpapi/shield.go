package httpapi

import (
	"aaru-go-api/internal/api"
	"aaru-go-api/internal/apiid"
	"aaru-go-api/internal/apitime"
	"aaru-go-api/internal/apperr"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/shield"
	"aaru-go-api/internal/sports"
	"context"
	"errors"
	"net/http"
	"strconv"
	"time"

	"github.com/google/uuid"
)

// GetSpoilerShield is GET /v1/me/spoiler-shield (FLD-005).
func (s *Server) GetSpoilerShield(ctx context.Context, _ api.GetSpoilerShieldRequestObject) (api.GetSpoilerShieldResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.GetSpoilerShield200JSONResponse(spoilerShieldDTO(mine)), nil
}

// SaveSpoilerShield is PUT /v1/me/spoiler-shield: the account's three switches.
func (s *Server) SaveSpoilerShield(ctx context.Context, req api.SaveSpoilerShieldRequestObject) (api.SaveSpoilerShieldResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	settings := shield.Settings{Scores: req.Body.HideScores, Length: req.Body.HideLength, Episodes: req.Body.HideEpisodes}
	if err := s.Shield.Save(ctx, userID, settings, time.Now()); err != nil {
		return nil, err
	}
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return nil, err
	}
	return api.SaveSpoilerShield200JSONResponse(spoilerShieldDTO(mine)), nil
}

// SaveSpoilerShieldOverride sets one show, team or league apart from the switches.
func (s *Server) SaveSpoilerShieldOverride(ctx context.Context, req api.SaveSpoilerShieldOverrideRequestObject) (api.SaveSpoilerShieldOverrideResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	kind := shield.Kind(req.Kind)
	name, err := s.spoilerName(ctx, userID, kind, req.Ref)
	if err != nil {
		return nil, err
	}
	o := shield.Override{Kind: kind, Ref: req.Ref, Name: name, Hide: req.Body.Hide}
	err = s.Shield.SetApart(ctx, userID, o, time.Now())
	if errors.Is(err, shield.ErrTooManyOverrides) {
		return nil, apperr.New(http.StatusConflict, "too_many_overrides",
			"You can set up to "+strconv.Itoa(shield.OverrideLimit)+" shows, teams and leagues apart. Put one back first.")
	}
	if err != nil {
		return nil, err
	}
	return api.SaveSpoilerShieldOverride200JSONResponse(spoilerOverrideDTO(o)), nil
}

// DeleteSpoilerShieldOverride puts it back under the switches.
func (s *Server) DeleteSpoilerShieldOverride(ctx context.Context, req api.DeleteSpoilerShieldOverrideRequestObject) (api.DeleteSpoilerShieldOverrideResponseObject, error) {
	userID, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.Shield.Forget(ctx, userID, shield.Kind(req.Kind), req.Ref); err != nil {
		return nil, err
	}
	return api.DeleteSpoilerShieldOverride204Response{}, nil
}

// spoilerName is the name of what is being set apart, as the server knows it, never the client's.
func (s *Server) spoilerName(ctx context.Context, userID uuid.UUID, kind shield.Kind, ref string) (string, error) {
	if kind == shield.KindShow {
		id, err := uuid.Parse(ref)
		if err != nil {
			return "", apperr.NotFound()
		}
		title, err := s.Catalog.Store.Title(ctx, id)
		if err != nil {
			return "", err
		}
		if title == nil || title.Type != core.MediaShow {
			return "", apperr.NotFound("No such show.")
		}
		return title.Title, nil
	}
	if !kind.Valid() || !isSportsProviderID(ref) {
		return "", apperr.NotFound()
	}
	// Any id is a provider lookup, on the shared budget (CON-001).
	if err := s.Sports.AllowEvent(userID); err != nil {
		return "", err
	}
	entity, err := s.Sports.Entity(ctx, sports.EntityKind(kind), ref)
	switch {
	case errors.Is(err, sports.ErrSportsOff):
		return "", errSportsOff
	case errors.Is(err, sports.ErrUnknownEntity):
		return "", apperr.NotFound("No such team or league.")
	case err != nil:
		return "", err
	}
	return entity.Name, nil
}

func spoilerShieldDTO(mine *shield.Shield) api.SpoilerShield {
	out := api.SpoilerShield{Overrides: []api.SpoilerShieldOverride{}}
	if mine == nil {
		return out
	}
	out.HideScores, out.HideLength, out.HideEpisodes = mine.Settings.Scores, mine.Settings.Length, mine.Settings.Episodes
	for _, o := range mine.Overrides {
		out.Overrides = append(out.Overrides, spoilerOverrideDTO(o))
	}
	return out
}

func spoilerOverrideDTO(o shield.Override) api.SpoilerShieldOverride {
	return api.SpoilerShieldOverride{Kind: api.SpoilerShieldKind(o.Kind), Ref: o.Ref, Name: o.Name, Hide: o.Hide}
}

// spoilerShieldExport is the shield in the account's export, with everything revealed.
func (s *Server) spoilerShieldExport(ctx context.Context, userID uuid.UUID) (api.SpoilerShieldExport, error) {
	mine, err := s.Shield.For(ctx, userID)
	if err != nil {
		return api.SpoilerShieldExport{}, err
	}
	reveals, err := s.Shield.Reveals(ctx, userID)
	if err != nil {
		return api.SpoilerShieldExport{}, err
	}
	out := api.SpoilerShieldExport{Shield: spoilerShieldDTO(mine), Reveals: make([]api.SpoilerReveal, 0, len(reveals))}
	for _, r := range reveals {
		dto := api.SpoilerReveal{SportEventId: r.EventID, RevealedAt: apitime.From(r.RevealedAt)}
		if e := r.Episode; e != nil {
			id := apiid.From(e.Title)
			dto.TitleId, dto.Season, dto.Episode = &id, &e.Key.Season, &e.Key.Episode
		}
		out.Reveals = append(out.Reveals, dto)
	}
	return out, nil
}
