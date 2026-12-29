import AaruAPI
import Foundation
import Testing
@testable import Aaru

/// A shared roadmap in the app (SHR-003): its link, its steps, and what its owner is told.
struct SharedRoadmapTests {
    private func title(_ id: String, _ name: String) -> Components.Schemas.TitleSummary {
        .init(id: id, _type: .book, title: name, isAnime: false, ids: .init(openLibrary: id))
    }

    @Test func aRoadmapLinkOpensTheShareSheet() throws {
        let url = try #require(URL(string: "https://aaruapp.com/r/k7Q2xPa9Lm3Z"))
        #expect(SharedLink(url)?.code == "k7Q2xPa9Lm3Z")
        #expect(InviteLink(url) == nil)
    }

    @Test func itsStepsKeepTheirOrderNotesAndPairs() {
        let sections = RoadmapSection.sections(SharedRoadmap(name: "Dune in order", steps: [
            .init(heading: "Start", note: "The first one.", items: [.init(title: title("1", "Dune"), note: "Slowly")]),
            .init(heading: "After", items: [
                .init(title: title("2", "Dune Messiah"), pair: 1),
                .init(title: title("3", "Children of Dune"), pair: 1),
                .init(title: title("4", "God Emperor of Dune"), optional: true),
            ]),
        ]))

        #expect(sections.map(\.heading) == ["Start", "After"])
        #expect(sections[0].note == "The first one.")
        #expect(sections[0].entries[0].note == "Slowly")
        #expect(sections[1].entries.map(\.optional) == [false, false, true])
        #expect(sections[1].entries.indices.map { sections[1].pairStarts(at: $0) } == [true, false, false])
        #expect(sections.flatMap(\.entries).allSatisfy { $0.item.entry == nil })
    }

    private func share(leftOut: Int, unchecked: Int) -> ListShare {
        ListShare(
            code: "abc", url: "https://aaruapp.com/r/abc", updatedAt: .now, current: true,
            leftOut: leftOut, unchecked: unchecked
        )
    }

    @Test func theOwnerIsToldWhatIsLeftOut() {
        #expect(share(leftOut: 0, unchecked: 0).leftOutLine == nil)
        #expect(share(leftOut: 1, unchecked: 0).leftOutLine == "1 title can't be shown on a public page.")
        #expect(share(leftOut: 0, unchecked: 2).leftOutLine
            == "2 titles still being checked: update the link in a few minutes.")
    }
}
