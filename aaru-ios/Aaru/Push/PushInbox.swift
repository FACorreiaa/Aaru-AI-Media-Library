import Foundation
import Observation

/// A notification the user tapped, waiting for the signed-in app to open its title. It outlives
/// a cold launch: the tap can arrive before any view is on screen.
@MainActor
@Observable
final class PushInbox {
    static let shared = PushInbox()

    /// The library item to open, from the alert's `libraryItemId`.
    var libraryItemID: String?
    /// The agent request to open, from the alert's `planId` (OUT-004).
    var planID: String?
    /// The capture to review, from the alert's `importId` (AG-006).
    var importID: String?
    /// The group channel or invites to open, from the alert's `url` (GRP-012).
    var groupLink: URL?
    /// The sport event to open in Sports, from a sports alert's `sportEventId` (SPT-007…009).
    var sportEventID: String?
}
