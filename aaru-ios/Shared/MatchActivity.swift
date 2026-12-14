#if os(iOS)
    import ActivityKit
    import Foundation

    /// A followed team's match on the Lock Screen and in the Dynamic Island (SPT-008). Only the
    /// server starts, updates and ends it, by push (`attributes-type: MatchActivityAttributes`),
    /// for users with sports alerts on; the app hands it the tokens (`LiveActivityRegistrar`). The
    /// keys are the server's (`MatchActivityAttributes` and `MatchActivityContent` in
    /// aaru-server-v2/internal/sports/alerts.go); ActivityKit matches a push-to-start on the
    /// type's name, so it stays `MatchActivityAttributes`.
    struct MatchActivityAttributes: ActivityAttributes {
        /// The score and the clock, as the provider has them (about every two minutes).
        struct ContentState: Codable, Hashable, Sendable {
            var homeScore: Int?
            var awayScore: Int?
            /// The clock as a fan reads it: "67′", "HT", "Q3". Live only.
            var progress: String?
            /// `live` or `finished`.
            var status: String

            var isFinished: Bool {
                status == "finished"
            }

            /// "2–1"; "0–0" before either side has a score.
            var score: String {
                "\(homeScore ?? 0)–\(awayScore ?? 0)"
            }
        }

        var eventId: String
        var sport: String
        var league: String?
        var homeName: String
        var awayName: String
        var homeBadgeUrl: String?
        var awayBadgeUrl: String?

        /// "FT" for football, "Final" for the rest, once it is over.
        var finalLabel: String {
            sport == "Soccer" ? String(localized: "FT") : String(localized: "Final")
        }

        /// The badges, saved for the extension: it cannot load from the network.
        var badgeURLs: [String] {
            [homeBadgeUrl, awayBadgeUrl].compactMap(\.self)
        }
    }
#endif
