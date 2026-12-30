package app.aaru.feature.firstrun

import app.aaru.rules.Onboarding.Kind

/** From one screen to another, and out. */
internal class Moves(val onNext: () -> Unit = {}, val onBack: () -> Unit = {}, val onSkip: () -> Unit = {})

/** What the user can do in the flow. The empty defaults are for previews and pictures. */
internal class FirstRunCallbacks(
    val onChange: ((FirstRunState) -> FirstRunState) -> Unit = {},
    val moves: Moves = Moves(),
    val onRows: (Kind) -> Unit = {},
    val onAnswer: (Boolean) -> Unit = {},
    val onBring: (StartedImport?) -> Unit = {}
)

internal fun FirstRunState.ways(on: FirstRunCallbacks): PageWays =
    PageWays(on.moves.onSkip, on.moves.onBack.takeIf { canGoBack }, busy)
