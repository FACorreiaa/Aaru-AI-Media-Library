import Foundation
import Testing
@testable import Aaru

/// SPT-012: the day bar's strip runs a month either side of the chosen day, never past a year
/// from today, and the model moves through it.
@MainActor
struct SportsDaysTests {
    private static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Lisbon") ?? .gmt
        return calendar
    }

    private static func date(_ year: Int, _ month: Int, _ day: Int) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: 12)) ?? .now
    }

    @Test func theStripRunsAMonthEitherSideOfToday() {
        let days = SportDay.strip(around: Self.date(2026, 12, 19), calendar: Self.calendar)

        #expect(days.count == 61)
        #expect(days.first?.key == "2026-11-19")
        #expect(days.last?.key == "2027-01-18")
        #expect(days.filter(\.isToday).map(\.key) == ["2026-12-19"])
    }

    @Test func theStripCentresOnTheChosenDayAndCountsFromToday() {
        let days = SportDay.strip(
            around: Self.date(2026, 12, 19), center: Self.date(2027, 3, 1), calendar: Self.calendar
        )

        #expect(days[30].key == "2027-03-01")
        #expect(days[30].offset == 72)
        #expect(days.allSatisfy { !$0.isToday })
    }

    @Test func theStripStopsAYearFromToday() {
        let days = SportDay.strip(
            around: Self.date(2026, 12, 19), center: Self.date(2027, 12, 15), calendar: Self.calendar
        )

        #expect(days.last?.key == "2027-12-20")
        #expect(days.last?.offset == SportDay.window)
    }

    @Test func theModelMovesADayAndBackToToday() {
        let now = Date.now
        let model = SportsModel(api: nil, now: now)
        let today = model.day

        model.move(by: 1, now: now)
        #expect(model.day.offset == 1)
        #expect(model.days.first?.offset == -29, "the strip follows the chosen day")

        model.move(by: -2, now: now)
        #expect(model.day.offset == -1)

        model.selectToday(now: now)
        #expect(model.day.key == today.key)
    }

    @Test func aScopedDayIsKeptApartFromTheWholeDay() {
        let day = SportDay.strip(around: .now, span: 0)[0]

        #expect(SportsModel.scheduleKey(.favorites, day) != SportsModel.scheduleKey(.all, day))
    }

    @Test func twoAnswersOnOneScreenRefreshWhileEitherNeedsIt() {
        let pending = SportsRefresh.Snapshot(pending: true, live: false)
        let live = SportsRefresh.Snapshot(pending: false, live: true)

        #expect(SportsRefresh.Snapshot.merged(pending, live) == .init(pending: true, live: true))
        #expect(SportsRefresh.Snapshot.merged(nil, live) == live)
        #expect(SportsRefresh.Snapshot.merged(nil, nil) == nil)
    }
}
