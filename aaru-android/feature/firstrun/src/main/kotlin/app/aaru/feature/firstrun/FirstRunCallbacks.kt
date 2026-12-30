package app.aaru.feature.firstrun

import app.aaru.rules.Onboarding.Kind

/** What the user can do in the flow. The empty defaults are for previews and pictures. */
internal class FirstRunCallbacks(
    val onChange: ((FirstRunState) -> FirstRunState) -> Unit = {},
    val onNext: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onSkip: () -> Unit = {},
    val onRows: (Kind) -> Unit = {},
    val onAnswer: (Boolean) -> Unit = {}
)

internal fun FirstRunState.ways(on: FirstRunCallbacks): PageWays =
    PageWays(on.onSkip, on.onBack.takeIf { canGoBack }, busy)
