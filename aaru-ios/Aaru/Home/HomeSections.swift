import AaruAPI
import SwiftUI

// MARK: The Field's sections

extension HomeScreen {
    /// The owl beside "The Field", and when it is: "Tuesday evening · 3 in progress · 2 airing today".
    var header: some View {
        HStack(spacing: AaruSpace.medium) {
            OwlHead(size: 48, idle: true)
            VStack(alignment: .leading, spacing: AaruSpace.xsmall) {
                Text("The Field")
                    .font(.aaruDisplay(.largeTitle, weight: .semibold))
                    .foregroundStyle(Color(.ink))
                    .accessibilityAddTraits(.isHeader)
                Text(model.fieldLine(countsInProgress: !compact))
                    .font(.subheadline)
                    .monospacedDigit()
                    .foregroundStyle(Color(.muted))
            }
        }
        .padding(.horizontal, AaruSpace.xlarge)
    }

    @ViewBuilder var tonightSection: some View {
        if let tonight = model.tonight {
            TonightCard(
                tonight: tonight,
                isPending: model.pending.contains(tonight.primary.libraryItemId),
                wide: !compact,
                onSetAside: { pick, verdict in Task { await model.setAside(pick, verdict: verdict) } },
                onMarkSeasonWatched: { entry in Task { await model.markSeasonWatched(entry) } },
                onMarkWatched: { entry in Task { await model.markNextWatched(entry) } }
            )
            .padding(.horizontal, AaruSpace.xlarge)
        }
    }

    /// The Field's composer (AG-006): a capture opens its review, then waits below until approved.
    @ViewBuilder var composer: some View {
        if let imports {
            CaptureComposer(imports: imports) { openedCapture = $0 }
                .padding(.horizontal, AaruSpace.xlarge)
        }
    }

    /// Captures being read or waiting for approval, newest first.
    var waitingCaptures: [ImportJob] {
        (imports?.jobs ?? []).filter(\.isWaitingCapture).sorted { $0.createdAt > $1.createdAt }
    }

    /// Captures and agent requests waiting for the user (AG-006, OUT-004), with the owl while any wait.
    @ViewBuilder var waitingSection: some View {
        if let api, !model.plans.isEmpty || !waitingCaptures.isEmpty {
            VStack(alignment: .leading, spacing: AaruSpace.medium) {
                HStack(spacing: AaruSpace.small) {
                    Text("Waiting for you").eyebrow()
                        .accessibilityAddTraits(.isHeader)
                    AgentPresence(label: String(localized: "Aaru is waiting for your answer"))
                }
                if let imports {
                    ForEach(waitingCaptures, id: \.id) { job in
                        NavigationLink {
                            ImportDetailView(id: job.id, imports: imports, library: library, lists: lists, api: api)
                        } label: {
                            CaptureCard(job: job)
                        }
                        .buttonStyle(.plain)
                    }
                }
                ForEach(model.plans, id: \.id) { plan in
                    // The card posts `.aaruPlanDecided`; Home's observer updates the list. A new
                    // status draws the card again, so an answer given in a sheet shows here too.
                    PlanCardView(api: api, plan: plan)
                        .id("\(plan.id)-\(plan.status.rawValue)")
                }
            }
            .padding(.horizontal, AaruSpace.xlarge)
        }
    }

    @ViewBuilder var welcome: some View {
        if isEmpty, model.isBlank || model.hasLoaded {
            HomeWelcome(
                isBlank: model.isBlank,
                onSearch: { router.showsSearch = true },
                onImport: { router.openSettings(.imports) },
                onLibrary: { onSelectTab(.library) }
            )
            .padding(.horizontal, AaruSpace.xlarge)
        }
    }

