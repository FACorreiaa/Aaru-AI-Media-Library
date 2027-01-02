package push

import (
	"aaru-go-api/internal/db/sqlc"
	"aaru-go-api/internal/shield"
	"aaru-go-api/internal/testdb"
	"context"
	"crypto/rand"
	"encoding/hex"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// fakeSender records what would have gone to Apple or a browser; some tokens are "dead".
type fakeSender struct {
	mu   sync.Mutex
	dead map[string]bool
	apns []struct {
		m Message
		d Device
	}
	web []struct {
		m Message
		s WebSubscription
	}
}

func (f *fakeSender) Send(_ context.Context, m Message, d Device) (Outcome, error) {
	if f.dead[d.Token] {
		return DeadToken, nil
	}
	f.mu.Lock()
	defer f.mu.Unlock()
	f.apns = append(f.apns, struct {
		m Message
		d Device
	}{m, d})
	return Sent, nil
}

type fakeWeb struct{ fakeSender }

func (f *fakeWeb) PublicKey() string { return "BPublicKeyForTests_abcdefghijklmnop" }

func (f *fakeWeb) Send(_ context.Context, m Message, s WebSubscription) (Outcome, error) {
	if f.dead[s.Endpoint] {
		return DeadToken, nil
	}
	f.mu.Lock()
	defer f.mu.Unlock()
	f.web = append(f.web, struct {
		m Message
		s WebSubscription
	}{m, s})
	return Sent, nil
}

func deviceToken() string {
	b := make([]byte, 32)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}

type airingEnv struct {
	pool    *pgxpool.Pool
	q       *sqlc.Queries
	user    uuid.UUID
	title   uuid.UUID
	item    uuid.UUID
	optIn   time.Time
	svc     *Service
	ctx     context.Context
	testing *testing.T
}

// newAiringEnv is a user watching a show, with episodes airing at the given offsets from now.
func newAiringEnv(t *testing.T, name string, airs ...time.Duration) *airingEnv {
	t.Helper()
	pool := testdb.New(t)
	ctx := context.Background()
	e := &airingEnv{pool: pool, q: sqlc.New(pool), user: uuid.New(), title: uuid.New(), item: uuid.New(), optIn: time.Now(), ctx: ctx, testing: t}
	e.svc = &Service{Q: e.q}
	exec := func(sql string, args ...any) {
		_, err := pool.Exec(ctx, sql, args...)
		require.NoError(t, err)
	}
	exec(`INSERT INTO users (id) VALUES ($1)`, e.user)
	exec(`INSERT INTO titles (id, type, title) VALUES ($1, 'show', $2)`, e.title, name)
	for i, offset := range airs {
		exec(`INSERT INTO show_episodes (id, title_id, season, episode, name, airs_at) VALUES ($1, $2, 1, $3, $4, $5)`,
			uuid.New(), e.title, i+1, "Episode "+string(rune('1'+i)), e.optIn.Add(offset))
	}
	exec(`INSERT INTO library_items (id, user_id, title_id, status, added_at, updated_at) VALUES ($1, $2, $3, 'in_progress', now(), now())`,
		e.item, e.user, e.title)
	return e
}

func (e *airingEnv) watched(episode int) {
	_, err := e.pool.Exec(e.ctx, `INSERT INTO episode_progress (id, library_item_id, season, episode) VALUES ($1, $2, 1, $3)`,
		uuid.New(), e.item, episode)
	require.NoError(e.testing, err)
}

func TestAiringAnnouncedOnce(t *testing.T) {
	hour := time.Hour
	e := newAiringEnv(t, "Severance", -24*hour, hour, hour, 5*hour)
	e.watched(3)
	live, dead := deviceToken(), deviceToken()
	require.NoError(t, e.svc.RegisterDevice(e.ctx, e.user, live, Production, "com.fernandocorreia.aaru.beta"))
	require.NoError(t, e.svc.RegisterDevice(e.ctx, e.user, dead, Sandbox, "com.fernandocorreia.aaru.beta"))
	require.NoError(t, e.svc.SaveNotificationSettings(e.ctx, e.user, Settings{Airing: true}, e.optIn))

	sender := &fakeSender{dead: map[string]bool{dead: true}}
	n := &AiringNotifier{Q: e.q, APNs: sender, Now: func() time.Time { return e.optIn.Add(2 * hour) }}
	_, err := n.RunOnce(e.ctx)
	require.NoError(t, err)
	_, err = n.RunOnce(e.ctx)
	require.NoError(t, err)

	require.Len(t, sender.apns, 1, "episode 2 only, and only once")
	got := sender.apns[0]
	assert.Equal(t, "Severance", got.m.Title)
	assert.Equal(t, "S1 E2 · “Episode 2” is out", got.m.Body)
	assert.Equal(t, strings.ToUpper(e.item.String()), got.m.Payload["libraryItemId"], "a tap opens the library item")
	assert.Equal(t, strings.ToUpper(e.title.String()), got.m.Payload["titleId"])
	assert.Equal(t, live, got.d.Token)
	devices, err := e.svc.Devices(e.ctx, e.user)
	require.NoError(t, err)
	assert.Equal(t, []Device{{Token: live, Environment: Production, Topic: "com.fernandocorreia.aaru.beta"}}, devices, "dead token forgotten")
}

func TestAiringNotSentWithoutOptIn(t *testing.T) {
	e := newAiringEnv(t, "Quiet Show", -time.Minute)
	require.NoError(t, e.svc.RegisterDevice(e.ctx, e.user, deviceToken(), Production, "com.fernandocorreia.aaru"))
	sender := &fakeSender{}
	sent, err := (&AiringNotifier{Q: e.q, APNs: sender}).RunOnce(e.ctx)
	require.NoError(t, err)
	assert.Zero(t, sent)
	assert.Empty(t, sender.apns)
}

func TestAiringReachesABrowserOnlyUser(t *testing.T) {
	e := newAiringEnv(t, "Pluribus", time.Minute)
	require.NoError(t, e.svc.SaveNotificationSettings(e.ctx, e.user, Settings{Airing: true}, e.optIn))
	live, dead := "https://fcm.googleapis.com/fcm/send/"+uuid.NewString(), "https://fcm.googleapis.com/fcm/send/"+uuid.NewString()
	for _, endpoint := range []string{live, dead} {
		require.NoError(t, e.q.SaveWebPushSubscription(e.ctx, sqlc.SaveWebPushSubscriptionParams{
			Endpoint: endpoint, UserID: e.user, P256dh: "p", Auth: "a", VapidKeyID: "k",
		}))
	}
	web := &fakeWeb{fakeSender{dead: map[string]bool{dead: true}}}
	n := &AiringNotifier{Q: e.q, Web: web, Now: func() time.Time { return e.optIn.Add(time.Hour) }}
	sent, err := n.RunOnce(e.ctx)
	require.NoError(t, err)
	assert.Equal(t, 1, sent)
	require.Len(t, web.web, 1)
	assert.Equal(t, live, web.web[0].s.Endpoint)
	assert.Equal(t, strings.ToUpper(e.item.String()), web.web[0].m.Payload["libraryItemId"])
	subs, err := e.svc.WebSubscriptions(e.ctx, e.user)
	require.NoError(t, err)
	require.Len(t, subs, 1)
	assert.Equal(t, live, subs[0].Endpoint)
}

// An episode with a date alone is kept as midnight UTC of it, which is still the evening before in
// New York: its alert waits for 9 in the morning there. An exact time is out everywhere at once.
func TestAiringWaitsForTheMorningWestOfUTC(t *testing.T) {
	const dated, exact = "S1 E1 · “Episode 1” is out", "S1 E2 · “Episode 2” is out"
	evening := time.Date(2026, 12, 25, 3, 0, 0, 0, time.UTC) // 22:00 on the 24th in New York.
	for _, tc := range []struct {
		name         string
		zone         *string
		first, later []string
	}{
		{"New York", ptr("America/New_York"), []string{exact}, []string{exact, dated}},
		{"UTC", ptr("UTC"), []string{dated, exact}, []string{dated, exact}},
		{"Tokyo", ptr("Asia/Tokyo"), []string{dated, exact}, []string{dated, exact}},
		{"no zone known", nil, []string{dated, exact}, []string{dated, exact}},
		{"a zone nobody knows", ptr("Mars/Olympus"), []string{dated, exact}, []string{dated, exact}},
	} {
		t.Run(tc.name, func(t *testing.T) {
			e := newAiringEnv(t, "Severance", 0, 0)
			_, err := e.pool.Exec(e.ctx, `UPDATE show_episodes SET airs_at_exact = episode = 2,
				airs_at = CASE episode WHEN 1 THEN timestamptz '2026-12-25 00:00Z' ELSE timestamptz '2026-12-25 02:00Z' END`)
			require.NoError(t, err)
			_, err = e.pool.Exec(e.ctx, `INSERT INTO user_progress (user_id, time_zone) VALUES ($1, $2)
				ON CONFLICT (user_id) DO UPDATE SET time_zone = EXCLUDED.time_zone`, e.user, tc.zone)
			require.NoError(t, err)
			require.NoError(t, e.svc.RegisterDevice(e.ctx, e.user, deviceToken(), Production, "com.fernandocorreia.aaru"))
			require.NoError(t, e.svc.SaveNotificationSettings(e.ctx, e.user, Settings{Airing: true}, evening.Add(-72*time.Hour)))

			sender := &fakeSender{}
			bodies := func(now time.Time) []string {
				_, err := (&AiringNotifier{Q: e.q, APNs: sender, Now: func() time.Time { return now }}).RunOnce(e.ctx)
				require.NoError(t, err)
				out := []string{}
				for _, sent := range sender.apns {
					out = append(out, sent.m.Body)
				}
				return out
			}
			assert.Equal(t, tc.first, bodies(evening))
			assert.Equal(t, tc.first, bodies(evening.Add(2*time.Hour)), "midnight in New York")
			assert.Equal(t, tc.first, bodies(evening.Add(11*time.Hour-time.Minute)), "a minute before 9 in New York")
			assert.Equal(t, tc.later, bodies(evening.Add(11*time.Hour)))
		})
	}
}

// Only the date whose morning has not come waits: one from the day before still goes out.
func TestAiringSendsYesterdaysDateWhileTodaysWaits(t *testing.T) {
	e := newAiringEnv(t, "Severance", 0, 0)
	_, err := e.pool.Exec(e.ctx, `UPDATE show_episodes SET airs_at = timestamptz '2026-12-24 00:00Z' + episode * interval '1 day'`)
	require.NoError(t, err)
	_, err = e.pool.Exec(e.ctx, `INSERT INTO user_progress (user_id, time_zone) VALUES ($1, 'America/New_York')
		ON CONFLICT (user_id) DO UPDATE SET time_zone = EXCLUDED.time_zone`, e.user)
	require.NoError(t, err)
	now := time.Date(2026, 12, 26, 1, 0, 0, 0, time.UTC) // 20:00 on the 25th in New York.
	require.NoError(t, e.svc.RegisterDevice(e.ctx, e.user, deviceToken(), Production, "com.fernandocorreia.aaru"))
	require.NoError(t, e.svc.SaveNotificationSettings(e.ctx, e.user, Settings{Airing: true}, now.Add(-72*time.Hour)))

	sender := &fakeSender{}
	_, err = (&AiringNotifier{Q: e.q, APNs: sender, Now: func() time.Time { return now }}).RunOnce(e.ctx)
	require.NoError(t, err)
	require.Len(t, sender.apns, 1)
	assert.Equal(t, "S1 E1 · “Episode 1” is out", sender.apns[0].m.Body)
}

func TestZonesWaiting(t *testing.T) {
	zones := []string{"America/New_York", "Atlantic/Azores", "Etc/GMT+12", "UTC", "Europe/Lisbon", "Asia/Tokyo", "", "Local", "Mars/Olympus"}
	for _, tc := range []struct {
		now  string
		want []string
	}{
		{"2026-12-25T03:00:00Z", []string{"America/New_York", "Atlantic/Azores", "Etc/GMT+12"}},
		{"2026-12-25T10:00:00Z", []string{"America/New_York", "Etc/GMT+12"}},
		{"2026-12-25T14:00:00Z", []string{"Etc/GMT+12"}},
		{"2026-12-25T21:00:00Z", []string{}},
		// In summer time the Azores are on UTC, and 9 in New York is an hour earlier in UTC.
		{"2026-07-10T03:00:00Z", []string{"America/New_York", "Etc/GMT+12"}},
		{"2026-07-10T13:00:00Z", []string{"Etc/GMT+12"}},
	} {
		now, err := time.Parse(time.RFC3339, tc.now)
		require.NoError(t, err)
		assert.Equal(t, tc.want, zonesWaiting(zones, now), tc.now)
	}
}

func ptr[T any](v T) *T { return &v }

func TestAHiddenEpisodeIsAnnouncedWithoutItsName(t *testing.T) {
	e := newAiringEnv(t, "Severance", time.Hour)
	require.NoError(t, e.svc.RegisterDevice(e.ctx, e.user, deviceToken(), Production, "com.fernandocorreia.aaru"))
	require.NoError(t, e.svc.SaveNotificationSettings(e.ctx, e.user, Settings{Airing: true}, e.optIn))
	require.NoError(t, (&shield.Store{Q: e.q}).Save(e.ctx, e.user, shield.Settings{Episodes: true}, e.optIn))
	sender := &fakeSender{}
	_, err := (&AiringNotifier{Q: e.q, APNs: sender, Now: func() time.Time { return e.optIn.Add(2 * time.Hour) }}).RunOnce(e.ctx)
	require.NoError(t, err)
	require.Len(t, sender.apns, 1)
	assert.Equal(t, "S1 E1 is out", sender.apns[0].m.Body)
}
