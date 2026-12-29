package shares

import (
	"aaru-go-api/internal/apperr"
	"aaru-go-api/internal/capture"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/db"
	"aaru-go-api/internal/db/sqlc"
	"aaru-go-api/internal/library"
	"aaru-go-api/internal/moderation"
	"aaru-go-api/internal/social"
	"aaru-go-api/internal/telemetry"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"reflect"
	"slices"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5/pgconn"
)

// SHR-003: a public link to a roadmap, a list planned in steps. The link shows a copy of the list's
// name, steps and titles, taken when it is made or updated: later edits stay private until then. The
// copy holds the owner's words, so it ends with the list and the account.

const (
	// MaxSharedTitles is the most titles a shared roadmap holds.
	MaxSharedTitles = 100
	// AlsoOnThisList heads the titles added by hand, which no step names.
	AlsoOnThisList = "Also on this list"
	// newAccountAge is how young an account that saves a roadmap is to count as a new one.
	newAccountAge = 24 * time.Hour
)

var errNoSuchList = apperr.NotFound("No such list.")

// roadmapSnapshot is what `shared_lists.snapshot` keeps. Titles are ids: their covers and names are
// the catalog's, read when the link is opened.
type roadmapSnapshot struct {
	Name  string                `json:"name"`
	Steps []library.RoadmapStep `json:"steps"`
}

// ListLink is a list's public link as its owner sees it.
type ListLink struct {
	Code      string
	UpdatedAt time.Time
	// Current: the link shows the list as it is now.
	Current bool
	// LeftOut counts titles of the list as it is now that a public page does not show.
	LeftOut int
}

// SharedRoadmap is a roadmap as its link shows it.
type SharedRoadmap struct {
	Name  string
	Steps []SharedStep
}

// SharedStep is one step of it.
type SharedStep struct {
	Heading, Note string
	Missing       []string
	Items         []SharedItem
}

// SharedItem is one title in its place.
type SharedItem struct {
	Title    core.Title
	Note     string
	Optional bool
	Pair     int
}

// ListURL is a roadmap link's address. Not `/s/`: installed Apple apps claim that path and do not
// know this kind, so a roadmap opens in the browser there.
func (s *Service) ListURL(code string) string { return s.WebBaseURL + "/r/" + code }

// ListLink is the list's link; nil when it is not shared.
func (s *Service) ListLink(ctx context.Context, listID, user uuid.UUID) (*ListLink, error) {
	now, leftOut, err := s.snapshot(ctx, listID, user)
	if err != nil {
		return nil, err
	}
	return s.link(ctx, listID, now, leftOut)
}

func (s *Service) link(ctx context.Context, listID uuid.UUID, now roadmapSnapshot, leftOut int) (*ListLink, error) {
	row, err := s.Q.SharedListByList(ctx, listID)
	if db.IsNoRows(err) {
		return nil, nil // nil: not shared
	}
	if err != nil {
		return nil, fmt.Errorf("list share: %w", err)
	}
	var kept roadmapSnapshot
	if err := json.Unmarshal(row.Snapshot, &kept); err != nil {
		return nil, fmt.Errorf("list share: %w", err)
	}
	// Compared as they are stored, so an empty and an absent list are the same.
	var fresh roadmapSnapshot
	payload, err := json.Marshal(now)
	if err != nil {
		return nil, fmt.Errorf("encode list share: %w", err)
	}
	if err := json.Unmarshal(payload, &fresh); err != nil {
		return nil, fmt.Errorf("list share: %w", err)
	}
	return &ListLink{Code: row.Code, UpdatedAt: row.UpdatedAt, Current: reflect.DeepEqual(kept, fresh), LeftOut: leftOut}, nil
}

