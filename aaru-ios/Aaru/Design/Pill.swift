import SwiftUI

/// The one pill (FLD-001): a chip you can read or tap, or the smaller `tag` that labels art. Every
/// capsule with words in it is drawn here; a button is not a pill (`AaruRadius.field`).
struct Pill: ViewModifier {
    enum Size {
        case chip, tag
    }

    let fill: Color
    let edge: Color?
    let size: Size

    func body(content: Content) -> some View {
        content
            .padding(.horizontal, size == .chip ? AaruSpace.medium : AaruSpace.small)
            .padding(.vertical, size == .chip ? AaruSpace.small : 3)
            .background(fill, in: .capsule)
            .overlay {
                if let edge {
                    Capsule().strokeBorder(edge, lineWidth: 1)
                }
            }
            .contentShape(.capsule)
    }
}

extension View {
    func pill(_ fill: Color = .clear, edge: Color? = nil, size: Pill.Size = .chip) -> some View {
        modifier(Pill(fill: fill, edge: edge, size: size))
    }
}
