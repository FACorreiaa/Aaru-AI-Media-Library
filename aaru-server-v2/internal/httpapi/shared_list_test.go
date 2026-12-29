package httpapi

import (
	"aaru-go-api/internal/catalog"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/imports"
	"aaru-go-api/internal/model"
	"aaru-go-api/internal/telemetry"
	"context"
	"fmt"
	"net/http"
	"strings"
	"testing"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// SHR-003: a public link to a roadmap. It shows a copy of the list's name, steps and titles, never
// anything else of its owner's, and saving it is a capture the person reviews.

type sharedRoadmap struct {
	*captureEnv
	listID, name  string
	first, second string
	missing       string
}

// newSharedRoadmap is a user whose two-step roadmap list holds two books.
func newSharedRoadmap(t *testing.T) *sharedRoadmap {
	t.Helper()
	r := &sharedRoadmap{
		first: "Dune " + uuid.NewString(), second: "Children of Dune " + uuid.NewString(),
		name: "Dune in order " + uuid.NewString()[:8], missing: "Nowhere " + uuid.NewString(),
	}
	m := &captureModel{responses: []model.Response{roadmapReport(r.name,
		[]map[string]any{{"heading": "Start", "note": "The first one."}, {"heading": "After"}},
		map[string]any{"title": r.first, "type": "book", "author": "A", "step": 1, "note": "Read slowly"},
		map[string]any{"title": r.second, "type": "book", "author": "A", "step": 2, "optional": true},
		map[string]any{"title": r.missing, "type": "book", "author": "A", "step": 2},
	)}}
	r.captureEnv = newCaptureEnv(t, m, nil)
	r.captureBook(r.first, "A")
	r.captureBook(r.second, "A")
	r.approvedCapture("the roadmap to read Dune")
	list := r.listNamed(r.name)
	require.NotNil(t, list)
	r.listID = list["id"].(string)
	return r
}

func (r *sharedRoadmap) path() string { return "/v1/lists/" + r.listID + "/share" }

func (r *sharedRoadmap) share() map[string]any {
	r.t.Helper()
	return r.json(http.MethodPut, r.path(), nil)
}

// opened is what a signed-out visitor sees.
func (r *sharedRoadmap) opened(code string) map[string]any {
	r.t.Helper()
	rec := r.send(http.MethodGet, "/v1/shares/"+code, nil, signedOut)
	require.Equal(r.t, http.StatusOK, rec.Code, rec.Body.String())
	return decode[map[string]any](r.t, rec)
}

func (r *sharedRoadmap) code(code string) int {
	return r.send(http.MethodGet, "/v1/shares/"+code, nil, signedOut).Code
}

func TestASharedRoadmapShowsItsStepsAndNothingOfItsOwners(t *testing.T) {
	r := newSharedRoadmap(t)
	assert.Nil(t, r.json(http.MethodGet, r.path(), nil)["link"], "not shared until asked")
	link := r.share()
	code := link["code"].(string)
	assert.Equal(t, "https://aaruapp.com/r/"+code, link["url"])
	assert.Equal(t, true, link["current"])
	assert.InDelta(t, 1, link["leftOut"], 0, "the title Aaru never found")
	assert.InDelta(t, 0, link["unchecked"], 0)

	rec := r.send(http.MethodGet, "/v1/shares/"+code, nil, signedOut)
	require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	for _, private := range []string{`"from"`, `"status"`, `"rating"`, `"entry"`, `"libraryItemId"`, r.user.String(), strings.ToUpper(r.user.String()), r.listID, r.missing, `"missing"`} {
		assert.NotContains(t, rec.Body.String(), private)
	}
	seen := decode[map[string]any](t, rec)
	assert.Equal(t, "list", seen["kind"])
	list := seen["list"].(map[string]any)
	assert.Equal(t, r.name, list["name"])
	steps := list["steps"].([]any)
	require.Len(t, steps, 2)
	start, after := steps[0].(map[string]any), steps[1].(map[string]any)
	assert.Equal(t, "Start", start["heading"])
	assert.Equal(t, "The first one.", start["note"])
	item := start["items"].([]any)[0].(map[string]any)
	assert.Equal(t, r.first, item["title"].(map[string]any)["title"])
	assert.Equal(t, "Read slowly", item["note"])
	assert.Equal(t, true, after["items"].([]any)[0].(map[string]any)["optional"])
}

func TestAnEditStaysPrivateUntilTheLinkIsUpdated(t *testing.T) {
	r := newSharedRoadmap(t)
	code := r.share()["code"].(string)
	renamed := r.name + " revised"
	require.Less(t, r.send(http.MethodPatch, "/v1/lists/"+r.listID, map[string]any{"name": renamed}).Code, 300)

	assert.Equal(t, r.name, r.opened(code)["list"].(map[string]any)["name"])
	link := r.json(http.MethodGet, r.path(), nil)["link"].(map[string]any)
	assert.Equal(t, false, link["current"], "the sheet can offer Update link")

	updated := r.share()
	assert.Equal(t, code, updated["code"], "the address stays")
	assert.Equal(t, true, updated["current"])
	assert.Equal(t, renamed, r.opened(code)["list"].(map[string]any)["name"])
}

func TestStopSharingEndsTheLinkAndANewOneHasANewAddress(t *testing.T) {
	r := newSharedRoadmap(t)
	code := r.share()["code"].(string)
	assert.Equal(t, http.StatusNoContent, r.send(http.MethodDelete, r.path(), nil).Code)
	assert.Equal(t, http.StatusNotFound, r.code(code))
	assert.Nil(t, r.json(http.MethodGet, r.path(), nil)["link"])
	assert.Equal(t, http.StatusNoContent, r.send(http.MethodDelete, r.path(), nil).Code, "stopping twice is fine")
	assert.NotEqual(t, code, r.share()["code"])
	assert.Equal(t, http.StatusNotFound, r.code(code))
}

func TestDeletingTheListOrTheAccountEndsTheLink(t *testing.T) {
	r := newSharedRoadmap(t)
	code := r.share()["code"].(string)
	require.Less(t, r.send(http.MethodDelete, "/v1/lists/"+r.listID, nil).Code, 300)
	assert.Equal(t, http.StatusNotFound, r.code(code))

	other := newSharedRoadmap(t)
	code = other.share()["code"].(string)
	_, err := other.pool.Exec(context.Background(), `DELETE FROM users WHERE id = $1`, other.user)
	require.NoError(t, err)
	assert.Equal(t, http.StatusNotFound, other.code(code))
}

func TestOnlyTheOwnerSharesAList(t *testing.T) {
	r := newSharedRoadmap(t)
	code := r.share()["code"].(string)
	_, stranger := r.signIn()
	for _, method := range []string{http.MethodGet, http.MethodPut, http.MethodDelete} {
		assert.Equal(t, http.StatusNotFound, r.send(method, r.path(), nil, stranger).Code, method)
		assert.Equal(t, http.StatusUnauthorized, r.send(method, r.path(), nil, signedOut).Code, method)
	}
	assert.Equal(t, http.StatusOK, r.code(code), "a stranger's Stop changes nothing")
}

func TestAListWithoutStepsIsNotShared(t *testing.T) {
	r := newSharedRoadmap(t)
	plain := r.json(http.MethodPost, "/v1/lists", map[string]any{"name": "Favourites"})
	rec := r.send(http.MethodPut, "/v1/lists/"+plain["id"].(string)+"/share", nil)
	assert.Equal(t, http.StatusUnprocessableEntity, rec.Code, rec.Body.String())
}

func TestTheWordFilterReadsTheWholeRoadmap(t *testing.T) {
	r := newSharedRoadmap(t)
	_, err := r.pool.Exec(context.Background(),
		`UPDATE list_roadmaps SET roadmap = jsonb_set(roadmap, '{steps,1,heading}', to_jsonb($2::text)) WHERE list_id = $1`,
		uuid.MustParse(r.listID), refusedPhrase())
	require.NoError(t, err)
	rec := r.send(http.MethodPut, r.path(), nil)
	assert.Equal(t, http.StatusUnprocessableEntity, rec.Code)
	assert.Equal(t, "content_not_allowed", captureCode(t, rec))
}

func TestAdultAndUncheckedTitlesAreLeftOut(t *testing.T) {
	r := newSharedRoadmap(t)
	ctx := context.Background()
	mark := func(title string, adult any) {
		_, err := r.pool.Exec(ctx, `UPDATE titles SET adult = $2 WHERE title = $1`, title, adult)
		require.NoError(t, err)
	}
	mark(r.second, nil)
	link := r.share()
	assert.InDelta(t, 1, link["unchecked"], 0, "a title not checked yet is left out, and said")
	assert.InDelta(t, 1, link["leftOut"], 0)
	assert.NotContains(t, fmt.Sprint(r.opened(link["code"].(string))), r.second)

	mark(r.second, false)
	assert.Equal(t, false, r.json(http.MethodGet, r.path(), nil)["link"].(map[string]any)["current"])
	assert.InDelta(t, 0, r.share()["unchecked"], 0)
	assert.Contains(t, fmt.Sprint(r.opened(link["code"].(string))), r.second)

	mark(r.second, true)
	assert.NotContains(t, fmt.Sprint(r.opened(link["code"].(string))), r.second, "marked later: gone from the page at once")

	mark(r.first, true)
	assert.Equal(t, http.StatusUnprocessableEntity, r.send(http.MethodPut, r.path(), nil).Code, "nothing left to show")
}

func TestATitleAddedByHandIsShownLast(t *testing.T) {
	r := newSharedRoadmap(t)
	tmdb := r.captureFilm("Dune the film " + uuid.NewString())
	require.Less(t, r.send(http.MethodPost, "/v1/lists/"+r.listID+"/items", map[string]any{"mediaRef": film(tmdb)}).Code, 300)
	steps := r.opened(r.share()["code"].(string))["list"].(map[string]any)["steps"].([]any)
	require.Len(t, steps, 3)
	assert.Equal(t, "Also on this list", steps[2].(map[string]any)["heading"])
}

func TestSavingASharedRoadmapIsAReviewThatKeepsItsSteps(t *testing.T) {
	r := newSharedRoadmap(t)
	code := r.share()["code"].(string)
	visitorID, visitor := r.signIn()
	plan := "/v1/shares/" + code + "/plan"
	assert.Equal(t, http.StatusUnauthorized, r.send(http.MethodPost, plan, nil, signedOut).Code)

	save := func() (id string, applied map[string]any) {
		rec := r.send(http.MethodPost, plan, nil, visitor)
		require.Equal(t, http.StatusAccepted, rec.Code, rec.Body.String())
		id = decode[map[string]any](t, rec)["id"].(string)
		lists := decode[map[string]any](t, r.send(http.MethodGet, "/v1/lists", nil, visitor))
		assert.NotContains(t, fmt.Sprint(lists), id, "nothing is written before the approval")
		worked, err := r.server.Imports.RunNext(context.Background(), &visitorID)
		require.NoError(t, err)
		require.True(t, worked)
		done := r.send(http.MethodPost, "/v1/imports/"+id+"/apply", nil, visitor)
		require.Equal(t, http.StatusOK, done.Code, done.Body.String())
		return id, decode[map[string]any](t, done)
	}
	saved := func(id string) map[string]any {
		job := decode[map[string]any](t, r.send(http.MethodGet, "/v1/imports/"+id, nil, visitor))
		list, ok := job["listId"].(string)
		require.True(t, ok, "%v", job)
		return decode[map[string]any](t, r.send(http.MethodGet, "/v1/lists/"+list, nil, visitor))
	}

	first, applied := save()
	mine := saved(first)
	assert.Equal(t, r.name, mine["name"])
	steps := mine["roadmap"].(map[string]any)["steps"].([]any)
	require.Len(t, steps, 2)
	start := steps[0].(map[string]any)
	assert.Equal(t, "Start", start["heading"])
	assert.Equal(t, "The first one.", start["note"])
	assert.Equal(t, "Read slowly", start["items"].([]any)[0].(map[string]any)["note"])
	assert.Equal(t, true, steps[1].(map[string]any)["items"].([]any)[0].(map[string]any)["optional"])

	second, _ := save()
	assert.Equal(t, r.name+" (2)", saved(second)["name"], "a second save never doubles the first")

	undo := r.send(http.MethodPost, "/v1/actions/"+applied["actionId"].(string)+"/undo", nil, visitor)
	require.Equal(t, http.StatusOK, undo.Code, undo.Body.String())
	assert.Equal(t, http.StatusNotFound, r.send(http.MethodGet, "/v1/lists/"+mine["id"].(string), nil, visitor).Code)
}

func TestOnlyARoadmapLinkIsPlanned(t *testing.T) {
	e := newSocialEnv(t)
	code := shareArrival(t, e, nil).code
	assert.Equal(t, http.StatusNotFound, e.send(http.MethodPost, "/v1/shares/"+code+"/plan", nil).Code)
	assert.Equal(t, http.StatusNotFound, e.send(http.MethodPost, "/v1/shares/nothere/plan", nil).Code)
	// A list is shared from the list, never by an id in a share target.
	body := map[string]any{"target": map[string]any{"kind": "list", "id": uuid.NewString()}}
	assert.GreaterOrEqual(t, e.send(http.MethodPost, "/v1/shares", body).Code, 400)
}

func TestAFriendSeesWhoSharedTheRoadmap(t *testing.T) {
	r := newSharedRoadmap(t)
	mine := r.claimHandle()
	ana := r.friendlyUser()
	r.befriend(mine, ana)
	code := r.share()["code"].(string)
	seen := decode[map[string]any](t, r.send(http.MethodGet, "/v1/shares/"+code, nil, ana.token))
	assert.Equal(t, mine, seen["from"].(map[string]any)["user"].(map[string]any)["handle"])
}

func TestALongRoadmapIsRefused(t *testing.T) {
	r := newSharedRoadmap(t)
	ctx := context.Background()
	store := catalog.NewStore(r.pool)
	for i := range 100 {
		title := core.Title{ID: uuid.New(), Type: core.MediaBook, Title: fmt.Sprintf("Filler %d", i), IDs: core.ExternalIDs{ISBN: uuid.NewString()}}
		require.NoError(t, store.Insert(ctx, title, nil, nil, nil))
		_, err := r.pool.Exec(ctx, `INSERT INTO list_items (id, list_id, title_id, position) VALUES ($1, $2, $3, $4)`,
			uuid.New(), uuid.MustParse(r.listID), title.ID, 10+i)
		require.NoError(t, err)
	}
	assert.Equal(t, http.StatusUnprocessableEntity, r.send(http.MethodPut, r.path(), nil).Code)
}

func TestASavedRoadmapCountsForItsOwnerAndNeverNamesTheSaver(t *testing.T) {
	sink := &recordingSinkG6{captured: map[uuid.UUID][]capturedG6{}}
	telemetry.Install(sink)
	defer telemetry.Install(nil)
	r := newSharedRoadmap(t)
	plan := "/v1/shares/" + r.share()["code"].(string) + "/plan"
	visitor, token := r.signIn()
	require.Equal(t, http.StatusAccepted, r.send(http.MethodPost, plan, nil).Code)
	require.Equal(t, http.StatusAccepted, r.send(http.MethodPost, plan, nil, token).Code)

	var saved []map[string]string
	for _, e := range sink.events(r.user) {
		if e.event == telemetry.ShareSaved {
			saved = append(saved, e.properties)
		}
	}
	assert.Equal(t, []map[string]string{{"kind": "list", "new_account": "yes"}}, saved, "the owner's own save is not counted")
	for _, e := range sink.events(visitor) {
		assert.NotEqual(t, telemetry.ShareSaved, e.event)
	}
}

// An adult work an import refuses stays in the roadmap as missing text, with no reason kept, so no
// missing title is ever on the public page (CAT-023).
func TestAnAdultTitleTheImportRefusedIsNotNamedInPublic(t *testing.T) {
	name, plain, adult := "Shelf "+uuid.NewString()[:8], "Plain "+uuid.NewString(), "Adult "+uuid.NewString()
	m := &captureModel{responses: []model.Response{roadmapReport(name, []map[string]any{{"heading": "Only"}},
		map[string]any{"title": plain, "type": "book", "author": "A", "step": 1},
		map[string]any{"title": adult, "type": "movie", "year": 2001, "step": 1},
	)}}
	r := &sharedRoadmap{captureEnv: newCaptureEnv(t, m, nil)}
	r.captureBook(plain, "A")
	r.captureFilm(adult)
	r.fake.mu.Lock()
	for i := range r.fake.titles {
		if r.fake.titles[i].Hit.Title == adult {
			r.fake.titles[i].Hit.Adult = true
		}
	}
	r.fake.mu.Unlock()
	// Not approvedCapture: that one reads books only.
	job := r.json(http.MethodPost, "/v1/imports/capture", map[string]any{"text": "the order"})
	r.runImports()
	r.json(http.MethodPost, "/v1/imports/"+job["id"].(string)+"/apply", nil)
	list := r.listNamed(name)
	require.NotNil(t, list)
	r.listID = list["id"].(string)
	require.Contains(t, fmt.Sprint(r.roadmapSteps(list)), adult, "the owner still sees it was not found")
	assert.NotContains(t, fmt.Sprint(r.opened(r.share()["code"].(string))), adult)
}

func TestSavingSharedRoadmapsSpendsTheDailyCaptures(t *testing.T) {
	r := newSharedRoadmap(t)
	plan := "/v1/shares/" + r.share()["code"].(string) + "/plan"
	_, visitor := r.signIn()
	for range imports.CapturesPerDay {
		require.Equal(t, http.StatusAccepted, r.send(http.MethodPost, plan, nil, visitor).Code)
	}
	assert.Equal(t, http.StatusTooManyRequests, r.send(http.MethodPost, plan, nil, visitor).Code)
}

type savedReport struct {
	reporter *uuid.UUID
	reason   string
	note     string
}

// reports are the ones that name this link.
func (r *sharedRoadmap) reports(code string) []savedReport {
	r.t.Helper()
	rows, err := r.pool.Query(context.Background(),
		"SELECT reporter_id, reason, note FROM social_reports WHERE target_user_id = $1 AND note LIKE 'shared-list:' || $2 || '%' ORDER BY created_at", r.user, code)
	require.NoError(r.t, err)
	defer rows.Close()
	var out []savedReport
	for rows.Next() {
		var s savedReport
		require.NoError(r.t, rows.Scan(&s.reporter, &s.reason, &s.note))
		out = append(out, s)
	}
	require.NoError(r.t, rows.Err())
	return out
}

func TestAnyoneCanReportASharedRoadmap(t *testing.T) {
	r := newSharedRoadmap(t)
	code := r.share()["code"].(string)
	path := "/v1/shares/" + code + "/report"
	before := reportCount(t, "spam")

	rec := r.send(http.MethodPost, path, map[string]any{"reason": "spam", "note": "  It sells something.  "}, signedOut)
	require.Equal(t, http.StatusNoContent, rec.Code, rec.Body.String())
	assert.InDelta(t, before+1, reportCount(t, "spam"), 0, "the owner's alert counts it")

	reader, token := r.signIn()
	require.Equal(t, http.StatusNoContent, r.send(http.MethodPost, path, map[string]any{"reason": "other"}, token).Code)

	saved := r.reports(code)
	require.Len(t, saved, 2)
	assert.Equal(t, savedReport{reason: "spam", note: "shared-list:" + code + "\nIt sells something."}, saved[0], "signed out: nothing about who sent it")
	assert.Equal(t, savedReport{reporter: &reader, reason: "other", note: "shared-list:" + code}, saved[1])
	assert.Equal(t, http.StatusOK, r.code(code), "a report takes nothing down by itself")
}

func TestAReportThatIsRefused(t *testing.T) {
	r := newSharedRoadmap(t)
	code := r.share()["code"].(string)
	path := "/v1/shares/" + code + "/report"
	report := func(path string, body map[string]any, token ...string) int {
		return r.send(http.MethodPost, path, body, token...).Code
	}
	assert.Equal(t, http.StatusUnprocessableEntity, report(path, map[string]any{"reason": "spam"}), "your own list")
	assert.Equal(t, http.StatusUnprocessableEntity, report(path, map[string]any{"reason": "spam", "note": strings.Repeat("n", 901)}, signedOut))
	assert.GreaterOrEqual(t, report(path, map[string]any{"reason": "dull"}, signedOut), 400)
	assert.Less(t, report(path, map[string]any{"reason": "dull"}, signedOut), 500)
	assert.Equal(t, http.StatusNotFound, report("/v1/shares/nosuchcode/report", map[string]any{"reason": "spam"}, signedOut))
	assert.Empty(t, r.reports(code))

	// The longest note there is still fits beside the code, whatever it is written in.
	require.Equal(t, http.StatusNoContent, report(path, map[string]any{"reason": "spam", "note": strings.Repeat("é", 900)}, signedOut))
	last := 0
	for range 10 {
		last = report(path, map[string]any{"reason": "spam"}, signedOut)
	}
	assert.Equal(t, http.StatusTooManyRequests, last)
}
