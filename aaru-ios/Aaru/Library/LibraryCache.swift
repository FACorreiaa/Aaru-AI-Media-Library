import Foundation

/// The last synced library on disk, so the shelf shows offline (APP-003). Cleared on sign-out.
struct LibraryCache {
    struct Snapshot: Codable {
        var token: String?
        var entries: [LibraryEntry]
    }

    let url: URL

    init(fileManager: FileManager = .default) {
        let base = (try? fileManager.url(
            for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true
        )) ?? fileManager.temporaryDirectory
        url = base.appendingPathComponent("library.json")
    }

    /// A cache at this file: tests keep theirs apart from the app's.
    init(url: URL) {
        self.url = url
    }

    func load() -> Snapshot? {
        guard let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(Snapshot.self, from: data)
    }

    func save(_ snapshot: Snapshot) {
        guard let data = try? JSONEncoder().encode(snapshot) else { return }
        try? data.write(to: url, options: [.atomic, .completeFileProtection])
    }

    func clear() {
        try? FileManager.default.removeItem(at: url)
    }
}