// ShareList makes the list's link, or brings the one it has up to date at the same address.
func (s *Service) ShareList(ctx context.Context, listID, user uuid.UUID) (ListLink, error) {
	if !s.createLimiter.Allow(user.String(), s.now()) {
		return ListLink{}, errRateLimited
	}
	snapshot, leftOut, err := s.snapshot(ctx, listID, user)
	if err != nil {
		return ListLink{}, err
	}
	if err := shareable(snapshot, leftOut); err != nil {
		return ListLink{}, err
	}
	payload, err := json.Marshal(snapshot)
	if err != nil {
		return ListLink{}, fmt.Errorf("encode list share: %w", err)
	}
	now := s.now()
	if err := s.Q.SharedListPut(ctx, sqlc.SharedListPutParams{ListID: listID, Snapshot: payload, UpdatedAt: now}); err != nil {
		return ListLink{}, listGone(err)
	}
	for range 3 {
		made, err := s.Q.SharedListLink(ctx, sqlc.SharedListLinkParams{
			Code: social.NewCode(), SenderID: user, ListID: listID, CreatedAt: now,
		})
		if err != nil {
			return ListLink{}, listGone(err)
		}
		link, err := s.link(ctx, listID, snapshot, leftOut)
		if err != nil {
			return ListLink{}, err
		}
		if link == nil {
			continue // the code was taken
		}
		if made > 0 {
			telemetry.Capture(telemetry.ShareCreated, user, map[string]string{"kind": string(KindList)})
		}
		return *link, nil
	}
	return ListLink{}, apperr.New(http.StatusInternalServerError, "internal", "Couldn't make a link. Try again.")
}

// listGone reads a write refused because the list, or its share, was deleted meanwhile as a 404.
func listGone(err error) error {
	var pgErr *pgconn.PgError
	if errors.As(err, &pgErr) && pgErr.Code == "23503" {
		return errNoSuchList
	}
	return fmt.Errorf("share list: %w", err)
}

// StopSharingList ends the list's link. One that is not shared stays so.
func (s *Service) StopSharingList(ctx context.Context, listID, user uuid.UUID) error {
	list, err := s.Library.List(ctx, listID, user)
	if err != nil {
		return err
	}
	if list == nil {
		return errNoSuchList
	}
	if err := s.Q.SharedListDelete(ctx, sqlc.SharedListDeleteParams{ListID: listID, UserID: user}); err != nil {
		return fmt.Errorf("stop sharing list: %w", err)
	}
	return nil
}

// shareable refuses a list with no steps or nothing to show, one past the limit, and words the
// filter does not allow anywhere in it.
func shareable(snapshot roadmapSnapshot, leftOut int) error {
	titles := 0
	for _, step := range snapshot.Steps {
		titles += len(step.Items)
	}
	switch {
	case titles == 0 && leftOut > 0:
		return Invalid("None of these titles can be shown on a public page yet. Try again later.")
	case titles == 0:
		return Invalid("Only a list with steps can be shared.")
	case titles > MaxSharedTitles:
		return Invalid(fmt.Sprintf("A shared list holds at most %d titles.", MaxSharedTitles))
	}
	words := []string{snapshot.Name}
	for _, step := range snapshot.Steps {
		words = append(append(words, step.Heading, step.Note), step.Missing...)
		for _, item := range step.Items {
			words = append(words, item.Note)
		}
	}
	for _, text := range words {
		if err := moderation.Check(moderation.SurfaceSharedList, text); err != nil {
			return err
		}
	}
	return nil
}

// snapshot is the user's list as a link would show it now: titles in the list's own order inside
// each step, those no step names last. Titles their provider marks adult, or was never asked about,
// are left out and counted. A list without steps has none.
func (s *Service) snapshot(ctx context.Context, listID, user uuid.UUID) (roadmapSnapshot, int, error) {
	list, err := s.Library.List(ctx, listID, user)
	if err != nil {
		return roadmapSnapshot{}, 0, err
	}
	if list == nil {
		return roadmapSnapshot{}, 0, errNoSuchList
	}
	out := roadmapSnapshot{Name: list.Name, Steps: []library.RoadmapStep{}}
	roadmap, err := s.Library.ListRoadmap(ctx, list.ID)
	if err != nil || roadmap == nil {
		return out, 0, err
	}
	marks, err := s.Catalog.Store.AdultMarks(ctx, list.TitleIDs)
	if err != nil {
		return roadmapSnapshot{}, 0, err
	}
	position := make(map[uuid.UUID]int, len(list.TitleIDs))
	var shown []uuid.UUID
	for i, id := range list.TitleIDs {
		if adult, known := marks[id]; !known || adult {
			continue
		}
		position[id] = i
		shown = append(shown, id)
	}
	placed := map[uuid.UUID]bool{}
	for _, step := range roadmap.Showing(shown).Steps {
		step.Items = slices.DeleteFunc(step.Items, func(it library.RoadmapItem) bool {
			again := placed[it.TitleID]
			placed[it.TitleID] = true
			return again
		})
		slices.SortStableFunc(step.Items, func(a, b library.RoadmapItem) int { return position[a.TitleID] - position[b.TitleID] })
		if len(step.Items) > 0 || len(step.Missing) > 0 {
			out.Steps = append(out.Steps, step)
		}
	}
	loose := library.RoadmapStep{Heading: AlsoOnThisList}
	for _, id := range shown {
		if !placed[id] {
			loose.Items = append(loose.Items, library.RoadmapItem{TitleID: id})
		}
	}
	if len(loose.Items) > 0 {
		out.Steps = append(out.Steps, loose)
	}
	return out, len(list.TitleIDs) - len(shown), nil
}

