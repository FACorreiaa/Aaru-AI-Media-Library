package middleware

import (
	"aaru-go-api/internal/reqctx"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/labstack/echo/v5"
	"github.com/stretchr/testify/assert"
)

func TestAClientNamesWhatItCanShow(t *testing.T) {
	for header, want := range map[string][2]bool{
		"": {false, false}, "shield": {true, false}, " Veil , shield,later": {true, true}, "shielded": {false, false},
		"shield," + strings.Repeat("a", 200): {false, false},
	} {
		var got [2]bool
		e := echo.New()
		e.Use(ClientFeatures())
		e.GET("/", func(c *echo.Context) error {
			ctx := c.Request().Context()
			got = [2]bool{reqctx.Supports(ctx, reqctx.FeatureShield), reqctx.Supports(ctx, reqctx.FeatureVeil)}
			return c.NoContent(http.StatusNoContent)
		})
		req := httptest.NewRequest(http.MethodGet, "/", nil)
		req.Header.Set("X-Aaru-Features", header)
		e.ServeHTTP(httptest.NewRecorder(), req)
		assert.Equal(t, want, got, header)
	}
}
