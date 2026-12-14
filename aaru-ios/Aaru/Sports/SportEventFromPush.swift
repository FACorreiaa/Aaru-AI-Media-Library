import AaruAPI
import SwiftUI

extension View {
    /// A sports alert's tap (SPT-007…009) or a match Live Activity's: the Sports tab, with that
    /// match or card in a sheet over it.
    func opensSportEventsFromPush(api: Client?) -> some View {
        modifier(SportEventFromPush(api: api))
    }
}

/// Reads `PushInbox.sportEventID`, which a tap before sign-in or launch leaves waiting.
private struct SportEventFromPush: ViewModifier {
    let api: Client?

    @State private var open: SportEventLink?
    @Environment(AppRouter.self) private var router

    func body(content: Content) -> some View {
        content
            .sheet(item: $open) { link in
                SportEventDetailView(model: SportsModel(api: api), id: link.id)
            }
            .onChange(of: PushInbox.shared.sportEventID, initial: true) { _, id in
                guard let id else { return }
                router.closeAssistant()
                if router.sportsAvailable {
                    router.select(.sports)
                }
                open = SportEventLink(id: id)
                PushInbox.shared.sportEventID = nil
            }
            .onChange(of: router.closeSheetsRequest) {
                open = nil
            }
    }
}
