import SwiftUI

/// A link that was made: the address, the share sheet and Copy link.
struct ShareLinkActions: View {
    let link: URL
    let name: String

    @State private var copied = false

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(link.absoluteString)
                .font(.callout.monospaced())
                .foregroundStyle(Color(.ink))
                .textSelection(.enabled)
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .well()
            HStack(spacing: 12) {
                ShareLink(item: link, message: Text(name)) {
                    Label("Share", systemImage: "square.and.arrow.up")
                        .frame(maxWidth: .infinity, minHeight: 32)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                Button {
                    Pasteboard.copy(link.absoluteString)
                    copied = true
                } label: {
                    Label(copied ? "Copied" : "Copy link", systemImage: copied ? "checkmark" : "doc.on.doc")
                        .frame(maxWidth: .infinity, minHeight: 32)
                }
                .buttonStyle(.bordered)
                .controlSize(.large)
            }
        }
    }
}
