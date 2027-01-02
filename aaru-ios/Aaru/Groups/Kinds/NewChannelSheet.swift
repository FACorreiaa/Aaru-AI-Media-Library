import AaruAPI
import SwiftUI

extension Components.Schemas.ChannelKind {
    /// The UI word. Stored kinds stay as they are: `shelf` reads "List" (a list the group edits
    /// together, UX-041) and `watch` reads "Watch party" (a Room, owner 2026-10-21).
    var label: String {
        switch self {
        case .text: String(localized: "Text")
        case .title: String(localized: "Title")
        case .watch: String(localized: "Watch party")
        case .shelf: String(localized: "List")
        }
    }

    /// One line for the kind picker.
    var explanation: String {
        switch self {
        case .text: String(localized: "Talk about anything.")
        case .title: String(localized: "One film, show or book. Spoilers stay hidden from anyone behind.")
        case .watch: String(localized: "Start watching together, with a shared countdown.")
        case .shelf: String(localized: "A list the whole group adds to.")
        }
    }

    var symbol: String {
        switch self {
        case .text: "number"
        case .title: "film.stack"
        case .watch: "play.rectangle"
        case .shelf: "list.bullet.rectangle.portrait"
        }
    }
}

/// A new channel: its kind, then a name (a title channel takes its title's) and topic.
struct NewChannelSheet: View {
    let groups: GroupsModel
    let groupID: String
    let onCreated: (GroupChannel) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var kind = ChannelKind.text
    @State private var name = ""
    @State private var topic = ""
    @State private var title: CatalogHit?
    @State private var picksTitle = false
    @State private var saving = false

    private var canSave: Bool {
        kind == .title ? title != nil : !name.trimmingCharacters(in: .whitespaces).isEmpty
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Kind") {
                    ForEach(ChannelKind.allCases, id: \.self) { option in
                        Button {
                            kind = option
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: option.symbol)
                                    .frame(width: 24)
                                    .foregroundStyle(Color(.accent))
                                    .accessibilityHidden(true)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(option.label)
                                    Text(option.explanation).font(.caption).foregroundStyle(Color(.muted))
                                }
                                Spacer(minLength: 8)
                                if kind == option {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(Color(.accent))
                                        .accessibilityHidden(true)
                                }
                            }
                            .contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(kind == option ? .isSelected : [])
                    }
                }
                if kind == .title {
                    Section("Title") {
                        Button(title?.title ?? String(localized: "Choose a title…"), systemImage: "magnifyingglass") {
                            picksTitle = true
                        }
                    }
                }
                Section {
                    HStack(spacing: 2) {
                        Text("#").foregroundStyle(Color(.muted))
                        TextField(
                            kind == .title
                                ? (title?.title ?? String(localized: "Named after the title"))
                                : String(localized: "movie-night"),
                            text: $name
                        )
                        .autocorrectionDisabled()
                        #if os(iOS)
                            .textInputAutocapitalization(.never)
                        #endif
                    }
                    TextField("Topic (optional)", text: $topic, axis: .vertical)
                        .lineLimit(1 ... 3)
                } footer: {
                    Text("Lowercase, with dashes for spaces.")
                }
                if let problem = groups.problem {
                    Text(problem).foregroundStyle(Color(.danger))
                }
            }
            .paperPage()
            .navigationTitle("New channel")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create", action: save).disabled(saving || !canSave)
                }
            }
            .sheet(isPresented: $picksTitle) {
                TitlePickerSheet(api: groups.api, navigationTitle: String(localized: "Choose a title")) { hit in
                    title = hit
                    return true
                }
            }
        }
        .onAppear { groups.problem = nil }
    }

    private func save() {
        Task {
            saving = true
            defer { saving = false }
            if let created = await groups.createChannel(
                in: groupID, kind: kind, name: name, topic: topic, title: kind == .title ? title?.mediaRef : nil
            ) {
                dismiss()
                onCreated(created)
            }
        }
    }
}

/// A channel's mark on a list: `#` for text, the poster for a title, a symbol for the others.
struct ChannelKindMark: View {
    let channel: GroupChannel
    @Environment(\.backgroundProminence) private var prominence

    var body: some View {
        if channel.kind == .title, let title = channel.title {
            PosterThumb(url: title.posterURL, kind: title.mediaKind, cornerRadius: 2)
                .frame(width: 14)
        } else {
            Image(systemName: channel.kind.symbol)
                .foregroundStyle(prominence == .increased ? Color(.onAccent) : Color(.muted))
                .accessibilityHidden(true)
        }
    }
}
