package httpapi

import (
	"aaru-go-api/internal/api"
	"net/http"
	"net/url"
	"strings"
	"testing"

	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// The Muse message, word for word: the same template as LuminaVault's museMessage and the web's
// public connect page (aaru-client src/lib/agents/muse.ts).
func TestMuseMessageIsTheSharedTemplate(t *testing.T) {
	assert.Equal(t,
		`Create a custom connector named Aaru. It is a remote MCP server using streamable HTTP at https://api.aaruapp.com/v1/mcp. `+
			`It needs the header "Authorization: Bearer <key>". Ask me for the key through your secure credential prompt, `+
			`not in this chat. Then list its tools to check that it works.`,
		museMessage("https://api.aaruapp.com/v1/mcp"))
}

func TestMuseSetupNeverCarriesAToken(t *testing.T) {
	base, err := url.Parse("https://api.aaruapp.com")
	require.NoError(t, err)
	setup := museSetup(base)
	assert.Equal(t, api.AgentMCPKindMuse, setup.Kind)
	assert.Equal(t, "Muse", setup.Title)
	assert.Equal(t, api.AgentSetupAuthToken, setup.Auth)
	assert.Equal(t, "https://api.aaruapp.com/v1/mcp", setup.Url)
	require.Len(t, setup.Steps, 1)
	message := setup.Steps[0].Text
	assert.Contains(t, message, "https://api.aaruapp.com/v1/mcp")
	assert.Contains(t, message, "named Aaru")
	assert.Contains(t, message, "secure credential prompt")
	require.NotNil(t, setup.Steps[0].Note)
	assert.Contains(t, *setup.Steps[0].Note, "never into a chat")

	all := setup.Prompt
	for _, s := range setup.Steps {
		all += s.Label + s.Text
		if s.Note != nil {
			all += *s.Note
		}
	}
	assert.NotContains(t, all, "aaru_mcp_", "no token prefix")
	assert.NotContains(t, all, agentSetupPlaceholder, "no placeholder either: the token goes to Muse's prompt")
}

// Muse is setup only: GET answers its steps, and a token can never be made as `muse`.
func TestMuseIsASetupNotATokenKind(t *testing.T) {
	h := newHarness(t)
	_, bearer := h.signIn()
	rec := h.do(http.MethodGet, "/v1/agent/setup/muse", bearer, nil)
	require.Equal(t, http.StatusOK, rec.Code, rec.Body.String())
	setup := decode[api.AgentSetup](t, rec)
	assert.Equal(t, api.AgentMCPKindMuse, setup.Kind)
	assert.True(t, strings.HasPrefix(setup.Steps[0].Text, "Create a custom connector named Aaru."))

	assert.Equal(t, http.StatusBadRequest, h.do(http.MethodPost, "/v1/agent/tokens", bearer, map[string]string{"kind": "muse"}).Code)
	// The key Muse asks for is an `other` token, with the same scopes as any MCP client.
	created := decode[api.AgentTokenCreated](t, h.do(http.MethodPost, "/v1/agent/tokens", bearer, map[string]string{"kind": "other", "name": "Muse"}))
	assert.True(t, strings.HasPrefix(created.Secret, "aaru_mcp_"))
	assert.Equal(t, api.AgentTokenKind("other"), created.Token.Kind)
	assert.NotContains(t, setup.Steps[0].Text, created.Secret)
}
