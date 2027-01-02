package httpapi

import (
	"aaru-go-api/internal/api"
	"net/http"
	"net/url"
	"slices"
	"strconv"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// TestNoGetTellsWhatIsHidden asks every GET in openapi.yaml as a user with the shield on and looks
// for a made-up score, clock, table, winner and episode in the answers (FLD-005). A route added
// later is asked too, without anyone remembering to.
func TestNoGetTellsWhatIsHidden(t *testing.T) {
	e, show := shieldedShow(t, withSportsAt(shieldedDay()))
	e.followShieldedDay(e.bearer)
	id := show.String()
	var item string
	require.NoError(t, e.pool.QueryRow(t.Context(), `SELECT id::text FROM library_items WHERE user_id = $1`, e.user).Scan(&item))
	list := e.json(http.MethodPost, "/v1/lists", map[string]any{"name": "Star Wars"})["id"].(string)
	added := e.send(http.MethodPost, "/v1/lists/"+list+"/items", map[string]any{"mediaRef": map[string]any{"titleId": id, "type": "show"}})
	require.Equal(t, http.StatusOK, added.Code, added.Body.String())
	match := e.json(http.MethodPost, "/v1/shares", map[string]any{"target": map[string]any{"kind": "sport_event", "id": "502"}})["code"].(string)
	shared := e.json(http.MethodPost, "/v1/shares", map[string]any{"target": map[string]any{"kind": "title", "ref": map[string]any{"titleId": id, "type": "show"}}})["code"].(string)

	// What goes in a path's braces: each row of it is asked. Anything else is an id nobody has.
	known := map[string][]map[string]string{
		"/v1/titles/":        {{"id": id}},
		"/v1/library/items/": {{"id": item}},
		"/v1/lists/":         {{"id": list}},
		"/v1/shares/":        {{"code": match}, {"code": shared}},
		"/v1/sports/events/": {{"id": "501"}, {"id": "502"}, {"id": "503"}},
		"/v1/sports/leagues": {{"id": "4328"}},
		"/v1/sports/entit":   {{"kind": "team", "id": "133604"}, {"kind": "league", "id": "4328"}, {"kind": "league", "id": "4443"}},
	}
	now := time.Now().UTC()
	query := url.Values{
		"from": {now.Add(-30 * day).Format(time.RFC3339)}, "to": {now.Add(10 * day).Format(time.RFC3339)},
		"date": {"2026-10-24"}, "q": {"andor"}, "type": {"show"}, "kind": {"show"}, "season": {"fall"}, "year": {"2026"},
		"region": {"PT"}, "by": {"artist"},
	}
	secrets := []string{
		`"score":` + strconv.Itoa(liveScore), `"score":` + strconv.Itoa(finalScore), `"points":` + strconv.Itoa(tablePoints),
		`"progress":"67"`, "Zed Winnerson",
	}
	for episode := 2; episode <= 5; episode++ {
		n := strconv.Itoa(episode)
		secrets = append(secrets, "Twist "+n, "Ending "+n, "frame-"+n)
	}

	spec, err := api.GetSwagger()
	require.NoError(t, err)
	// walk asks every route, and says which secrets were told by which.
	walk := func() (told map[string][]string, answered int) {
		told = map[string][]string{}
		for path, entry := range spec.Paths.Map() {
			if entry.Get == nil {
				continue
			}
			params := []map[string]string{{}}
			for prefix, rows := range known {
				if strings.HasPrefix(path, prefix) {
					params = rows
				}
			}
			asked := url.Values{}
			for _, p := range slices.Concat(entry.Parameters, entry.Get.Parameters) {
				if p.Value.In == "query" && p.Value.Required {
					require.Contains(t, query, p.Value.Name, "%s needs a value for it here", path)
					asked[p.Value.Name] = query[p.Value.Name]
				}
			}
			for _, row := range params {
				at := path
				for name, value := range row {
					at = strings.ReplaceAll(at, "{"+name+"}", value)
				}
				for strings.Contains(at, "{") {
					open, end := strings.Index(at, "{"), strings.Index(at, "}")
					at = at[:open] + uuid.NewString() + at[end+1:]
				}
				rec := e.send(http.MethodGet, at+"?"+asked.Encode(), nil)
				if rec.Code == http.StatusOK {
					answered++
				}
				for _, secret := range secrets {
					if strings.Contains(rec.Body.String(), secret) {
						told[secret] = append(told[secret], at)
					}
				}
			}
		}
		return told, answered
	}

	e.sportAnswers(e.bearer) // once nothing is still being fetched
	told, answered := walk()
	for _, secret := range secrets {
		assert.NotEmpty(t, told[secret], "no route tells %q with the shield off, so finding none with it on says nothing", secret)
	}
	assert.Greater(t, answered, 50)

	e.shieldOn(e.bearer, true, true, true)
	hidden, still := walk()
	assert.Empty(t, hidden)
	assert.Equal(t, answered, still, "hiding something breaks no route")
}
