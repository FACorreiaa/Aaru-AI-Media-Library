import Testing
@testable import Aaru

/// LIB-009: the slider saves once, however the rating was moved.
@MainActor
struct RatingDraftTests {
    private final class Saves {
        var values: [Double] = []
    }

    private let saves = Saves()

    private func save(_ value: Double) {
        saves.values.append(value)
    }

    @Test func aHeldThumbNeverSaves() async throws {
        let draft = RatingDraft(pause: .milliseconds(10))
        draft.hold(at: RatingDraft.resting)
        draft.move(to: 6, save)
        try await Task.sleep(for: .milliseconds(100))
        #expect(saves.values.isEmpty)
        #expect(draft.moved == 6)
        draft.move(to: 7.5, save)
        draft.release(save)
        try await wait { !saves.values.isEmpty }
        #expect(saves.values == [7.5])
    }

    @Test func theSavedRatingShowsUntilTheTitleHasIt() {
        let draft = RatingDraft()
        draft.move(to: 8, save)
        draft.settle()
        #expect(draft.moved == 8)
        draft.flush(save)
        #expect(draft.moved == 8)
        draft.settle()
        #expect(draft.moved == nil)
    }

    @Test func lettingGoWhereItRestsSavesFive() {
        let draft = RatingDraft()
        draft.hold(at: RatingDraft.resting)
        draft.release(save)
        draft.flush(save)
        #expect(saves.values == [5])
    }

    @Test func aRunOfStepsIsOneSave() async throws {
        let draft = RatingDraft(pause: .milliseconds(50))
        for value in [5.5, 6, 6.5] {
            draft.move(to: value, save)
        }
        try await wait { !saves.values.isEmpty }
        try await Task.sleep(for: .milliseconds(150))
        #expect(saves.values == [6.5])
    }

    @Test func leavingSavesWhatWaitsOnce() {
        let draft = RatingDraft()
        draft.move(to: 0, save)
        draft.flush(save)
        draft.flush(save)
        #expect(saves.values == [0])
    }

    @Test func clearingForgetsWhatWaits() async throws {
        let draft = RatingDraft(pause: .milliseconds(10))
        draft.move(to: 3, save)
        draft.clear()
        try await Task.sleep(for: .milliseconds(100))
        draft.flush(save)
        #expect(saves.values.isEmpty)
    }

    private func wait(for condition: () -> Bool) async throws {
        for _ in 0 ..< 200 where !condition() {
            try await Task.sleep(for: .milliseconds(10))
        }
    }
}
