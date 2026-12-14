#if os(iOS)
    import ActivityKit
    import SwiftUI
    import WidgetKit

    /// A followed team's match (SPT-008): Lock Screen, banner and Dynamic Island. Both sides with
    /// their badges and the score, the clock and the league; "FT" or "Final" once it is over. The
    /// server pushes each change (about every two minutes); a tap opens the match in Sports.
    /// A badge the app has not saved yet draws as the team's initials.
    struct MatchLiveActivity: Widget {
        var body: some WidgetConfiguration {
            ActivityConfiguration(for: MatchActivityAttributes.self) { context in
                MatchLockScreen(attributes: context.attributes, state: context.state, isStale: context.isStale)
                    .activityBackgroundTint(Color(.paper))
                    .activitySystemActionForegroundColor(Color(.ink))
                    .widgetURL(WidgetLink.sportEvent(context.attributes.eventId))
            } dynamicIsland: { context in
                MatchIsland.make(context.attributes, context.state)
            }
        }
    }

    /// The clock, "FT" once over, or nothing.
    func matchClock(_ attributes: MatchActivityAttributes, _ state: MatchActivityAttributes.ContentState) -> String? {
        state.isFinished ? attributes.finalLabel : state.progress
    }

    struct MatchLockScreen: View {
        let attributes: MatchActivityAttributes
        let state: MatchActivityAttributes.ContentState
        let isStale: Bool

        var body: some View {
            VStack(spacing: 8) {
                if let league = attributes.league {
                    Text(league)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(Color(.muted))
                        .lineLimit(1)
                }
                HStack(alignment: .center, spacing: 12) {
                    MatchSide(name: attributes.homeName, badgeURL: attributes.homeBadgeUrl)
                    VStack(spacing: 2) {
                        Text(state.score)
                            .font(.title.weight(.bold))
                            .monospacedDigit()
                            .foregroundStyle(Color(.ink))
                            .contentTransition(.numericText())
                        if let clock = matchClock(attributes, state) {
                            Text(clock)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(state.isFinished ? Color(.muted) : Color(.accent))
                        }
                    }
                    .frame(minWidth: 72)
                    MatchSide(name: attributes.awayName, badgeURL: attributes.awayBadgeUrl)
                }
                if isStale, !state.isFinished {
                    Text("Waiting for the next score")
                        .font(.caption2)
                        .foregroundStyle(Color(.muted))
                }
            }
            .padding(16)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(MatchSpoken.text(attributes, state))
        }
    }

    private struct MatchSide: View {
        let name: String
        let badgeURL: String?

        var body: some View {
            VStack(spacing: 6) {
                MatchBadge(name: name, badgeURL: badgeURL, side: 36)
                Text(name)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(Color(.ink))
                    .lineLimit(2)
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
        }
    }

    /// A team's saved badge, else its initials in a circle.
    struct MatchBadge: View {
        let name: String
        let badgeURL: String?
        let side: CGFloat

        var body: some View {
            Group {
                if let data = NowPlayingArtwork.load(for: badgeURL),
                   let source = CGImageSourceCreateWithData(data as CFData, nil),
                   let image = CGImageSourceCreateImageAtIndex(source, 0, nil)
                {
                    Image(decorative: image, scale: 1)
                        .resizable()
                        .scaledToFit()
                } else {
                    Circle()
                        .fill(Color(.surface))
                        .overlay { Circle().strokeBorder(Color(.line), lineWidth: 1) }
                        .overlay {
                            Text(MatchSpoken.initials(name))
                                .font(.system(size: side * 0.36, weight: .semibold))
                                .foregroundStyle(Color(.ink))
                        }
                }
            }
            .frame(width: side, height: side)
            .accessibilityHidden(true)
        }
    }

    /// The match in the Dynamic Island. Compact: each side's initials and score. Minimal: the
    /// score. Expanded: badges and names either side of the score, the clock and the league.
    enum MatchIsland {
        static func make(
            _ attributes: MatchActivityAttributes,
            _ state: MatchActivityAttributes.ContentState
        ) -> DynamicIsland {
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    MatchSide(name: attributes.homeName, badgeURL: attributes.homeBadgeUrl)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    MatchSide(name: attributes.awayName, badgeURL: attributes.awayBadgeUrl)
                }
                DynamicIslandExpandedRegion(.center) {
                    VStack(spacing: 2) {
                        Text(state.score)
                            .font(.title2.weight(.bold))
                            .monospacedDigit()
                            .contentTransition(.numericText())
                        if let clock = matchClock(attributes, state) {
                            Text(clock)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(state.isFinished ? Color(.muted) : Color(.accent))
                        }
                    }
                }
                DynamicIslandExpandedRegion(.bottom) {
                    if let league = attributes.league {
                        Text(league)
                            .font(.caption)
                            .foregroundStyle(Color(.muted))
                            .lineLimit(1)
                    }
                }
            } compactLeading: {
                Text("\(MatchSpoken.initials(attributes.homeName)) \(state.homeScore ?? 0)")
                    .font(.caption.weight(.semibold))
                    .monospacedDigit()
            } compactTrailing: {
                Text("\(state.awayScore ?? 0) \(MatchSpoken.initials(attributes.awayName))")
                    .font(.caption.weight(.semibold))
                    .monospacedDigit()
            } minimal: {
                Text(state.score)
                    .font(.caption2.weight(.semibold))
                    .monospacedDigit()
            }
            .widgetURL(WidgetLink.sportEvent(attributes.eventId))
            .keylineTint(Color(.accent))
        }
    }

    enum MatchSpoken {
        /// "ARS" for Arsenal, "MC" for Manchester City: the first letters, at most three.
        static func initials(_ name: String) -> String {
            let words = name.split(separator: " ").filter { $0.first?.isLetter == true }
            if words.count >= 2 {
                return String(words.prefix(3).compactMap(\.first)).uppercased()
            }
            return String(name.prefix(3)).uppercased()
        }

        /// "Arsenal 2, Chelsea 1, 67′".
        static func text(
            _ attributes: MatchActivityAttributes,
            _ state: MatchActivityAttributes.ContentState
        ) -> String {
            var parts = [
                "\(attributes.homeName) \(state.homeScore ?? 0)",
                "\(attributes.awayName) \(state.awayScore ?? 0)",
            ]
            if let clock = matchClock(attributes, state) {
                parts.append(clock)
            }
            return parts.joined(separator: ", ")
        }
    }

    // MARK: Previews

    #Preview("Match", as: .content, using: MatchActivityAttributes(
        eventId: "2401234", sport: "Soccer", league: "English Premier League", homeName: "Arsenal",
        awayName: "Chelsea"
    )) {
        MatchLiveActivity()
    } contentStates: {
        MatchActivityAttributes.ContentState(homeScore: 1, awayScore: 0, progress: "23′", status: "live")
        MatchActivityAttributes.ContentState(homeScore: 2, awayScore: 1, progress: nil, status: "finished")
    }
#endif
