package imports

import (
	"aaru-go-api/internal/core"
	"regexp"
	"strings"
)

// BOOK-004 (owner, 2026-12-19): a Kindle's `My Clippings.txt`, copied off the device over USB
// (`documents/My Clippings.txt`). Kindle has no API and Amazon no export Aaru can read, but every
// highlight, note and bookmark lands in this one file, each as a block:
//
//	Leviathan Wakes (The Expanse Book 1) (Corey, James S. A.)
//	- Your Highlight on page 12 | Location 170-172 | Added on Sunday, 5 June 2016 14:12:20
//
//	The highlighted text…
//	==========
//
// A book someone highlighted or wrote a note in is a book they were reading, so each one becomes
// one `in_progress` row matched by title and author (BOOK-001's rule; the file has no ISBN and no
// year). The highlighted text and notes are never read into a row, stored or sent anywhere.
// Bookmarks alone say nothing and are skipped, as are documents with no author (a PDF sent to the
// Kindle). The second line is in the Kindle's language; English is read for now.

// kindleSeparator ends every clipping.
const kindleSeparator = "=========="

// kindleKind is the clipping's type, from its second line.
type kindleKind int

const (
	kindleUnknown kindleKind = iota
	kindleHighlight
	kindleNote
	kindleBookmark
)

// kindleKindPattern reads the English type: "- Your Highlight on page 12 | …" on current Kindles,
// "- Highlight Loc. 170-72 | …" on older ones, "- Your Clip This Article …" for an article.
var kindleKindPattern = regexp.MustCompile(`^-\s*(?:Your\s+)?(Highlight|Note|Bookmark|Clip)\b`)

// kindleSeriesPattern is a bracket that places a book in a series or names an edition:
// "(The Expanse Book 1)", "(Dune Chronicles, #1)", "(Penguin Classics)", "(Kindle Edition)".
var kindleSeriesPattern = regexp.MustCompile(`(?i)\b(book|vol\.?|volume|series|edition|classics|trilogy|saga|cycle|chronicles?)\b|#\s*\d|\d`)

// IsKindleClippings reports whether text reads as a `My Clippings.txt`: blocks closed by the
// separator line, the first one with a "- …" second line.
func IsKindleClippings(text string) bool {
	head := charPrefix(text, 64*1024)
	blocks := kindleBlocks(head)
	if len(blocks) == 0 || !strings.Contains(head, kindleSeparator) {
		return false
	}
	lines := blocks[0]
	return len(lines) >= 2 && strings.HasPrefix(lines[1], "- ")
}

// ParseKindleClippings reads a `My Clippings.txt` into one row per highlighted book.
func ParseKindleClippings(text string) ([]Row, error) {
	blocks := kindleBlocks(text)
	if len(blocks) == 0 {
		return nil, formatError("This does not look like a Kindle's My Clippings.txt.")
	}
	var rows []Row
	seen := map[string]bool{}
	read := 0
	for _, lines := range blocks {
		if len(lines) < 2 {
			continue
		}
		kind := kindleKindOf(lines[1])
		if kind == kindleUnknown {
			continue
		}
		read++
		if kind == kindleBookmark {
			continue
		}
		title, author, ok := KindleBookOf(lines[0])
		if !ok {
			continue
		}
		key := core.NormalizeTitle(title) + "|" + core.NormalizeTitle(author)
		if seen[key] {
			continue
		}
		seen[key] = true
		status := core.StatusInProgress
		rows = append(rows, Row{
			SourceKey: ptr("kindle:" + title + " · " + author), Type: core.MediaBook, Title: title,
			Author: ptr(author), Status: &status, Lists: []string{},
		})
	}
	if read == 0 {
		return nil, formatError("Aaru reads a My Clippings.txt from a Kindle set to English for now, " +
			"and this one is in another language.")
	}
	return rows, nil
}

// kindleBlocks splits the file at its separators into each clipping's non-empty lines (the
// blank line before the text is dropped with it). A byte-order mark and Windows line ends go.
func kindleBlocks(text string) [][]string {
	text = strings.ReplaceAll(strings.TrimPrefix(text, "\uFEFF"), "\r\n", "\n")
	var blocks [][]string
	var lines []string
	for line := range strings.SplitSeq(text, "\n") {
		line = strings.TrimSpace(strings.TrimPrefix(line, "\uFEFF"))
		if line == kindleSeparator {
			if len(lines) > 0 {
				blocks = append(blocks, lines)
			}
			lines = nil
			continue
		}
		if line != "" {
			lines = append(lines, line)
		}
	}
	return blocks
}

func kindleKindOf(line string) kindleKind {
	m := kindleKindPattern.FindStringSubmatch(line)
	if m == nil {
		return kindleUnknown
	}
	switch m[1] {
	case "Highlight", "Clip":
		return kindleHighlight
	case "Note":
		return kindleNote
	}
	return kindleBookmark
}

// KindleBookOf is a clipping's first line as a book: the title, and the author in the last
// bracket. "Corey, James S. A." reads "James S. A. Corey"; of several authors ("A; B") the first
// is kept. A series or edition bracket left on the title goes. No author bracket is no book.
func KindleBookOf(line string) (title, author string, ok bool) {
	rest, last, found := cutLastBracket(line)
	if !found {
		return "", "", false
	}
	author = kindleAuthor(last)
	for {
		before, bracket, more := cutLastBracket(rest)
		if !more || !kindleSeriesPattern.MatchString(bracket) {
			break
		}
		rest = before
	}
	title = strings.TrimSpace(rest)
	if title == "" || author == "" {
		return "", "", false
	}
	return title, author, true
}

// cutLastBracket splits "Title (Inner (x))" at its closing bracket's match: "Title", "Inner (x)".
func cutLastBracket(s string) (before, inner string, found bool) {
	s = strings.TrimSpace(s)
	if !strings.HasSuffix(s, ")") {
		return s, "", false
	}
	depth := 0
	for i := len(s) - 1; i >= 0; i-- {
		switch s[i] {
		case ')':
			depth++
		case '(':
			depth--
			if depth == 0 {
				return strings.TrimSpace(s[:i]), strings.TrimSpace(s[i+1 : len(s)-1]), true
			}
		}
	}
	return s, "", false
}

func kindleAuthor(raw string) string {
	first, _, _ := strings.Cut(raw, ";")
	first = strings.TrimSpace(first)
	if last, given, ok := strings.Cut(first, ","); ok && !strings.Contains(given, ",") {
		last, given = strings.TrimSpace(last), strings.TrimSpace(given)
		if last != "" && given != "" {
			return given + " " + last
		}
	}
	return first
}
