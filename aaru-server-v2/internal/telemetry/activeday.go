package telemetry

import (
	"sync"
	"time"

	"github.com/google/uuid"
)

// UnknownPlatform is a client that did not say which one it is: a build from before OBS-001.
const UnknownPlatform = "unknown"

// ActiveDays counts the days each account opened Aaru (OBS-001). The zero value is ready to use.
//
// It remembers only the last day it counted per account and platform, in this process. A restart
// may count a day twice, which changes nothing: retention counts accounts, not events.
type ActiveDays struct {
	mu   sync.Mutex
	last map[activeKey]string
}

type activeKey struct {
	user     uuid.UUID
	platform string
}

// Opened counts the account's local day (UTC without a zone) unless it already was. A day before
// the last one counted is not new either, so travelling west does not count one twice.
func (a *ActiveDays) Opened(user uuid.UUID, platform string, zone *time.Location, now time.Time) {
	if zone == nil {
		zone = time.UTC
	}
	day := now.In(zone).Format(time.DateOnly)
	key := activeKey{user, platform}
	a.mu.Lock()
	if a.last[key] >= day {
		a.mu.Unlock()
		return
	}
	if a.last == nil {
		a.last = map[activeKey]string{}
	}
	a.last[key] = day
	a.mu.Unlock()
	Capture(ActiveDay, user, map[string]string{"platform": platform})
}
