import AaruAPI
import Foundation

// Home with nothing on it: what counts as that, and what it leaves out then. A row of zeros is no
// welcome.

extension HomeModel {
    /// Nothing of the user's own: no rows from the library. Discover's rows may still be there.
    var isEmpty: Bool {
        continueWatching.isEmpty && startWatching.isEmpty && upcoming.isEmpty && unfinished.isEmpty
            && listening.isEmpty && reading.isEmpty
    }

    /// Nothing for a phone's Home to list: no title under way and nothing airing. It leaves out Plan
    /// to watch and Unfinished, so either alone still gets Discover's rows.
    func isPhoneEmpty(_ watching: WatchingList) -> Bool {
        watching.isEmpty && upcoming.isEmpty && listening.isEmpty && reading.isEmpty
    }

    /// A new account: nothing in the library at all. Unknown counts are not a guess at empty.
    var isBlank: Bool {
        counts?.total == 0
    }

    /// The recap of the moment, offered only when it has something to play: a new account, or one
    /// whose history was all imported, has an empty year. Asks only while a recap is offered; a
    /// failure leaves the banner as it was.
    func loadOfferedRecap(_ api: Client) async {
        guard let period = RecapPeriod.offered(now: now(), calendar: calendar) else {
            offeredRecap = nil
            return
        }
        let query = Operations.GetStats.Input.Query(
            year: period.year, month: period.month, tz: calendar.timeZone.identifier
        )
        guard case let .ok(response) = try? await api.getStats(query: query),
              let stats = try? response.body.json
        else { return }
        offeredRecap = RecapDeck.isEmpty(stats) ? nil : period
    }
}