// sharedRoadmap is what the list's link shows; nil when it is no longer shared. A title marked adult
// since the copy was made is not shown.
func (s *Service) sharedRoadmap(ctx context.Context, listID uuid.UUID) (*SharedRoadmap, error) {
	raw, err := s.Q.SharedListSnapshot(ctx, listID)
	if db.IsNoRows(err) {
		return nil, nil // nil: not shared
	}
	if err != nil {
		return nil, fmt.Errorf("shared roadmap: %w", err)
	}
	var kept roadmapSnapshot
	if err := json.Unmarshal(raw, &kept); err != nil {
		return nil, fmt.Errorf("shared roadmap: %w", err)
	}
	var ids []uuid.UUID
	for _, step := range kept.Steps {
		for _, item := range step.Items {
			ids = append(ids, item.TitleID)
		}
	}
	titles, err := s.Catalog.Store.Titles(ctx, ids)
	if err != nil {
		return nil, err
	}
	marks, err := s.Catalog.Store.AdultMarks(ctx, ids)
	if err != nil {
		return nil, err
	}
	byID := make(map[uuid.UUID]core.Title, len(titles))
	for _, t := range titles {
		if !marks[t.ID] {
			byID[t.ID] = t
		}
	}
	out := &SharedRoadmap{Name: kept.Name, Steps: []SharedStep{}}
	for _, step := range kept.Steps {
		shown := SharedStep{Heading: step.Heading, Note: step.Note, Missing: step.Missing, Items: []SharedItem{}}
		for _, item := range step.Items {
			if t, ok := byID[item.TitleID]; ok {
				shown.Items = append(shown.Items, SharedItem{Title: t, Note: item.Note, Optional: item.Optional, Pair: item.Pair})
			}
		}
		if len(shown.Items) > 0 || len(shown.Missing) > 0 {
			out.Steps = append(out.Steps, shown)
		}
	}
	return out, nil
}

// PlanRoadmap is a shared roadmap as titles to capture, each in its step, and the name of the list
// they make. What the roadmap could not find has no kind to look for, so it is not copied.
func (s *Service) PlanRoadmap(ctx context.Context, code string) ([]capture.Title, string, *Share, error) {
	share, err := s.Share(ctx, code)
	if err != nil {
		return nil, "", nil, err
	}
	if share == nil || share.Target.Kind != KindList {
		return nil, "", nil, ErrNoSuchShare
	}
	roadmap, err := s.sharedRoadmap(ctx, share.Target.ListID)
	if err != nil {
		return nil, "", nil, err
	}
	if roadmap == nil {
		return nil, "", nil, ErrNoSuchShare
	}
	var titles []capture.Title
	for i, step := range roadmap.Steps {
		for _, item := range step.Items {
			titles = append(titles, capture.Title{
				Type: item.Title.Type, Title: item.Title.Title, Year: item.Title.Year, IDs: item.Title.IDs,
				Place: &capture.Place{
					Step: i + 1, Heading: step.Heading, StepNote: step.Note,
					Note: item.Note, Optional: item.Optional, Pair: item.Pair,
				},
			})
		}
	}
	name := []rune(roadmap.Name)
	return titles, string(name[:min(len(name), capture.MaxListName)]), share, nil
}

// RoadmapSaved counts a saved roadmap for its sender, and whether a new account saved it. The
// sender's own saves are not counted.
func (s *Service) RoadmapSaved(ctx context.Context, share *Share, viewer uuid.UUID) error {
	if share.Sender == nil || *share.Sender == viewer {
		return nil
	}
	since, err := s.Q.ShareViewerSince(ctx, viewer)
	if err != nil {
		return fmt.Errorf("saver's account: %w", err)
	}
	fresh := "no"
	if s.now().Sub(since) < newAccountAge {
		fresh = "yes"
	}
	telemetry.Capture(telemetry.ShareSaved, *share.Sender, map[string]string{"kind": string(KindList), "new_account": fresh})
	return nil
}
