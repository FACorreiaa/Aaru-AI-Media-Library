package httpapi

import (
	"aaru-go-api/internal/api"
	"aaru-go-api/internal/apitime"
	"aaru-go-api/internal/apperr"
	"aaru-go-api/internal/imports"
	"aaru-go-api/internal/reqctx"
	"aaru-go-api/internal/shares"
	"aaru-go-api/internal/social"
	"context"

	"github.com/google/uuid"
)

// SHR-003: a roadmap's public link.

// GetListShare is GET /v1/lists/{id}/share: the list's link, when it has one.
func (s *Server) GetListShare(ctx context.Context, req api.GetListShareRequestObject) (api.GetListShareResponseObject, error) {
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	link, err := s.Shares.ListLink(ctx, req.Id.ID(), user)
	if err != nil {
		return nil, err
	}
	out := api.ListShareState{}
	if link != nil {
		dto := s.listShareDTO(*link)
		out.Link = &dto
	}
	return api.GetListShare200JSONResponse(out), nil
}

// ShareList is PUT /v1/lists/{id}/share: make the link, or bring it up to date.
func (s *Server) ShareList(ctx context.Context, req api.ShareListRequestObject) (api.ShareListResponseObject, error) {
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	link, err := s.Shares.ShareList(ctx, req.Id.ID(), user)
	if err != nil {
		return nil, err
	}
	return api.ShareList200JSONResponse(s.listShareDTO(link)), nil
}

// StopSharingList is DELETE /v1/lists/{id}/share.
func (s *Server) StopSharingList(ctx context.Context, req api.StopSharingListRequestObject) (api.StopSharingListResponseObject, error) {
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.Shares.StopSharingList(ctx, req.Id.ID(), user); err != nil {
		return nil, err
	}
	return api.StopSharingList204Response{}, nil
}

// PlanSharedRoadmap is POST /v1/shares/{code}/plan: the roadmap as a capture the person reviews, by
// exact ids and in its steps. Nothing is written until they approve it.
func (s *Server) PlanSharedRoadmap(ctx context.Context, req api.PlanSharedRoadmapRequestObject) (api.PlanSharedRoadmapResponseObject, error) {
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	titles, name, share, err := s.Shares.PlanRoadmap(ctx, req.Code)
	if err != nil {
		return nil, err
	}
	if len(titles) == 0 {
		return nil, apperr.Validation("code", "This list has no titles to add.")
	}
	job, err := s.Imports.CreateCapture(ctx, user, imports.CaptureRequest{Titles: titles, ListName: name})
	if err != nil {
		return nil, err
	}
	// Counting never fails the save.
	if err := s.Shares.RoadmapSaved(ctx, share, user); err != nil {
		s.Log.Warn("Saved roadmap not counted", "error", err.Error())
	}
	return api.PlanSharedRoadmap202JSONResponse(ImportJobDTO(job)), nil
}

// ReportSharedRoadmap is POST /v1/shares/{code}/report. Public, as the page it reports is.
func (s *Server) ReportSharedRoadmap(ctx context.Context, req api.ReportSharedRoadmapRequestObject) (api.ReportSharedRoadmapResponseObject, error) {
	if req.Body == nil {
		return nil, apperr.BadRequest()
	}
	var viewer *uuid.UUID
	if id, ok := reqctx.UserID(ctx); ok {
		viewer = &id
	}
	reason := social.ReportReason(req.Body.Reason)
	if err := s.Shares.ReportRoadmap(ctx, req.Code, reason, req.Body.Note, viewer, reqctx.ClientAddress(ctx)); err != nil {
		return nil, err
	}
	return api.ReportSharedRoadmap204Response{}, nil
}

func (s *Server) listShareDTO(link shares.ListLink) api.ListShare {
	return api.ListShare{
		Code: link.Code, Url: s.Shares.ListURL(link.Code), UpdatedAt: apitime.From(link.UpdatedAt),
		Current: link.Current, LeftOut: link.Never, Unchecked: link.Unchecked,
	}
}

func sharedRoadmapDTO(r shares.SharedRoadmap) *api.SharedRoadmap {
	steps := make([]api.SharedRoadmapStep, 0, len(r.Steps))
	for _, s := range r.Steps {
		items := make([]api.SharedRoadmapItem, 0, len(s.Items))
		for _, it := range s.Items {
			items = append(items, api.SharedRoadmapItem{
				Title: TitleSummaryDTO(it.Title), Note: nonEmpty(it.Note), Optional: trueOrNil(it.Optional), Pair: positiveOrNil(it.Pair),
			})
		}
		steps = append(steps, api.SharedRoadmapStep{Heading: s.Heading, Note: nonEmpty(s.Note), Items: items})
	}
	return &api.SharedRoadmap{Name: r.Name, Steps: steps}
}
