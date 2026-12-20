import SwiftUI

/// Settings' eight pages (DESIGN.md §18), in order. The raw value is the web's slug, so
/// `aaru://settings/<slug>` and `/app/settings/<slug>` name the same page.
enum SettingsPage: String, CaseIterable, Identifiable, Hashable {
    case account
    case friends
    case notifications
    case imports = "import"
    case connections
    case data
    case about
    case delete

    var id: String {
        rawValue
    }

    var title: String {
        switch self {
        case .account: String(localized: "Account")
        case .friends: String(localized: "Friends & privacy")
        case .notifications: String(localized: "Notifications")
        case .imports: String(localized: "Import")
        case .connections: String(localized: "Connections")
        case .data: String(localized: "Your data")
        case .about: String(localized: "About")
        case .delete: String(localized: "Delete account")
        }
    }

    /// A line under the row on iPhone and iPad, for the one page whose name hides what it offers:
    /// Connections is where an AI assistant connects (OUT-004). Generic: no assistant is named.
    var subtitle: String? {
        switch self {
        case .connections: String(localized: "Ask your AI assistant about your library")
        default: nil
        }
    }

    var symbol: String {
        switch self {
        case .account: "person.crop.circle.fill"
        case .friends: "person.2.fill"
        case .notifications: "bell.badge.fill"
        case .imports: "tray.and.arrow.down.fill"
        case .connections: "app.connected.to.app.below.fill"
        case .data: "externaldrive.fill"
        case .about: "info"
        case .delete: "trash.fill"
        }
    }

    /// The tinted square behind the symbol, as in the system Settings, in Aaru's own four: the
    /// accent for the account, gold for what brings titles in, danger for what removes them,
    /// muted for the rest. The glyph on every one is `onAccent`.
    var tint: Color {
        switch self {
        case .account: Color(.accent)
        case .imports, .connections: Color(.gold)
        case .delete: Color(.danger)
        case .friends, .notifications, .data, .about: Color(.muted)
        }
    }

    /// The Mac's Settings scene has seven panes: Delete account sits at the bottom of Account.
    static let macPanes: [SettingsPage] = [.account, .friends, .notifications, .imports, .connections, .data, .about]

    var macPane: SettingsPage {
        self == .delete ? .account : self
    }
}

/// Where Settings' stack goes: a page, an import job opened from Import, History, the chats with
/// Aaru, or one of them (ASK-011), or AI data sharing (PRV-002).
enum SettingsRoute: Hashable {
    case page(SettingsPage)
    case job(String)
    case history
    case chats
    case chat(String)
    case aiSharing
}