    /// The user's own rows. Continue watching leaves out the show Tonight already leads with,
    /// and whatever is playing now.
    @ViewBuilder var ownRows: some View {
        let playing = model.playingItemIds
        let continuing = model.continueWatching.filter { entry in
            guard !playing.contains(entry.libraryItemId) else { return false }
            guard let lead = model.tonight?.primary.markable else { return true }
            return entry.libraryItemId != lead.libraryItemId
        }
        if !continuing.isEmpty {
            HomeRow(
                title: String(localized: "Continue watching"),
                trailing: continuing.count > HomeModel.continueLimit
                    ? (
                        String(localized: "All \(String(continuing.count))"),
                        { nowPage = NowGroupRoute(group: .watching) }
                    ) : nil
            ) {
                ForEach(continuing.prefix(HomeModel.continueLimit), id: \.libraryItemId) { entry in
                    ContinueCard(
                        entry: entry,
                        width: cardWidth(.wide),
                        isPending: model.pending.contains(entry.libraryItemId)
                    ) { Task { await model.markNextWatched(entry) } }
                        .markWatchedMenu(library.entry(entry.libraryItemId), api: api, library: library) {
                            #if os(iOS)
                                // Starts the Live Activity; not "Start watching", which is a row (UX-052).
                                Button("Watching now…", systemImage: "play.circle") {
                                    Task { await model.startWatching(entry) }
                                }
                            #endif
                        }
                }
            }
        }
        shelfRows
        if !model.startable.isEmpty {
            HomeRow(title: String(localized: "Start watching")) {
                ForEach(model.startable, id: \.libraryItemId) { entry in
                    StartCard(entry: entry, width: cardWidth(.poster))
                        .markWatchedMenu(library.entry(entry.libraryItemId), api: api, library: library) {}
                }
            }
        }
        if !model.unfinished.isEmpty {
            HomeRow(title: String(localized: "Unfinished")) {
                ForEach(model.unfinished, id: \.libraryItemId) { entry in
                    UnfinishedCard(
                        entry: entry,
                        reason: model.unfinishedLabel(entry),
                        width: cardWidth(.poster)
                    )
                }
            }
        }
    }

    /// A phone's Home (HOME-001, owner 2026-12-25): what the user is watching first, then what they
    /// read, listen to, and what airs next. The rest has its own tab or page. A new account gets the
    /// welcome and Discover's rows instead.
    @ViewBuilder var phoneSections: some View {
        nowPlayingSection
        waitingSection
        welcome
        let watching = model.watching
        if !watching.isEmpty {
            WatchingListView(
                list: watching, library: library, api: api, onShowAll: { nowPage = $0 }, onStart: startsWatching,
                onProblem: { model.problem = $0 }
            )
        }
        shelfRows
        composer
        if model.isPhoneEmpty(watching), model.hasLoaded || model.loadFailed {
            discoverRows
        }
    }

    private var startsWatching: ((ContinueEntry) -> Void)? {
        #if os(iOS)
            { entry in Task { await model.startWatching(entry) } }
        #else
            nil
        #endif
    }

    /// Books and manga being read, albums being listened to, and what airs next.
    @ViewBuilder private var shelfRows: some View {
        let reading = model.reading
        if !reading.isEmpty {
            ReadingRow(
                items: reading,
                library: library,
                api: api,
                width: cardWidth(.wide),
                onShowAll: { nowPage = NowGroupRoute(group: .reading) },
                onProblem: { model.problem = $0 }
            )
        }
        if !model.listening.isEmpty {
            HomeRow(title: String(localized: "Listening")) {
                ForEach(model.listening) { row in
                    ListeningCard(row: row, width: cardWidth(.poster))
                }
            }
        }
        if !model.upcoming.isEmpty {
            HomeRow(
                title: String(localized: "Airing soon"),
                trailing: (String(localized: "See calendar"), { onSelectTab(.calendar) })
            ) {
                ForEach(model.upcoming, id: \.cellID) { entry in
                    AiringCard(
                        entry: entry,
                        when: model.airingLabel(entry),
                        width: cardWidth(.banner)
                    ) {
                        Task {
                            if await !model.openAiring(entry) {
                                path.append(entry.libraryItemId)
                            }
                        }
                    }
                    .markWatchedMenu(library.entry(entry.libraryItemId), api: api, library: library) {}
                }
            }
        }
    }

