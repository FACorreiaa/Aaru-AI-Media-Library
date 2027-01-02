package sports

import (
	"regexp"
	"strconv"
	"strings"
)

// SPT-009 · a fight card's results, fight by fight, read from the provider's free-text result.
// TheSportsDB has no feed for fights: a card (UFC, MMA, boxing) is one event, and its result is
// text someone fills in as the card goes or after it, a table with one tab-separated line a fight:
//
//	Main card (Paramount+ / CBS)
//	Weight class 	Method 	Round 	Time 	Notes
//	Lightweight 	Diego Lopes 	def. 	Charles Oliveira (c) 	KO (punches) 	1 	0:58
//
// Lines in any other shape (the summary above the table, headers) are skipped; a fight not yet
// fought ("vs." with no result) is not a result.

// BoutOutcome is how a fight ended.
type BoutOutcome string

// The three outcomes.
const (
	BoutWin       BoutOutcome = "win"
	BoutDraw      BoutOutcome = "draw"
	BoutNoContest BoutOutcome = "no_contest"
)

// Bout is one fight's result on a card.
type Bout struct {
	// Segment is the part of the card it was on: "Main card", "Preliminary card".
	Segment     *string
	WeightClass *string
	// Winner is the winner; with a draw or no contest, the first named.
	Winner  string
	Loser   string
	Outcome BoutOutcome
	Method  *string
	Round   *int
	Time    *string
}

// WithoutLength is the result alone: the round and the time say how long the fight was (FLD-005).
func (b Bout) WithoutLength() Bout {
	b.Round, b.Time = nil, nil
	return b
}

// Key tells two results of the same card apart: an alert is sent once per key.
func (b Bout) Key() string {
	return strings.ToLower(b.Winner + "|" + b.Loser)
}

// Involves is whether the fighter fought in it, by name: a card names its fighters only as text.
func (b Bout) Involves(name string) bool {
	n := foldName(name)
	return n != "" && (foldName(b.Winner) == n || foldName(b.Loser) == n)
}

var (
	titleMark    = regexp.MustCompile(`\s*\((?:c|ic|uc)\)\s*$`)
	clockPattern = regexp.MustCompile(`^\d{1,2}:\d{2}$`)
	segmentHead  = regexp.MustCompile(`(?i)^((?:early\s+)?(?:main|preliminary|prelim)\s+card)\b`)
)

func foldName(s string) string {
	return strings.Join(strings.Fields(strings.ToLower(titleMark.ReplaceAllString(s, ""))), " ")
}

// Bouts reads a card's results from the provider's text, in card order; none for a match or a
// card nothing is posted for yet.
func Bouts(result *string) []Bout {
	out := []Bout{}
	if result == nil {
		return out
	}
	var segment *string
	for _, line := range strings.Split(strings.ReplaceAll(*result, "\r", ""), "\n") {
		if !strings.Contains(line, "\t") {
			if m := segmentHead.FindStringSubmatch(strings.TrimSpace(line)); m != nil {
				name := strings.ToUpper(m[1][:1]) + strings.ToLower(m[1][1:])
				segment = &name
			}
			continue
		}
		fields := []string{}
		for _, f := range strings.Split(line, "\t") {
			if f = strings.TrimSpace(f); f != "" {
				fields = append(fields, f)
			}
		}
		if bout, ok := boutOf(fields); ok {
			bout.Segment = segment
			out = append(out, bout)
		}
	}
	return out
}

func boutOf(fields []string) (Bout, bool) {
	verb := -1
	for i, f := range fields {
		switch strings.ToLower(f) {
		case "def.", "def", "vs.", "vs", "drew", "drew with":
			verb = i
		}
		if verb >= 0 {
			break
		}
	}
	if verb < 1 || verb+1 >= len(fields) {
		return Bout{}, false
	}
	bout := Bout{
		Winner: titleMark.ReplaceAllString(fields[verb-1], ""),
		Loser:  titleMark.ReplaceAllString(fields[verb+1], ""),
	}
	if verb >= 2 {
		weight := strings.Join(fields[:verb-1], " ")
		bout.WeightClass = &weight
	}
	rest := fields[verb+2:]
	if len(rest) > 0 {
		method := rest[0]
		bout.Method = &method
		rest = rest[1:]
	}
	if len(rest) > 0 {
		if round, err := strconv.Atoi(rest[0]); err == nil && round > 0 && round < 20 {
			bout.Round = &round
			rest = rest[1:]
		}
	}
	if len(rest) > 0 && clockPattern.MatchString(rest[0]) {
		clock := rest[0]
		bout.Time = &clock
	}
	method := ""
	if bout.Method != nil {
		method = strings.ToLower(*bout.Method)
	}
	switch verb := strings.ToLower(fields[verb]); {
	case strings.Contains(method, "no contest"):
		bout.Outcome = BoutNoContest
	case strings.Contains(method, "draw") || strings.HasPrefix(verb, "drew"):
		bout.Outcome = BoutDraw
	case strings.HasPrefix(verb, "def"):
		bout.Outcome = BoutWin
	default:
		// "vs." with no draw or no contest: not fought yet, or not posted.
		return Bout{}, false
	}
	if bout.Winner == "" || bout.Loser == "" {
		return Bout{}, false
	}
	return bout, true
}

// Line is the bout as one alert line: "Lopes def. Oliveira · KO (punches) R1 0:58".
func (b Bout) Line() string {
	var line string
	switch b.Outcome {
	case BoutDraw:
		line = b.Winner + " and " + b.Loser + " drew"
	case BoutNoContest:
		line = b.Winner + " vs. " + b.Loser + ": no contest"
	default:
		line = b.Winner + " def. " + b.Loser
	}
	detail := []string{}
	if b.Method != nil && b.Outcome == BoutWin {
		detail = append(detail, *b.Method)
	}
	if b.Round != nil {
		detail = append(detail, "R"+strconv.Itoa(*b.Round))
	}
	if b.Time != nil {
		detail = append(detail, *b.Time)
	}
	if len(detail) > 0 {
		line += " · " + strings.Join(detail, " ")
	}
	return line
}
