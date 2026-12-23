import Foundation
import OpenAPIRuntime
import OpenAPIURLSession

public extension Client {
    /// A client for the Aaru API at `baseURL` (the host; every path already starts with `/v1`).
    static func aaru(
        baseURL: URL,
        session: SessionMiddleware,
        timeZone: TimeZoneMiddleware = TimeZoneMiddleware(),
        transport: any ClientTransport = URLSessionTransport()
    ) -> Client {
        Client(
            serverURL: baseURL,
            transport: transport,
            // The retry is last, next to the transport, so a resent read carries the same headers.
            middlewares: [session, timeZone, ChatAudioContentTypeMiddleware(), ConnectionRetryMiddleware()]
        )
    }

    /// Tells the server the app was opened or came back to the front: it reads a connected
    /// MyAnimeList back soon (SCR-010) and counts today as a day Aaru was used on this platform
    /// (OBS-001). Never call it from a widget or a background refresh. A failure is dropped.
    func reportOpened() async {
        #if os(macOS)
            _ = try? await requestMALPull(query: .init(client: .mac))
        #else
            _ = try? await requestMALPull(query: .init(client: .ios))
        #endif
    }
}
