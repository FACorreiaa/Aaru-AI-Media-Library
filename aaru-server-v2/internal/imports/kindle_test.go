package imports

import (
	"aaru-go-api/internal/core"
	"strings"
	"testing"

	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// fzKindle is a My Clippings.txt as a Kindle writes it (BOOK-004): a byte-order mark, Windows line
// ends, a current and an older type line, a note, a bookmark-only book, the same book twice, a
// personal document with no author, and an article clip.
const fzKindle = "\uFEFFLeviathan Wakes (The Expanse Book 1) (Corey, James S. A.)\r\n" +
	"- Your Highlight on page 12 | Location 170-172 | Added on Sunday, 5 June 2016 14:12:20\r\n" +
	"\r\n" +
	"The highlighted text stays on the Kindle.\r\n" +
	"==========\r\n" +
	"Leviathan Wakes (The Expanse Book 1) (Corey, James S. A.)\r\n" +
	"- Your Note on page 13 | Location 180 | Added on Sunday, 5 June 2016 14:15:02\r\n" +
	"\r\n" +
	"A private note.\r\n" +
	"==========\r\n" +
	"Dune (Dune Chronicles, #1) (Frank Herbert)\r\n" +
	"- Highlight Loc. 170-72 | Added on Monday, January 2, 2012, 08:10 PM\r\n" +
	"\r\n" +
	"Fear is the mind-killer.\r\n" +
	"==========\r\n" +
	"The Left Hand of Darkness (Ursula K. Le Guin)\r\n" +
	"- Your Bookmark on Location 300 | Added on Tuesday, 3 March 2020 09:00:00\r\n" +
	"\r\n" +
	"==========\r\n" +
	"meeting-notes.pdf\r\n" +
	"- Your Highlight on page 1 | Added on Tuesday, 3 March 2020 09:00:00\r\n" +
	"\r\n" +
	"Agenda.\r\n" +
	"==========\r\n" +
	"Good Omens (Pratchett, Terry; Gaiman, Neil)\r\n" +
	"- Your Highlight on page 5 | Location 70 | Added on Tuesday, 3 March 2020 09:00:00\r\n" +
	"\r\n" +
	"Text.\r\n" +
	"==========\r\n"

func TestKindleClippingsAreItsHighlightedBooks(t *testing.T) {
	rows, err := ParseKindleClippings(fzKindle)
	require.NoError(t, err)
	require.Len(t, rows, 3)

	titles := make([]string, len(rows))
	for i, row := range rows {
		titles[i] = row.Title + " · " + *row.Author
		assert.Equal(t, core.MediaBook, row.Type)
		require.NotNil(t, row.Status)
		assert.Equal(t, core.StatusInProgress, *row.Status)
		assert.Nil(t, row.Notes, "a highlight or a note never becomes a note")
		assert.Nil(t, row.Year)
		assert.Empty(t, row.Lists)
	}
	assert.Equal(t, []string{
		"Leviathan Wakes · James S. A. Corey",
		"Dune · Frank Herbert",
		"Good Omens · Terry Pratchett",
	}, titles)
}

func TestKindleClippingsKeepNoHighlightedText(t *testing.T) {
	rows, err := ParseKindleClippings(fzKindle)
	require.NoError(t, err)
	for _, row := range rows {
		for _, field := range []string{row.Title, *row.Author, *row.SourceKey} {
			assert.NotContains(t, field, "mind-killer")
			assert.NotContains(t, field, "private note")
		}
	}
}

func TestKindleBookOf(t *testing.T) {
	for line, want := range map[string][2]string{
		"1984 (George Orwell)": {"1984", "George Orwell"},
		"Nineteen Eighty-Four (Penguin Modern Classics) (Orwell, George)":    {"Nineteen Eighty-Four", "George Orwell"},
		"The Name of the Wind (The Kingkiller Chronicle) (Patrick Rothfuss)": {"The Name of the Wind", "Patrick Rothfuss"},
		"Gödel, Escher, Bach (Douglas R. Hofstadter)":                        {"Gödel, Escher, Bach", "Douglas R. Hofstadter"},
		"Piranesi (Susanna Clarke)":                                          {"Piranesi", "Susanna Clarke"},
		"Le Petit Prince (Saint-Exupéry, Antoine de)":                        {"Le Petit Prince", "Antoine de Saint-Exupéry"},
		"Notes (from underground) (Fyodor Dostoevsky)":                       {"Notes (from underground)", "Fyodor Dostoevsky"},
	} {
		title, author, ok := KindleBookOf(line)
		require.True(t, ok, line)
		assert.Equal(t, want, [2]string{title, author}, line)
	}
	for _, line := range []string{"meeting-notes.pdf", "(Frank Herbert)", "Dune ()", "Dune (Frank Herbert"} {
		_, _, ok := KindleBookOf(line)
		assert.False(t, ok, line)
	}
}

func TestKindleClippingsDetected(t *testing.T) {
	source, err := DetectFormat(fzKindle)
	require.NoError(t, err)
	assert.Equal(t, core.SourceKindleClippings, source)

	for _, text := range []string{
		"Title,Date\nRoma,1/5/19\n",
		"Name,Year,Watched\n==========\n",
		"A list of shows\n==========\n",
	} {
		source, err := DetectFormat(text)
		require.NoError(t, err, text)
		assert.NotEqual(t, core.SourceKindleClippings, source, text)
	}
}

func TestKindleClippingsInAnotherLanguageSayWhy(t *testing.T) {
	german := "Der Prozess (Kafka, Franz)\n" +
		"- Ihre Markierung auf Seite 3 | Position 40-41 | Hinzugefügt am Montag, 2. Januar 2012 20:10:00\n\n" +
		"Jemand musste Josef K. verleumdet haben.\n==========\n"
	_, err := ParseKindleClippings(german)
	require.True(t, isFormatError(err))
	assert.Contains(t, err.Error(), "English")
}

func TestKindleClippingsOfBookmarksOnlyHaveNoRows(t *testing.T) {
	rows, err := ParseKindleClippings("Dune (Frank Herbert)\n- Your Bookmark on Location 3 | Added on Monday\n\n==========\n")
	require.NoError(t, err)
	assert.Empty(t, rows)
}

func TestKindleClippingsUploadedAsAnotherFileAreRefused(t *testing.T) {
	_, err := ParseKindleClippings(strings.Repeat("Title,Date\n", 3))
	require.True(t, isFormatError(err))
}