    /// The side column on wide screens: the last import, the week,
    /// the library's counts, the recap and the user's lists.
    @ViewBuilder var sideBlocks: some View {
        if let imports, let job = lastImport {
            NavigationLink {
                ImportDetailView(id: job.id, imports: imports, library: library, lists: lists, api: api)
            } label: {
                LastImportCard(job: job)
            }
            .buttonStyle(.plain)
            .padding(.horizontal, AaruSpace.xlarge)
        }
        summary
        if let offered = model.offeredRecap {
            RecapBanner(period: offered) { recap = offered }
                .padding(.horizontal, AaruSpace.xlarge)
        }
        if !lists.lists.isEmpty {
            HomeRow(
                title: String(localized: "Your lists"),
                trailing: (String(localized: "All lists"), { router.select(.lists) })
            ) {
                ForEach(lists.lists, id: \.id) { list in
                    NavigationLink {
                        ListDetailView(listID: list.id, lists: lists, library: library, api: api)
                    } label: {
                        ListChip(list: list)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    /// The streak and level (to Achievements), the last 7 days (to Insights, shown at zero too)
    /// and the library's counts (to Library, hidden at zero). A new account has none of them: a
    /// row of zeros is no welcome.
    @ViewBuilder private var summary: some View {
        if let achievements, let progress = achievements.progress,
           !model.isBlank || progress.total > 0 || progress.streak.current > 0
        {
            NavigationLink {
                AchievementsView(model: achievements)
            } label: {
                StreakBar(progress: progress, isLink: true)
            }
            .buttonStyle(.plain)
            .padding(.horizontal, AaruSpace.xlarge)
        }
        if !model.isBlank, let stats = model.weekStats {
            NavigationLink {
                InsightsView(api: api, library: library, model: InsightsModel(api: api, span: .last7))
            } label: {
                WeekStrip(stats: stats)
            }
            .buttonStyle(.plain)
            .padding(.horizontal, AaruSpace.xlarge)
        }
        if let counts = model.counts, counts.total > 0 {
            CountChips(counts: counts) { onShowLibrary(LibraryFilter(status: $0)) }
        }
    }

    private var lastImport: ImportJob? {
        // Captures wait under "Waiting for you" instead.
        imports?.jobs.filter { !$0.isCapture }.max { $0.createdAt < $1.createdAt }
    }

    /// DISC-001 on Home: a break from the user's own rows, then three public rows by the kinds
    /// the user keeps (2026-10-28). "More on Discover" leads to the rest.
    @ViewBuilder var discoverRows: some View {
        let rows = model.discoverHere
        if !rows.isEmpty {
            VStack(alignment: .leading, spacing: AaruSpace.section) {
                VStack(alignment: .leading, spacing: AaruSpace.xsmall) {
                    Divider().padding(.bottom, AaruSpace.medium)
                    HStack(alignment: .firstTextBaseline) {
                        Text("Discover").eyebrow()
                            .accessibilityAddTraits(.isHeader)
                        Spacer()
                        HomeRowLink(label: String(localized: "More on Discover")) { onSelectTab(.discover) }
                    }
                    Text("What is out there, the same for everyone.")
                        .font(.footnote)
                        .foregroundStyle(Color(.muted))
                }
                .padding(.horizontal, AaruSpace.xlarge)
                ForEach(rows, id: \.id) { row in
                    discoverRow(row)
                }
            }
        }
    }

    private func discoverRow(_ row: DiscoverRow) -> some View {
        HomeRow(title: row.title, note: row.note) {
            ForEach(row.items) { hit in
                DiscoverCard(
                    hit: hit,
                    libraryItemID: model.libraryItemID(hit),
                    badge: DiscoverCard.releaseBadge(hit.releaseDate, row: row.id),
                    width: cardWidth(.poster),
                    isAdding: model.adding.contains(hit.id)
                ) { status in
                    Task { await model.add(hit, status: status) }
                } onAddToList: {
                    listTarget = hit
                }
            }
        }
    }
}
