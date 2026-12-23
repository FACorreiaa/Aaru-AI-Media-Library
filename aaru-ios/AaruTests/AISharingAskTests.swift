import Testing
@testable import Aaru

/// PRV-002: what counts as tagging `@aaru` in a group message, which asks about AI sharing.
struct AISharingAskTests {
    @Test(arguments: [
        "@aaru what should I watch?",
        "hey @Aaru, what's next",
        "what about this one (@AARU)",
        "line one\n@aaru",
        "@ana and @aaru",
    ])
    func aTagOfAaruIsFound(body: String) {
        #expect(AISharingAsk.tagsAaru(body))
    }

    @Test(arguments: [
        "aaru is great",
        "mail me at owl@aaru.example",
        "@aarument",
        "@aaru_fan",
        "@@aaru",
        "@aaru@home",
        "@ aaru",
        "",
    ])
    func anythingElseIsNot(body: String) {
        #expect(!AISharingAsk.tagsAaru(body))
    }
}
