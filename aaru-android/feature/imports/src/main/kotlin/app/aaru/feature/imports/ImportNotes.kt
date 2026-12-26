package app.aaru.feature.imports

import android.content.res.Resources
import app.aaru.data.CallResult
import app.aaru.data.imports.PickedFile
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.rules.ImportAsk
import app.aaru.rules.ImportSource
import java.util.UUID

/** Why an import did not begin. */
internal sealed interface NotBegun {
    data class Failed(val why: CallResult.Failure) : NotBegun

    data object Unreadable : NotBegun

    data class TooLarge(val source: ImportSource) : NotBegun

    /** Trakt was asked, and did not finish. */
    data object TraktFailed : NotBegun

    /** There is no file picker, or no browser. */
    data object NoApp : NotBegun
}

/** What a screen that starts imports is told once. */
internal sealed interface Begun {
    data class Import(val id: UUID) : Begun

    /** A page to open in the browser. */
    data class Page(val url: String) : Begun

    data class Not(val why: NotBegun) : Begun
}

internal fun PickedFile.problem(source: ImportSource): NotBegun? = when (this) {
    is PickedFile.Read -> null
    PickedFile.TooLarge -> NotBegun.TooLarge(source)
    PickedFile.Unreadable -> NotBegun.Unreadable
}

internal fun NotBegun.toast(words: Resources): Toast = Toast(
    when (this) {
        is NotBegun.Failed -> why.words(words)

        NotBegun.Unreadable -> words.getString(R.string.import_file_unreadable)

        is NotBegun.TooLarge -> words.getString(
            if (source.asks == ImportAsk.History) R.string.import_file_large_history else R.string.import_file_large,
            source.mostBytes / BYTES_IN_MB
        )

        NotBegun.TraktFailed -> words.getString(R.string.import_trakt_failed)

        NotBegun.NoApp -> words.getString(R.string.import_no_app)
    },
    ToastTone.Problem
)

internal fun CallResult.Failure.words(words: Resources): String = when (this) {
    CallResult.Offline -> words.getString(Design.string.offline)
    is CallResult.Refused -> message ?: words.getString(Design.string.went_wrong)
}

private const val BYTES_IN_MB = 1024 * 1024
