package httpapi

import (
	"aaru-go-api/internal/catalog"
	"aaru-go-api/internal/realtime"
	"net/http"
	"testing"

	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// A veiled message keeps its text on the server for a client that knows to ask for it (FLD-005).

// as is a GET by someone whose client sends these features.
func (e *groupEnv) as(token, features, path string) []map[string]any {
	e.t.Helper()
	headers := map[string]string{"Authorization": "Bearer " + token}
	if features != "" {
		headers["X-Aaru-Features"] = features
	}
	return items(e.t, e.harness.send(http.MethodGet, path, headers, ""))
}

func TestAVeiledMessageComesWithoutItsTextUntilItIsRevealed(t *testing.T) {
	env := newGroupEnv(t)
	tmdb := env.stubShow("Severance", catalog.StatusReturning, 2, 5, false)
	fx := env.setUpKind("title", map[string]any{"type": "show", "ids": map[string]any{"tmdb": tmdb}})
	path := channelPath(fx.group, fx.channel)
	env.watch(tmdb, [][2]int{{1, 1}, {1, 2}, {1, 3}})
	env.watch(tmdb, [][2]int{{1, 1}}, fx.ana.Token)
	before := env.listen(fx.ana.uid)
	after := &frames{hub: env.server.Realtime}
	_, ok := env.server.Realtime.Attach(realtime.Caller{User: fx.ana.uid, Veil: true}, after.sink, nil)
	require.True(t, ok)

	secret := env.post(path, "the ending of episode 3!")["id"].(string)
	env.send(http.MethodPost, path+"/messages", map[string]any{"body": "who's in?", "spoilerFree": true})

	bodies := func(list []map[string]any) []any {
		out := []any{}
		for _, m := range list {
			out = append(out, m["body"])
		}
		return out
	}
	all := []any{"the ending of episode 3!", "who's in?"}
	assert.ElementsMatch(t, all, bodies(env.as(fx.ana.Token, "", path+"/messages")), "an app that does not ask is answered as before")
	withheld := env.as(fx.ana.Token, "shield, veil", path+"/messages")
	assert.ElementsMatch(t, []any{"", "who's in?"}, bodies(withheld))
	for _, m := range withheld {
		if m["id"] == secret {
			assert.Equal(t, true, m["veiled"])
		}
	}
	assert.ElementsMatch(t, all, bodies(env.as(env.bearer, "veil", path+"/messages")), "the author always reads it")

	live := func(f *frames) []any {
		var created []map[string]any
		for _, e := range f.all() {
			if e["type"] == "message.created" {
				created = append(created, e["message"].(map[string]any))
			}
		}
		return bodies(created)
	}
	assert.Equal(t, all, live(before))
	assert.Equal(t, []any{"", "who's in?"}, live(after), "the socket too")

	reveal := path + "/messages/" + secret + "/reveal"
	shown := env.send(http.MethodPost, reveal, nil, fx.ana.Token)
	require.Equal(t, http.StatusOK, shown.Code, shown.Body.String())
	assert.Equal(t, "the ending of episode 3!", decode[map[string]any](t, shown)["body"])
	_, stranger := env.signIn()
	assert.Equal(t, http.StatusNotFound, env.send(http.MethodPost, reveal, nil, stranger).Code)
}

func TestAVeiledPostComesWithoutItsTextUntilItIsRevealed(t *testing.T) {
	env := newGroupEnv(t)
	env.claimHandle()
	ana := env.friend(env.user)
	tmdb := env.stubShow("Severance", catalog.StatusReturning, 2, 5, false)
	env.watch(tmdb, [][2]int{{1, 1}, {1, 2}, {1, 3}})
	posted := env.send(http.MethodPost, "/v1/board/posts", map[string]any{
		"body": "the ending of episode 3!", "rating": 9, "title": map[string]any{"type": "show", "ids": map[string]any{"tmdb": tmdb}},
	})
	require.Equal(t, http.StatusCreated, posted.Code, posted.Body.String())
	id := decode[map[string]any](t, posted)["id"].(string)

	assert.Equal(t, "the ending of episode 3!", env.as(ana.Token, "", "/v1/board")[0]["body"])
	post := env.as(ana.Token, "veil", "/v1/board")[0]
	assert.Equal(t, "", post["body"])
	assert.Equal(t, true, post["veiled"])
	assert.NotNil(t, post["title"], "what it is about still shows")

	shown := env.send(http.MethodPost, "/v1/board/posts/"+id+"/reveal", nil, ana.Token)
	require.Equal(t, http.StatusOK, shown.Code, shown.Body.String())
	assert.Equal(t, "the ending of episode 3!", decode[map[string]any](t, shown)["body"])
	_, stranger := env.signIn()
	assert.Equal(t, http.StatusNotFound, env.send(http.MethodPost, "/v1/board/posts/"+id+"/reveal", nil, stranger).Code)
}
