import AaruAPI
import SwiftUI

/// Rewatch and reread in the Title room: a finished or caught-up title watched or read again. Before a run,
/// Start (shows, anime, books, manga) and Log (one tap, every kind but albums), with the count so
/// far. During one, its progress, a page or chapter for a book or manga, Finish and Stop; a show's
/// season map ticks the rewatch, and "Show first watch" puts the original ticks back on screen.
/// Under both, the finished runs, each removable. Every write has an undo toast.
struct TitleRevisit: View {
    @Bindable var model: TitleDetailModel
    @State private var page = ""
    @State private var chapter = ""
    @FocusState private var focused: Bool

    private var entry: LibraryEntry {
        model.entry
    }

    private var visible: Bool {
        model.canRevisit || entry.activeRun != nil || !model.completedRuns.isEmpty
    }

    var body: some View {
        if visible {
            VStack(alignment: .leading, spacing: 12) {
                HStack(alignment: .firstTextBaseline) {
                    Text(model.isReadKind ? "Read again" : "Watch again").eyebrow()
                        .accessibilityAddTraits(.isHeader)
                    Spacer()
                    if let count = model.revisitCountLabel {
                        Text(count)
                            .font(.subheadline)
                            .monospacedDigit()
                            .foregroundStyle(Color(.muted))
                    }
                }
                if let active = entry.activeRun {
                    activeRun(active)
                } else if model.canRevisit {
                    startButtons
                }
                history
            }
            .panel()
            .onChange(of: entry.activeRun, initial: true) {
                page = entry.activeRun?.bookProgress?.page.map(String.init) ?? ""
                chapter = entry.activeRun?.mangaProgress?.chapter.map(String.init) ?? ""
            }
        }
    }

    // MARK: Before a run

    private var startButtons: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 12) { startButtonsContent }
            VStack(alignment: .leading, spacing: 12) { startButtonsContent }
        }
        .controlSize(.regular)
        .buttonBorderShape(.capsule)
        .disabled(model.runBusy)
    }

    @ViewBuilder private var startButtonsContent: some View {
        if model.canStartRun {
            Button(model.isReadKind ? "Start reread" : "Start rewatch", systemImage: "arrow.counterclockwise") {
                Task { await model.startRun(log: false) }
            }
            .buttonStyle(.bordered)
        }
        Button(model.isReadKind ? "Log a reread" : "Log a rewatch", systemImage: "plus") {
            Task { await model.startRun(log: true) }
        }
        .buttonStyle(.bordered)
    }

    // MARK: During a run

    private func activeRun(_ run: Components.Schemas.LibraryRunSummary) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(model.isReadKind ? "Rereading" : "Rewatching")
                    .font(.headline)
                Text(runLine(run))
                    .font(.subheadline)
                    .monospacedDigit()
                    .foregroundStyle(Color(.muted))
            }
            if model.isShow {
                Toggle("Show first watch", isOn: $model.viewingOriginal)
                    .font(.subheadline)
            }
            if entry.title._type == .book {
                numberField("Page", text: $page, total: entry.title.pageCount) {
                    guard let number = Int(page), number >= 0 else { return }
                    await model.saveRunPage(number)
                }
            }
            if entry.title._type == .manga {
                numberField("Chapter", text: $chapter, total: entry.title.chapterCount) {
                    guard let number = Int(chapter), number >= 0 else { return }
                    await model.saveRunChapter(number)
                }
            }
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 12) { runButtons(run) }
                VStack(alignment: .leading, spacing: 12) { runButtons(run) }
            }
            .controlSize(.regular)
            .buttonBorderShape(.capsule)
            .disabled(model.runBusy)
        }
    }

    @ViewBuilder private func runButtons(_ run: Components.Schemas.LibraryRunSummary) -> some View {
        if model.isShow {
            Button("Mark all rewatched", systemImage: "checkmark.circle") {
                Task { await model.markRunShowWatched() }
            }
            .buttonStyle(.borderedProminent)
        } else {
            Button(model.isReadKind ? "Finish reread" : "Finish rewatch", systemImage: "checkmark") {
                Task { await model.finishRun() }
            }
            .buttonStyle(.borderedProminent)
        }
        Button(model.isReadKind ? "Stop rereading" : "Stop rewatching", role: .destructive) {
            Task { await model.deleteRun(run.id) }
        }
        .buttonStyle(.bordered)
    }

    /// "Started Dec 19 · 3 of 10 episodes": when it began, and a show's rewatch progress.
    private func runLine(_ run: Components.Schemas.LibraryRunSummary) -> String {
        let started = String(localized: "Started \(run.startedAt.formatted(.dateTime.month(.abbreviated).day()))")
        guard let progress = run.progress, progress.airedCount > 0 else { return started }
        let episodes = String(
            localized: "\(String(progress.watchedCount)) of \(String(progress.airedCount)) episodes"
        )
        return "\(started) · \(episodes)"
    }

    private func numberField(
        _ label: LocalizedStringKey,
        text: Binding<String>,
        total: Int?,
        save: @escaping () async -> Void
    ) -> some View {
        LabeledContent {
            TextField(label, text: text)
                .multilineTextAlignment(.trailing)
                .monospacedDigit()
                .focused($focused)
            #if os(iOS)
                .keyboardType(.numberPad)
            #endif
                .onSubmit { Task { await save() } }
        } label: {
            Text(label)
            if let total {
                Text("of \(total)")
            }
        }
        .toolbar {
            if focused {
                ToolbarItem(placement: .keyboard) {
                    Button("Save") {
                        focused = false
                        Task { await save() }
                    }
                }
            }
        }
    }

    // MARK: History

    @ViewBuilder private var history: some View {
        let runs = model.completedRuns
        if !runs.isEmpty {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(Array(runs.enumerated()), id: \.element.id) { index, run in
                    if index > 0 {
                        Divider()
                    }
                    historyRow(run, number: runs.count - index)
                }
            }
        }
    }

    private func historyRow(_ run: Components.Schemas.LibraryRun, number: Int) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(model.isReadKind ? "Reread \(number)" : "Rewatch \(number)")
                    .font(.subheadline.weight(.medium))
                Text((run.finishedAt ?? run.startedAt).formatted(date: .abbreviated, time: .omitted))
                    .font(.caption)
                    .monospacedDigit()
                    .foregroundStyle(Color(.muted))
                if let note = run.notes {
                    Text(note)
                        .font(.caption)
                        .foregroundStyle(Color(.muted))
                        .lineLimit(2)
                }
            }
            Spacer()
            Button("Remove", systemImage: "trash", role: .destructive) {
                Task { await model.deleteRun(run.id) }
            }
            .labelStyle(.iconOnly)
            .buttonStyle(.borderless)
            .disabled(model.runBusy)
        }
        .padding(.vertical, 8)
    }
}
