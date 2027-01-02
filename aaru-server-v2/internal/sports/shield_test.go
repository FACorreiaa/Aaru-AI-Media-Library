package sports

import (
	"testing"

	"github.com/stretchr/testify/assert"
)

func TestOnlyAClockEveryMatchGoesThroughIsPlain(t *testing.T) {
	for clock, plain := range map[string]bool{
		"0": true, "67": true, "90": true, "45'": true, " HT ": true, "2h": true, "Q4": true, "P3": true,
		"91": false, "105": false, "90+4": false, "ET": false, "AET": false, "PEN": false, "OT": false, "IN10": false, "2-1": false, "": false, "-1": false,
	} {
		got := Event{Progress: &clock}.PlainClock()
		assert.Equal(t, plain, got != nil, clock)
	}
	assert.Nil(t, Event{}.PlainClock())
}

func TestWhenAnEventHasBegun(t *testing.T) {
	one, fights := 1, "Main card\r\nLightweight \tA \tdef. \tB \tKO \t1 \t0:58\r\n"
	for name, c := range map[string]struct {
		event Event
		want  bool
	}{
		"scheduled":                        {Event{Status: StatusScheduled}, false},
		"live":                             {Event{Status: StatusLive}, true},
		"finished":                         {Event{Status: StatusFinished}, true},
		"scheduled, with a score":          {Event{Status: StatusScheduled, Home: &Side{}, Away: &Side{Score: &one}}, true},
		"a card with a fight posted early": {Event{Status: StatusScheduled, Result: &fights}, true},
	} {
		assert.Equal(t, c.want, c.event.Shielded().Begun, name)
	}
}
