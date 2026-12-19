package httpapi

import (
	"aaru-go-api/internal/api"
	"aaru-go-api/internal/apiid"
	"aaru-go-api/internal/apperr"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/library"
	"context"
	"time"
)

// Rewatch and reread run handlers (/v1/library/items/{id}/runs*).

// StartLibraryRun is POST /v1/library/items/{id}/runs.
func (s *Server) StartLibraryRun(ctx context.Context, req api.StartLibraryRunRequestObject) (api.StartLibraryRunResponseObject, error) {
	if req.Body == nil {
		return nil, apperr.BadRequest()
	}
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	logMode := req.Body.Mode != nil && *req.Body.Mode == api.StartLibraryRunRequestModeLog
	var startedAt, finishedAt *time.Time
	if req.Body.StartedAt != nil {
		t := req.Body.StartedAt.Time
		startedAt = &t
	}
	if req.Body.FinishedAt != nil {
		t := req.Body.FinishedAt.Time
		finishedAt = &t
	}
	write, err := s.Library.StartRun(ctx, req.Id.ID(), user, library.StartRunRequest{
		Log: logMode, StartedAt: startedAt, FinishedAt: finishedAt, Notes: req.Body.Notes,
	}, library.UserCaller)
	if err != nil {
		return nil, err
	}
	dto, err := LibraryEntryWithWatchedDTO(ctx, s.Library.Store, write.Entry)
	if err != nil {
		return nil, err
	}
	resp := api.StartLibraryRun200JSONResponse{Body: dto}
	if write.Action != nil {
		resp.Headers.AaruAction = apiid.Ptr(write.Action.ID)
	}
	return resp, nil
}

// UpdateLibraryRun is PATCH /v1/library/items/{id}/runs/{runId}.
func (s *Server) UpdateLibraryRun(ctx context.Context, req api.UpdateLibraryRunRequestObject) (api.UpdateLibraryRunResponseObject, error) {
	if req.Body == nil {
		return nil, apperr.BadRequest()
	}
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	p := library.RunPatch{
		Finished: req.Body.Finished, BookPage: req.Body.BookPage, BookPercent: req.Body.BookPercent,
		MangaChapter: req.Body.MangaChapter, MangaVolume: req.Body.MangaVolume, Notes: req.Body.Notes,
		Clear: map[library.RunClearable]bool{},
	}
	if req.Body.FinishedAt != nil {
		t := req.Body.FinishedAt.Time
		p.FinishedAt = &t
	}
	if req.Body.Clear != nil {
		for _, c := range *req.Body.Clear {
			switch k := library.RunClearable(c); k {
			case library.RunClearNotes, library.RunClearBookProgress, library.RunClearMangaProgress:
				p.Clear[k] = true
			}
		}
	}
	write, err := s.Library.PatchRun(ctx, req.Id.ID(), req.RunId.ID(), user, p, library.UserCaller)
	if err != nil {
		return nil, err
	}
	dto, err := LibraryEntryWithWatchedDTO(ctx, s.Library.Store, write.Entry)
	if err != nil {
		return nil, err
	}
	resp := api.UpdateLibraryRun200JSONResponse{Body: dto}
	if write.Action != nil {
		resp.Headers.AaruAction = apiid.Ptr(write.Action.ID)
	}
	return resp, nil
}

// DeleteLibraryRun is DELETE /v1/library/items/{id}/runs/{runId}.
func (s *Server) DeleteLibraryRun(ctx context.Context, req api.DeleteLibraryRunRequestObject) (api.DeleteLibraryRunResponseObject, error) {
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	write, err := s.Library.DeleteRun(ctx, req.Id.ID(), req.RunId.ID(), user, library.UserCaller)
	if err != nil {
		return nil, err
	}
	dto, err := LibraryEntryWithWatchedDTO(ctx, s.Library.Store, write.Entry)
	if err != nil {
		return nil, err
	}
	resp := api.DeleteLibraryRun200JSONResponse{Body: dto}
	if write.Action != nil {
		resp.Headers.AaruAction = apiid.Ptr(write.Action.ID)
	}
	return resp, nil
}

// SetRunEpisodeWatched is PUT /v1/library/items/{id}/runs/{runId}/episodes/{season}/{episode}.
func (s *Server) SetRunEpisodeWatched(ctx context.Context, req api.SetRunEpisodeWatchedRequestObject) (api.SetRunEpisodeWatchedResponseObject, error) {
	if req.Body == nil {
		return nil, apperr.BadRequest()
	}
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	key, err := core.NewEpisodeKey(req.Season, req.Episode)
	if err != nil {
		return nil, err
	}
	write, err := s.Library.SetRunEpisode(ctx, req.Id.ID(), req.RunId.ID(), user, key, req.Body.Watched, library.UserCaller)
	if err != nil {
		return nil, err
	}
	dto, err := LibraryEntryWithWatchedDTO(ctx, s.Library.Store, write.Entry)
	if err != nil {
		return nil, err
	}
	resp := api.SetRunEpisodeWatched200JSONResponse{Body: dto}
	id := write.Action.ID
	resp.Headers.AaruAction = apiid.Ptr(id)
	return resp, nil
}

// MarkRunSeasonWatched is POST /v1/library/items/{id}/runs/{runId}/seasons/{season}/watched.
func (s *Server) MarkRunSeasonWatched(ctx context.Context, req api.MarkRunSeasonWatchedRequestObject) (api.MarkRunSeasonWatchedResponseObject, error) {
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	write, err := s.Library.MarkRunSeasonWatched(ctx, req.Id.ID(), req.RunId.ID(), user, req.Season, library.UserCaller)
	if err != nil {
		return nil, err
	}
	dto, err := LibraryEntryWithWatchedDTO(ctx, s.Library.Store, write.Entry)
	if err != nil {
		return nil, err
	}
	resp := api.MarkRunSeasonWatched200JSONResponse{Body: dto}
	id := write.Action.ID
	resp.Headers.AaruAction = apiid.Ptr(id)
	return resp, nil
}

// MarkRunShowWatched is POST /v1/library/items/{id}/runs/{runId}/watched.
func (s *Server) MarkRunShowWatched(ctx context.Context, req api.MarkRunShowWatchedRequestObject) (api.MarkRunShowWatchedResponseObject, error) {
	user, err := currentUser(ctx)
	if err != nil {
		return nil, err
	}
	result, err := s.Library.MarkRunShowWatched(ctx, req.Id.ID(), req.RunId.ID(), user, library.UserCaller)
	if err != nil {
		return nil, err
	}
	dto, err := LibraryEntryWithWatchedDTO(ctx, s.Library.Store, result.Entry)
	if err != nil {
		return nil, err
	}
	out := api.ShowWatched{Entry: dto, Episodes: result.Episodes}
	if result.Action != nil {
		a := ActionDTO(*result.Action)
		out.Action = &a
	}
	return api.MarkRunShowWatched200JSONResponse(out), nil
}
