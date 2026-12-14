package sports

import (
	"testing"
)

// UFC 335's result as TheSportsDB posted it (2026-12-12), cut to a few fights of each kind.
const ufc335 = "Diego Lopes captured the BMF championship with a stunning 58-second knockout of Charles Oliveira in the main event.\r\n\r\n" +
	"Main card (Paramount+ / CBS)\r\n" +
	"Weight class \t\t\t\tMethod \tRound \tTime \tNotes\r\n" +
	"Lightweight \tDiego Lopes \tdef. \tCharles Oliveira (c) \tKO (punches) \t1 \t0:58 \t\r\n" +
	"Flyweight \tBrandon Moreno \tdef. \tCharles Johnson \tDecision (unanimous) (29–28, 29–28, 29–28) \t3 \t5:00 \t\r\n" +
	"Preliminary card (Paramount+ / CBS)\r\n" +
	"Lightweight \tChase Hooper \tvs. \tChris Padilla \tNo Contest (accidental knee to the groin) \t2 \t1:28 \t\r\n" +
	"Early preliminary card (Paramount+ / Pluto TV)\r\n" +
	"Women's Bantamweight \tMichelle Montague \tdef. \tJacqueline Cavalcanti \tTechnical Submission (kimura) \t2 \t2:20 \t\r\n" +
	"Featherweight \tJohn Yannis \tvs. \tMalcolm Wellmaker \tDraw (majority) \t3 \t5:00\r\n" +
	"Bantamweight \tCody Haddon \tvs. \tChris Gutiérrez \t\t\t"

func TestBoutsReadsACard(t *testing.T) {
	text := ufc335
	bouts := Bouts(&text)
	if len(bouts) != 5 {
		t.Fatalf("got %d bouts, want 5 (the unfought one skipped): %+v", len(bouts), bouts)
	}
	first := bouts[0]
	if first.Winner != "Diego Lopes" || first.Loser != "Charles Oliveira" || first.Outcome != BoutWin {
		t.Fatalf("first bout = %+v", first)
	}
	if first.Segment == nil || *first.Segment != "Main card" || first.WeightClass == nil || *first.WeightClass != "Lightweight" {
		t.Fatalf("first bout's segment and weight = %v %v", first.Segment, first.WeightClass)
	}
	if first.Round == nil || *first.Round != 1 || first.Time == nil || *first.Time != "0:58" {
		t.Fatalf("first bout's round and time = %v %v", first.Round, first.Time)
	}
	if got := first.Line(); got != "Diego Lopes def. Charles Oliveira · KO (punches) R1 0:58" {
		t.Fatalf("line = %q", got)
	}
	if bouts[2].Outcome != BoutNoContest || *bouts[2].Segment != "Preliminary card" {
		t.Fatalf("no contest = %+v", bouts[2])
	}
	if bouts[3].Segment == nil || *bouts[3].Segment != "Early preliminary card" {
		t.Fatalf("early prelims segment = %v", bouts[3].Segment)
	}
	if bouts[4].Outcome != BoutDraw || bouts[4].Line() != "John Yannis and Malcolm Wellmaker drew · R3 5:00" {
		t.Fatalf("draw = %+v %q", bouts[4], bouts[4].Line())
	}
}

func TestBoutsOfNothing(t *testing.T) {
	if got := Bouts(nil); len(got) != 0 {
		t.Fatalf("nil result gave %v", got)
	}
	prose := "Arsenal won 2–1 with a late goal."
	if got := Bouts(&prose); len(got) != 0 {
		t.Fatalf("prose gave %v", got)
	}
}

func TestBoutInvolvesByFoldedName(t *testing.T) {
	b := Bout{Winner: "Diego Lopes", Loser: "Charles Oliveira"}
	if !b.Involves("charles  oliveira (c)") || b.Involves("Charles") || b.Involves("") {
		t.Fatal("Involves should match the whole folded name only")
	}
}
