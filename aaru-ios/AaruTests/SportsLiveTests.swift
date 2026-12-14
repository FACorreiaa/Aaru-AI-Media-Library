import Foundation
import Testing
@testable import Aaru

/// SPT-006…009 on Apple: the match Live Activity reads the server's keys, tables group and
/// refresh as Sports does, a card's fights read as a fan says them, and a sport link opens its
/// event.
struct SportsLiveTests {
    #if os(iOS)
        @Test func theMatchActivityDecodesTheServersContentState() throws {
            let json = Data(#"{"homeScore":0,"awayScore":0,"progress":"1′","status":"live"}"#.utf8)
            let state = try JSONDecoder().decode(MatchActivityAttributes.ContentState.self, from: json)

            #expect(state.homeScore == 0 && state.awayScore == 0)
            #expect(state.progress == "1′")
            #expect(!state.isFinished)
            #expect(state.score == "0–0")
        }

        @Test func aFinishedMatchWithoutAClockDecodes() throws {
            let json = Data(#"{"homeScore":2,"awayScore":1,"status":"finished"}"#.utf8)
            let state = try JSONDecoder().decode(MatchActivityAttributes.ContentState.self, from: json)

            #expect(state.isFinished)
            #expect(state.progress == nil)
            #expect(state.score == "2–1")
        }

        @Test func theMatchActivityDecodesTheServersAttributes() throws {
            let json = Data(#"""
            {"eventId":"902","sport":"Soccer","league":"Premier League","homeName":"Arsenal","awayName":"Chelsea"}
            """#.utf8)
            let attributes = try JSONDecoder().decode(MatchActivityAttributes.self, from: json)

            #expect(attributes.eventId == "902")
            #expect(attributes.homeBadgeUrl == nil)
            #expect(attributes.badgeURLs.isEmpty)
            #expect(attributes.finalLabel == "FT")
        }
    #endif

    @Test func aSportLinkNamesItsEvent() throws {
        let url = try #require(WidgetLink.sportEvent("2601530"))

        #expect(WidgetLink.sportEventId(in: url) == "2601530")
        #expect(WidgetLink.libraryItemId(in: url) == nil)
        #expect(try WidgetLink.sportEventId(in: #require(URL(string: "aaru://title/ABC"))) == nil)
    }

    @Test func standingsKeepTableOrderByGroup() {
        let rows = [
            row(1, "Celtics", group: "Eastern Conference"),
            row(1, "Thunder", group: "Western Conference"),
            row(2, "Knicks", group: "Eastern Conference"),
        ]
        let groups = StandingsGroups.of(rows)

        #expect(groups.map(\.name) == ["Eastern Conference", "Western Conference"])
        #expect(groups[0].rows.map(\.team.name) == ["Celtics", "Knicks"])
    }

    @Test func aLeagueWithoutGroupsIsOneUnnamedGroup() {
        let groups = StandingsGroups.of([row(1, "Arsenal"), row(2, "Manchester City")])

        #expect(groups.count == 1)
        #expect(groups[0].name.isEmpty)
    }

    @Test func aPendingTableIsAskedAgainButNotWhileMatchesPlay() {
        let pending = SportStandingsList(items: [], pending: true, unavailable: false)
        let ready = SportStandingsList(
            items: [SportStandings(leagueId: "4328", rows: [], pending: false, unavailable: false)],
            pending: false, unavailable: false
        )
        var policy = SportsRefresh()

        #expect(policy.next(after: SportsRefresh.Snapshot(pending)) == SportsRefresh.pendingDelay)
        #expect(policy.next(after: SportsRefresh.Snapshot(ready)) == nil)
    }

    @Test func aFightReadsAsAFanSaysIt() {
        let win = SportBout(
            segment: "Main card", weightClass: "Lightweight", winner: "Diego Lopes", loser: "Charles Oliveira",
            outcome: .win, method: "KO (punches)", round: 1, time: "0:58"
        )
        let draw = SportBout(winner: "John Yannis", loser: "Malcolm Wellmaker", outcome: .draw, round: 3, time: "5:00")
        let noContest = SportBout(winner: "Chase Hooper", loser: "Chris Padilla", outcome: .noContest)

        #expect(BoutText.headline(win) == "Diego Lopes def. Charles Oliveira")
        #expect(BoutText.detail(win) == "KO (punches) · R1 · 0:58")
        #expect(BoutText.headline(draw) == "John Yannis and Malcolm Wellmaker drew")
        #expect(BoutText.headline(noContest) == "Chase Hooper vs. Chris Padilla: no contest")
        #expect(BoutText.detail(noContest) == nil)
        #expect(BoutSegments.of([win, draw]).map(\.name) == ["Main card", ""])
    }

    private func row(_ rank: Int, _ team: String, group: String? = nil) -> SportStandingRow {
        SportStandingRow(rank: rank, team: SportSide(name: team), group: group, isFavorite: false)
    }
}
