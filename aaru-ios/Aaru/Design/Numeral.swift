import Foundation

extension Int {
    /// A count, "1,908" whatever the phone's region: Aaru speaks English only (FLD-001).
    var numeral: String {
        formatted(.number.locale(Locale(identifier: "en_US")))
    }
}
