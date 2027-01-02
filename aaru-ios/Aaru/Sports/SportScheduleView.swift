import SwiftUI

/// Sports → All: the day bar's day, every event of the followed leagues, grouped by league under
/// its badge. Events a followed team plays in carry the accent edge.
struct SportScheduleView: View {
    let model: SportsModel
    let onFind: () -> Void
    let onOpen: (SportEvent) -> Void

    var body: some View {
        if let schedule = model.schedule {
            if schedule.groups.isEmpty {
                emptyDay(pending: schedule.pending)
            } else {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 20, pinnedViews: .sectionHeaders) {
                        SportScheduleGroups(schedule: schedule, onOpen: onOpen)
                        SportsCredit()
                    }
                    .frame(maxWidth: 720, alignment: .leading)
                    .frame(maxWidth: .infinity)
                    .padding(16)
                }
            }
        } else if model.failed(.all) {
            LoadFailedView(
                title: String(localized: "Couldn't load the schedule"),
                message: String(localized: "This day's events didn't load.")
            ) { await model.loadSchedule(model.day, scope: .all) }
        } else {
            ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    @ViewBuilder
    private func emptyDay(pending: Bool) -> some View {
        if pending {
            VStack(spacing: 8) {
                ProgressView()
                QuietNote(String(localized: "Fetching your leagues…"))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ContentUnavailableView {
                Label(
                    "Nothing on \(model.day.isToday ? String(localized: "today") : model.day.spoken)",
                    systemImage: "calendar"
                )
            } description: {
                Text("The leagues you follow have no events this day.")
            } actions: {
                Button("Find leagues and teams", action: onFind)
                    .buttonStyle(.bordered)
            }
        }
    }
}

/// One day's events as league sections, for a `LazyVStack` with pinned headers: All's whole day
/// and Favorites' followed events share it.
struct SportScheduleGroups: View {
    let schedule: SportSchedule
    let onOpen: (SportEvent) -> Void

    var body: some View {
        ForEach(schedule.groups, id: \.groupKey) { group in
            Section {
                VStack(spacing: 0) {
                    ForEach(Array(group.events.enumerated()), id: \.element.id) { index, event in
                        if index > 0 {
                            Divider().padding(.leading, 12)
                        }
                        SportEventRow(event: event) { onOpen(event) }
                    }
                }
                .card()
            } header: {
                LeagueHeader(group: group)
            }
        }
        if schedule.pending {
            HStack(spacing: 8) {
                ProgressView().controlSize(.small)
                QuietNote(String(localized: "Fetching more leagues…"))
            }
        }
    }
}

extension SportScheduleGroup {
    /// A group's identity on screen: its league id, else its name.
    var groupKey: String {
        leagueId ?? "\(sport)|\(league)"
    }
}

/// A league's pinned header: badge, name and sport, on Paper so rows pass under it.
private struct LeagueHeader: View {
    let group: SportScheduleGroup

    var body: some View {
        HStack(spacing: 10) {
            SportBadge(url: group.badgeUrl, sport: group.sport, size: 24)
            Text(group.league)
                .font(.aaruDisplay(.headline, weight: .semibold))
                .foregroundStyle(Color(.ink))
            Text(group.sport)
                .font(.subheadline)
                .foregroundStyle(Color(.muted))
            Spacer(minLength: 0)
        }
        .padding(.vertical, 6)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.paper))
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

/// SPT-012's day bar over Favorites and All: the chosen day's name, Today while another day is
/// chosen, a calendar to any day within a year (a popover; a sheet on iPhone), and a strip a
/// month either side of the chosen day, scrolled to it.
struct SportDayBar: View {
    let model: SportsModel
    @State private var showsCalendar = false

    var body: some View {
        VStack(spacing: 4) {
            HStack(spacing: 8) {
                Text(model.day.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(Color(.ink))
                    .lineLimit(1)
                    .accessibilityHidden(true)
                Spacer(minLength: 0)
                if !model.day.isToday {
                    Button("Today") { model.selectToday() }
                        .buttonStyle(.bordered)
                        .controlSize(.small)
                }
                Button("Choose a day", systemImage: "calendar") { showsCalendar = true }
                    .labelStyle(.iconOnly)
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .popover(isPresented: $showsCalendar) {
                        SportCalendar(model: model) { showsCalendar = false }
                            .presentationCompactAdaptation(.sheet)
                            .presentationDetents([.medium, .large])
                    }
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)
            SportDateStrip(days: model.days, selection: model.day) { model.select($0) }
        }
    }
}

/// A month calendar for any day the schedule answers; picking one closes it.
private struct SportCalendar: View {
    let model: SportsModel
    let onDone: () -> Void

    var body: some View {
        DatePicker(
            "Day",
            selection: Binding(
                get: { model.day.date },
                set: { date in
                    model.select(date: date)
                    onDone()
                }
            ),
            in: SportDay.range(now: .now),
            displayedComponents: .date
        )
        .datePickerStyle(.graphical)
        .labelsHidden()
        .padding(16)
        .frame(minWidth: 320)
    }
}

/// The days, side by side, scrolled to the chosen one: weekday over the day's number, Today
/// in the accent, the chosen day filled.
struct SportDateStrip: View {
    let days: [SportDay]
    let selection: SportDay
    let onSelect: (SportDay) -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal) {
                HStack(spacing: 6) {
                    ForEach(days) { day in
                        DayButton(day: day, isSelected: day == selection) { onSelect(day) }
                            .id(day.key)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
            }
            .scrollIndicators(.hidden)
            .onAppear { proxy.scrollTo(selection.key, anchor: .center) }
            .onChange(of: selection) { _, day in
                withAnimation(reduceMotion ? nil : AaruMotion.ease()) {
                    proxy.scrollTo(day.key, anchor: .center)
                }
            }
        }
    }
}

private struct DayButton: View {
    let day: SportDay
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 2) {
                Text(day.weekday)
                    .font(.caption.weight(.semibold))
                Text(day.dayNumber)
                    .font(.title3.weight(.semibold))
                    .monospacedDigit()
            }
            .foregroundStyle(foreground)
            .frame(minWidth: 52)
            .padding(.vertical, 8)
            .padding(.horizontal, 6)
            .background(
                isSelected ? Color(.accent) : .clear,
                in: .rect(cornerRadius: AaruRadius.field, style: .continuous)
            )
            .contentShape(.rect(cornerRadius: AaruRadius.field, style: .continuous))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(day.spoken)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private var foreground: Color {
        if isSelected {
            return Color(.onAccent)
        }
        return Color(day.isToday ? .accent : .ink)
    }
}
