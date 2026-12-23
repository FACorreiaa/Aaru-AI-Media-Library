package telemetry

import (
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

type activeDaySink struct {
	mu     sync.Mutex
	counts map[uuid.UUID][]string
}

func (s *activeDaySink) Capture(event Event, user uuid.UUID, properties map[string]string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if event == ActiveDay {
		s.counts[user] = append(s.counts[user], properties["platform"])
	}
}

func TestAnActiveDayCountsOncePerAccountPlatformAndLocalDay(t *testing.T) {
	sink := &activeDaySink{counts: map[uuid.UUID][]string{}}
	Install(sink)
	defer Install(nil)
	tokyo, err := time.LoadLocation("Asia/Tokyo")
	require.NoError(t, err)
	var days ActiveDays
	one, two := uuid.New(), uuid.New()
	evening := time.Date(2026, 12, 23, 14, 30, 0, 0, time.UTC) // 23:30 in Tokyo

	days.Opened(one, "ios", tokyo, evening)
	days.Opened(one, "ios", tokyo, evening.Add(10*time.Minute))
	assert.Equal(t, []string{"ios"}, sink.counts[one], "the same day counts once")

	days.Opened(one, "ios", tokyo, evening.Add(time.Hour))
	assert.Equal(t, []string{"ios", "ios"}, sink.counts[one], "past local midnight is a new day")

	days.Opened(one, "ios", nil, evening.Add(time.Hour))
	assert.Len(t, sink.counts[one], 2, "a zone still on the day before is not a new day")

	days.Opened(one, "web", tokyo, evening)
	assert.Equal(t, []string{"ios", "ios", "web"}, sink.counts[one], "each platform has its own")

	days.Opened(two, UnknownPlatform, nil, evening)
	assert.Equal(t, []string{"unknown"}, sink.counts[two])
}

func TestAnActiveDayCountsOnceWhenOpensRace(t *testing.T) {
	sink := &activeDaySink{counts: map[uuid.UUID][]string{}}
	Install(sink)
	defer Install(nil)
	var days ActiveDays
	user, now := uuid.New(), time.Now()
	var wg sync.WaitGroup
	for range 20 {
		wg.Go(func() { days.Opened(user, "mac", time.UTC, now) })
	}
	wg.Wait()
	assert.Equal(t, []string{"mac"}, sink.counts[user])
}
