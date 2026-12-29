package middleware

import (
	"testing"

	"github.com/stretchr/testify/assert"
)

// InviteTests.publicPaths: only a bare invite code is public.
func TestOnlyABareInviteCodeIsPublic(t *testing.T) {
	assert.True(t, IsPublic("/v1/invites/abc123"))
	assert.False(t, IsPublic("/v1/invites/"))
	assert.False(t, IsPublic("/v1/invites/abc/redeem"))
	assert.False(t, IsPublic("/v1/social/invites"))
	assert.True(t, IsPublic("/v1/health"))
}

// ShareTests.publicPath: only a share's preview path is public.
func TestOnlyAShareCodesPreviewPathIsPublic(t *testing.T) {
	assert.True(t, IsPublic("/v1/shares/abc"))
	assert.False(t, IsPublic("/v1/shares/"))
	assert.False(t, IsPublic("/v1/shares"))
	assert.False(t, IsPublic("/v1/shares/abc/x"))
	assert.True(t, IsPublic("/v1/invites/abc"), "invites stay public")
}

// A shared roadmap's page is public, so reporting it is too (SHR-003), and nothing beside it.
func TestReportingAShareIsPublicAndSavingItIsNot(t *testing.T) {
	assert.True(t, IsPublic("/v1/shares/abc/report"))
	assert.False(t, IsPublic("/v1/shares/abc/plan"))
	assert.False(t, IsPublic("/v1/shares//report"))
	assert.False(t, IsPublic("/v1/shares/abc/x/report"))
	assert.False(t, IsPublic("/v1/shares/abc/report/x"))
	assert.False(t, IsPublic("/v1/invites/abc/report"))
	assert.False(t, IsPublic("/v1/social/reports"))
}
