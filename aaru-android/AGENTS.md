# Aaru for Android

<!-- ui-rules:android -->

## Android UI rules

- **Native navigation:** Use a navigation bar (3–5 destinations) and this repo's Compose navigation. NEVER put a web-style top-left logo on every screen, hide primary routes in a hamburger menu, or show tutorial tooltips on first tap.
- **Platform fidelity:** Use bottom sheets for mid-flow choices, not top-anchored web modals. Never swallow or block system back, predictive back included.
- **Safe areas and gestures:** Draw edge to edge and respect the system bar, cutout and gesture insets on every scroll container and sticky bar. Inset horizontal carousels and sliders, or yield at the edges, so they do not hijack the back gesture.
- **Ergonomics and targets:** Minimum touch target **48×48 dp**; the drawn icon may be smaller. Keep primary actions in the lower thumb zone. Never put a destructive action where the thumb rests, or a primary action in an unreachable top corner.
- **Font scale:** Use `sp` for text, never fixed heights that clip it at 200% font scale. Use lazy lists for long content, not a `Column` over unbounded lists. Verify the keyboard never covers the focused input or the submit button.
- **True dark mode:** Do NOT invert the light palette. Use stepped dark gray surfaces, not pure `#000` everywhere, and lower accent saturation.
- **Offline states:** Never answer a dropped connection with a generic "Something went wrong". Show an offline indicator, keep cached content, and offer an explicit retry.
- **Single framework era:** Match the repo's API generation. NEVER mix deprecated and current patterns, such as `LiveData` with `StateFlow`, or Material 2 with Material 3 components.

<!-- /ui-rules:android -->
